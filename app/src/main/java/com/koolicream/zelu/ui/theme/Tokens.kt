package com.koolicream.zelu.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// The approved mock's colours (design/mock/final.html, the four html[data-skin] blocks). Every colour on screen comes
// from here; nothing else is typed into a screen. Two themes (Flickbook, Chit Board), each light and dark.
// 60-30-10: page 60%, ink 30%, the accent (marigold or rickshaw yellow) 10%, on today's dot or bar, the Bills badge and Save.

enum class Skin(val key: String) { FLICK("flick"), CHIT("chit") }

/** A CSS box-shadow layer: x, y, blur, spread (dp) and colour. */
@Immutable
data class Shade(val x: Float, val y: Float, val blur: Float, val spread: Float, val color: Color)

@Immutable
class ZPal(
    val skin: Skin, val dark: Boolean,
    val bg: Color, val surf: Color, val chip: Color, val sheet: Color, val key: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val line: Color, val fig: Color,
    val acc: Color, val onAcc: Color, val plus: Color, val onPlus: Color, val bar: Color,
    val pos: Color, val posInk: Color, val warn: Color, val dotRing: Color, val tdStroke: Color?,
    val toast: Color, val toastInk: Color, val undo: Color,
    val w1: Color, val w1i: Color, val w2: Color, val w2i: Color,
    val e1: List<Shade>, val e2: List<Shade>, val e3: List<Shade>,
    /** Font widths (CSS font-stretch, %): money, section titles, the wordmark. */
    val figW: Float, val titleW: Float, val wordW: Float,
    /** The carousel's page dots. */
    val dot: Color,
) {
    /** CSS color-mix(in srgb, [c] p%, transparent). */
    fun mix(c: Color, p: Float) = c.copy(alpha = c.alpha * p)
}

private fun c(hex: Long) = Color(hex)
private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a * 255 + 0.5f).toInt())

val FlickLight = ZPal(
    Skin.FLICK, false,
    bg = c(0xFFEDEDE7), surf = c(0xFFFFFFFF), chip = c(0xFFE5E5DE), sheet = c(0xFFEDEDE7), key = c(0xFFFFFFFF),
    ink = c(0xFF1B1C19), ink2 = c(0xFF585B54), ink3 = c(0xFF666962), line = rgba(27, 28, 25, .11f), fig = c(0xFF1B1C19),
    acc = c(0xFFFFB01F), onAcc = c(0xFF1B1C19), plus = c(0xFF1B1C19), onPlus = c(0xFFFFFFFF), bar = c(0xFFFFFFFF),
    pos = c(0xFF1E7A46), posInk = c(0xFF6CC795), warn = c(0xFFA8400D), dotRing = c(0xFF1B1C19), tdStroke = c(0xFF1B1C19),
    toast = c(0xFF1B1C19), toastInk = c(0xFFF3F3EC), undo = c(0xFFFFB01F),
    w1 = c(0xFF1B1C19), w1i = c(0xFFF3F3EC), w2 = c(0xFFFFFFFF), w2i = c(0xFF1B1C19),
    e1 = listOf(Shade(0f, 3f, 8f, 0f, rgba(27, 28, 25, .07f))),
    e2 = listOf(Shade(0f, 2f, 4f, 0f, rgba(27, 28, 25, .09f)), Shade(0f, 6f, 16f, 0f, rgba(27, 28, 25, .08f))),
    e3 = listOf(Shade(0f, 2f, 4f, 0f, rgba(27, 28, 25, .10f)), Shade(0f, 12f, 32f, 0f, rgba(27, 28, 25, .10f))),
    figW = 112f, titleW = 108f, wordW = 120f, dot = rgba(127, 128, 120, .4f),
)

val FlickDark = ZPal(
    Skin.FLICK, true,
    bg = c(0xFF121311), surf = c(0xFF1C1D1A), chip = c(0xFF2A2B27), sheet = c(0xFF242521), key = c(0xFF30312C),
    ink = c(0xFFE9E9E1), ink2 = c(0xFFA6A99F), ink3 = c(0xFF979A91), line = rgba(233, 233, 225, .11f), fig = c(0xFFF2B544),
    acc = c(0xFFF2B544), onAcc = c(0xFF121311), plus = c(0xFFE9E9E1), onPlus = c(0xFF121311), bar = c(0xFF242521),
    pos = c(0xFF6CC795), posInk = c(0xFF6CC795), warn = c(0xFFEE9A6C), dotRing = Color.Transparent, tdStroke = null,
    toast = c(0xFF30312C), toastInk = c(0xFFE9E9E1), undo = c(0xFFF2B544),
    w1 = c(0xFF3A3C35), w1i = c(0xFFF3F3EC), w2 = c(0xFF2A2B27), w2i = c(0xFFE9E9E1),
    e1 = listOf(Shade(0f, 1f, 2f, 0f, rgba(0, 0, 0, .28f))),
    e2 = listOf(Shade(0f, 1f, 3f, 0f, rgba(0, 0, 0, .32f))),
    e3 = listOf(Shade(0f, 2f, 4f, 0f, rgba(0, 0, 0, .32f)), Shade(0f, 12f, 32f, 0f, rgba(0, 0, 0, .30f))),
    figW = 112f, titleW = 108f, wordW = 120f, dot = rgba(127, 128, 120, .4f),
)

val ChitLight = ZPal(
    Skin.CHIT, false,
    bg = c(0xFFEEEDE7), surf = c(0xFFF9F8F4), chip = c(0xFFE4E3DC), sheet = c(0xFFEEEDE7), key = c(0xFFF9F8F4),
    ink = c(0xFF151618), ink2 = c(0xFF55575B), ink3 = c(0xFF67696D), line = c(0xFFD8D7CF), fig = c(0xFF151618),
    acc = c(0xFFFFC800), onAcc = c(0xFF151618), plus = c(0xFF151618), onPlus = c(0xFFFFC800), bar = c(0xFFF9F8F4),
    pos = c(0xFF18703F), posInk = c(0xFF5BC287), warn = c(0xFFA3430C), dotRing = c(0xFF151618), tdStroke = c(0xFF151618),
    toast = c(0xFF151618), toastInk = c(0xFFF4F2EB), undo = c(0xFFFFD84D),
    w1 = c(0xFF151618), w1i = c(0xFFF4F2EB), w2 = c(0xFFF9F8F4), w2i = c(0xFF151618),
    e1 = listOf(Shade(0f, 3f, 8f, 0f, rgba(21, 22, 24, .08f))),
    e2 = listOf(Shade(0f, 2f, 4f, 0f, rgba(21, 22, 24, .10f)), Shade(0f, 6f, 16f, 0f, rgba(21, 22, 24, .08f))),
    e3 = listOf(Shade(0f, 2f, 4f, 0f, rgba(21, 22, 24, .10f)), Shade(0f, 12f, 32f, 0f, rgba(21, 22, 24, .08f))),
    figW = 112f, titleW = 118f, wordW = 122f, dot = c(0xFFD8D7CF),
)

val ChitDark = ZPal(
    Skin.CHIT, true,
    bg = c(0xFF121315), surf = c(0xFF1C1D20), chip = c(0xFF2A2C30), sheet = c(0xFF222428), key = c(0xFF2C2E33),
    ink = c(0xFFECEAE3), ink2 = c(0xFFA6A8AC), ink3 = c(0xFF8E9095), line = c(0xFF303236), fig = c(0xFFF5C84A),
    acc = c(0xFFF5C84A), onAcc = c(0xFF151618), plus = c(0xFFF5C84A), onPlus = c(0xFF151618), bar = c(0xFF24262A),
    pos = c(0xFF5BC287), posInk = c(0xFF5BC287), warn = c(0xFFEE9A6C), dotRing = Color.Transparent, tdStroke = null,
    toast = c(0xFF2E3034), toastInk = c(0xFFECEAE3), undo = c(0xFFF5C84A),
    w1 = c(0xFF34363C), w1i = c(0xFFF4F2EB), w2 = c(0xFF26282C), w2i = c(0xFFECEAE3),
    e1 = emptyList(),
    e2 = listOf(Shade(0f, 2f, 6f, 0f, rgba(0, 0, 0, .35f))),
    e3 = listOf(Shade(0f, 8f, 24f, 0f, rgba(0, 0, 0, .45f))),
    figW = 112f, titleW = 118f, wordW = 122f, dot = c(0xFF303236),
)

fun palette(skin: Skin, dark: Boolean): ZPal = when (skin) {
    Skin.FLICK -> if (dark) FlickDark else FlickLight
    Skin.CHIT -> if (dark) ChitDark else ChitLight
}

/** The sheets' dimmed backdrop (rgba(12,13,14,.45)), the same in every theme. */
val Scrim = rgba(12, 13, 14, .45f)

val LocalPal = staticCompositionLocalOf { FlickLight }
