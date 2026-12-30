package com.koolicream.zelu

import androidx.compose.foundation.selection.toggleable

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Shared pieces for the sheets that rise from the bottom (split, contacts, add a payment), so they all look and move alike.

/** A sheet from the bottom: a handle, rounded top, the card colour. Drag down, tap outside or Back closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ZSheet(onDismiss: () -> Unit, state: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                color: Color = ZColor.Card, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = color, tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), contentWindowInsets = { WindowInsets(0) }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding(), content = content)
    }
}

/** The one main action of a sheet or page: full width, accent, 52dp. Faded and inert until [enabled]. */
@Composable internal fun PrimaryButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // The one main button everywhere: black (the design's ink, never the theme accent), 52 tall, 16 corners. Its words shrink
    // to fit at large text rather than end in "…".
    Box(modifier.fillMaxWidth().heightIn(min = 52.dp).zPress().graphicsLayer { alpha = if (enabled) 1f else 0.4f }
        .clip(RoundedCornerShape(16.dp)).background(RvPrimary).clickable(enabled = enabled) { onClick() }, contentAlignment = Alignment.Center) {
        FitText(text, RvOnPrimary, 16.sp, fontWeight = FontWeight.SemiBold, minScale = 0.6f, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** A quiet text action (Cancel, Clear, Save and add another): no fill, no border, 48dp tall. */
@Composable internal fun QuietButton(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = ZColor.Muted,
                                     enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).clickable(enabled = enabled) { onClick() }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) color else ZColor.Muted.copy(alpha = 0.5f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** An action that deletes or replaces something: red text in a red outline, 48dp tall. Ask before it acts. */
@Composable internal fun DangerButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn.copy(alpha = if (enabled) 1f else 0.4f), zRound(24.dp))
        .clickable(enabled = enabled) { onClick() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = ZColor.Warn.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The one chip: a small pill inside a 48dp tap area. Picked = the theme colour; otherwise the page colour with a thin line. */
@Composable internal fun ZChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(zRound(20.dp)).toggleable(value = on, role = androidx.compose.ui.semantics.Role.Checkbox) { onClick() }, contentAlignment = Alignment.Center) {
        Text(text, color = if (on) ZColor.AccentInk else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.clip(zRound(20.dp)).background(if (on) ZColor.Accent else ZColor.Paper)
                .border(1.dp, if (on) ZColor.Accent else ZColor.Line, zRound(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

/** The one switch: full size, theme colours. */
@Composable internal fun ZSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange, modifier = modifier,
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = ZColor.AccentInk, checkedTrackColor = ZColor.Accent, checkedBorderColor = ZColor.Accent,
            uncheckedThumbColor = ZColor.Muted, uncheckedTrackColor = ZColor.Paper, uncheckedBorderColor = ZColor.Line))
}

/** The one question dialog: title, a line, then a quiet button and the main (or delete) button. */
@Composable internal fun ZDialog(title: String, text: String?, confirm: String, onConfirm: () -> Unit, dismiss: String?, onDismiss: () -> Unit,
                                 danger: Boolean = false, onOutside: (() -> Unit)? = null, body: (@Composable () -> Unit)? = null) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onOutside ?: onDismiss) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
            Text(title, color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (text != null) { Spacer(Modifier.height(6.dp)); Text(text, color = ZColor.Muted, fontSize = 14.sp, lineHeight = 20.sp) }
            body?.let { Spacer(Modifier.height(12.dp)); it() }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (dismiss != null) { QuietButton(dismiss) { onDismiss() }; Spacer(Modifier.width(8.dp)) }
                if (danger) DangerButton(confirm) { onConfirm() }
                else Box(Modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Accent).clickable { onConfirm() }.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center) { Text(confirm, color = ZColor.AccentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }
}

/** "Shital Purushottam" → "SP"; one word → its first letter. */
internal fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

/** A round initials avatar; picked, it turns accent and a green tick pops in at its corner. */
@Composable internal fun PersonAvatar(label: String, on: Boolean, size: Dp = 48.dp, strong: Boolean = false) {
    val tick by animateFloatAsState(if (on) 1f else 0f, tween(if (noMotion()) 0 else 200, easing = ZEaseOut), label = "tick")
    Box(Modifier.size(size)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(if (on || strong) RvPrimary else ZColor.Tile), contentAlignment = Alignment.Center) {
            Text(label, color = if (on || strong) RvOnPrimary else ZColor.Ink, fontSize = (size.value * 0.31f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        if (tick > 0f) Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(20.dp).scale(tick).clip(CircleShape).background(ZColor.Card).padding(2.dp)
            .clip(CircleShape).background(ZColor.Income), contentAlignment = Alignment.Center) {
            ZGlyph("✓", color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
        }
    }
}

/** One person in a sideways row: avatar over their first name. */
@Composable internal fun PersonPick(name: String, on: Boolean, avatar: String = initials(name), onClick: () -> Unit) {
    Column(Modifier.width(68.dp).clip(zRound(12.dp)).zPress().clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        PersonAvatar(avatar, on)
        Spacer(Modifier.height(8.dp))
        Text(name.trim().substringBefore(' '), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** "+ Contacts" at the start of a people row: a dashed ring with a plus. */
@Composable internal fun ContactsPick(label: String, onClick: () -> Unit) {
    Column(Modifier.width(68.dp).clip(zRound(12.dp)).zPress().clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(CircleShape).border(1.5.dp, ZColor.Line, CircleShape), contentAlignment = Alignment.Center) {
            DuoIcon(DIc.Plus, 20.dp, ZColor.Ink)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** − n + with round buttons; the number in tabular figures. */
@Composable internal fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.clip(zRound(24.dp)).background(ZColor.Tile).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun b(t: String, ok: Boolean, go: () -> Unit) = Box(Modifier.size(40.dp).zPress().graphicsLayer { alpha = if (ok) 1f else 0.35f }
            .clip(CircleShape).background(ZColor.Card).clickable(enabled = ok) { go() }, contentAlignment = Alignment.Center) {
            Text(t, color = ZColor.Ink, fontSize = 20.sp)
        }
        b("−", value > min) { onChange(value - 1) }
        Text("$value", color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.widthIn(min = 32.dp))
        b("+", value < max) { onChange(value + 1) }
    }
}

/** A section label above a group: 13sp, muted. */
@Composable internal fun SheetLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp))
}

/** A bordered group of rows, 16dp corners. */
@Composable internal fun SheetGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(zRound(16.dp)).border(1.dp, ZColor.Line, zRound(16.dp)), content = content)
}

@Composable internal fun SheetDivider(start: Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(if (ZStyle.apple) 0.5.dp else 1.dp).background(ZColor.Line))
}
