package com.koolicream.zelu.ui.theme

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.koolicream.zelu.R

// The mock's CSS, said in Compose: its variable fonts at the exact width and weight, its line heights, and its
// box-shadows (offset, blur and colour as written there).

private val families = HashMap<String, FontFamily>()

/** Archivo (Flickbook) or Anek Latin (Chit Board) at a CSS font-stretch [width] (%), with every weight the mock uses. */
@OptIn(ExperimentalTextApi::class)
fun zFamily(skin: Skin, width: Float = 100f): FontFamily = families.getOrPut("${skin.key}|$width") {
    val res = if (skin == Skin.CHIT) R.font.anek_latin else R.font.archivo
    FontFamily(listOf(400, 500, 600, 700).map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.width(width)))
    })
}

/** A text style as the mock writes it: px size (sp here), weight, font-stretch, line height in px, letter-spacing in em. */
fun zStyle(
    skin: Skin, size: Float, color: Color, weight: Int = 400, width: Float = 100f,
    lineHeight: Float = size * 1.4f, letterEm: Float = 0f, align: TextAlign = TextAlign.Start, tabular: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = zFamily(skin, width), fontWeight = FontWeight(weight), fontSize = size.sp, color = color,
    lineHeight = lineHeight.sp, letterSpacing = letterEm.em, textAlign = align,
    fontFeatureSettings = if (tabular) "tnum" else null,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

@Composable
fun ZText(
    text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
    ellipsis: Boolean = false,
) = BasicText(text, modifier, style, maxLines = maxLines, softWrap = maxLines != 1,
    overflow = if (ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip)

@Composable
fun ZText(
    text: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
    ellipsis: Boolean = false,
) = BasicText(text, modifier, style, maxLines = maxLines, softWrap = maxLines != 1,
    overflow = if (ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip)

/**
 * CSS box-shadow, drawn under the element: each layer's offset, blur (as CSS means it: twice the Gaussian sigma) and
 * spread. Opaque elements cover the middle, as in the browser.
 */
fun Modifier.cssShadow(shades: List<Shade>, shape: Shape): Modifier = if (shades.isEmpty()) this else drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawIntoCanvas { canvas ->
        for (s in shades) {
            val p = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                color = s.color.toArgb()
                val sigma = s.blur.dpPx(density) / 2f
                // Android's blur radius → sigma is radius * 0.57735 + 0.5 (Skia); undo that so the blur matches CSS.
                val r = (sigma - 0.5f) / 0.57735f
                if (r > 0f) maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
            }
            val dx = s.x.dpPx(density); val dy = s.y.dpPx(density); val sp = s.spread.dpPx(density)
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.translate(dx, dy)
            when (outline) {
                is Outline.Rectangle -> outline.rect.let { canvas.nativeCanvas.drawRect(it.left - sp, it.top - sp, it.right + sp, it.bottom + sp, p) }
                is Outline.Rounded -> {
                    val rr = outline.roundRect
                    val path = Path().apply {
                        addRoundRect(RoundRect(rr.left - sp, rr.top - sp, rr.right + sp, rr.bottom + sp,
                            rr.topLeftCornerRadius.let { androidx.compose.ui.geometry.CornerRadius(it.x + sp, it.y + sp) },
                            rr.topRightCornerRadius.let { androidx.compose.ui.geometry.CornerRadius(it.x + sp, it.y + sp) },
                            rr.bottomRightCornerRadius.let { androidx.compose.ui.geometry.CornerRadius(it.x + sp, it.y + sp) },
                            rr.bottomLeftCornerRadius.let { androidx.compose.ui.geometry.CornerRadius(it.x + sp, it.y + sp) }))
                    }
                    canvas.nativeCanvas.drawPath(path.asAndroidPath(), p)
                }
                is Outline.Generic -> canvas.nativeCanvas.drawPath(outline.path.asAndroidPath(), p)
            }
            canvas.nativeCanvas.restore()
        }
    }
}

private fun Float.dpPx(density: Float) = this * density


/** Indian grouping: ₹3,12,480. Negative amounts take the true minus sign, as in the mock. */
fun inrText(v: Double): String {
    val n = Math.round(v); val neg = n < 0
    val s = kotlin.math.abs(n).toString()
    val out = if (s.length <= 3) s else {
        val last3 = s.takeLast(3); var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        parts.joinToString(",") + "," + last3
    }
    return (if (neg) "−" else "") + "₹" + out
}

/** ₹60K, ₹1.25L: the mock's short form (shortInr). */
fun inrShort(v: Double): String {
    val n = Math.round(v)
    fun trim(x: String) = x.trimEnd('0').trimEnd('.')
    return when {
        n >= 100_000 -> "₹" + trim(String.format(java.util.Locale.US, if (n >= 1_000_000) "%.1f" else "%.2f", n / 100_000.0)) + "L"
        n >= 1000 -> "₹" + String.format(java.util.Locale.US, "%.1f", n / 1000.0).removeSuffix(".0") + "K"
        else -> "₹$n"
    }
}

/** A hidden amount never hints at its size: always the same dots (the mock's maskOf). */
fun masked(short: Boolean = false, plus: Boolean = false): String =
    (if (plus) "+" else "") + if (short) "₹••" else "₹••••"

@Composable
fun rememberPath(d: String): Path = remember(d) { androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath() }
