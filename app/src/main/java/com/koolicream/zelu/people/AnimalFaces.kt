package com.koolicream.zelu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp

// Every person's face: a friendly cartoon animal drawn in Zelu's own warm colours, on a soft round tint. The animal comes from the
// name, so the same person is the same animal every time, on the split screen, the collected view and the People page.

internal enum class Animal { CAT, DOG, BEAR, FOX, PANDA, RABBIT, OWL, ELEPHANT, KOALA, LION, FROG, PENGUIN }

/** The name as a key: small letters, one space between words, so "MEERA  K" and "Meera K" are the same animal. */
internal fun animalKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

/** The person's animal, the same for the same name on every phone and every start. */
internal fun animalOf(name: String): Animal = Animal.entries[Math.floorMod(animalKey(name).hashCode(), Animal.entries.size)]

private object Fur {
    val ink = Color(0xFF1B1C19); val white = Color(0xFFFFFFFF); val cream = Color(0xFFFAF4E6)
    val amber = Color(0xFFFFB01F); val amberDeep = Color(0xFFE08E12); val sand = Color(0xFFEBCB98); val rust = Color(0xFFD0692F)
    val brown = Color(0xFF9C6B45); val brownLight = Color(0xFFCC9D6E); val grey = Color(0xFFA6A89F); val greyLight = Color(0xFFE2E1DA)
    val green = Color(0xFF7DC79A); val greenDeep = Color(0xFF4E9F70); val pink = Color(0xFFF2A99E); val pinkDeep = Color(0xFFE38478)
}

/** The soft round behind each animal: five warm tints, light and dark. */
private val TINT_LIGHT = listOf(Color(0xFFFFEDC2), Color(0xFFDDEBDF), Color(0xFFF8DDCB), Color(0xFFE6E5DD), Color(0xFFFFE1A3))
private val TINT_DARK = listOf(Color(0xFF4A3F22), Color(0xFF2B3D31), Color(0xFF4A3428), Color(0xFF3A3B35), Color(0xFF55431C))

/** A person's face: [name]'s animal at [size], on its tint. TalkBack hears the name from the row beside it, not from the picture. */
@Composable internal fun AnimalFace(name: String, size: Dp, modifier: Modifier = Modifier) {
    val a = remember(name) { animalOf(name) }; val dark = ZTheme.dark
    Canvas(modifier.size(size).clearAndSetSemantics { }) { drawAnimal(a, dark) }
}

/** Draws [a] to fill this round space. Coordinates are parts of the width: 0.5, 0.5 is the middle. */
internal fun DrawScope.drawAnimal(a: Animal, dark: Boolean) {
    val s = size.minDimension
    fun o(x: Float, y: Float) = Offset(x * s, y * s)
    fun dot(c: Color, x: Float, y: Float, r: Float) = drawCircle(c, r * s, o(x, y))
    fun oval(c: Color, l: Float, t: Float, r: Float, b: Float) = drawOval(c, o(l, t), Size((r - l) * s, (b - t) * s))
    fun tri(c: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * s, p[1] * s); lineTo(p[2] * s, p[3] * s); lineTo(p[4] * s, p[5] * s); close() }, c)
    fun line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 0.018f) = drawLine(c, o(x1, y1), o(x2, y2), w * s, StrokeCap.Round)
    fun smile(c: Color, cx: Float, cy: Float, w: Float, d: Float, sw: Float = 0.022f) =
        drawPath(Path().apply { moveTo((cx - w) * s, cy * s); quadraticBezierTo(cx * s, (cy + d) * s, (cx + w) * s, cy * s) }, c, style = Stroke(sw * s, cap = StrokeCap.Round))
    fun eyes(y: Float = 0.52f, gap: Float = 0.10f, r: Float = 0.042f) {
        for (x in listOf(0.5f - gap, 0.5f + gap)) { dot(Fur.ink, x, y, r); dot(Fur.white, x - r * 0.35f, y - r * 0.4f, r * 0.34f) }
    }
    fun cheeks(y: Float = 0.62f, gap: Float = 0.19f) { for (x in listOf(0.5f - gap, 0.5f + gap)) drawCircle(Fur.pink.copy(alpha = 0.55f), 0.045f * s, o(x, y)) }

    val tints = if (dark) TINT_DARK else TINT_LIGHT
    drawCircle(tints[a.ordinal % tints.size], s / 2, o(0.5f, 0.5f))
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, s, s)) }) { scale(1.1f, o(0.5f, 0.56f)) { when (a) {
        Animal.CAT -> {
            tri(Fur.amber, 0.22f, 0.46f, 0.27f, 0.17f, 0.46f, 0.32f); tri(Fur.amber, 0.78f, 0.46f, 0.73f, 0.17f, 0.54f, 0.32f)
            tri(Fur.pink, 0.27f, 0.38f, 0.29f, 0.24f, 0.39f, 0.32f); tri(Fur.pink, 0.73f, 0.38f, 0.71f, 0.24f, 0.61f, 0.32f)
            dot(Fur.amber, 0.5f, 0.56f, 0.29f)
            line(Fur.amberDeep, 0.5f, 0.29f, 0.5f, 0.36f, 0.026f); line(Fur.amberDeep, 0.43f, 0.30f, 0.44f, 0.36f, 0.022f); line(Fur.amberDeep, 0.57f, 0.30f, 0.56f, 0.36f, 0.022f)
            oval(Fur.cream, 0.38f, 0.56f, 0.62f, 0.74f)
            eyes(); cheeks()
            tri(Fur.pinkDeep, 0.46f, 0.585f, 0.54f, 0.585f, 0.5f, 0.635f)
            smile(Fur.ink, 0.5f, 0.655f, 0.045f, 0.03f, 0.016f)
            for (y in listOf(0.61f, 0.66f)) { line(Fur.ink.copy(alpha = 0.55f), 0.34f, y, 0.22f, y - 0.02f, 0.01f); line(Fur.ink.copy(alpha = 0.55f), 0.66f, y, 0.78f, y - 0.02f, 0.01f) }
        }
        Animal.DOG -> {
            dot(Fur.sand, 0.5f, 0.55f, 0.28f)
            rotate(18f, o(0.27f, 0.47f)) { oval(Fur.brown, 0.17f, 0.30f, 0.35f, 0.66f) }
            rotate(-18f, o(0.73f, 0.47f)) { oval(Fur.brown, 0.65f, 0.30f, 0.83f, 0.66f) }
            oval(Fur.brownLight, 0.53f, 0.38f, 0.66f, 0.52f)
            oval(Fur.cream, 0.37f, 0.56f, 0.63f, 0.76f)
            eyes(0.49f); cheeks(0.63f, 0.2f)
            oval(Fur.ink, 0.45f, 0.575f, 0.55f, 0.635f)
            smile(Fur.ink, 0.5f, 0.665f, 0.05f, 0.025f, 0.016f)
            oval(Fur.pinkDeep, 0.475f, 0.675f, 0.525f, 0.735f)
        }
        Animal.BEAR -> {
            dot(Fur.brown, 0.28f, 0.32f, 0.1f); dot(Fur.brown, 0.72f, 0.32f, 0.1f); dot(Fur.brownLight, 0.28f, 0.32f, 0.05f); dot(Fur.brownLight, 0.72f, 0.32f, 0.05f)
            dot(Fur.brown, 0.5f, 0.56f, 0.29f)
            oval(Fur.brownLight, 0.38f, 0.56f, 0.62f, 0.75f)
            eyes(0.5f); cheeks(0.6f, 0.2f)
            oval(Fur.ink, 0.45f, 0.575f, 0.55f, 0.635f)
            smile(Fur.ink, 0.5f, 0.66f, 0.045f, 0.03f, 0.016f)
        }
        Animal.FOX -> {
            tri(Fur.rust, 0.2f, 0.44f, 0.24f, 0.14f, 0.44f, 0.3f); tri(Fur.rust, 0.8f, 0.44f, 0.76f, 0.14f, 0.56f, 0.3f)
            tri(Fur.ink, 0.235f, 0.21f, 0.24f, 0.14f, 0.3f, 0.19f); tri(Fur.ink, 0.765f, 0.21f, 0.76f, 0.14f, 0.7f, 0.19f)
            tri(Fur.cream, 0.27f, 0.38f, 0.28f, 0.23f, 0.38f, 0.31f); tri(Fur.cream, 0.73f, 0.38f, 0.72f, 0.23f, 0.62f, 0.31f)
            dot(Fur.rust, 0.5f, 0.55f, 0.29f)
            drawPath(Path().apply { moveTo(0.22f * s, 0.56f * s); quadraticBezierTo(0.36f * s, 0.52f * s, 0.5f * s, 0.6f * s); quadraticBezierTo(0.64f * s, 0.52f * s, 0.78f * s, 0.56f * s)
                quadraticBezierTo(0.7f * s, 0.84f * s, 0.5f * s, 0.84f * s); quadraticBezierTo(0.3f * s, 0.84f * s, 0.22f * s, 0.56f * s); close() }, Fur.cream)
            eyes(0.5f)
            oval(Fur.ink, 0.46f, 0.62f, 0.54f, 0.67f)
            smile(Fur.ink, 0.5f, 0.69f, 0.04f, 0.025f, 0.016f)
        }
        Animal.PANDA -> {
            dot(Fur.ink, 0.28f, 0.32f, 0.1f); dot(Fur.ink, 0.72f, 0.32f, 0.1f)
            dot(Fur.white, 0.5f, 0.56f, 0.29f)
            rotate(-20f, o(0.39f, 0.52f)) { oval(Fur.ink, 0.32f, 0.46f, 0.46f, 0.58f) }
            rotate(20f, o(0.61f, 0.52f)) { oval(Fur.ink, 0.54f, 0.46f, 0.68f, 0.58f) }
            for (x in listOf(0.4f, 0.6f)) { dot(Fur.white, x, 0.515f, 0.03f); dot(Fur.ink, x, 0.52f, 0.016f) }
            cheeks(0.64f, 0.2f)
            oval(Fur.ink, 0.46f, 0.6f, 0.54f, 0.65f)
            smile(Fur.ink, 0.5f, 0.675f, 0.045f, 0.03f, 0.016f)
        }
        Animal.RABBIT -> {
            oval(Fur.greyLight, 0.33f, 0.06f, 0.46f, 0.42f); oval(Fur.greyLight, 0.54f, 0.06f, 0.67f, 0.42f)
            oval(Fur.pink, 0.365f, 0.12f, 0.425f, 0.37f); oval(Fur.pink, 0.575f, 0.12f, 0.635f, 0.37f)
            dot(Fur.greyLight, 0.5f, 0.58f, 0.27f)
            oval(Fur.white, 0.39f, 0.59f, 0.61f, 0.75f)
            eyes(0.53f, 0.1f); cheeks(0.64f, 0.18f)
            oval(Fur.pinkDeep, 0.47f, 0.6f, 0.53f, 0.645f)
            line(Fur.ink, 0.5f, 0.645f, 0.5f, 0.68f, 0.014f); smile(Fur.ink, 0.5f, 0.675f, 0.035f, 0.02f, 0.014f)
        }
        Animal.OWL -> {
            tri(Fur.brown, 0.26f, 0.4f, 0.27f, 0.2f, 0.4f, 0.32f); tri(Fur.brown, 0.74f, 0.4f, 0.73f, 0.2f, 0.6f, 0.32f)
            dot(Fur.brownLight, 0.5f, 0.56f, 0.3f)
            oval(Fur.cream, 0.36f, 0.62f, 0.64f, 0.86f)
            for (x in listOf(0.39f, 0.61f)) { dot(Fur.white, x, 0.5f, 0.11f); dot(Fur.ink, x, 0.5f, 0.055f); dot(Fur.white, x - 0.02f, 0.48f, 0.018f) }
            tri(Fur.amber, 0.46f, 0.58f, 0.54f, 0.58f, 0.5f, 0.66f)
            for ((x, y) in listOf(0.44f to 0.72f, 0.56f to 0.72f, 0.5f to 0.78f)) smile(Fur.brownLight, x, y, 0.025f, 0.02f, 0.012f)
        }
        Animal.ELEPHANT -> {
            dot(Fur.grey, 0.24f, 0.52f, 0.17f); dot(Fur.grey, 0.76f, 0.52f, 0.17f); dot(Fur.pink, 0.25f, 0.53f, 0.1f); dot(Fur.pink, 0.75f, 0.53f, 0.1f)
            dot(Fur.grey, 0.5f, 0.52f, 0.25f)
            drawPath(Path().apply { moveTo(0.5f * s, 0.58f * s); cubicTo(0.5f * s, 0.7f * s, 0.47f * s, 0.78f * s, 0.56f * s, 0.84f * s) }, Fur.grey, style = Stroke(0.1f * s, cap = StrokeCap.Round))
            line(Fur.ink.copy(alpha = 0.18f), 0.47f, 0.68f, 0.53f, 0.68f, 0.012f); line(Fur.ink.copy(alpha = 0.18f), 0.47f, 0.74f, 0.53f, 0.745f, 0.012f)
            eyes(0.48f, 0.1f, 0.038f); cheeks(0.6f, 0.17f)
        }
        Animal.KOALA -> {
            dot(Fur.grey, 0.24f, 0.38f, 0.14f); dot(Fur.grey, 0.76f, 0.38f, 0.14f); dot(Fur.greyLight, 0.24f, 0.39f, 0.08f); dot(Fur.greyLight, 0.76f, 0.39f, 0.08f)
            dot(Fur.grey, 0.5f, 0.57f, 0.27f)
            eyes(0.52f, 0.12f, 0.038f); cheeks(0.66f, 0.18f)
            oval(Fur.ink, 0.44f, 0.53f, 0.56f, 0.69f)
            dot(Fur.white.copy(alpha = 0.5f), 0.475f, 0.57f, 0.015f)
            smile(Fur.ink, 0.5f, 0.73f, 0.035f, 0.02f, 0.014f)
        }
        Animal.LION -> {
            for (k in 0 until 12) { val t = Math.toRadians(k * 30.0); dot(Fur.amberDeep, 0.5f + 0.27f * kotlin.math.cos(t).toFloat(), 0.55f + 0.27f * kotlin.math.sin(t).toFloat(), 0.11f) }
            dot(Fur.amberDeep, 0.5f, 0.55f, 0.3f)
            dot(Fur.sand, 0.33f, 0.36f, 0.06f); dot(Fur.sand, 0.67f, 0.36f, 0.06f)
            dot(Fur.sand, 0.5f, 0.56f, 0.22f)
            oval(Fur.cream, 0.4f, 0.58f, 0.6f, 0.72f)
            eyes(0.51f, 0.085f, 0.036f)
            tri(Fur.brown, 0.46f, 0.585f, 0.54f, 0.585f, 0.5f, 0.63f)
            smile(Fur.ink, 0.5f, 0.65f, 0.04f, 0.025f, 0.015f)
        }
        Animal.FROG -> {
            dot(Fur.green, 0.35f, 0.36f, 0.12f); dot(Fur.green, 0.65f, 0.36f, 0.12f)
            oval(Fur.green, 0.18f, 0.38f, 0.82f, 0.82f)
            for (x in listOf(0.35f, 0.65f)) { dot(Fur.white, x, 0.36f, 0.08f); dot(Fur.ink, x, 0.37f, 0.042f); dot(Fur.white, x - 0.014f, 0.355f, 0.013f) }
            oval(Fur.greenDeep.copy(alpha = 0.35f), 0.28f, 0.6f, 0.72f, 0.8f)
            smile(Fur.greenDeep, 0.5f, 0.62f, 0.17f, 0.09f, 0.026f)
            cheeks(0.6f, 0.23f)
            dot(Fur.greenDeep, 0.46f, 0.52f, 0.012f); dot(Fur.greenDeep, 0.54f, 0.52f, 0.012f)
        }
        Animal.PENGUIN -> {
            dot(Fur.ink, 0.5f, 0.55f, 0.31f)
            dot(Fur.white, 0.42f, 0.58f, 0.16f); dot(Fur.white, 0.58f, 0.58f, 0.16f); oval(Fur.white, 0.32f, 0.6f, 0.68f, 0.82f)
            for (x in listOf(0.42f, 0.58f)) { dot(Fur.ink, x, 0.54f, 0.036f); dot(Fur.white, x - 0.012f, 0.527f, 0.012f) }
            cheeks(0.63f, 0.17f)
            tri(Fur.amber, 0.45f, 0.6f, 0.55f, 0.6f, 0.5f, 0.67f)
        }
    } }
    }
}
