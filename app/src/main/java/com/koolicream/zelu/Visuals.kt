package com.koolicream.zelu

import androidx.compose.material.icons.rounded.MoveToInbox

import androidx.compose.material.icons.automirrored.rounded.Send

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.addOutline
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SouthWest

// Light themes keep their grey (muted) text dark enough to read on the page in daylight.
// ---- Zelu themes: pick a palette (6 of them) x light/dark. 60-30-10: paper / card+ink / accent ----
object ZTheme {
    var dark by mutableStateOf(false)
    var palette by mutableStateOf(0)
}

// One mode of a palette. Soft tints and InkSoft are blended from these.
class PalSet(
    val paper: Long, val card: Long, val ink: Long, val muted: Long, val line: Long,
    val accent: Long, val accentInk: Long, val income: Long, val warn: Long,
)

// [style] is the theme's whole look, not just its colours: "classic" keeps Zelu's usual fonts and shapes; "passbook"
// uses a printed-ledger look (IBM Plex type with typewriter numbers, square corners, ruled lines, no gradients).
class Pal(val name: String, val light: PalSet, val dark: PalSet, val style: String = "classic")

// The new look's colours (look/ZeluColors.kt), handed to the screens that aren't rebuilt yet, so every tab wears the same theme.
private fun palOf(skin: Skin): Pal {
    fun Color.l() = toArgb().toLong() and 0xFFFFFFFFL
    fun set(c: ZeluColors) = PalSet(c.page.l(), c.card.l(), c.ink.l(), c.ink2.l(), c.line.compositeOver(c.card).l(), c.ink.l(), c.page.l(), c.moneyIn.l(), c.warn.l())
    return Pal(skin.label, set(zeluColors(skin, false)), set(zeluColors(skin, true)), "mock")
}

val PALETTES: List<Pal> = listOf(palOf(Skin.FLICKBOOK), palOf(Skin.CHIT_BOARD),
    // The new Home themes: an ink hero card with one highlight colour, or a deep blue card. Same layout in all.
    // The revamp design's own look: grey page, white cards, near-black text and black buttons; black and charcoal in
    // dark. New installs start here. Gold is kept for small accents (dots, lines), never for text.
    Pal("Zelu",
        PalSet(0xFFF5F5F5, 0xFFFFFFFF, 0xFF141414, 0xFF5F6B6A, 0xFFE6E6E6, 0xFF141414, 0xFFFFFFFF, 0xFF1F8A4C, 0xFFD64545),
        PalSet(0xFF0B0B0B, 0xFF1A1A1A, 0xFFEEEEEE, 0xFF9AA9A9, 0xFF2C2C2C, 0xFFEEEEEE, 0xFF0B0B0B, 0xFF4CC38A, 0xFFF07070)),
    Pal("Ink + Amber",
        PalSet(0xFFF1F2F2, 0xFFFFFFFF, 0xFF1C1E1D, 0xFF6F7372, 0xFFE9EAEA, 0xFF1C1E1D, 0xFFFFFFFF, 0xFF1F8A4C, 0xFFC4501E),
        PalSet(0xFF0F0F10, 0xFF1A1A1C, 0xFFEDEDED, 0xFF9A9D9C, 0xFF2A2A2D, 0xFFEDEDED, 0xFF0F0F10, 0xFF4CC38A, 0xFFE8864A)),
    Pal("Ink + Lime",
        PalSet(0xFFF1F2F2, 0xFFFFFFFF, 0xFF1C1E1D, 0xFF6F7372, 0xFFE9EAEA, 0xFF1C1E1D, 0xFFFFFFFF, 0xFF1F8A4C, 0xFFC4501E),
        PalSet(0xFF0F0F10, 0xFF1A1A1C, 0xFFEDEDED, 0xFF9A9D9C, 0xFF2A2A2D, 0xFFEDEDED, 0xFF0F0F10, 0xFF4CC38A, 0xFFE8864A)),
    Pal("Ink + Mint",
        PalSet(0xFFF1F2F2, 0xFFFFFFFF, 0xFF1C1E1D, 0xFF6F7372, 0xFFE9EAEA, 0xFF1C1E1D, 0xFFFFFFFF, 0xFF1F8A4C, 0xFFC4501E),
        PalSet(0xFF0F0F10, 0xFF1A1A1C, 0xFFEDEDED, 0xFF9A9D9C, 0xFF2A2A2D, 0xFFEDEDED, 0xFF0F0F10, 0xFF4CC38A, 0xFFE8864A)),
    Pal("Midnight blue",
        PalSet(0xFFEFF5FB, 0xFFFFFFFF, 0xFF12142B, 0xFF5E6A80, 0xFFE3EAF3, 0xFF1C2364, 0xFFFFFFFF, 0xFF1F8A4C, 0xFFC4501E),
        PalSet(0xFF0A0C1A, 0xFF141830, 0xFFE8ECF6, 0xFF97A0B5, 0xFF1E2340, 0xFF6E80F0, 0xFF0A0C1A, 0xFF4CC38A, 0xFFE8864A)),
    // The bolder themes: one strong accent, tinted page and cards. No gradients.
    Pal("Aurora",
        PalSet(0xFFF4F2FF, 0xFFFFFFFF, 0xFF1B1740, 0xFF545078, 0xFFE0DCF7, 0xFF5B3DF5, 0xFFFFFFFF, 0xFF0C875E, 0xFFD9344F),
        PalSet(0xFF15152B, 0xFF1F1E3B, 0xFFE6E4F5, 0xFFA19DCB, 0xFF302E55, 0xFFA89DF0, 0xFF15152B, 0xFF5FC99C, 0xFFE8868F)),
    // Graphite: neutral near-black (or white) with no tint, white/black main buttons, orange only for overdue. Colours only.
    Pal("Graphite",
        PalSet(0xFFFAFAFA, 0xFFFFFFFF, 0xFF1A1A1A, 0xFF6E6E6E, 0xFFE5E5E5, 0xFF1A1A1A, 0xFFFFFFFF, 0xFF17804F, 0xFFC4501E),
        PalSet(0xFF1A1A1A, 0xFF252525, 0xFFE6E6E6, 0xFFA3A3A3, 0xFF353535, 0xFFE6E6E6, 0xFF1A1A1A, 0xFF6FCF97, 0xFFE8864A)),
    // A whole different look: a bank passbook. Blue-black ink on white, teal for actions and money in, red for overdue.
    Pal("Passbook",
        PalSet(0xFFFBFBF8, 0xFFFFFFFF, 0xFF14202E, 0xFF5B6573, 0xFFD7DCE0, 0xFF0B6E69, 0xFFFFFFFF, 0xFF0B6E69, 0xFFB4281E),
        PalSet(0xFF121920, 0xFF1B232D, 0xFFE6ECF2, 0xFF98A4B1, 0xFF2C3743, 0xFF4DB3AC, 0xFF121920, 0xFF4DB3AC, 0xFFE58B81),
        style = "passbook"),
    // Soft: neumorphic. Cards are the page colour, raised by a light and a dark shadow instead of a fill.
    Pal("Soft",
        PalSet(0xFFE6EAF0, 0xFFE6EAF0, 0xFF1E2633, 0xFF5C6676, 0xFFD3D9E1, 0xFF3962D0, 0xFFFFFFFF, 0xFF19784F, 0xFFB74137),
        PalSet(0xFF22262D, 0xFF22262D, 0xFFE4E7EC, 0xFF9AA1AD, 0xFF2E333B, 0xFF7C9BE8, 0xFF14171D, 0xFF6FC596, 0xFFE58B81),
        style = "soft"),
    // Glass: spatial. Frosted see-through cards over a soft two-colour glow on the page.
    Pal("Glass",
        PalSet(0xFFEEF0F5, 0xFFF7F8FB, 0xFF18202E, 0xFF566072, 0xFFDCE1EA, 0xFF2F5BE0, 0xFFFFFFFF, 0xFF197A50, 0xFFC7423A),
        PalSet(0xFF14171D, 0xFF1E222B, 0xFFE6E8EB, 0xFFA3AAB6, 0xFF2E3440, 0xFF6F8EE8, 0xFF14171D, 0xFF6FC596, 0xFFE58B81),
        style = "glass"),
    // Ocean Breeze: navy, sky blue and aqua on a pale blue page, with a puffy 3D finish (lit from the top, soft shade below).
    // Apple: iPhone system colours. Grey page, white grouped cards, iOS blue, hairline dividers, no shadows, tight bold titles.
    Pal("Apple",
        PalSet(0xFFF2F2F7, 0xFFFFFFFF, 0xFF1D1D1F, 0xFF636366, 0xFFE5E5EA, 0xFF006BE0, 0xFFFFFFFF, 0xFF23883C, 0xFFB25E00),
        PalSet(0xFF121214, 0xFF1C1C1E, 0xFFE5E5EA, 0xFF98989F, 0xFF2C2C2E, 0xFF409CFF, 0xFF000000, 0xFF5CC97A, 0xFFF5A04A),
        style = "apple"),
    Pal("Ocean Breeze",
        PalSet(0xFFE8F6FF, 0xFFFFFFFF, 0xFF0E2440, 0xFF4F6378, 0xFFCFE6F5, 0xFF0B3D91, 0xFFFFFFFF, 0xFF17806F, 0xFFC0392B),
        PalSet(0xFF111820, 0xFF1A232E, 0xFFE3ECF4, 0xFF98A8B8, 0xFF2A3644, 0xFF6FB4EC, 0xFF111820, 0xFF7FD9C9, 0xFFE58B81),
        style = "puffy"),
)

// The current theme's look beyond colour: type and corner shapes.
object ZStyle {
    val mock: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "mock"
    val passbook: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "passbook"
    val soft: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "soft"
    val apple: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "apple"
    val puffy: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "puffy"
    val glass: Boolean get() = PALETTES.getOrNull(ZTheme.palette)?.style == "glass"
    private val plexSans by lazy { androidx.compose.ui.text.font.FontFamily(
        androidx.compose.ui.text.font.Font(R.font.ibmplexsans_regular, androidx.compose.ui.text.font.FontWeight.Normal),
        androidx.compose.ui.text.font.Font(R.font.ibmplexsans_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(R.font.ibmplexsans_bold, androidx.compose.ui.text.font.FontWeight.SemiBold)) }
    private val plexMono by lazy { androidx.compose.ui.text.font.FontFamily(
        androidx.compose.ui.text.font.Font(R.font.ibmplexmono_regular, androidx.compose.ui.text.font.FontWeight.Normal),
        androidx.compose.ui.text.font.Font(R.font.ibmplexmono_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(R.font.ibmplexmono_bold, androidx.compose.ui.text.font.FontWeight.SemiBold)) }
    /** Body text family, or null for the system font. The design is Inter everywhere, so every theme uses it except
     *  Passbook (IBM Plex) and Apple (the phone's own font, as on an iPhone). Before, only first launch used Inter. */
    val text: androidx.compose.ui.text.font.FontFamily? get() = when { mock -> Look.fonts.text; passbook -> plexSans; apple -> null; else -> FlFont }
    /** Family for money amounts: typewriter figures in Passbook. */
    val num: androidx.compose.ui.text.font.FontFamily? get() = if (passbook) plexMono else null
    /** Passbook squares every rounded corner off to at most 4dp; other themes keep theirs. */
    fun corner(r: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp = if (passbook && r > 4.dp) 4.dp else r
}

/** A card surface in the theme's style: a plain fill, raised soft shadows (Soft) or frosted glass (Glass). Replaces clip+background. */
fun Modifier.zCard(shape: androidx.compose.ui.graphics.Shape = androidx.compose.ui.graphics.RectangleShape, outline: Boolean = false): Modifier =
    zCardFill(shape).then(if (outline && (ZTheme.dark || ZStyle.passbook || ZStyle.apple) && !ZStyle.puffy && !ZStyle.soft && !ZStyle.apple) Modifier.border(1.dp, ZColor.Line, shape) else Modifier)

private fun Modifier.zCardFill(shape: androidx.compose.ui.graphics.Shape): Modifier = when {
    ZStyle.soft -> this.softRaise(shape).clip(shape).background(ZColor.Card)
    ZStyle.puffy -> this.lift(shape, 3).clip(shape).background(ZColor.Card).puffShine(shape, if (ZTheme.dark) 0.06f else 0.55f)
    ZStyle.glass -> this.composed {
        // Inside a pop-up the card is solid and the app behind it is blurred (Android 12+), so nothing shows through.
        val win = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        if (win != null) androidx.compose.runtime.SideEffect {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                win.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                win.attributes = win.attributes.apply { blurBehindRadius = 80; dimAmount = 0.25f }
            } else win.setDimAmount(0.6f)
        }
        this.clip(shape).background(if (win != null) ZColor.Card else ZColor.Card.copy(alpha = if (ZTheme.dark) 0.55f else 0.62f))
            .border(1.dp, Color.White.copy(alpha = if (ZTheme.dark) 0.10f else 0.75f), shape)
    }
    // Cards float at level 1; the same card used as a pop-up window floats at level 4.
    else -> this.composed {
        val inDialog = androidx.compose.ui.platform.LocalView.current.parent is androidx.compose.ui.window.DialogWindowProvider
        this.lift(shape, if (inDialog) 4 else 1).clip(shape).background(ZColor.Card)
    }
}

/** A filled surface (buttons, chips): plain, or puffy with shine and shadow in Ocean Breeze. */
fun Modifier.zFill(shape: androidx.compose.ui.graphics.Shape, color: Color): Modifier =
    // Filled main buttons sit at level 2: a tight edge shadow and a soft drop.
    if (!ZStyle.puffy) this.zPress().then(if (color == ZColor.Accent) Modifier.lift(shape, 2) else Modifier).clip(shape).background(color)
    else this.zPress().lift(shape, 2).clip(shape).background(color).puffShine(shape, if (ZTheme.dark) 0.18f else 0.30f)

/** Ocean Breeze's puffy edge: a flat bright hairline along the top. No gradients. No-op outside Ocean Breeze. */
fun Modifier.puffShine(shape: androidx.compose.ui.graphics.Shape, shine: Float): Modifier = if (!ZStyle.puffy) this else this.drawWithContent {
    drawRect(Color.White.copy(alpha = if (ZTheme.dark) 0.10f else 0.9f), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
    drawContent()
}

/** Elevation shadow, lit from above and tinted with the theme's ink instead of black. Level 1 = cards (one faint shadow),
 *  3 = menus and popovers (a tight edge shadow plus a soft far one). Light mode only: dark mode shows height with lighter surfaces. */
fun Modifier.lift(shape: androidx.compose.ui.graphics.Shape, level: Int): Modifier {
    if (ZTheme.dark || ZStyle.passbook || ZStyle.apple) return this
    val ink = ZColor.Ink
    val layers = if (level == 2) listOf(Triple(1f, 2f, 0.10f), Triple(6f, 16f, 0.08f)) else if (level >= 4) listOf(Triple(4f, 8f, 0.10f), Triple(24f, 48f, 0.10f)) else if (level == 3) listOf(Triple(2f, 4f, 0.10f), Triple(12f, 32f, 0.08f)) else listOf(Triple(3f, 8f, 0.08f))
    return this.drawBehind {
        val path = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        drawIntoCanvas { c ->
            layers.forEach { (y, blur, a) ->
                val p = androidx.compose.ui.graphics.Paint().apply { color = Card0 }
                p.asFrameworkPaint().setShadowLayer(blur.dp.toPx() / 2f, 0f, y.dp.toPx(), ink.copy(alpha = a).toArgb())
                c.drawPath(path, p)
            }
        }
    }
}

private fun Modifier.softRaise(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val dark = ZTheme.dark
    val lo = if (dark) Color(0xFF16191E) else Color(0xFFC3C9D3)
    val hi = if (dark) Color(0xFF2E333B) else Color(0xFFFFFFFF)
    return this.drawBehind {
        val o = shape.createOutline(size, layoutDirection, this)
        val path = androidx.compose.ui.graphics.Path().apply { addOutline(o) }
        drawIntoCanvas { c ->
            val r = 6.dp.toPx(); val blur = 10.dp.toPx()
            listOf(lo to r, hi to -r).forEach { (col, d) ->
                val p = androidx.compose.ui.graphics.Paint().apply { color = Card0 }
                p.asFrameworkPaint().setShadowLayer(blur, d, d, col.toArgb())
                c.drawPath(path, p)
            }
        }
    }
}
private val Card0 get() = ZColor.Card

/** The page background: flat paper in every theme. */
fun Modifier.zPage(): Modifier = this.background(ZColor.Paper)

/** Icon tile shape: round, or an iOS-style rounded square in the Apple theme. */
fun zIconShape(): androidx.compose.ui.graphics.Shape = if (ZStyle.apple) androidx.compose.foundation.shape.RoundedCornerShape(9.dp) else CircleShape

/** A rounded corner that follows the theme's shape (square-ish in Passbook). */
fun zRound(r: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.shape.RoundedCornerShape(ZStyle.corner(r))

// The chosen palette is saved by name ("colours"). Older versions saved a position in a longer list ("palette");
// those palettes are gone, so each maps to the closest one here.
private val OLD_PALETTES = listOf("Sand", "Ocean", "Ocean", "Ocean", "Ocean", "Peach", "Ocean", "Mono")
private val REMOVED_PALETTES = mapOf("Ice" to "Aurora", "Mint" to "Graphite", "Sage" to "Graphite", "Volt" to "Graphite", "Lagoon" to "Aurora", "Ocean" to "Aurora", "Lavender" to "Aurora", "Peach" to "Aurora", "Ember" to "Aurora", "Mono" to "Graphite", "Sand" to "Graphite", "Minimal" to "Graphite", "Rose" to "Aurora")

const val DEFAULT_PALETTE = "Flickbook"

// The looks that fit the new design. The others are kept in PALETTES so old backups still read, but they aren't offered,
// and a phone that had one saved opens on Flickbook.
val DESIGN_PALETTES = setOf("Flickbook", "Chit Board")

fun paletteIndex(sp: android.content.SharedPreferences): Int {
    // Themes that are gone move to the closest one left. A new install (nothing saved yet) and anything unknown open on
    // the design's own look, "Zelu"; people who already picked a colour keep it.
    val old = if (sp.contains("palette")) OLD_PALETTES.getOrNull(sp.getInt("palette", 0)) else null
    val saved = sp.getString("colours", null) ?: old ?: DEFAULT_PALETTE
    val name = (REMOVED_PALETTES[saved] ?: saved).let { if (it in DESIGN_PALETTES) it else DEFAULT_PALETTE }
    val i = PALETTES.indexOfFirst { it.name == name }
    return if (i >= 0) i else PALETTES.indexOfFirst { it.name == DEFAULT_PALETTE }.coerceAtLeast(0)
}

/** Light or dark as you chose it; until you choose, as the phone is set. */
internal fun darkChosen(c: android.content.Context): Boolean =
    c.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE).let { sp -> if (sp.contains("dark")) sp.getBoolean("dark", false)
        else c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES }

fun savePalette(sp: android.content.SharedPreferences, index: Int) {
    sp.edit().putString("colours", PALETTES[index].name).apply()
}

private fun mix(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

object ZColor {
    private val s: PalSet get() = PALETTES[ZTheme.palette.coerceIn(0, PALETTES.size - 1)].let { if (ZTheme.dark) it.dark else it.light }
    val Paper get() = Color(s.paper)
    val Card get() = Color(s.card)
    val Ink get() = Color(s.ink)
    val InkSoft get() = mix(Color(s.ink), Color(s.paper), 0.22f)
    val Muted get() = Color(s.muted)
    // Dividers a little stronger on light themes, so rows and cards separate clearly.
    val Line get() = if (ZTheme.dark || ZStyle.mock) Color(s.line) else mix(Color(s.line), Color(s.ink), 0.10f)
    val Accent get() = Color(s.accent)
    val AccentInk get() = Color(s.accentInk)
    val Income get() = Color(s.income)
    // Overdue and warning text darkened on light themes so it reads at 4.5:1 or more, on the card and on its soft pill.
    val Warn get() = if (ZTheme.dark || ZStyle.mock) Color(s.warn) else mix(Color(s.warn), Color.Black, 0.22f)
    // Soft tints for pills and highlight tiles, blended from the card colour.
    val WarnSoft get() = mix(Color(s.card), Color(s.warn), 0.10f)
    val IncomeSoft get() = mix(Color(s.card), Color(s.income), 0.14f)
    val OrangeSoft get() = mix(Color(s.card), Color(s.accent), 0.16f)
    val AmberSoft get() = mix(Color(s.card), AmberInk, 0.16f)
    val AmberInk get() = if (ZTheme.dark) Color(0xFFE3B35A) else Color(0xFF8A5A00)
    // Neutral round tile behind category icons: white on tinted cards, a soft grey on white ones, lifted in dark mode.
    val Tile get() = when {
        ZStyle.mock -> Look.colors.chip
        ZStyle.puffy -> mix(Color(s.card), Color(s.accent), if (ZTheme.dark) 0.16f else 0.09f)
        ZTheme.dark -> mix(Color(s.card), Color(s.ink), 0.09f)
        s.card == 0xFFFFFFFF -> mix(Color(s.card), Color(s.ink), 0.06f)
        else -> Color.White
    }
}

// Safe-to-spend heat map: 20 steps from green (plenty of room) through yellow and orange to red (nearly out).
// [room] is today's daily allowance against a normal day (budget / days in month); 2x or more is full green.
// Light mode uses deeper tones so pale yellow stays readable on a light card.
fun heatColor(room: Double): Color {
    val stops = if (ZTheme.dark) listOf(0xFF34C759, 0xFF86D678, 0xFFD6E28C, 0xFFF5D246, 0xFFFAB46E, 0xFFF58232, 0xFFEB483C)
        else listOf(0xFF1E9E48, 0xFF5AA83C, 0xFF9A9E1E, 0xFFC99A06, 0xFFD9822A, 0xFFD9621C, 0xFFD23A2E)
    val at = listOf(0f, 0.2f, 0.35f, 0.5f, 0.65f, 0.8f, 1f)
    val step = Math.round((1 - room.coerceIn(0.0, 2.0) / 2) * 19).toInt()
    val t = step / 19f
    val i = (1 until at.size).first { t <= at[it] }
    return mix(Color(stops[i - 1]), Color(stops[i]), (t - at[i - 1]) / (at[i] - at[i - 1]))
}
// The bar's piece beyond the budget, a darker red than the last heat step.
val HeatOver get() = if (ZTheme.dark) Color(0xFFA8231B) else Color(0xFF8E1B14)

data class Brand(val key: String, val name: String, val bg: Color, val fg: Color, val mark: String)

val BRANDS = listOf(
    Brand("blinkit", "Blinkit", Color(0xFFF8CB46), Color(0xFF1C1C1C), "B"),
    Brand("swiggy", "Swiggy", Color(0xFFFC8019), Color(0xFFFFFFFF), "S"),
    Brand("zomato", "Zomato", Color(0xFFE23744), Color(0xFFFFFFFF), "Z"),
    Brand("zepto", "Zepto", Color(0xFF5F259F), Color(0xFFFFFFFF), "Z"),
    Brand("amazon", "Amazon", Color(0xFF232F3E), Color(0xFFFF9900), "a"),
    Brand("flipkart", "Flipkart", Color(0xFF2874F0), Color(0xFFFFFFFF), "F"),
    Brand("myntra", "Myntra", Color(0xFFFF3F6C), Color(0xFFFFFFFF), "M"),
    Brand("uber", "Uber", Color(0xFF111111), Color(0xFFFFFFFF), "U"),
    Brand("rapido", "Rapido", Color(0xFFFCC419), Color(0xFF1C1C1C), "R"),
    Brand("netflix", "Netflix", Color(0xFFE50914), Color(0xFFFFFFFF), "N"),
    Brand("pharmeasy", "PharmEasy", Color(0xFF10847E), Color(0xFFFFFFFF), "P"),
    Brand("bookmyshow", "BookMyShow", Color(0xFFC4242B), Color(0xFFFFFFFF), "b"),
    Brand("airtel", "Airtel", Color(0xFFE40000), Color(0xFFFFFFFF), "A"),
    Brand("jio", "Jio", Color(0xFF0A3D91), Color(0xFFFFFFFF), "J"),
    Brand("irctc", "IRCTC", Color(0xFF2B3A9E), Color(0xFFFFFFFF), "IR"),
    Brand("indian railway", "Indian Railways", Color(0xFF2B3A9E), Color(0xFFFFFFFF), "IR"),
    Brand("hpcl", "HPCL", Color(0xFF0B5EA8), Color(0xFFFFFFFF), "H"),
    Brand("urban co", "Urban Company", Color(0xFF111111), Color(0xFFFFFFFF), "UC"),
    Brand("urbanclap", "Urban Company", Color(0xFF111111), Color(0xFFFFFFFF), "UC"),
    Brand("snabbit", "Snabbit", Color(0xFFFF1F7A), Color(0xFFFFFFFF), "S"),
    Brand("karachi bakery", "Karachi Bakery", Color(0xFFE5398A), Color(0xFFFFFFFF), "K"),
    Brand("mcdonald", "McDonald's", Color(0xFFDA291C), Color(0xFFFFC72C), "M"),
    Brand("country delight", "Country Delight", Color(0xFF1E9E4A), Color(0xFFFFFFFF), "C"),
    Brand("mother dairy", "Mother Dairy", Color(0xFF00843D), Color(0xFFFFFFFF), "M"),
)

// Bright, clearly different colours, one per category, each with a lighter tone for dark mode. They sit on a
// neutral tile (ZColor.Tile), so the icon itself carries the colour and stands out.
private fun buildCatColors(): Map<String, Color> {
    val d = ZTheme.dark
    fun c(light: Long, dark: Long) = Color(if (d) dark else light)
    // The design's own colours, shown as they are; in dark mode a quarter lighter so they read on the dark tile.
    val exact = mutableSetOf<Color>()
    fun d(hex: Long) = Color(hex).let { if (d) mix(it, Color.White, 0.25f) else it }.also { exact += it }
    return mapOf(
        // Nothing sorted it yet: a soft, dusty red (the app's warning tone), not an alarm. It shows on the unsorted payee,
        // its bar on Payees and Spend, and its tile.
        "Unknown" to c(0xFFB5645E, 0xFFD2807A),
        "Food" to d(0xFFE8772E),
        "Groceries" to d(0xFF2F9E58),
        "Shopping" to d(0xFFC24FA0),
        "Health" to d(0xFFE0484D),
        "Travel" to d(0xFF2F7FD8),
        "Entertainment" to d(0xFF6B4FD0),
        "Bills" to d(0xFFE8A317),
        "Insurance" to c(0xFF2563EB, 0xFF60A5FA),
        "Fuel" to c(0xFFEAB308, 0xFFFACC15),
        "Transport" to c(0xFF3B82F6, 0xFF60A5FA),
        "Home services" to c(0xFFF59E0B, 0xFFFBBF24),
        "Rent" to d(0xFF4E7BB8),
        "EMI" to c(0xFF64748B, 0xFF94A3B8),
        "Subscriptions" to d(0xFF5560D6),
        "Gym" to c(0xFF65A30D, 0xFFA3E635),
        "Fitness" to c(0xFF65A30D, 0xFFA3E635),
        "Milk & Dairy" to c(0xFF0EA5E9, 0xFF7DD3FC),
        "Internet" to c(0xFF2563EB, 0xFF93C5FD),
        "Mobile" to c(0xFF7C3AED, 0xFFC4B5FD),
        "Laundry" to c(0xFF0891B2, 0xFF67E8F9),
        "Maid" to c(0xFFA16207, 0xFFE0B04A),
        "Domestic help" to c(0xFFA16207, 0xFFE0B04A),
        "Donation" to c(0xFFF43F5E, 0xFFFB7185),
        "Investment" to c(0xFF16A34A, 0xFF4ADE80),
        "FASTag" to c(0xFF475569, 0xFFA8B3C2),
        "Education" to d(0xFF3A63C9),
        "Personal care" to c(0xFFDB2777, 0xFFF9A8D4),
        "ATM / Cash" to c(0xFF15803D, 0xFF86EFAC),
        "Bank charges" to c(0xFFB45309, 0xFFF59E0B),
        "Wallet" to c(0xFF7C3AED, 0xFFC4B5FD),
        "Income" to ZColor.Income,
        "Refund" to ZColor.Income,
        "Transfer" to ZColor.Muted,
        "Card bill" to ZColor.Muted,
    ).mapValues { (_, col) -> if (col in exact) col else calm(col) }
}

// Every category colour is pulled a third of the way toward a warm grey: still easy to tell apart, but no longer loud next
// to the app's own soft tones. (Unknown is already a soft tone and Muted is grey, so they barely move.)
private fun calm(col: Color): Color = mix(col, Color(if (ZTheme.dark) 0xFF9A8F85 else 0xFF7A6F66), 0.32f)

// Built once per palette+mode, because a few entries follow the theme (Accent, Ink, Income, Muted).
private var catKey = -1
private var catCache: Map<String, Color> = emptyMap()
val CAT_COLORS: Map<String, Color>
    get() {
        val k = ZTheme.palette * 2 + (if (ZTheme.dark) 1 else 0)
        if (k != catKey) { catCache = buildCatColors(); catKey = k }
        return catCache
    }

// Emoji shown instead of a letter for service/abstract categories that rarely have a
// recognizable brand logo. Merchant-heavy categories (Food, Shopping…) keep the initial.
val CAT_ICON: Map<String, String> = mapOf(
    "Investment" to "🏺",      // amphora / jar
    "FASTag" to "🛣️",    // motorway
    "Education" to "🎓",       // graduation cap
    "Subscriptions" to "🔁",   // repeat
    "Gym" to "🏋️",
    "Fitness" to "🏋️",       // weightlifter
    "Personal care" to "💇",   // haircut
    "ATM / Cash" to "🏧",      // ATM
    "Bank charges" to "💸",    // money flying away
    "Transfer" to "↔️",        // left-right arrow
    "Card bill" to "💳",       // credit card
    "Education" to "🎓",
    "Wallet" to "👛",          // coin purse
    "Donation" to "🙏",        // folded hands
    "Maid" to "🧹",            // broom
    "Domestic help" to "🧹",
    "Laundry" to "🧺",         // basket
    "Home services" to "🔧",   // wrench
    "Milk & Dairy" to "🥛",    // glass of milk
    "Internet" to "🌐",        // globe
    "Mobile" to "📱",          // phone
    "Bills" to "🧾",           // receipt
    "Insurance" to "🛡️",       // shield
    "EMI" to "🏦",             // bank
    "Rent" to "🏠",            // house
)

// Logos of UPI and payment apps and the shops that run them, matched on the payee name as a whole word or phrase.
private val PAY_LOGOS: List<Pair<Regex, Int>> = listOf(
    // Added first, so these names win over the generic entries below ("sony", "amazon", "vodafone").
    "sony ?liv" to R.drawable.pay_sonyliv, "jio ?hotstar|hotstar" to R.drawable.pay_jiohotstar, "\\bjio\\b(?! ?(?:mart|cinema|payments|financial|fiber|fibre))" to R.drawable.pay_jio, "\\baha\\b" to R.drawable.pay_aha,
    "amazon ?prime|prime video" to R.drawable.pay_primevideo, "kuku ?fm" to R.drawable.pay_kukufm,
    "\\bvi\\b|vodafone ?idea" to R.drawable.pay_vi, "\\bbsnl\\b" to R.drawable.pay_bsnl,
    "openai|chat ?gpt" to R.drawable.pay_openai, "\\bclaude\\b|anthropic" to R.drawable.pay_claude,
    "audible" to R.drawable.pay_audible,
    "zee ?5|zee5" to R.drawable.pay_zee5,
    "amazon ?pay" to R.drawable.pay_amazonpay, "bhim" to R.drawable.pay_bhim, "cred" to R.drawable.pay_cred, "dhani" to R.drawable.pay_dhani,
    "digi ?khata" to R.drawable.pay_digikhata, "fam ?pay" to R.drawable.pay_fampay, "flipkart" to R.drawable.pay_flipkart,
    "google ?pay|gpay|g pay" to R.drawable.pay_gpay, "groww" to R.drawable.pay_groww, "jupiter" to R.drawable.pay_jupiter,
    "kiwi" to R.drawable.pay_kiwi, "make ?my ?trip" to R.drawable.pay_makemytrip, "mobi ?kwik" to R.drawable.pay_mobikwik,
    "navi" to R.drawable.pay_navi, "paytm" to R.drawable.pay_paytm, "phone ?pe" to R.drawable.pay_phonepe, "pop ?upi" to R.drawable.pay_popupi,
    "samsung ?pay" to R.drawable.pay_samsungpay, "shriram ?one" to R.drawable.pay_shriramone, "slice" to R.drawable.pay_slice,
    "super\\.? ?money" to R.drawable.pay_supermoney, "tata ?neu" to R.drawable.pay_tataneu, "time ?pay" to R.drawable.pay_timepay,
    "whatsapp" to R.drawable.pay_whatsapp, "bajaj ?fin" to R.drawable.pay_bajaj, "aditya birla capital" to R.drawable.pay_abcapital,
    "niyo" to R.drawable.pay_niyo, "omni ?card" to R.drawable.pay_omnicard,
    // Batch 2 to 4 shop and brand logos. Longer names come before the short ones they contain.
    "first ?club" to R.drawable.pay_firstclub, "domino" to R.drawable.pay_dominos, "mc ?donald" to R.drawable.pay_mcdonalds,
    "kfc" to R.drawable.pay_kfc, "pvr" to R.drawable.pay_pvr, "tata ?aia" to R.drawable.pay_tataaia, "kisetsu|credit ?saison" to R.drawable.pay_creditsaison, "myntra" to R.drawable.pay_myntra, "rapido|roppen" to R.drawable.pay_rapido, "meesho|fashnear" to R.drawable.pay_meesho, "zerodha" to R.drawable.pay_zerodha, "upstox|rksv" to R.drawable.pay_upstox, "ola ?cabs|ola ?money|ani technologies|olacabs" to R.drawable.pay_ola,
    "hdfc ?ergo" to R.drawable.pay_hdfcergo, "hdfc ?life" to R.drawable.pay_hdfclife, "niva" to R.drawable.pay_niva,
    "aditya birla health" to R.drawable.pay_abhealth, "max ?fashion" to R.drawable.pay_max, "ajio" to R.drawable.pay_ajio,
    "centro" to R.drawable.pay_centro, "zudio" to R.drawable.pay_zudio, "bajaj ?electric" to R.drawable.pay_bajajelectricals,
    "croma" to R.drawable.pay_croma, "vijay ?sales" to R.drawable.pay_vijaysales, "ikea" to R.drawable.pay_ikea,
    "pantaloons?" to R.drawable.pay_pantaloons, "westside" to R.drawable.pay_westside, "adidas" to R.drawable.pay_adidas,
    "puma" to R.drawable.pay_puma, "nike" to R.drawable.pay_nike, "sony" to R.drawable.pay_sony, "\\blg\\b" to R.drawable.pay_lg,
    "samsung" to R.drawable.pay_samsung, "xiaomi|\\bmi\\b" to R.drawable.pay_mi, "one ?plus" to R.drawable.pay_oneplus,
    "reliance digital" to R.drawable.pay_reliancedigital, "decathlon" to R.drawable.pay_decathlon,
    "tata ?1 ?mg|1mg" to R.drawable.pay_tata1mg, "jockey" to R.drawable.pay_jockey, "bharat ?gas" to R.drawable.pay_bharatgas,
    "hp ?gas" to R.drawable.pay_hpgas, "indigo" to R.drawable.pay_indigo, "air ?india" to R.drawable.pay_airindia,
    "air ?asia" to R.drawable.pay_airasia, "blue ?dart" to R.drawable.pay_bluedart, "dtdc" to R.drawable.pay_dtdc,
    "\\bdhl\\b" to R.drawable.pay_dhl, "first ?cry" to R.drawable.pay_firstcry, "\\bdell\\b" to R.drawable.pay_dell,
    "\\bhp\\b" to R.drawable.pay_hp, "amazon" to R.drawable.pay_amazon,
    "d ?mart" to R.drawable.pay_dmart, "apollo" to R.drawable.pay_apollo, "airtel" to R.drawable.pay_airtel,
    "indian ?railways|irctc" to R.drawable.pay_indianrailways, "pure ?o ?natural" to R.drawable.pay_pureonatural,
    "goibibo" to R.drawable.pay_goibibo, "zepto" to R.drawable.pay_zepto, "nobroker" to R.drawable.pay_nobroker,
    "blinkit" to R.drawable.pay_blinkit, "\\bjio\\b" to R.drawable.pay_jio, "snabbit" to R.drawable.pay_snabbit,
    "country ?delight" to R.drawable.pay_countrydelight, "medplus" to R.drawable.pay_medplus,
    "\\bmeta\\b" to R.drawable.pay_meta, "google ?play" to R.drawable.pay_googleplay,
    "book ?my ?show" to R.drawable.pay_bookmyshow,
    "red ?bus" to R.drawable.pay_redbus,
    "my ?gate" to R.drawable.pay_mygate, "apna ?complex" to R.drawable.pay_apnacomplex, "\\badda\\b" to R.drawable.pay_adda,
    "burger ?king" to R.drawable.pay_burgerking, "taco ?bell" to R.drawable.pay_tacobell, "subway" to R.drawable.pay_subway,
    "haldiram" to R.drawable.pay_haldirams, "wow! ?momo|wow ?momo" to R.drawable.pay_wowmomo, "starbucks" to R.drawable.pay_starbucks,
    "cult\\.?fit|cult fit" to R.drawable.pay_cultfit,
    "home ?essentials|hē" to R.drawable.pay_he,
).map { (k, v) -> Regex("""\b(?:$k)\b""", RegexOption.IGNORE_CASE) to v }

// Each name is matched against the patterns once and remembered (0 = no logo); lists redraw often.
private val payLogoCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
fun payLogoFor(name: String): Int? {
    if (name.isBlank()) return null
    payLogoCache[name]?.let { return if (it == 0) null else it }
    val found = PAY_LOGOS.firstOrNull { it.first.containsMatchIn(name) }?.second
    payLogoCache[name] = found ?: 0
    return found
}

// The network of each credit card (label -> Visa, Mastercard, RuPay, Amex, Diners, Maestro): read from its messages, or picked by you.
object CardNet {
    val names = listOf("Visa", "Mastercard", "RuPay", "Amex", "Diners", "Maestro")
    fun logo(net: String?): Int? = when (net) {
        "Visa" -> R.drawable.net_visa; "Mastercard" -> R.drawable.net_mastercard; "RuPay" -> R.drawable.net_rupay
        "Amex" -> R.drawable.net_amex; "Diners" -> R.drawable.net_diners; "Maestro" -> R.drawable.net_maestro
        else -> null
    }
}

@Composable
fun NetBadge(account: String, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    val logo = CardNet.logo(LocalAccountInfo.current.networks[account]) ?: return
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color.White), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(logo), contentDescription = null, modifier = Modifier.size(size * 0.8f))
    }
}

fun brandFor(name: String): Brand? {
    val n = name.lowercase()
    return BRANDS.firstOrNull { n.contains(it.key) }
}

// User-made categories: name -> (emoji, ARGB colour). Snapshot state so tiles recompose.
object CustomCats {
    var map by mutableStateOf<Map<String, Pair<String, Long>>>(emptyMap())
    val names: List<String> get() = map.keys.toList()
}

// Chip label for a custom category (old ones carry an emoji; new ones use an icon, so just the name).
fun customLabel(c: String): String {
    val e = CustomCats.map[c]?.first
    return if (e == null || e.startsWith("i:")) c else "$e $c"
}

fun catColor(cat: String): Color =
    CAT_COLORS[cat] ?: CustomCats.map[cat]?.let { Color(it.second) } ?: IncomeCats.color(cat) ?: Color(0xFF7B8C85)

// (match words in the account label, logo slug, brand colour)
private val BANKS_UI = listOf(
    Triple(listOf("HDFC"), "hdfc", 0xFF004C8F), Triple(listOf("ICICI"), "icic", 0xFFB02A30),
    Triple(listOf("SBI"), "sbin", 0xFF22409A), Triple(listOf("AXIS"), "utib", 0xFF97144D),
    Triple(listOf("KOTAK"), "kkbk", 0xFFD71921), Triple(listOf("UNION"), "ubin", 0xFFD2232A),
    Triple(listOf("YES"), "yesb", 0xFF0B5FA5), Triple(listOf("IDFC"), "idfb", 0xFF9C1D26),
    Triple(listOf("INDUS"), "indb", 0xFF8B1C3A), Triple(listOf("BARODA", "BOB"), "barb", 0xFFEF7D00),
    Triple(listOf("PNB", "PUNJAB"), "punb", 0xFFA6192E), Triple(listOf("CANARA"), "cnrb", 0xFF1B75BB),
    Triple(listOf("BANK OF INDIA", "BOI"), "bkid", 0xFF0A4D8C), Triple(listOf("FEDERAL"), "fdrl", 0xFF1C4E9A),
    Triple(listOf("RBL"), "ratn", 0xFF21409A), Triple(listOf("IDBI"), "ibkl", 0xFF00796B),
    Triple(listOf("KARNATAKA"), "karb", 0xFFB71C1C), Triple(listOf("SOUTH INDIAN", "SIB"), "sibl", 0xFF1E5AA8),
    Triple(listOf("KVB", "VYSYA"), "kvbl", 0xFF7B2D8E), Triple(listOf("STANDARD CHARTERED", "SCB"), "scbl", 0xFF0473EA),
    Triple(listOf("AU "), "aubl", 0xFFE8731A), Triple(listOf("PAYTM"), "pytm", 0xFF0A8FD6),
    Triple(listOf("UCO"), "ucba", 0xFF1F5FA8), Triple(listOf("IOB"), "ioba", 0xFF1B3F8B), Triple(listOf("BANDHAN"), "bdbl", 0xFFC62828),
    Triple(listOf("HSBC"), "hsbc", 0xFFDB0011), Triple(listOf("CITI"), "citi", 0xFF056DAE), Triple(listOf("DBS"), "dbs", 0xFFE31837),
    Triple(listOf("IPPB"), "ippb", 0xFFE2231A), Triple(listOf("NSDL"), "nsdlpb", 0xFF1A5BA6), Triple(listOf("AMEX"), "amex", 0xFF006FCF),
)

private fun bankEntry(account: String) = account.uppercase().let { a ->
    BANKS_UI.firstOrNull { e -> e.first.any { a.startsWith(it) || a.contains(" $it") } }
}

fun bankColor(account: String): Color = bankEntry(account)?.let { Color(it.third) }
    ?: IndianBanks.forAccount(account)?.let { Color(it.color) } ?: ZColor.Ink

// What to show where a logo goes when Zelu has no logo file for the bank: its short mark in its colour,
// or the first letter when the bank is not one Zelu knows.
@Composable
fun BankMark(account: String, fallback: Color = ZColor.Accent, size: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val bk = IndianBanks.forAccount(account)
    if (bk == null) {
        Text(account.take(1).uppercase(), color = fallback, fontWeight = FontWeight.SemiBold, fontSize = size)
    } else {
        val s = when { bk.mark.length <= 2 -> size.value; bk.mark.length == 3 -> size.value * 0.8f; else -> size.value * 0.62f }
        Text(bk.mark, color = Color(bk.color), fontWeight = FontWeight.SemiBold, fontSize = s.sp, maxLines = 1, softWrap = false)
    }
}

// Drawable resource id of the bank's logo, or null when we have none.
fun bankLogoRes(account: String): Int? = logoFor(bankEntry(account)?.second
    ?: IndianBanks.forAccount(account)?.let { IndianBanks.logoSlug[it.label] })

private fun logoFor(slug: String?): Int? = when (slug) {
    "hdfc" -> R.drawable.bank_hdfc; "icic" -> R.drawable.bank_icic; "sbin" -> R.drawable.bank_sbin
    "utib" -> R.drawable.bank_utib; "kkbk" -> R.drawable.bank_kkbk; "ubin" -> R.drawable.bank_ubin
    "yesb" -> R.drawable.bank_yesb; "idfb" -> R.drawable.bank_idfb; "indb" -> R.drawable.bank_indb
    "barb" -> R.drawable.bank_barb; "punb" -> R.drawable.bank_punb; "cnrb" -> R.drawable.bank_cnrb
    "bkid" -> R.drawable.bank_bkid; "fdrl" -> R.drawable.bank_fdrl; "ratn" -> R.drawable.bank_ratn
    "ibkl" -> R.drawable.bank_ibkl; "karb" -> R.drawable.bank_karb; "sibl" -> R.drawable.bank_sibl
    "kvbl" -> R.drawable.bank_kvbl; "scbl" -> R.drawable.bank_scbl; "aubl" -> R.drawable.bank_aubl
    "pytm" -> R.drawable.bank_pytm
    "ucba" -> R.drawable.bank_ucba; "ioba" -> R.drawable.bank_ioba; "bdbl" -> R.drawable.bank_bdbl
    "mahb" -> R.drawable.bank_mahb; "idib" -> R.drawable.bank_idib; "cbin" -> R.drawable.bank_cbin
    "psib" -> R.drawable.bank_psib; "jaka" -> R.drawable.bank_jaka; "csbk" -> R.drawable.bank_csbk
    "dlxb" -> R.drawable.bank_dlxb; "ciub" -> R.drawable.bank_ciub; "tmbl" -> R.drawable.bank_tmbl
    "ntbl" -> R.drawable.bank_ntbl; "dcbl" -> R.drawable.bank_dcbl; "esmf" -> R.drawable.bank_esmf
    "ujvn" -> R.drawable.bank_ujvn; "fino" -> R.drawable.bank_fino; "airp" -> R.drawable.bank_airp; "mgb" -> R.drawable.bank_mgb
    "hsbc" -> R.drawable.bank_hsbc; "citi" -> R.drawable.bank_citi; "dbs" -> R.drawable.bank_dbs
    "ippb" -> R.drawable.bank_ippb; "nsdlpb" -> R.drawable.bank_nsdlpb; "amex" -> R.drawable.net_amex
    "jiop" -> R.drawable.bank_jiop
    else -> null
}

@Composable
fun MerchantTile(name: String, category: String, size: Dp = 38.dp, kind: Kind? = null) {
    payLogoFor(name)?.let { logo ->
        Box(Modifier.size(size).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(logo), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        return
    }
    BrandLogos.forName(name)?.let { BrandTile(it, size); return }
    val b = brandFor(name)
    val moneyIn = kind == Kind.INCOME || kind == Kind.REFUND
    // Transfers and person-to-person lending get the banking-style swap icon. Money in gets its category's icon (salary,
    // interest...): the arrows on a card already say which way the money went, so the tile does not repeat them.
    val icon = when {
        b != null -> null
        // Lent and borrowed use the same icons as in the category picker, so the choice you made shows on the payment.
        kind == Kind.LENT -> androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Send
        kind == Kind.BORROWED -> androidx.compose.material.icons.Icons.Rounded.MoveToInbox
        kind == Kind.TRANSFER -> CatIcons.forCategory("Transfer")
        kind == Kind.REFUND -> CatIcons.forCategory("Refund")
        else -> CatIcons.forCategory(category)
    }
    // Old custom categories may still hold an emoji.
    val emoji = if (b == null && icon == null) CustomCats.map[category]?.first?.takeIf { !it.startsWith("i:") } else null
    // The icon carries the colour; the round tile behind it stays neutral so the colour stands out.
    val bg = b?.bg ?: ZColor.Tile
    val fg = b?.fg ?: when {
        moneyIn -> ZColor.Income
        kind == Kind.LENT -> androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFF60A5FA else 0xFF3B82F6)
        kind == Kind.BORROWED -> androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFFA78BFA else 0xFF8B5CF6)
        else -> catColor(category)
    }
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            b != null -> Text(b.mark, color = b.fg, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
            icon != null -> Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.6f))
            emoji != null -> Text(emoji, fontSize = (size.value * 0.44f).sp)
            else -> Text((name.ifBlank { category }).trim().take(1).uppercase(),
                color = fg, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.4f).sp)
        }
    }
}

// Which accounts have others linked under them (main account -> linked ones). Read by the account tiles and the Link accounts page.
// What account and card tiles anywhere on screen read: each card's network, the labels joined into each account,
// the limits you typed, and how to ask for one. Provided once at the top of the screen (ZeluApp) from the AppState
// that owns it, so no tile reaches into a global.
class AccountInfo(
    val networks: Map<String, String> = emptyMap(),
    val links: Map<String, List<String>> = emptyMap(),
    val manualLimits: Set<String> = emptySet(),
    val askLimit: (String) -> Unit = {},
    val networksChanged: () -> Unit = {},
)
val LocalAccountInfo = androidx.compose.runtime.compositionLocalOf { AccountInfo() }

// Hide balances: one switch for account balances, total balance and card limits.
// Money on the account, card and loan cards: hidden behind dots while the eye button is on.
fun privateMoney(v: Double): String = if (Privacy.hideBalance) Privacy.MASK else money(v)

object Privacy {
    var hideBalance by mutableStateOf(false)
    const val MASK = "₹ ••••"
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE)
    fun load(c: android.content.Context) { hideBalance = sp(c).getBoolean("hide_balance", false) }
    fun setBalance(c: android.content.Context, on: Boolean) { hideBalance = on; sp(c).edit().putBoolean("hide_balance", on).apply() }
}

/** Material type scale in the theme's text family (IBM Plex Sans in Passbook; the system font otherwise). */
fun zTypography(): androidx.compose.material3.Typography {
    // The design's text: slightly tight letters (-0.011em, not Material's +0.5sp) and lines 1.4 times the size, so a 13sp
    // caption doesn't sit on a 24sp line. Text that sets its own spacing or line height keeps it.
    val base = androidx.compose.material3.Typography()
    fun d(x: androidx.compose.ui.text.TextStyle) = x.copy(letterSpacing = (-0.011f).em, lineHeight = 1.4.em)
    val t = androidx.compose.material3.Typography(
        displayLarge = base.displayLarge.copy(letterSpacing = (-0.011f).em), displayMedium = base.displayMedium.copy(letterSpacing = (-0.011f).em), displaySmall = base.displaySmall.copy(letterSpacing = (-0.011f).em),
        headlineLarge = base.headlineLarge.copy(letterSpacing = (-0.011f).em), headlineMedium = base.headlineMedium.copy(letterSpacing = (-0.011f).em), headlineSmall = base.headlineSmall.copy(letterSpacing = (-0.011f).em),
        titleLarge = d(base.titleLarge), titleMedium = d(base.titleMedium), titleSmall = d(base.titleSmall),
        bodyLarge = d(base.bodyLarge), bodyMedium = d(base.bodyMedium), bodySmall = d(base.bodySmall),
        labelLarge = d(base.labelLarge), labelMedium = d(base.labelMedium), labelSmall = d(base.labelSmall))
    if (ZStyle.apple) {
        // Apple type: big text tighter, body text at normal spacing.
        val tight = (-0.02f).em
        return androidx.compose.material3.Typography(
            displayLarge = t.displayLarge.copy(letterSpacing = tight, fontWeight = FontWeight.SemiBold), displayMedium = t.displayMedium.copy(letterSpacing = tight, fontWeight = FontWeight.SemiBold),
            displaySmall = t.displaySmall.copy(letterSpacing = tight, fontWeight = FontWeight.SemiBold), headlineLarge = t.headlineLarge.copy(letterSpacing = tight, fontWeight = FontWeight.SemiBold),
            headlineMedium = t.headlineMedium.copy(letterSpacing = tight, fontWeight = FontWeight.SemiBold), headlineSmall = t.headlineSmall.copy(letterSpacing = tight),
            bodyLarge = t.bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = t.bodyMedium.copy(letterSpacing = 0.sp), bodySmall = t.bodySmall.copy(letterSpacing = 0.sp))
    }
    val f = ZStyle.text ?: return t
    return androidx.compose.material3.Typography(
        displayLarge = t.displayLarge.copy(fontFamily = f), displayMedium = t.displayMedium.copy(fontFamily = f), displaySmall = t.displaySmall.copy(fontFamily = f),
        headlineLarge = t.headlineLarge.copy(fontFamily = f), headlineMedium = t.headlineMedium.copy(fontFamily = f), headlineSmall = t.headlineSmall.copy(fontFamily = f),
        titleLarge = t.titleLarge.copy(fontFamily = f), titleMedium = t.titleMedium.copy(fontFamily = f), titleSmall = t.titleSmall.copy(fontFamily = f),
        bodyLarge = t.bodyLarge.copy(fontFamily = f), bodyMedium = t.bodyMedium.copy(fontFamily = f), bodySmall = t.bodySmall.copy(fontFamily = f),
        labelLarge = t.labelLarge.copy(fontFamily = f), labelMedium = t.labelMedium.copy(fontFamily = f), labelSmall = t.labelSmall.copy(fontFamily = f),
    )
}

/** Passbook's header rule: a double line across the top, like the ruled head of a ledger page. */
fun androidx.compose.ui.Modifier.ledgerRule(): androidx.compose.ui.Modifier = this
    .drawBehind {
        val w = 1.dp.toPx(); val c = ZColor.Ink
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, w / 2), androidx.compose.ui.geometry.Offset(size.width, w / 2), w)
        drawLine(c, androidx.compose.ui.geometry.Offset(0f, w * 3.5f), androidx.compose.ui.geometry.Offset(size.width, w * 3.5f), w)
    }
    .padding(top = 12.dp)
