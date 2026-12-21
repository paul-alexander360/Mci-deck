package com.paulalexander.mcideck

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Instructor mode: build a printable deck of patient sheets.

private val tagOrder = listOf(Tag.IMMEDIATE, Tag.DELAYED, Tag.MINOR, Tag.DECEASED)

@Composable
fun BuildDeckScreen(system: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scene by remember { mutableStateOf(Scenes.busRollover) }
    val counts = remember { mutableStateMapOf<Tag, Int>().apply { putAll(PatientGenerator.tagCounts(Scenes.busRollover, 24)) } }
    var size by remember { mutableStateOf(SheetSize.HALF) }
    var working by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<File?>(null) }
    var savedToDownloads by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val total = tagOrder.sumOf { counts[it] ?: 0 }

    fun fill(n: Int) { counts.putAll(PatientGenerator.tagCounts(scene, n)) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Build a patient deck", null, "HOME", onBack, right = { SystemChip(system) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel("Incident")
            for (s in Scenes.all) SceneRow(s.name, s.hint, scene == s) {
                scene = s; fill(total.coerceAtLeast(1)); made = null
            }

            SectionLabel("Patients by color")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fill with the scene's usual mix:", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                for (n in listOf(10, 24, 50)) SquareButton("$n", Color.White, Ink) { fill(n); made = null }
            }
            for (t in tagOrder) {
                CountRow(t, counts[t] ?: 0) { counts[t] = it.coerceIn(0, 100); made = null }
            }
            Text(
                "Total: $total patients · ${(total + size.perPage - 1) / size.perPage} pages",
                color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
            )

            SectionLabel("Sheet size")
            Segmented(listOf("Half · 2/page", "Quarter · 4/page"), selected = size.ordinal) {
                size = SheetSize.entries[it]; made = null
            }
            Text(
                if (size == SheetSize.HALF) "Full details: vitals, injuries, moulage, role player notes, front and back figure."
                else "Body figure, what you see, and the ${if (system == "SALT") "START" else system} checks only.",
                color = Muted, fontSize = 12.sp, lineHeight = 16.sp
            )
            Text(
                "Children 1 to 8 are graded with JumpSTART. Every sheet has a fold-off evaluator strip with the right tag.",
                color = Muted, fontSize = 12.sp, lineHeight = 16.sp
            )

            val file = made
            if (file != null) {
                Column(
                    Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("DECK READY", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Text(
                        if (savedToDownloads) "Saved to your Downloads folder as ${file.name}"
                        else "Made ${file.name}. Tap SHARE to save it to Files or Drive.",
                        color = Ink, fontSize = 13.sp, lineHeight = 18.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SquareButton("PRINT", Ink, Color.White) { PdfDeck.print(context, file) }
                        SquareButton("SHARE", Ink, Color.White) { PdfDeck.share(context, file) }
                    }
                }
            }
            error?.let { Text(it, color = TagRed, fontSize = 13.sp) }
        }
        BigButton(if (working) "MAKING PDF…" else "MAKE PDF", Modifier.padding(14.dp)) {
            if (working || total == 0) return@BigButton
            working = true; error = null
            val chosen = scene
            val want = counts.toMap()
            scope.launch {
                try {
                    val (f, saved) = withContext(Dispatchers.Default) {
                        val patients = PatientGenerator.generate(chosen, want)
                        val out = PdfDeck.build(context, chosen, patients, size)
                        out to runCatching { PdfDeck.saveToDownloads(context, out) }.getOrDefault(false)
                    }
                    made = f; savedToDownloads = saved
                } catch (e: Exception) {
                    error = "Couldn't make the PDF: ${e.message}"
                } finally {
                    working = false
                }
            }
        }
    }
}

@Composable
private fun CountRow(tag: Tag, count: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(16.dp).background(tagColor(tag)).border(BorderStroke(1.dp, Ink)))
        Text(tag.label.uppercase(), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f).padding(start = 4.dp))
        SquareButton("−", Color.White, Ink) { onChange(count - 1) }
        Text("$count", color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp,
            textAlign = TextAlign.Center, modifier = Modifier.width(40.dp))
        SquareButton("+", Color.White, Ink) { onChange(count + 1) }
    }
}
