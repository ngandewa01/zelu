package com.koolicream.zelu

// Old Zelu's marks in the new look: a shop's or a bank's own mark on a small white square, as the Jan 1 page draws a bank's
// mark on an account card. A shop with no mark keeps its letters on the quiet square.

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp

/** The page's hairline round a white mark, so it keeps its edge on a white card. */
private val MarkEdge = Color(0x141B1C19)

/** A logo on a white square with rounded corners; the logo fills two thirds of it. */
@Composable internal fun LogoTile(res: Int, size: Dp, corner: Dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(Color.White).border(androidx.compose.ui.unit.Dp.Hairline, MarkEdge, RoundedCornerShape(corner))
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Image(painterResource(res), null, Modifier.size(size * 0.66f)) }

/** A shop: its mark from old Zelu where there is one, else its letters. [letters] is the size of the letters, in sp. */
@Composable internal fun ShopMark(name: String, size: Dp, corner: Dp, letters: Float, modifier: Modifier = Modifier) {
    val logo = remember(name) { payLogoFor(name) }
    if (logo != null) { LogoTile(logo, size, corner, modifier); return }
    val c = Look.colors
    Box(modifier.size(size).background(c.chip, RoundedCornerShape(corner)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Text(tileLetters(name), color = c.ink, style = Look.text(letters, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false)
    }
}

/** A bank's mark from old Zelu, small, in front of an account's name; nothing where Zelu has no mark for it. */
@Composable internal fun BankDot(account: String, size: Dp, modifier: Modifier = Modifier) {
    val logo = remember(account) { bankLogoRes(account) } ?: return
    LogoTile(logo, size, size * 0.3f, modifier)
}
