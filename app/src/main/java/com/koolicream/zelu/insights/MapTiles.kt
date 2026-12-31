package com.koolicream.zelu

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import kotlin.math.max
import kotlin.math.min

// What stands in each tile of the map: which size of text fits, how a long name breaks, and where the pill goes. SpendMap
// decides the boxes; this measures the words it needs for that, so it can run off the main thread.

/** One thing the map can show. [name] is written as it is spoken; [un] is the striped tile (not named, or "3 more shops"). */
internal class MapEntry(val key: String, val name: String, val value: Double, val line: String, val rank: Int, val un: Boolean = false, /** The rise, for the one tile with the ring. */ val rise: Double? = null)

/** The mock's two tiles, and a smaller one for the tiles it couldn't fit words in. Text sizes, then the padding inside. */
internal enum class TileSize(val name1: Float, val amount: Float, val pad: Float) { BIG(16f, 22f, 10f), MID(14f, 15f, 10f), SMALL(12f, 12f, 8f) }

internal enum class Pill { NONE, CORNER, UNDER }

internal class TileFace(/** The space left of its words, and the least right of them. */ val left: Float, val right: Float, val entry: MapEntry, val box: MapTile, val size: TileSize, /** Lines the name takes. */ val lines: List<String>, val withLine: Boolean, val pill: Pill, /** The amount's text size. */ val amount: Float = size.amount, /** A big tile just high enough for its three lines: they stand closer together. */ val tight: Boolean = false)
internal class TileMap(val faces: List<TileFace>, val height: Float)

internal class TileMaker(private val measurer: TextMeasurer, density: Density, private val nameStyle: (Float) -> TextStyle, private val figureStyle: (Float) -> TextStyle) {
    private val d = density.density
    private val seen = HashMap<Pair<String, Float>, Float>()
    private fun wide(t: String, size: Float) = seen.getOrPut(t to size) { measurer.measure(t, nameStyle(size), softWrap = false, maxLines = 1).size.width / d + 0.5f }
    private fun wideFigure(t: String, size: Float) = seen.getOrPut(t to -size) { measurer.measure(t, figureStyle(size), softWrap = false, maxLines = 1).size.width / d + 0.5f }
    private fun nameHigh(size: Float) = size * 1.2f * font
    private fun textHigh(size: Float) = size * 1.4f * font
    private val font = density.fontScale

    // Hidden amounts are drawn as dots, and the tiles must not move when they are.
    private fun short(v: Double, size: Float) = max(wideFigure(chartMoney(v), size), wideFigure("₹••", size))
    private fun full(v: Double, size: Float) = max(wideFigure(money(v), size), wideFigure(HOME_MASK, size))

    /** The name on as few lines as fit [room], breaking only between words; null when a word alone is wider. */
    fun lines(name: String, size: Float, room: Float): List<String>? {
        val out = ArrayList<String>()
        for (w in name.split(' ').filter { it.isNotEmpty() }) {
            val joined = if (out.isEmpty()) w else out.last() + " " + w
            if (out.isNotEmpty() && wide(joined, size) <= room) out[out.lastIndex] = joined
            else if (wide(w, size) <= room) out += w
            else return null
        }
        return out.ifEmpty { listOf(name) }
    }

    private fun item(e: MapEntry, width: Float): MapItem {
        val s = TileSize.SMALL; val most = width * 0.42f
        val amount = short(e.value, s.amount); val one = min(wide(e.name, s.name1), most)
        val h = 2 * s.pad + nameHigh(s.name1) + textHigh(s.amount) + 1f
        // On two lines: the narrowest place to break the name.
        val words = e.name.split(' ').filter { it.isNotEmpty() }
        val two = (1 until words.size).minOfOrNull { i -> max(wide(words.take(i).joinToString(" "), s.name1), wide(words.drop(i).joinToString(" "), s.name1)) }?.let { min(it, most) }
        val side = s.pad + RIGHT; val across = max(one, amount) + side
        return if (two == null || two >= one) MapItem(e.key, e.value, across, h) else MapItem(e.key, e.value, across, h, max(two, amount) + side, h + nameHigh(s.name1))
    }

    fun make(entries: List<MapEntry>, width: Float): TileMap {
        val list = entries.filter { it.value > 0 }
        val layout = SpendMap.layout(list.map { item(it, width) }, width); val by = list.associateBy { it.key }
        return TileMap(layout.tiles.map { face(by.getValue(it.key), it) }, layout.height)
    }

    private fun face(e: MapEntry, b: MapTile): TileFace {
        // A small tile is made exactly as wide as its words need: a hair more, so rounding never says that they don't fit.
        fun room(s: TileSize) = 0.05f + when (s) { TileSize.BIG -> b.w - 2 * s.pad; TileSize.MID -> b.w - 2 * MID_SIDE; TileSize.SMALL -> b.w - s.pad - RIGHT }
        // Words that nearly fill a tile stand in its middle, so they never touch one side only.
        fun left(s: TileSize, l: List<String>) = min(s.pad, max(RIGHT, (b.w - max(l.maxOf { wide(it, s.name1) }, short(e.value, s.amount))) / 2))
        // Big, as the mock decides it, when the whole name and amount do fit.
        if (b.w >= SpendMap.BIG_W && b.h >= SpendMap.BIG_H) TileSize.BIG.let { s ->
            val high = 2 * s.pad + nameHigh(s.name1) + textHigh(s.amount)
            // An amount a little too wide for the tile is set a little smaller, never cut.
            val amount = s.amount * min(1f, room(s) / full(e.value, s.amount))
            if (wide(e.name, s.name1) <= room(s) && amount >= 17f && high <= b.h) {
                val lineFits = e.line.isNotEmpty() && wide(e.line, 12f) <= room(s)
                val tight = lineFits && high + textHigh(12f) + 2f > b.h && 2 * TIGHT_PAD + nameHigh(s.name1) + (s.amount * 1.1f + 12f * 1.2f) * font + 1f <= b.h
                val withLine = tight || lineFits && high + textHigh(12f) + 2f <= b.h
                val pill = if (e.rise == null) Pill.NONE else {
                    val w = wide(money(e.rise), 13f) + 26f
                    if (s.pad + wide(e.name, s.name1) + 6f + w + 8f <= b.w) Pill.CORNER
                    else if (w <= room(s) && high + textHigh(12f) + 2f + textHigh(13f) + 4f + 12f <= b.h) Pill.UNDER else Pill.NONE
                }
                return TileFace(s.pad, s.pad, e, b, s, listOf(e.name), withLine, pill, amount, tight)
            }
        }
        for (s in listOf(TileSize.MID, TileSize.SMALL)) {
            val l = lines(e.name, s.name1, room(s)) ?: continue
            if (l.size <= 2 && short(e.value, s.amount) <= room(s) && 2 * s.pad + nameHigh(s.name1) * l.size + textHigh(s.amount) <= b.h + 0.5f) return TileFace(left(s, l), RIGHT, e, b, s, l, false, Pill.NONE)
        }
        // Only a shop with a very long name comes here: it is cut at the end of its last line.
        val fits = ((b.h - 16f - textHigh(12f)) / nameHigh(12f)).toInt().coerceIn(1, 2)
        return TileFace(TileSize.SMALL.pad, RIGHT, e, b, TileSize.SMALL, if (fits == 1) listOf(e.name) else brokenAnywhere(e.name, room(TileSize.SMALL)), false, Pill.NONE)
    }

    private fun brokenAnywhere(name: String, room: Float): List<String> {
        val words = name.split(' ').filter { it.isNotEmpty() }
        val first = (words.size - 1 downTo 1).firstOrNull { wide(words.take(it).joinToString(" "), 12f) <= room } ?: 1
        return listOf(words.take(first).joinToString(" "), words.drop(first).joinToString(" ")).filter { it.isNotEmpty() }
    }

    companion object {
        const val TIGHT_PAD = 8f
        /** The least space right of a small tile's words. */
        const val RIGHT = 2.5f
        /** The least space on each side of a middle tile's words; 10 when there is room. */
        const val MID_SIDE = 5f
        fun nameText(size: Float): TextStyle = Look.text(size, FontWeight.SemiBold, line = 1.2.em)
        fun figureText(size: Float, tight: Boolean = false): TextStyle = Look.text(size, FontWeight.SemiBold, Look.fonts.figure, line = if (tight) 1.1.em else 1.4.em)
    }
}

/** The categories as the map's entries, then what nothing could name; or one category's shops. */
internal object MapEntries {
    const val UNNAMED_KEY = "?"; const val MORE_KEY = "+"
    fun all(sp: InsightsData.Spending): List<MapEntry> {
        val up = sp.riser
        if (MockLook.five) { val keep = (listOfNotNull(up) + sp.cats).distinct().take(3).sortedBy { sp.cats.indexOf(it) }; val rest = sp.cats.filter { it !in keep }
            return keep.mapIndexed { i, o -> MapEntry(o.name, catName(o.name), o.spent, InsightsData.percent(o.share), i, rise = if (o === up) o.changeShown else null) } +
                (if (rest.isEmpty()) emptyList() else listOf(MapEntry(MORE_KEY, plural(rest.size, "smaller one", "smaller ones"), rest.sumOf { it.spent }, "", 3))) +
                (if (sp.unnamed > 0.5) listOf(MapEntry(UNNAMED_KEY, "Not named", sp.unnamed, plural(sp.unnamedPayments, "payment", "payments"), 9, un = true)) else emptyList()) }
        return sp.cats.mapIndexed { i, o -> MapEntry(o.name, catName(o.name), o.spent, InsightsData.percent(o.share), i, rise = if (o === up) o.changeShown else null) } +
            (if (sp.unnamed > 0.5) listOf(MapEntry(UNNAMED_KEY, "Not named", sp.unnamed, plural(sp.unnamedPayments, "payment", "payments"), 9, un = true)) else emptyList())
    }
    /** [people]: names, in small letters, that are people and not shops. */
    fun shops(cat: InsightsData.Cat, people: Set<String>): List<MapEntry> {
        val (top, rest) = InsightsData.shopTiles(cat)
        return top.mapIndexed { i, s -> MapEntry(s.name, niceName(s.name), s.spent, if (s.name.trim().lowercase() in people) plural(s.payments, "payment", "payments") else plural(s.payments, "visit", "visits"), i) } +
            (if (rest.isEmpty()) emptyList() else listOf(MapEntry(MORE_KEY, plural(rest.size, "more shop", "more shops"), rest.sumOf { it.spent }, "", 6, un = true)))
    }
}
