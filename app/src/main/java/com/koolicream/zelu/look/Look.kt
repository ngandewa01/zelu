package com.koolicream.zelu

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** A theme's letters: running text, and the wider cuts for money, titles and the word "zelu". Bundled, so they work offline. */
internal class ZeluFonts(val text: FontFamily, val figure: FontFamily, val title: FontFamily, val word: FontFamily)

private fun one(res: Int) = FontFamily(Font(res, FontWeight.SemiBold))
private val ARCHIVO by lazy { ZeluFonts(
    FontFamily(Font(R.font.archivo_regular, FontWeight.Normal), Font(R.font.archivo_medium, FontWeight.Medium), Font(R.font.archivo_semibold, FontWeight.SemiBold)),
    one(R.font.archivo_figure), one(R.font.archivo_title), one(R.font.archivo_word)) }
private val ANEK by lazy { ZeluFonts(
    FontFamily(Font(R.font.anek_regular, FontWeight.Normal), Font(R.font.anek_medium, FontWeight.Medium), Font(R.font.anek_semibold, FontWeight.SemiBold)),
    one(R.font.anek_figure), one(R.font.anek_title), one(R.font.anek_word)) }

/** The look in use: its theme, colours, letters and motion. Reading these while drawing follows a theme change by itself. */
internal object Look {
    val skin: Skin get() = Skin.of(PALETTES.getOrNull(ZTheme.palette)?.name)
    val colors: ZeluColors get() = zeluColors(skin, ZTheme.dark)
    val fonts: ZeluFonts get() = fontsOf(skin)
    fun fontsOf(s: Skin) = if (s == Skin.CHIT_BOARD) ANEK else ARCHIVO

    // The mock's three curves. Things arrive fast and settle softly; sheets glide.
    val easeOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val easeDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    val easeCount = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    /** Text exactly as the mock sets it: lines 1.4 times the size with the letters centred, and figures of one width. */
    fun text(size: Float, weight: FontWeight = FontWeight.Normal, family: FontFamily = fonts.text, line: TextUnit = 1.4.em, spacing: TextUnit = 0.sp) =
        TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, lineHeight = line, letterSpacing = spacing, fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
}

/** A raised surface: the mock's soft shadows, then the shape filled with [fill]. */
internal fun Modifier.raised(shape: Shape, shades: List<Shade>, fill: Color): Modifier =
    (if (shades.isEmpty()) this else drawBehind {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        drawIntoCanvas { c ->
            shades.forEach { s ->
                val p = Paint().apply { color = fill }
                // A CSS blur of b spreads as far as an Android shadow of 0.87 b.
                p.asFrameworkPaint().setShadowLayer((s.blur * 0.866f).dp.toPx(), 0f, s.y.dp.toPx(), s.color.toArgb())
                c.drawPath(path, p)
            }
        }
    }).clip(shape).background(fill)
