package com.koolicream.zelu

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// The icon and colour a category of your own can take. The colours are the look's own (ink, grey, amber, green, rust), each kept
// as its light value with the dark theme's pair beside it, so a category looks right in both; the icons are old Zelu's picker.
internal object CatHues {
    /** Light value, dark value, name. */
    val all: List<Triple<Long, Long, String>> = listOf(
        Triple(0xFF1B1C19, 0xFFE9E9E1, "Ink"), Triple(0xFFB9BAB2, 0xFF55574F, "Grey"), Triple(0xFFFFB01F, 0xFFF2B544, "Amber"),
        Triple(0xFF1E7A46, 0xFF6CC795, "Green"), Triple(0xFFA8400D, 0xFFEE9A6C, "Rust"),
    )
    /** The colour kept for a category, as drawn in this theme. A colour from before (old Zelu's) is drawn as it was. */
    fun shown(kept: Long, dark: Boolean): Color { val p = all.firstOrNull { it.first == kept || it.second == kept } ?: return Color(kept); return Color(if (dark) p.second else p.first) }
    /** Ink or paper over a tile of [fill], whichever reads. */
    fun over(fill: Color): Color = if (fill.luminance() > 0.42f) Color(0xFF1B1C19) else Color(0xFFF3F3EC)
    /** A new category's colour before one is picked. */
    fun first(name: String): Long = all[Math.floorMod(name.trim().lowercase().hashCode(), all.size)].first

    /** The icons shown first, the everyday ones; the rest of old Zelu's picker opens under them. */
    val firstIcons = listOf("restaurant", "grocery", "bag", "coffee", "fuel", "car", "bus", "flight", "home", "bolt", "phone", "wifi",
        "movie", "fitness", "school", "child", "pets", "medicine", "gift", "clothes", "party", "cut", "tools", "star")
    /** Old Zelu's other icons, less the two that draw the same as one already shown (cart as grocery, taxi as car). */
    val moreIcons: List<String> get() = OldIcons.byKey.keys.filter { it !in firstIcons && it !in lookAlikes }
    private val lookAlikes = setOf("cart", "taxi")
    /** What LineIcon draws for a picker key. */
    fun icon(key: String): String = LineIcons.OLD + "i:" + key
}
