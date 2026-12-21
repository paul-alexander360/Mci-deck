package com.paulalexander.mcideck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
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

// Body area shapes, parsed once.
private val regionCache = HashMap<String, Path>()

private fun regionPath(inj: Injury): Path? {
    val d = BodyRegions.pathFor(inj) ?: return null
    return regionCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }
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
                if (inj.spot.back != back) continue
                val path = regionPath(inj) ?: continue
                val color = markColor(inj.mark)
                withTransform({
                    scale(k, k, pivot = Offset.Zero)
                    translate(-vb.x, -vb.y)
                }) {
                    if (inj.mark == Mark.PENETRATING) {
                        // Red stripes over the area, so it reads differently from a burn.
                        drawPath(path, color.copy(alpha = 0.15f))
                        clipPath(path) {
                            val b = path.getBounds()
                            var lx = b.left - b.height
                            while (lx < b.right) {
                                drawLine(color, Offset(lx, b.bottom), Offset(lx + b.height, b.top), strokeWidth = 2.2f)
                                lx += 7f
                            }
                        }
                        drawPath(path, color, style = Stroke(width = 1.6f))
                    } else {
                        drawPath(path, color.copy(alpha = 0.45f))
                        drawPath(path, color, style = Stroke(width = 1f))
                    }
                }
            }
        }
    }
}
