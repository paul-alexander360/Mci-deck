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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// The body figure from the paper triage tag (public domain artwork), with
// injuries drawn on top as red hatched ovals.

private class ViewBox(val x: Float, val y: Float, val w: Float, val h: Float)

private val FRONT = ViewBox(476f, 10f, 329f, 777f)
private val BACK = ViewBox(485f, 841f, 317f, 779f)

// The figure's centre line, used to mirror a spot to the other side.
private const val MIDLINE = 640f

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
                // Spot x is for the patient's right. On the front view the patient's
                // right is on the viewer's left; on the back view it is on the right.
                val onViewerLeft = if (back) inj.left else !inj.left
                val x = if (!s.sided || onViewerLeft) s.x else 2 * MIDLINE - s.x
                val cx = (x - vb.x) * k
                val cy = (s.y - vb.y) * k
                val oval = Rect(cx - s.rx * k, cy - s.ry * k, cx + s.rx * k, cy + s.ry * k)

                drawOval(TagRed.copy(alpha = 0.18f), topLeft = oval.topLeft, size = oval.size)
                val gap = maxOf(7f * k, 3.dp.toPx())
                val line = maxOf(1.2f * k, 0.8.dp.toPx())
                clipPath(Path().apply { addOval(oval) }) {
                    var lx = oval.left - oval.height
                    while (lx < oval.right) {
                        drawLine(TagRed, Offset(lx, oval.bottom), Offset(lx + oval.height, oval.top), strokeWidth = line)
                        lx += gap
                    }
                }
                drawOval(
                    TagRed, topLeft = oval.topLeft, size = oval.size,
                    style = Stroke(width = maxOf(2.5f * k, 1.2.dp.toPx()))
                )
            }
        }
    }
}
