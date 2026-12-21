package com.paulalexander.mcideck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// The body figure from the paper triage tag (public domain artwork), with
// injuries drawn on top as red hatched ovals.

private class ViewBox(val x: Float, val y: Float, val w: Float, val h: Float)

private val FRONT = ViewBox(476f, 10f, 329f, 777f)
private val BACK = ViewBox(485f, 841f, 317f, 779f)

// Paul's injury colors: burns red, chemical green, blunt blue, penetrating a red circle.
val MarkRed = Color(0xFFD7261E)
val MarkGreen = Color(0xFF1E9E3E)
val MarkBlue = Color(0xFF1F5FD1)

fun markColor(m: Mark): Color = when (m) {
    Mark.BURN, Mark.PENETRATING -> MarkRed
    Mark.CHEMICAL -> MarkGreen
    Mark.BLUNT -> MarkBlue
}

@Composable
fun BodyFigure(injuries: List<Injury>, back: Boolean, modifier: Modifier = Modifier) {
    val vb = if (back) BACK else FRONT
    Box(modifier.aspectRatio(vb.w / vb.h)) {
        Image(
            painterResource(if (back) R.drawable.body_back else R.drawable.body_front),
            contentDescription = if (back) "Body, back view" else "Body, front view",
            modifier = Modifier.fillMaxSize()
        )
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / vb.w
            for (inj in injuries) {
                val s = inj.spot
                if (s.back != back) continue
                val cx = (inj.drawX() - vb.x) * k
                val cy = (s.y - vb.y) * k
                val oval = Rect(cx - s.rx * k, cy - s.ry * k, cx + s.rx * k, cy + s.ry * k)

                val color = markColor(inj.mark)
                if (inj.mark == Mark.PENETRATING) {
                    // Red circle, not filled.
                    drawOval(color, topLeft = oval.topLeft, size = oval.size, style = Stroke(width = maxOf(3.5f * k, 2.dp.toPx())))
                } else {
                    drawOval(color.copy(alpha = 0.45f), topLeft = oval.topLeft, size = oval.size)
                    drawOval(color, topLeft = oval.topLeft, size = oval.size, style = Stroke(width = maxOf(1.5f * k, 1.dp.toPx())))
                }
            }
        }
    }
}
