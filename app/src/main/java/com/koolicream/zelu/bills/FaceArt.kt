package com.koolicream.zelu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The picture behind the words of a credit card: the face's colours and its pattern, all from plain shapes (rules/CardFaces.kt says which).
// Each is drawn once, off the main thread, into a picture of the card's size and kept, so a card that moves costs no more than a plain one.

internal object FaceArt {
    /** [dark] is only set where it changes the picture: a pale face is a little dimmer at night. */
    data class Key(val id: String, val dark: Boolean, val wide: Int, val high: Int)
    private val kept = object : LruCache<Key, Bitmap>(24 * 1024) { override fun sizeOf(k: Key, b: Bitmap) = b.byteCount / 1024 }

    fun key(f: CardFace, dark: Boolean, size: IntSize) = Key(f.id, dark && f.pale, size.width, size.height)
    fun ready(k: Key): Bitmap? = kept.get(k)
    fun make(f: CardFace, k: Key): Bitmap = kept.get(k) ?: draw(f, k.dark, k.wide, k.high).also { it.prepareToDraw(); kept.put(k, it) }

    fun draw(f: CardFace, dark: Boolean, wide: Int, high: Int): Bitmap = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.scale(wide / W, high / H); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); fun all() = c.drawRect(0f, 0f, W, H, p)
        p.shader = LinearGradient(20f, 0f, 308f, 190f, IntArray(f.ground.size) { f.ground[it].toInt() }, null, Shader.TileMode.CLAMP); all()
        f.marks.forEach { Pen(c, it.color.toInt(), it.strength).draw(it.pattern) }
        // A little light from above and shade below, as on a real card.
        val top = if (f.pale) WHITE else BLACK
        p.shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(seen(top, if (f.pale) .35f else .14f), seen(top, 0f), seen(BLACK, 0f), seen(BLACK, if (f.pale) .03f else .16f)), floatArrayOf(0f, .3f, .55f, 1f), Shader.TileMode.CLAMP); all()
        p.shader = null
        if (f.calm > 0f) { p.color = seen(if (f.pale) WHITE else BLACK, f.calm); all() }
        if (dark && f.pale) { p.color = seen(BLACK, .1f); all() }
    }
}

/** The picture of a face at [size]; null for the moment it takes to draw it the first time. */
@Composable internal fun rememberFaceArt(face: CardFace, dark: Boolean, size: IntSize): ImageBitmap? {
    val key = FaceArt.key(face, dark, size); var art by remember(key) { mutableStateOf(FaceArt.ready(key)?.asImageBitmap()) }
    LaunchedEffect(key) { if (art == null && size.width > 0 && size.height > 0) art = withContext(Dispatchers.Default) { try { FaceArt.make(face, key).asImageBitmap() } catch (e: Throwable) { CrashLog.warn("FaceArt", e); null } } }
    return art
}

private const val W = 328f
private const val H = 190f
private const val WHITE = 0xFFFFFF
private const val BLACK = 0x000000
private fun seen(rgb: Int, part: Float) = (rgb and 0xFFFFFF) or ((part * 255).toInt().coerceIn(0, 255) shl 24)

/** Draws one pattern in one colour, on a card of 328 by 190. */
private class Pen(private val c: Canvas, private val color: Int, private val o: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private fun rad(deg: Float) = (deg * PI / 180).toFloat()
    private fun rnd(seed: Long): () -> Float { var s = seed; return { s = s * 16807 % 2147483647; s / 2147483647f } }

    /** Nothing at [x1], full strength at [x2]. */
    private fun fade(x1: Float, x2: Float = W, y1: Float = 0f, y2: Float = 0f) { p.shader = LinearGradient(x1, y1, x2, y2, seen(color, 0f), seen(color, o), Shader.TileMode.CLAMP) }
    private fun glow(x: Float, y: Float, r: Float, middle: Float? = null) {
        p.shader = if (middle == null) RadialGradient(x, y, r, seen(color, o), seen(color, 0f), Shader.TileMode.CLAMP)
            else RadialGradient(x, y, r, intArrayOf(seen(color, o), seen(color, middle), seen(color, 0f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
    }
    private fun lines(width: Float, round: Boolean = false, join: Paint.Join = Paint.Join.MITER) { p.style = Paint.Style.STROKE; p.strokeWidth = width; p.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT; p.strokeJoin = join }
    private inline fun path(make: Path.() -> Unit) = c.drawPath(Path().apply(make), p)
    private fun Path.line(x1: Float, y1: Float, x2: Float, y2: Float) { moveTo(x1, y1); lineTo(x2, y2) }

    fun draw(k: FacePattern) { when (k) {
        FacePattern.EDGE -> { p.color = seen(color, 1f); c.drawRect(0f, 0f, W, 5f, p) }
        FacePattern.ARCS -> { fade(120f); for (i in 0..6) { lines(11 - i * 1.2f); c.drawCircle(336f, -14f, 46f + i * 25, p) } }
        FacePattern.PETAL -> { fade(120f); lines(1.6f); val x = 318f; val y = 22f; val l = 190f; val q = .19f
            for (i in 0..8) { val a = rad(i * 20f) - .1f; path { moveTo(x, y)
                quadTo(x - l * .55f * cos(a - q), y + l * .55f * sin(a - q), x - l * cos(a), y + l * sin(a)); quadTo(x - l * .55f * cos(a + q), y + l * .55f * sin(a + q), x, y) } } }
        FacePattern.EMBER -> glow(250f, 0f, 150f)
        FacePattern.RAIN -> { fade(130f, 320f); lines(1.5f, round = true); val r = rnd(7)
            path { repeat(46) { val x = 140 + r() * 200; val y = r() * 150 - 10; val l = 8 + r() * 26; line(x, y, x - l * .55f, y + l) } } }
        FacePattern.AURA -> glow(300f, 30f, 190f, middle = o * .28f)
        FacePattern.LATTICE -> { fade(130f); lines(1f); for (y in 0..8) for (x in 0..10) c.drawCircle(128f + x * 22, 4f + y * 22, 15.5f, p) }
        FacePattern.SATIN -> { fade(120f, W, H, 0f)
            path { moveTo(96f, 190f); cubicTo(150f, 120f, 210f, 170f, 240f, 90f); smooth(240f, 90f, 210f, 170f, 300f, 10f, 328f, -6f); lineTo(328f, 60f); cubicTo(296f, 66f, 292f, 120f, 262f, 150f); smooth(262f, 150f, 292f, 120f, 200f, 178f, 186f, 190f); close() }
            path { moveTo(196f, 190f); cubicTo(236f, 150f, 250f, 168f, 276f, 118f); smooth(276f, 118f, 250f, 168f, 306f, 60f, 328f, 52f); lineTo(328f, 120f); cubicTo(312f, 128f, 306f, 160f, 280f, 190f); close() } }
        FacePattern.MIST -> glow(190f, -20f, 150f)
        FacePattern.DOTS -> { fade(120f); for (y in 0..14) for (x in 0..16) { val t = x / 16f * (1 - y / 22f); if (t > .08f) c.drawCircle(126f + x * 13, 2f + y * 13, .5f + t * 3.4f, p) } }
        FacePattern.BEAM -> { fade(120f, 340f)
            path { moveTo(150f, 190f); lineTo(262f, 0f); lineTo(290f, 0f); lineTo(178f, 190f); close() }
            path { moveTo(206f, 190f); lineTo(318f, 0f); lineTo(328f, 0f); lineTo(328f, 22f); lineTo(230f, 190f); close() }
            path { moveTo(262f, 190f); lineTo(328f, 78f); lineTo(328f, 130f); lineTo(292f, 190f); close() } }
        FacePattern.RELIEF -> { fade(120f); lines(3.2f); c.save(); c.rotate(18f, 285f, 40f)
            for (i in 0..6) { val r = 30f + i * 13; c.drawRoundRect(210f - i * 15, -40f - i * 15, 360f + i * 15, 90f + i * 15, r, r, p) }; c.restore() }
        FacePattern.TIDE -> { fade(90f); lines(2f); path { for (i in 0..14) for (n in 0..23) { val x = 70f + n * 12; val y = 18 + i * 12 + sin(x / 46 + i * .55f) * (4 + i * .7f); if (n == 0) moveTo(x, y) else lineTo(x, y) } } }
        FacePattern.HORIZON -> { fade(130f); path { arcTo(196f, 34f, 320f, 158f, 180f, 180f, true); close() }; lines(2f); path { for (i in 0..7) (100 + i * 4 + i * i * 1.4f).let { line(118f + i * 5, it, 328f, it) } } }
        FacePattern.SCALES -> { fade(120f); lines(1.3f); path { for (y in 0..10) for (x in 0..8) { val a = 130f + x * 26 + (if (y % 2 == 1) 13 else 0); val b = y * 18f - 6; for (r in listOf(13f, 8f)) arcTo(a - r, b - r, a + r, b + r, 180f, -180f, true) } } }
        FacePattern.GUILL -> { fade(140f); lines(.9f); for (i in 0..17) { c.save(); c.rotate(i * 10f, 262f, 70f); c.drawOval(170f, 36f, 354f, 104f, p); c.restore() } }
        FacePattern.BLOCKS -> { fade(140f, 340f); val r = rnd(23)
            for (y in 0..4) for (x in 0..7) if (r() < .62f * (x + 2) / 9) { if (r() < .5f) c.drawRoundRect(140f + x * 24, 6f + y * 26, 158f + x * 24, 24f + y * 26, 4f, 4f, p) else c.drawCircle(149f + x * 24, 15f + y * 26, 9f, p) } }
        FacePattern.RAYS -> { fade(110f); lines(2.4f); path { for (i in 0..15) { val a = rad(90 + i * 5.8f); line(334f, 196f, 334 + 300 * cos(a), 196 - 300 * sin(a)) } } }
        FacePattern.PLAIN -> { fade(150f); path { moveTo(328f, 0f); lineTo(328f, 190f); lineTo(222f, 190f); arcTo(221f, -19.1f, 601f, 360.9f, 174.2f, 69.9f, false); close() } }
        FacePattern.BLOOM -> { p.shader = RadialGradient(276f, 48f, 120f, seen(color, o), seen(color, 0f), Shader.TileMode.CLAMP); c.drawCircle(276f, 48f, 120f, p); p.shader = null; p.color = seen(color, o * .28f); c.drawCircle(276f, 48f, 58f, p) }
        FacePattern.PINS -> { fade(140f); lines(1f); path { for (i in 0..18) line(168f + i * 9, 0f, 168f + i * 9, 190f) } }
        FacePattern.QUILT -> { fade(130f); lines(1.2f); val some = Path()
            path { for (y in 0..6) for (x in 0..7) { val a = 136f + x * 30 + (if (y % 2 == 1) 15 else 0); val b = y * 30f; fun Path.tile() { moveTo(a, b - 14); lineTo(a + 14, b); lineTo(a, b + 14); lineTo(a - 14, b); close() }; tile(); if ((x * 3 + y * 5) % 4 == 0) some.tile() } }
            p.style = Paint.Style.FILL; p.alpha = 153; c.drawPath(some, p) }
        FacePattern.CAPSULE -> { c.save(); c.rotate(32f, 250f, 80f); fade(140f); for (i in 0..7) { val y = -20f + i * 53 % 70; c.drawRoundRect(160f + i * 24, y, 172f + i * 24, y + 60 + i * 37 % 70, 6f, 6f, p) }; c.restore() }
        FacePattern.BRUSH -> { fade(90f); lines(1f); val r = rnd(91); path { for (i in 0..63) line(60 + r() * 170, i * 3f, 328f, i * 3f) } }
        FacePattern.SPARK -> { fade(190f); lines(3.4f); path { for (i in 0..8) line(226f + i * 13, 190f, 328f, 20f + i * 19) } }
        FacePattern.BASKET -> { fade(130f); lines(2f, round = true); path { for (y in 0..7) for (x in 0..7) { val a = 138f + x * 25; val b = 4f + y * 25; for (d in listOf(4f, 10f, 16f)) if ((x + y) % 2 == 1) line(a, b + d, a + 19, b + d) else line(a + d, b, a + d, b + 19) } } }
        FacePattern.WEAVE -> { fade(120f); lines(1f); path { for (i in -8..29) { line(120f + i * 13, 0f, 230f + i * 13, 190f); line(230f + i * 13, 0f, 120f + i * 13, 190f) } } }
        FacePattern.RIDGE -> { fade(120f); lines(1.3f, join = Paint.Join.ROUND); path { for (i in 0..12) { val y = 10f + i * 11; moveTo(120f, y + 30); lineTo(190f, y + 4); lineTo(226f, y + 18); lineTo(276f, y - 18); lineTo(328f, y + 2) } } }
        FacePattern.CONTOUR -> { fade(120f); lines(1.4f); path { for (i in 1..10) { for (n in 0..36) { val t = rad(n * 10f); val q = i * 13 * (1 + .16f * sin(3 * t + i * .25f) + .09f * cos(5 * t - i * .2f)); val x = 268 + q * 1.15f * cos(t); val y = 62 + q * .9f * sin(t); if (n == 0) moveTo(x, y) else lineTo(x, y) }; close() } } }
        FacePattern.HONEY -> { fade(120f); lines(1.2f); path { for (y in 0..8) for (x in 0..8) { val a = 130f + x * 25 + (if (y % 2 == 1) 12.5f else 0f); val b = y * 21.6f; for (n in 0..5) { val t = rad(60f * n + 30); if (n == 0) moveTo(a + 13 * cos(t), b + 13 * sin(t)) else lineTo(a + 13 * cos(t), b + 13 * sin(t)) }; close() } } }
        FacePattern.HILLS -> { fade(160f); for ((y, q) in listOf(40f to 1f, 78f to .8f, 116f to .62f, 154f to .45f)) { p.alpha = (255 * q).toInt(); path { moveTo(150f, y + 44); cubicTo(214f, y + 40, 268f, y - 20, 330f, y - 34); lineTo(330f, y - 8); cubicTo(268f, y + 2, 214f, y + 58, 150f, y + 62); close() } } }
        FacePattern.SLATS -> { fade(150f); val r = rnd(31); for (i in 0..9) { val w = 40 + r() * 120; val y = 8 + i * 13.5f; c.drawRoundRect(334 - w, y, 334f, y + 4, 2f, 2f, p) } }
    } }

    /** An SVG "S": the first handle mirrors the one before it, ([x2],[y2]) seen from where the line stands ([x],[y]). */
    private fun Path.smooth(x: Float, y: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float) = cubicTo(2 * x - x2, 2 * y - y2, x3, y3, x4, y4)
}
