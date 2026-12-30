package com.koolicream.zelu

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.style.TextAlign

/**
 * One line of text that never breaks and never loses characters: when it doesn't fit its width it is drawn a little
 * smaller, down to [minScale] of [fontSize]. For amounts, where a cut "₹1,23,45,6" reads as a smaller number than it is.
 */
@Composable internal fun FitText(
    text: String, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier, fontWeight: FontWeight? = null,
    style: TextStyle = TextStyle.Default, textAlign: TextAlign? = null, minScale: Float = 0.55f,
) {
    var scale by remember(text, fontSize) { mutableStateOf(1f) }
    var ready by remember(text, fontSize) { mutableStateOf(false) }
    Text(text, color = color, fontSize = fontSize * scale, fontWeight = fontWeight, style = style, textAlign = textAlign, maxLines = 1, softWrap = false,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r -> if (r.didOverflowWidth && scale > minScale) scale = (scale * 0.9f).coerceAtLeast(minScale) else ready = true })
}
