package com.paulalexander.mcideck

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.PathParser
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class SheetSize(val label: String, val perPage: Int) {
    HALF("Half sheet", 2),
    QUARTER("Quarter sheet", 4)
}

// Builds the printable patient deck as a PDF on US Letter paper.
// Everything is drawn as vectors, so it prints sharp.
object PdfDeck {
    private const val PAGE_W = 612   // US Letter in points
    private const val PAGE_H = 792
    private const val MARGIN = 18f

    private val INK = 0xFF15191D.toInt()
    private val MUTED = 0xFF5D656D.toInt()
    private val LINE = 0xFFC9CED3.toInt()
    private val RED = 0xFFC8312B.toInt()
    private val YELLOW = 0xFFE9B824.toInt()
    private val GREEN = 0xFF2F8A4A.toInt()
    private val BLACK = 0xFF1B1B1B.toInt()

    private val COND = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val SANS = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val SANS_BOLD = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val SANS_ITALIC = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
    private val MONO = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    private val MONO_BOLD = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    // Paul's injury colors, same as the app.
    private fun markInt(m: Mark) = when (m) {
        Mark.BURN, Mark.PENETRATING -> 0xFFD7261E.toInt()
        Mark.CHEMICAL -> 0xFF1E9E3E.toInt()
        Mark.BLUNT -> 0xFF1F5FD1.toInt()
    }

    private fun tagInt(t: Tag) = when (t) {
        Tag.DECEASED -> BLACK
        Tag.IMMEDIATE -> RED
        Tag.DELAYED -> YELLOW
        Tag.MINOR -> GREEN
    }

    // ----- Body figure paths, read once from the vector drawables -----

    private class Figure(val x: Float, val y: Float, val w: Float, val h: Float, val paths: List<Pair<Path, Float>>)

    private var front: Figure? = null
    private var back: Figure? = null

    private fun loadFigure(context: Context, res: Int, x: Float, y: Float, w: Float, h: Float): Figure {
        val ns = "http://schemas.android.com/apk/res/android"
        val out = mutableListOf<Pair<Path, Float>>()
        val parser = context.resources.getXml(res)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "path") {
                val data = parser.getAttributeValue(ns, "pathData") ?: continue
                val width = parser.getAttributeFloatValue(ns, "strokeWidth", 1.8f)
                PathParser.createPathFromPathData(data)?.let { out += it to width }
            }
        }
        parser.close()
        return Figure(x, y, w, h, out)
    }

    // Body area shapes (see BodyRegions), parsed once.
    private val regionCache = HashMap<String, Path>()
    private fun regionPath(inj: Injury): Path? {
        val d = BodyRegions.pathFor(inj) ?: return null
        return regionCache.getOrPut(d) { PathParser.createPathFromPathData(d) }
    }

    private fun figures(context: Context): Pair<Figure, Figure> {
        val f = front ?: loadFigure(context, R.drawable.body_front, 476f, 10f, 329f, 777f).also { front = it }
        val b = back ?: loadFigure(context, R.drawable.body_back, 485f, 841f, 317f, 779f).also { back = it }
        return f to b
    }

    // Draws one view of the body, height h, top-left at (left, top). Returns its width.
    private fun drawFigure(c: Canvas, fig: Figure, injuries: List<Injury>, isBack: Boolean, left: Float, top: Float, h: Float, numbers: Boolean): Float {
        val k = h / fig.h
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = INK; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        c.save()
        c.translate(left, top)
        c.scale(k, k)
        c.translate(-fig.x, -fig.y)
        for ((p, w) in fig.paths) {
            stroke.strokeWidth = maxOf(w, 0.9f / k)
            c.drawPath(p, stroke)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
        val num = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); typeface = MONO_BOLD; textSize = 6.5f / k; textAlign = Paint.Align.CENTER }
        for (inj in injuries) {
            val s = inj.spot
            if (s.back != isBack) continue
            val cx = inj.drawX()
            val oval = RectF(cx - s.rx, s.y - s.ry, cx + s.rx, s.y + s.ry)
            val col = markInt(inj.mark)
            val area = regionPath(inj)
            if (area != null) {
                if (inj.mark == Mark.PENETRATING) {
                    // Red stripes over the area, so it reads differently from a burn.
                    c.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 38 })
                    c.save()
                    c.clipPath(area)
                    val b = RectF().also { area.computeBounds(it, true) }
                    val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 2.2f }
                    var lx = b.left - b.height()
                    while (lx < b.right) { c.drawLine(lx, b.bottom, lx + b.height(), b.top, stripe); lx += 7f }
                    c.restore()
                    c.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = 1.6f })
                } else {
                    c.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; alpha = 115 })
                    c.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = 1.0f })
                }
            }
            if (numbers) {
                val r = 5f / k
                val nx = if (cx <= BODY_MIDLINE) oval.right + r * 0.6f else oval.left - r * 0.6f
                val ny = oval.top + r * 0.2f
                c.drawCircle(nx, ny, r, dot)
                c.drawText("${inj.number}", nx, ny + num.textSize * 0.35f, num)
            }
        }
        c.restore()
        return fig.w * k
    }

    // ----- Text helpers -----

    private fun paint(size: Float, face: Typeface, color: Int = INK) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color }

    // Wrapped text. Returns its height.
    private fun text(c: Canvas, s: String, x: Float, y: Float, width: Float, p: TextPaint, maxLines: Int = 20): Float {
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, p, width.toInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.12f)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        c.save(); c.translate(x, y); layout.draw(c); c.restore()
        return layout.height.toFloat()
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, color: Int = MUTED) {
        val p = paint(5.6f, MONO, color).apply { letterSpacing = 0.12f }
        c.drawText(s.uppercase(), x, y + 5.6f, p)
    }

    private fun box(c: Canvas, r: RectF, width: Float = 0.9f, color: Int = INK) {
        c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; this.color = color })
    }

    private fun fill(c: Canvas, r: RectF, color: Int) {
        c.drawRect(r, Paint().apply { this.color = color })
    }

    private fun dashed(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int = MUTED) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = 0.7f; pathEffect = DashPathEffect(floatArrayOf(3f, 2.5f), 0f) }
        c.drawLine(x1, y1, x2, y2, p)
    }

    // Black number block, title, subtitle, system strip, 4-color stripe. Returns the bottom.
    private fun header(c: Canvas, x: Float, y: Float, w: Float, h: Float, p: Patient, scene: Scene, numSize: Float, titleSize: Float, sub: String, system: String): Float {
        val numW = h * 1.25f
        fill(c, RectF(x, y, x + numW, y + h), INK)
        val np = paint(numSize, COND, 0xFFFFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
        c.drawText("%02d".format(p.number), x + numW / 2, y + h / 2 + numSize * 0.36f, np)
        val stripW = h * 0.32f
        fill(c, RectF(x + w - stripW, y, x + w, y + h), INK)
        c.save()
        c.translate(x + w - stripW / 2 + 2.2f, y + h / 2)
        c.rotate(-90f)
        val sp = paint(6.3f, SANS_BOLD, 0xFFFFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.12f }
        // Shrink long names (JumpSTART) so they fit inside the strip.
        val room = h - 8f
        val wide = sp.measureText(system)
        if (wide > room) sp.textSize *= room / wide
        c.drawText(system, 0f, 0f, sp)
        c.restore()
        box(c, RectF(x, y, x + w, y + h), 1.2f)
        val tx = x + numW + 9f
        val tw = w - numW - stripW - 16f
        val tp = paint(titleSize, COND).apply { letterSpacing = 0.03f }
        val title = (scene.name + if (titleSize > 11f) " · " + scene.place else "").uppercase()
        c.drawText(android.text.TextUtils.ellipsize(title, tp, tw, android.text.TextUtils.TruncateAt.END).toString(), tx, y + h / 2 - 1f, tp)
        text(c, sub, tx, y + h / 2 + 2f, tw, paint(7f, SANS, MUTED), maxLines = 2)
        val sy = y + h
        val seg = w / 4
        listOf(BLACK, RED, YELLOW, GREEN).forEachIndexed { i, col -> fill(c, RectF(x + i * seg, sy, x + (i + 1) * seg, sy + 3f), col) }
        return sy + 3f
    }

    private fun systemFor(p: Patient) = if (p.isChild) "JumpSTART" else "START"

    private fun evaluator(c: Canvas, x: Float, y: Float, w: Float, p: Patient, long: Boolean) {
        val g = Triage.grade(p)
        dashed(c, x, y, x + w, y)
        val sq = 11f
        val top = y + 7f
        fill(c, RectF(x + 8f, top, x + 8f + sq, top + sq), tagInt(g.tag))
        box(c, RectF(x + 8f, top, x + 8f + sq, top + sq), 0.8f)
        val tp = paint(10.5f, COND).apply { letterSpacing = 0.04f }
        c.drawText(g.tag.label.uppercase(), x + 8f + sq + 6f, top + sq - 1.5f, tp)
        val tagW = tp.measureText(g.tag.label.uppercase())
        if (long) {
            val step = g.steps[g.decidingStep]
            c.drawText(step.answer, x + 8f + sq + 12f + tagW, top + sq - 2f, paint(6.8f, SANS, MUTED))
        }
        val ep = paint(5.4f, MONO, MUTED).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f }
        c.drawText(if (long) "✂ EVALUATOR · FOLD OR TEAR OFF" else "✂ EVALUATOR", x + w - 8f, top + sq - 2.5f, ep)
    }

    private fun fmtVital(v: Int?) = v?.toString() ?: "—"

    // ----- Half sheet: 2 per page, full details -----

    private fun halfSheet(c: Canvas, ctx: Context, x: Float, y: Float, w: Float, h: Float, p: Patient, scene: Scene) {
        val d = p.details!!
        val (frontFig, backFig) = figures(ctx)
        val lb = Math.round(d.weightKg * 2.2046)
        val sub = "${if (p.male) "Male" else "Female"} · ${p.ageText} · ${d.weightKg} kg ($lb lb) · Allergies: ${d.allergies} · Meds: ${d.meds}"
        val top = header(c, x, y, w, 44f, p, scene, 30f, 13f, sub, systemFor(p))
        val bottomStrip = 26f
        val bodyBottom = y + h - bottomStrip
        box(c, RectF(x, y, x + w, y + h), 1.2f)

        val leftW = w * 0.64f
        val pad = 9f
        val lx = x + pad
        val cw = leftW - pad * 2
        c.drawLine(x + leftW, top, x + leftW, bodyBottom, Paint().apply { color = LINE; strokeWidth = 0.8f })

        var cy = top + 8f
        label(c, "Found", lx, cy); cy += 9f
        cy += text(c, p.seen, lx, cy, cw, paint(7.6f, SANS), maxLines = 3) + 6f

        // Triage checks
        val checks = p.checks()
        val cellW = cw / 4
        val cellH = 30f
        checks.forEachIndexed { i, ch ->
            val r = RectF(lx + i * cellW + 1f, cy, lx + (i + 1) * cellW - 1f, cy + cellH)
            box(c, r, 0.9f)
            label(c, ch.label, r.left + 4f, r.top + 4f)
            text(c, ch.answer, r.left + 4f, r.top + 13f, r.width() - 7f, paint(7.2f, MONO_BOLD), maxLines = 2)
        }
        cy += cellH + 6f

        // Vital signs
        val vit = listOf(
            "HR" to fmtVital(d.hr),
            "RR" to if (p.vitals.breathing || p.vitals.breathesAfterAirway || p.vitals.breathesAfterRescue) "${p.vitals.respRate}" else "0",
            "GCS" to "${d.gcs}",
            "Skin" to d.skin
        )
        val vr = RectF(lx, cy, lx + cw, cy + 26f)
        box(c, vr, 0.9f)
        val weights = listOf(1f, 1f, 1f, 2f)   // no BP or SpO2: no equipment during MCI triage
        var vx = lx
        vit.forEachIndexed { i, (k, v) ->
            val vw = cw * weights[i] / weights.sum()
            if (i > 0) c.drawLine(vx, cy, vx, cy + 26f, Paint().apply { color = INK; strokeWidth = 0.6f })
            label(c, k, vx + 4f, cy + 3.5f)
            text(c, v, vx + 4f, cy + 12f, vw - 6f, paint(if (v.length > 8) 6.4f else 9f, MONO_BOLD), maxLines = 1)
            vx += vw
        }
        cy += 26f + 7f

        // Injuries and moulage
        val half = (cw - 10f) / 2
        label(c, "Injuries", lx, cy)
        label(c, "Moulage", lx + half + 10f, cy)
        val injText = if (d.injuryLines.isEmpty()) "No visible injuries"
        else d.injuryLines.mapIndexed { i, s -> "${i + 1}  $s" }.joinToString("\n")
        val h1 = text(c, injText, lx, cy + 9f, half, paint(7f, SANS), maxLines = 5)
        val h2 = text(c, d.moulage, lx + half + 10f, cy + 9f, half, paint(7f, SANS), maxLines = 5)
        cy += 9f + maxOf(h1, h2) + 6f

        // Role player
        if (cy < bodyBottom - 24f) {
            label(c, "Role player", lx, cy)
            val rh = text(c, d.rolePlay, lx + 6f, cy + 9f, cw - 6f, paint(7f, SANS_ITALIC), maxLines = ((bodyBottom - cy - 14f) / 8.5f).toInt().coerceIn(1, 4))
            fill(c, RectF(lx, cy + 9f, lx + 1.6f, cy + 9f + rh), INK)
        }

        // Body figures
        val fx = x + leftW
        val fw = w - leftW
        val figH = minOf(bodyBottom - top - 30f, (fw - 24f) / 2 * frontFig.h / frontFig.w)
        val oneW = frontFig.w * figH / frontFig.h
        val gap = (fw - oneW * 2) / 3
        drawFigure(c, frontFig, p.injuries, false, fx + gap, top + 10f, figH, numbers = true)
        drawFigure(c, backFig, p.injuries, true, fx + gap * 2 + oneW, top + 10f, figH, numbers = true)
        val lp = paint(5.6f, MONO, MUTED).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.12f }
        c.drawText("FRONT", fx + gap + oneW / 2, bodyBottom - 8f, lp)
        c.drawText("BACK", fx + gap * 2 + oneW * 1.5f, bodyBottom - 8f, lp)

        evaluator(c, x, bodyBottom, w, p, long = true)
    }

    // ----- Quarter sheet: 4 per page, figure + criteria -----

    private fun quarterSheet(c: Canvas, ctx: Context, x: Float, y: Float, w: Float, h: Float, p: Patient, scene: Scene) {
        val (frontFig, backFig) = figures(ctx)
        val sub = "${if (p.male) "Male" else "Female"} · ${p.ageText}"
        val top = header(c, x, y, w, 36f, p, scene, 24f, 10f, sub, systemFor(p))
        box(c, RectF(x, y, x + w, y + h), 1.2f)
        val bottomStrip = 25f
        val bodyBottom = y + h - bottomStrip
        val pad = 9f

        val figH = 172f
        val oneW = frontFig.w * figH / frontFig.h
        val fx = x + (w - oneW * 2 - 24f) / 2
        drawFigure(c, frontFig, p.injuries, false, fx, top + 8f, figH, numbers = false)
        drawFigure(c, backFig, p.injuries, true, fx + oneW + 24f, top + 8f, figH, numbers = false)
        val lp = paint(5.2f, MONO, MUTED).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.12f }
        c.drawText("FRONT", fx + oneW / 2, top + figH + 16f, lp)
        c.drawText("BACK", fx + oneW * 1.5f + 24f, top + figH + 16f, lp)

        var cy = top + figH + 24f
        cy += text(c, p.seen, x + pad, cy, w - pad * 2, paint(7.6f, SANS), maxLines = 3) + 6f

        val rowH = 15f
        val checks = p.checks()
        val tr = RectF(x + pad, cy, x + w - pad, cy + rowH * checks.size)
        box(c, tr, 0.9f)
        checks.forEachIndexed { i, ch ->
            val ry = cy + i * rowH
            if (i > 0) c.drawLine(tr.left, ry, tr.right, ry, Paint().apply { color = LINE; strokeWidth = 0.6f })
            c.drawText(ch.label, tr.left + 5f, ry + rowH - 4.5f, paint(7.4f, SANS))
            val ap = paint(7.4f, MONO_BOLD).apply { textAlign = Paint.Align.RIGHT }
            val ans = android.text.TextUtils.ellipsize(ch.answer, ap, tr.width() * 0.62f, android.text.TextUtils.TruncateAt.END).toString()
            c.drawText(ans, tr.right - 5f, ry + rowH - 4.5f, ap)
        }

        evaluator(c, x, bodyBottom, w, p, long = false)
    }

    // ----- Document -----

    fun build(context: Context, scene: Scene, patients: List<Patient>, size: SheetSize): File {
        val doc = PdfDocument()
        try {
        val per = size.perPage
        val pages = (patients.size + per - 1) / per
        for (pg in 0 until pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pg + 1).create())
            val c = page.canvas
            val usableW = PAGE_W - MARGIN * 2
            val usableH = PAGE_H - MARGIN * 2
            for (slot in 0 until per) {
                val idx = pg * per + slot
                if (idx >= patients.size) break
                val p = patients[idx]
                if (size == SheetSize.HALF) {
                    val cellH = usableH / 2
                    val y = MARGIN + slot * cellH
                    halfSheet(c, context, MARGIN, y + 4f, usableW, cellH - 8f, p, scene)
                } else {
                    val cellW = usableW / 2
                    val cellH = usableH / 2
                    val x = MARGIN + (slot % 2) * cellW
                    val y = MARGIN + (slot / 2) * cellH
                    quarterSheet(c, context, x + 4f, y + 4f, cellW - 8f, cellH - 8f, p, scene)
                }
            }
            // Cut lines
            if (size == SheetSize.HALF) dashed(c, 0f, PAGE_H / 2f, PAGE_W.toFloat(), PAGE_H / 2f, LINE)
            else {
                dashed(c, 0f, PAGE_H / 2f, PAGE_W.toFloat(), PAGE_H / 2f, LINE)
                dashed(c, PAGE_W / 2f, 0f, PAGE_W / 2f, PAGE_H.toFloat(), LINE)
            }
            doc.finishPage(page)
        }
        val dir = File(context.cacheDir, "decks").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }   // keep only the latest deck
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date())
        val name = "MCI-Deck-${scene.id}-${patients.size}pts-${size.name.lowercase()}-$stamp.pdf"
        val file = File(dir, name)
        FileOutputStream(file).use { doc.writeTo(it) }
        return file
        } finally {
            doc.close()   // frees the page memory even if something failed
        }
    }

    // Copies the PDF to the phone's Downloads folder (Android 10 and newer). Returns true if saved.
    fun saveToDownloads(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out -> FileInputStream(file).use { it.copyTo(out) } }
                ?: throw java.io.IOException("Couldn't open Downloads")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)   // don't leave an empty file in Downloads
            false
        }
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share patient deck").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun print(context: Context, file: File) {
        val pm = context.getSystemService(PrintManager::class.java) ?: return
        pm.print(file.nameWithoutExtension, object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(
                    PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true
                )
            }
            override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                try {
                    FileInputStream(file).use { input -> FileOutputStream(dest.fileDescriptor).use { input.copyTo(it) } }
                    cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    cb.onWriteFailed(e.message)
                }
            }
        }, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_LETTER).build())
    }
}
