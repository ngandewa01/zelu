package com.koolicream.zelu

import androidx.compose.ui.graphics.Color

// Every colour of the new look, copied from the approved mock (design/mock/final.html). Screens take their colours from
// Look.colors and never spell one out themselves.

/** One soft shadow, as the mock writes it: how far down, how blurred, what colour. */
internal class Shade(val y: Float, val blur: Float, val color: Color)

internal class ZeluColors(
    val page: Color, val card: Color, val chip: Color, val sheet: Color, val key: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val line: Color,
    val figure: Color,                              // the big spend figure
    val accent: Color, val onAccent: Color,
    val plus: Color, val onPlus: Color, val bar: Color,
    val moneyIn: Color, val moneyInOnInk: Color, val warn: Color,
    val dotRing: Color, val barRing: Color,         // the outline round today's dot and today's bar
    val hero: Color, val onHero: Color,             // the first bank card
    val dot: Color, val dotOn: Color,               // the dots under the bank cards; the one in view is also larger
    val toast: Color, val onToast: Color, val undo: Color,
    val low: List<Shade>, val mid: List<Shade>, val high: List<Shade>,
    val warm: Color,                                // a late or today ticket's stub, when it isn't the first
    val quiet: Color,                               // a day's bar that isn't picked
    val ask: Color,                                 // "What was this?" on a payment still to be named
)

internal enum class Skin(val label: String, val about: String) {
    FLICKBOOK("Flickbook", "Pace line against your plan"), CHIT_BOARD("Chit Board", "A bar for every day");
    companion object { fun of(name: String?) = entries.firstOrNull { it.label == name } ?: FLICKBOOK }
}

/** What dims the page behind an open sheet, the same in every theme. */
internal val SheetScrim = Color(0xFF0C0D0E).copy(alpha = 0.45f)

private val None = Color.Transparent
private fun shade(y: Int, blur: Int, a: Float, base: Long) = Shade(y.toFloat(), blur.toFloat(), Color(base).copy(alpha = a))

private val FLICK_LIGHT = ZeluColors(
    page = Color(0xFFEDEDE7), card = Color(0xFFFFFFFF), chip = Color(0xFFE5E5DE), sheet = Color(0xFFEDEDE7), key = Color(0xFFFFFFFF),
    ink = Color(0xFF1B1C19), ink2 = Color(0xFF585B54), ink3 = Color(0xFF666962), line = Color(0xFF1B1C19).copy(alpha = 0.11f),
    figure = Color(0xFF1B1C19), accent = Color(0xFFFFB01F), onAccent = Color(0xFF1B1C19),
    plus = Color(0xFF1B1C19), onPlus = Color(0xFFFFFFFF), bar = Color(0xFFFFFFFF),
    moneyIn = Color(0xFF1E7A46), moneyInOnInk = Color(0xFF6CC795), warn = Color(0xFFA8400D),
    dotRing = Color(0xFF1B1C19), barRing = Color(0xFF1B1C19), hero = Color(0xFF1B1C19), onHero = Color(0xFFF3F3EC),
    dot = Color(0xFF7F8078).copy(alpha = 0.4f), dotOn = Color(0xFF7F8078).copy(alpha = 0.4f), toast = Color(0xFF1B1C19), onToast = Color(0xFFF3F3EC), undo = Color(0xFFFFB01F),
    low = listOf(shade(3, 8, .07f, 0xFF1B1C19)), mid = listOf(shade(2, 4, .09f, 0xFF1B1C19), shade(6, 16, .08f, 0xFF1B1C19)),
    high = listOf(shade(2, 4, .10f, 0xFF1B1C19), shade(12, 32, .10f, 0xFF1B1C19)), warm = Color(0xFFFFE7B8), quiet = Color(0xFFB9BAB2), ask = Color(0xFF8A5D00))

private val FLICK_DARK = ZeluColors(
    page = Color(0xFF121311), card = Color(0xFF1C1D1A), chip = Color(0xFF2A2B27), sheet = Color(0xFF242521), key = Color(0xFF30312C),
    ink = Color(0xFFE9E9E1), ink2 = Color(0xFFA6A99F), ink3 = Color(0xFF979A91), line = Color(0xFFE9E9E1).copy(alpha = 0.11f),
    figure = Color(0xFFF2B544), accent = Color(0xFFF2B544), onAccent = Color(0xFF121311),
    plus = Color(0xFFE9E9E1), onPlus = Color(0xFF121311), bar = Color(0xFF242521),
    moneyIn = Color(0xFF6CC795), moneyInOnInk = Color(0xFF6CC795), warn = Color(0xFFEE9A6C),
    dotRing = None, barRing = None, hero = Color(0xFF3A3C35), onHero = Color(0xFFF3F3EC),
    dot = Color(0xFF7F8078).copy(alpha = 0.4f), dotOn = Color(0xFF7F8078).copy(alpha = 0.4f), toast = Color(0xFF30312C), onToast = Color(0xFFE9E9E1), undo = Color(0xFFF2B544),
    low = listOf(shade(1, 2, .28f, 0xFF000000)), mid = listOf(shade(1, 3, .32f, 0xFF000000)),
    high = listOf(shade(2, 4, .32f, 0xFF000000), shade(12, 32, .30f, 0xFF000000)), warm = Color(0xFF4A3B1C), quiet = Color(0xFF55574F), ask = Color(0xFFF2B544))

private val CHIT_LIGHT = ZeluColors(
    page = Color(0xFFEEEDE7), card = Color(0xFFF9F8F4), chip = Color(0xFFE4E3DC), sheet = Color(0xFFEEEDE7), key = Color(0xFFF9F8F4),
    ink = Color(0xFF151618), ink2 = Color(0xFF55575B), ink3 = Color(0xFF67696D), line = Color(0xFFD8D7CF),
    figure = Color(0xFF151618), accent = Color(0xFFFFC800), onAccent = Color(0xFF151618),
    plus = Color(0xFF151618), onPlus = Color(0xFFFFC800), bar = Color(0xFFF9F8F4),
    moneyIn = Color(0xFF18703F), moneyInOnInk = Color(0xFF5BC287), warn = Color(0xFFA3430C),
    dotRing = Color(0xFF151618), barRing = Color(0xFF151618), hero = Color(0xFF151618), onHero = Color(0xFFF4F2EB),
    dot = Color(0xFFD8D7CF), dotOn = Color(0xFF151618), toast = Color(0xFF151618), onToast = Color(0xFFF4F2EB), undo = Color(0xFFFFD84D),
    low = listOf(shade(3, 8, .08f, 0xFF151618)), mid = listOf(shade(2, 4, .10f, 0xFF151618), shade(6, 16, .08f, 0xFF151618)),
    high = listOf(shade(2, 4, .10f, 0xFF151618), shade(12, 32, .08f, 0xFF151618)), warm = Color(0xFFFFE7B8), quiet = Color(0xFFB9BAB2), ask = Color(0xFF8A5D00))

private val CHIT_DARK = ZeluColors(
    page = Color(0xFF121315), card = Color(0xFF1C1D20), chip = Color(0xFF2A2C30), sheet = Color(0xFF222428), key = Color(0xFF2C2E33),
    ink = Color(0xFFECEAE3), ink2 = Color(0xFFA6A8AC), ink3 = Color(0xFF8E9095), line = Color(0xFF303236),
    figure = Color(0xFFF5C84A), accent = Color(0xFFF5C84A), onAccent = Color(0xFF151618),
    plus = Color(0xFFF5C84A), onPlus = Color(0xFF151618), bar = Color(0xFF24262A),
    moneyIn = Color(0xFF5BC287), moneyInOnInk = Color(0xFF5BC287), warn = Color(0xFFEE9A6C),
    dotRing = None, barRing = None, hero = Color(0xFF34363C), onHero = Color(0xFFF4F2EB),
    dot = Color(0xFF303236), dotOn = Color(0xFFECEAE3), toast = Color(0xFF2E3034), onToast = Color(0xFFECEAE3), undo = Color(0xFFF5C84A),
    low = emptyList(), mid = listOf(shade(2, 6, .35f, 0xFF000000)), high = listOf(shade(8, 24, .45f, 0xFF000000)), warm = Color(0xFF4A3B1C), quiet = Color(0xFF55574F), ask = Color(0xFFF2B544))

internal fun zeluColors(skin: Skin, dark: Boolean): ZeluColors = when (skin) {
    Skin.FLICKBOOK -> if (dark) FLICK_DARK else FLICK_LIGHT
    Skin.CHIT_BOARD -> if (dark) CHIT_DARK else CHIT_LIGHT
}
