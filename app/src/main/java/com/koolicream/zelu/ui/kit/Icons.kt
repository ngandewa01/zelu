package com.koolicream.zelu.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.ui.theme.rememberPath

// The mock's one line icon set, on its 24-unit grid, copied path for path (design/mock/final.html, var P and NAV).
object Ico {
    const val eye = "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"
    const val pupil = "M12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z"
    const val slash = "M4 4l16 16"
    const val menu = "M4 7h16M4 12h16M4 17h16"
    const val chevL = "M15 5l-7 7 7 7"
    const val chevR = "M9 5l7 7-7 7"
    const val chevD = "M6 9l6 6 6-6"
    const val plus = "M12 5v14M5 12h14"
    const val close = "M6 6l12 12M18 6L6 18"
    const val check = "M5 12.5l4.5 4.5L19 7"
    const val tag = "M3 12V4h8l10 10-8 8zM7.5 7.5h.01"
    const val sms = "M4 5h16v11H9l-5 4z"
    const val cal = "M4 6h16v14H4zM4 10h16M8 3v5M16 3v5"
    const val file = "M6 3h8l4 4v14H6zM14 3v4h4"
    const val incoming = "M17 7L7 17M7 9v8h8"
    const val list = "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"
    const val steady = "M3 15l6-4 4 3 8-6"
    const val trend = "M3 17l6-6 4 4 8-8M15 7h6v6"
    const val moon = "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"
    const val sunRays = "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"
    const val sunCore = "M12 8a4 4 0 1 1 0 8 4 4 0 0 1 0-8z"

    // Tab icons: outline when off; when on, filled parts act out the meaning.
    const val homeOff = "M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z"
    const val homeWalls = "M5 11.2h14V19a1 1 0 0 1-1 1h-4v-5.5h-4V20H6a1 1 0 0 1-1-1z"
    const val homeRoof = "M3 11.5L12 4l9 7.5"
    const val payOff = "M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6"
    const val payBody = "M5.5 2.5h13v19l-3.25-2.2L12 21.5l-3.25-2.2L5.5 21.5z"
    const val payLines = "M9 8h6M9 12h6"
    const val insOff = "M12 3a9 9 0 1 0 9 9h-9zM15 3.5A9 9 0 0 1 20.5 9H15z"
    const val insPie = "M11 4a9 9 0 1 0 9 9h-9z"
    const val insSlice = "M14 1.5a8.5 8.5 0 0 1 8.5 8.5H14z"
    const val billsOff = "M4 6h16v14H4zM4 10h16M8 3v5M16 3v5"
    const val billsRings = "M8 3v4M16 3v4"
    const val billsTop = "M4 7a1 1 0 0 1 1-1h14a1 1 0 0 1 1 1v3H4z"
    const val billsPage = "M4 11h16v8a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1z"
    const val billsTick = "M9 15.5l2 2 4-4"
}

/** One layer of an icon: its path, and whether it is stroked (with this width, in grid units) or filled. */
class IcLayer(val d: String, val color: Color, val stroke: Float? = 1.75f)

/** A line icon from the mock: [d] stroked in [color], [size] square, stroke in grid units like the SVG (scales with size). */
@Composable
fun Ic(d: String, color: Color, size: Dp = 24.dp, stroke: Float = 1.75f, modifier: Modifier = Modifier) =
    IcLayers(listOf(IcLayer(d, color, stroke)), size, modifier)

@Composable
fun IcLayers(layers: List<IcLayer>, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val paths: List<Path> = layers.map { rememberPath(it.d) }
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            layers.forEachIndexed { i, l ->
                val st = l.stroke
                if (st == null) drawPath(paths[i], l.color, style = Fill)
                else drawPath(paths[i], l.color, style = Stroke(width = st, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
