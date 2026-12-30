package com.koolicream.zelu

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * One category (or shop) on the map. [minW] and [minH] are the smallest box, in dp, its name and amount are readable in.
 * A name of two words can also stand on two lines: [tallW] and [tallH] are the narrower, taller box for that.
 */
internal class MapItem(val key: String, val value: Double, val minW: Float, val minH: Float, val tallW: Float = minW, val tallH: Float = minH)

/** Where a tile is drawn, in dp, with the space between tiles already taken off. */
internal data class MapTile(val key: String, val x: Float, val y: Float, val w: Float, val h: Float)

internal class MapLayout(val tiles: List<MapTile>, val height: Float)

/**
 * The spending map: tiles sized by spend, laid out as the approved mock does (its `squarify`). The mock lets a small tile
 * shrink until its name goes and it slides over its neighbour. Here every tile keeps a readable size: the mock's own
 * strips stay for as long as they can, and only the tiles after them are arranged again. When everything is readable
 * already, the result is the mock's layout to the pixel. Sizes are in dp; nothing here draws.
 */
internal object SpendMap {
    /** Taken off each side of a tile, so 6 between two tiles, as in the mock. */
    const val GAP = 3f
    private const val BEAM = 24
    private const val MAX_IN_STRIP = 5
    /** How much of the map small tiles may take beyond their true size before the map grows for it, and how far it grows. */
    private const val GIVEN = 0.15
    private const val TALLER = 1.4f
    private const val SLACK = 1.12
    /** What giving up one of the mock's own strips costs, so the big tiles stay where the mock has them if they can. */
    private const val LOSE_STRIP = 0.3
    /** What it costs when a tile the mock writes big (amount in full, and its share) no longer has the room for that. */
    private const val LOSE_BIG = 0.25
    /** From this size the mock writes a tile big. */
    const val BIG_W = 96f; const val BIG_H = 76f

    /** The mock's height for a map this wide: 92% of the width, from 300 to 380. */
    fun height(width: Float): Float = Math.round(min(380.0, max(300.0, width * 0.92))).toFloat()

    fun layout(items: List<MapItem>, width: Float): MapLayout {
        val list = items.filter { it.value > 0 }
        val base = height(width)
        if (list.isEmpty() || width <= 0f) return MapLayout(emptyList(), base)
        val cells = list.map {
            Cell(it.key, it.value, listOf(it.minW to it.minH, it.tallW to it.tallH).map { (w, h) -> min(w + 2 * GAP, width).toDouble() to h + 2.0 * GAP }.distinct()) }
        // Many small categories, or large text, can need more room than the mock's height. The map then grows, instead of
        // dropping a name or drawing a small category as big as a large one: a little for the sizes, as far as needed for the names.
        val total = list.sumOf { it.value }
        var h = base; var best: MapLayout? = null; var least = Double.MAX_VALUE
        while (h < base * 6 && (best == null || h <= base * TALLER)) {
            arrange(cells, width.toDouble(), h.toDouble())?.let { boxes ->
                val whole = width.toDouble() * h
                val given = boxes.sumOf { max(0.0, it.w * it.h / whole - it.c.v / total) }
                if (given < least - 0.01) { least = given; best = MapLayout(boxes.map(::tile), h) }
            }
            if (least <= GIVEN) break
            h += 12f
        }
        best?.let { return it }
        // Text so large that even this isn't enough: one tile to a line, still in order.
        var y = 0.0
        val lines = cells.map { c -> Box(c, 0.0, y, width.toDouble(), c.shapes[0].second).also { y += c.shapes[0].second } }
        return MapLayout(lines.map(::tile), y.toFloat())
    }

    /** [shapes]: the boxes, width and height, it is readable in; any one of them will do. */
    private class Cell(val key: String, val v: Double, val shapes: List<Pair<Double, Double>>) {
        val minW = shapes.minOf { it.first }; val minH = shapes.minOf { it.second }; val minArea = shapes.minOf { it.first * it.second }
        /** The least length along a strip [thick] across; null when no shape fits that thickness. */
        fun along(down: Boolean, thick: Double): Double? =
            shapes.filter { (if (down) it.first else it.second) <= thick + 0.01 }.minOfOrNull { if (down) it.second else it.first }
    }
    private class Box(val c: Cell, val x: Double, val y: Double, val w: Double, val h: Double) {
        val fits get() = c.shapes.any { w >= it.first - 0.01 && h >= it.second - 0.01 }
    }
    private class Rect(val x: Double, val y: Double, val w: Double, val h: Double)
    private class Strip(val boxes: List<Box>, val rest: Rect)
    /** [cost] so far, and [guess] with what the tiles still to come will at least be off by. */
    private class State(val at: Int, val rest: Rect, val boxes: List<Box>, val cost: Double, val guess: Double)

    private fun tile(b: Box) = MapTile(b.c.key, (b.x + GAP).toFloat(), (b.y + GAP).toFloat(), (b.w - 2 * GAP).toFloat(), (b.h - 2 * GAP).toFloat())

    /** The mock's squarify, strip by strip, each strip with the room left after it. */
    private fun squarify(cells: List<Cell>, w0: Double, h0: Double): List<Strip> {
        val scale = w0 * h0 / cells.sumOf { it.v }
        val out = ArrayList<Strip>()
        var r = Rect(0.0, 0.0, w0, h0)
        var i = 0
        while (i < cells.size) {
            val len = min(r.w, r.h)
            fun worst(n: Int): Double {
                val a = cells.subList(i, i + n).map { it.v * scale }; val s = a.sum()
                return max(len * len * a.max() / (s * s), s * s / (len * len * a.min()))
            }
            var n = 1
            while (i + n < cells.size && worst(n + 1) <= worst(n)) n++
            val row = cells.subList(i, i + n); val s = row.sumOf { it.v * scale }
            var off = 0.0
            if (r.w >= r.h) {
                val cw = s / r.h
                val b = row.map { c -> val oh = c.v * scale / cw; Box(c, r.x, r.y + off, cw, oh).also { off += oh } }
                r = Rect(r.x + cw, r.y, r.w - cw, r.h); out += Strip(b, r)
            } else {
                val rh = s / r.w
                val b = row.map { c -> val ow = c.v * scale / rh; Box(c, r.x + off, r.y, ow, rh).also { off += ow } }
                r = Rect(r.x, r.y + rh, r.w, r.h - rh); out += Strip(b, r)
            }
            i += n
        }
        return out
    }

    /** Every tile readable inside w x h, or null when they can't all be. */
    private fun arrange(cells: List<Cell>, w: Double, h: Double): List<Box>? {
        val strips = squarify(cells, w, h)
        if (strips.all { s -> s.boxes.all { it.fits } }) return strips.flatMap { it.boxes }
        val total = cells.sumOf { it.v }
        fun ideal(c: Cell) = c.v / total * w * h
        val big = strips.flatMap { it.boxes }.filter(::isBig).map { it.c }
        val readable = strips.takeWhile { s -> s.boxes.all { it.fits } }
        var best: List<Box>? = null; var bestCost = Double.MAX_VALUE
        // Keep as many of the mock's first strips as possible; dropping one has to earn its place.
        for (kept in readable.size downTo 0) {
            val head = readable.take(kept).flatMap { it.boxes }
            val room = if (kept == 0) Rect(0.0, 0.0, w, h) else readable[kept - 1].rest
            val tail = tail(cells.drop(head.size), room, big, ::ideal) ?: continue
            val all = head + tail
            val c = all.sumOf { cost(it, ideal(it.c), w * h) } + upsideDown(all) + LOSE_STRIP * (readable.size - kept) + small(all, big)
            if (c < bestCost - 1e-9) { bestCost = c; best = all }
        }
        return best
    }

    private fun isBig(b: Box) = b.w - 2 * GAP >= BIG_W && b.h - 2 * GAP >= BIG_H
    private fun small(boxes: List<Box>, big: List<Cell>) = LOSE_BIG * boxes.count { it.c in big && !isBig(it) }

    /** How far a tile is from its true size, and how thin it is. */
    private fun cost(b: Box, ideal: Double, whole: Double): Double {
        val area = b.w * b.h
        val thin = abs(ln(b.w / b.h))
        return abs(area - ideal) / whole * 2 + thin * thin * 0.03
    }

    /** A category that cost more must not be drawn smaller than one that cost less. */
    private fun upsideDown(boxes: List<Box>): Double {
        var n = 0.0
        for (a in boxes) for (b in boxes) if (a.c.v > b.c.v * 1.02) {
            val over = b.w * b.h / (a.w * a.h) - 1.0
            if (over > 0.01) n += 0.1 + over * 0.5
        }
        return n
    }

    private fun tail(cells: List<Cell>, room: Rect, big: List<Cell>, ideal: (Cell) -> Double): List<Box>? {
        if (cells.isEmpty()) return emptyList()
        val whole = room.w * room.h
        if (whole <= 0 || cells.sumOf { it.minArea } > whole) return null
        // How much room the cells from i on need at the least.
        val needW = DoubleArray(cells.size + 1); val needH = DoubleArray(cells.size + 1); val needA = DoubleArray(cells.size + 1)
        // What the cells from i on would like: their true size, or their least size when that is more.
        val wish = DoubleArray(cells.size + 1)
        for (i in cells.indices.reversed()) {
            wish[i] = wish[i + 1] + max(cells[i].minArea * SLACK, ideal(cells[i]))
            needW[i] = max(needW[i + 1], cells[i].minW); needH[i] = max(needH[i + 1], cells[i].minH)
            needA[i] = needA[i + 1] + cells[i].minArea
        }
        var level = mapOf(0 to listOf(State(0, room, emptyList(), 0.0, 0.0)))
        val done = ArrayList<State>()
        while (level.isNotEmpty()) {
            val next = HashMap<Int, ArrayList<State>>()
            for (states in level.values) for (s in states) {
                val left = cells.subList(s.at, cells.size); val sum = left.sumOf { it.v }
                for (n in 1..min(MAX_IN_STRIP, left.size)) for (down in listOf(s.rest.w >= s.rest.h, s.rest.w < s.rest.h)) {
                    val last = n == left.size
                    // By size, and also just thin enough that a name on two lines fits in the strip after this one.
                    val extent = if (down) s.rest.w else s.rest.h
                    val wanted = left.subList(0, n).sumOf { it.v } / sum * extent
                    val tries = if (last) listOf(extent) else listOf(wanted) +
                        left.subList(n, left.size).flatMap { c -> c.shapes.map { extent - if (down) it.first else it.second } }.distinct().filter { it < wanted }.sortedDescending().take(2)
                    for (thick in tries) {
                        val strip = strip(left.subList(0, n), s.rest, down, thick, last, needW[s.at + n], needH[s.at + n], needA[s.at + n]) ?: continue
                        val r = strip.rest
                        if (!last && (r.w < needW[s.at + n] - 0.01 || r.h < needH[s.at + n] - 0.01 || r.w * r.h < needA[s.at + n])) continue
                        val cost = s.cost + strip.boxes.sumOf { cost(it, ideal(it.c), whole) } + small(strip.boxes, big)
                        val st = State(s.at + n, r, s.boxes + strip.boxes, cost, cost + max(0.0, wish[s.at + n] - r.w * r.h) / whole * 4)
                        if (last) done += st else next.getOrPut(st.at) { ArrayList() } += st
                    }
                }
            }
            level = next.mapValues { (_, l) -> l.sortedBy { it.guess }.take(BEAM) }
        }
        return (done.map { it.boxes to it.cost } + listOfNotNull(rows(cells, room)?.let { l -> l to l.sumOf { cost(it, ideal(it.c), whole) } + small(l, big) }))
            .minByOrNull { it.second + upsideDown(it.first) }?.first
    }

    /** Full rows from top to bottom: the plainest way to fit many small tiles, for when strips inside strips run out of room. */
    private fun rows(cells: List<Cell>, r: Rect): List<Box>? {
        val total = cells.sumOf { it.v }
        class Part(val cost: Double, val from: Int)
        val best = arrayOfNulls<Part>(cells.size + 1); best[0] = Part(0.0, 0)
        for (to in 1..cells.size) for (from in max(0, to - MAX_IN_STRIP - 1) until to) {
            val before = best[from] ?: continue
            val row = cells.subList(from, to); val sum = row.sumOf { it.v }
            val h = max(row.maxOf { it.shapes[0].second }, sum / total * r.h)
            val widths = share(row.map { it.v }, row.map { it.along(false, h) ?: return@map Double.MAX_VALUE }, r.w) ?: continue
            val c = before.cost + row.indices.sumOf { i -> cost(Box(row[i], 0.0, 0.0, widths[i], h), row[i].v / total * r.w * r.h, r.w * r.h) }
            if (c < (best[to]?.cost ?: Double.MAX_VALUE)) best[to] = Part(c, from)
        }
        val cuts = ArrayList<IntRange>(); var at = cells.size
        while (at > 0) { val p = best[at] ?: return null; cuts.add(0, p.from until at); at = p.from }
        val heights = share(cuts.map { c -> cells.slice(c).sumOf { it.v } }, cuts.map { c -> cells.slice(c).maxOf { it.shapes[0].second } }, r.h) ?: return null
        var y = r.y
        return cuts.flatMapIndexed { i, c ->
            val row = cells.slice(c); val widths = share(row.map { it.v }, row.map { it.along(false, heights[i]) ?: return null }, r.w) ?: return null
            var x = r.x
            row.mapIndexed { j, cell -> Box(cell, x, y, widths[j], heights[i]).also { x += widths[j] } }.also { y += heights[i] }
        }
    }

    /** The first cells of what is left as one column ([down]) or one row, never thinner or shorter than they need. */
    private fun strip(cells: List<Cell>, r: Rect, down: Boolean, wanted: Double, last: Boolean, restW: Double, restH: Double, restArea: Double): Strip? {
        val len = if (down) r.h else r.w; val extent = if (down) r.w else r.h
        val across = cells.maxOf { if (down) it.minW else it.minH }
        // Leave the tiles after this strip enough room, with some to spare: boxes never pack without waste.
        val room = if (last) extent else extent - max(if (down) restW else restH, restArea * SLACK / len)
        if (across > room + 0.01) return null
        var thick = if (last) extent else wanted.coerceIn(across, max(across, room))
        var least = cells.map { it.along(down, thick) ?: return null }
        // Too thin for everything in it to fit side by side: the next thickness at which a tile can take its other shape.
        while (!last && least.sum() > len + 0.01) {
            thick = cells.flatMap { c -> c.shapes.map { if (down) it.first else it.second } }.filter { it > thick + 0.01 && it <= room + 0.01 }.minOrNull() ?: return null
            least = cells.map { it.along(down, thick) ?: return null }
        }
        val lens = share(cells.map { it.v }, least, len) ?: return null
        var off = 0.0
        val boxes = cells.mapIndexed { i, c ->
            (if (down) Box(c, r.x, r.y + off, thick, lens[i]) else Box(c, r.x + off, r.y, lens[i], thick)).also { off += lens[i] } }
        return Strip(boxes, if (down) Rect(r.x + thick, r.y, r.w - thick, r.h) else Rect(r.x, r.y + thick, r.w, r.h - thick))
    }

    /** [len] shared out by value, each part at least its own minimum; null when the minimums don't fit. */
    private fun share(v: List<Double>, least: List<Double>, len: Double): List<Double>? {
        if (least.sum() > len + 0.01) return null
        val held = BooleanArray(v.size)
        while (true) {
            val free = len - v.indices.sumOf { if (held[it]) least[it] else 0.0 }
            val sum = v.indices.sumOf { if (held[it]) 0.0 else v[it] }
            val short = v.indices.filter { !held[it] && free * v[it] / sum < least[it] }
            if (short.isEmpty()) return v.indices.map { if (held[it]) least[it] else free * v[it] / sum }
            short.forEach { held[it] = true }
            if (held.all { it }) { val s = least.sum(); return least.map { it * len / s } }
        }
    }
}
