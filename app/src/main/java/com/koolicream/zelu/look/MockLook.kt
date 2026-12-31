package com.koolicream.zelu

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Only on this picture branch: the changes suggested on "Zelu, all screens", never part of the app until the user agrees.
internal object MockLook { @Volatile var five = false }

/** The yellow for words: warm on dark, a darker amber where the card is white (5.6 to 1). */
@Composable internal fun askInk(): Color = if (ZTheme.dark) Look.colors.accent else Color(0xFF8A5D00)
