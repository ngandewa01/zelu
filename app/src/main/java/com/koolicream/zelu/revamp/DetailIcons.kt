package com.koolicream.zelu

// Phosphor duotone icons (phosphoricons.com, MIT licence) for the Payment page, Split and Events, split like Ph.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object DIc {
    val CaretDown by lazy { PhIcon(phVec("DIcCaretDownT", "M208,96l-80,80L48,96Z"), phVec("DIcCaretDownL", "M215.39,92.94A8,8,0,0,0,208,88H48a8,8,0,0,0-5.66,13.66l80,80a8,8,0,0,0,11.32,0l80-80A8,8,0,0,0,215.39,92.94ZM128,164.69,67.31,104H188.69Z")) }
    val CaretUp by lazy { PhIcon(phVec("DIcCaretUpT", "M208,160H48l80-80Z"), phVec("DIcCaretUpL", "M213.66,154.34l-80-80a8,8,0,0,0-11.32,0l-80,80A8,8,0,0,0,48,168H208a8,8,0,0,0,5.66-13.66ZM67.31,152,128,91.31,188.69,152Z")) }
    val PencilSimple by lazy { PhIcon(phVec("PencilSimpleTone", "M221.66,90.34,192,120,136,64l29.66-29.66a8,8,0,0,1,11.31,0L221.66,79A8,8,0,0,1,221.66,90.34Z"), phVec("PencilSimpleLine", "M227.31,73.37,182.63,28.68a16,16,0,0,0-22.63,0L36.69,152A15.86,15.86,0,0,0,32,163.31V208a16,16,0,0,0,16,16H92.69A15.86,15.86,0,0,0,104,219.31L227.31,96a16,16,0,0,0,0-22.63ZM92.69,208H48V163.31l88-88L180.69,120ZM192,108.68,147.31,64l24-24L216,84.68Z")) }
    val ArrowsSplit by lazy { PhIcon(phVec("ArrowsSplitTone", "M192,136v80H64V136l64-64Z"), phVec("ArrowsSplitLine", "M229.66,189.66l-32,32a8,8,0,0,1-11.32,0l-32-32a8,8,0,0,1,11.32-11.32L184,196.69V139.31l-56-56-56,56v57.38l18.34-18.35a8,8,0,0,1,11.32,11.32l-32,32a8,8,0,0,1-11.32,0l-32-32a8,8,0,0,1,11.32-11.32L56,196.69V136a8,8,0,0,1,2.34-5.66L120,68.69V24a8,8,0,0,1,16,0V68.69l61.66,61.65A8,8,0,0,1,200,136v60.69l18.34-18.35a8,8,0,0,1,11.32,11.32Z")) }
    val UsersThree by lazy { PhIcon(phVec("UsersThreeTone", "M168,144a40,40,0,1,1-40-40A40,40,0,0,1,168,144ZM64,56A32,32,0,1,0,96,88,32,32,0,0,0,64,56Zm128,0a32,32,0,1,0,32,32A32,32,0,0,0,192,56Z"), phVec("UsersThreeLine", "M244.8,150.4a8,8,0,0,1-11.2-1.6A51.6,51.6,0,0,0,192,128a8,8,0,0,1,0-16,24,24,0,1,0-23.24-30,8,8,0,1,1-15.5-4A40,40,0,1,1,219,117.51a67.94,67.94,0,0,1,27.43,21.68A8,8,0,0,1,244.8,150.4ZM190.92,212a8,8,0,1,1-13.85,8,57,57,0,0,0-98.15,0,8,8,0,1,1-13.84-8,72.06,72.06,0,0,1,33.74-29.92,48,48,0,1,1,58.36,0A72.06,72.06,0,0,1,190.92,212ZM128,176a32,32,0,1,0-32-32A32,32,0,0,0,128,176ZM72,120a8,8,0,0,0-8-8A24,24,0,1,1,87.24,82a8,8,0,1,0,15.5-4A40,40,0,1,0,37,117.51,67.94,67.94,0,0,0,9.6,139.19a8,8,0,1,0,12.8,9.61A51.6,51.6,0,0,1,64,128,8,8,0,0,0,72,120Z")) }
    val Confetti by lazy { PhIcon(phVec("ConfettiTone", "M58.89,154.89l42.22,42.22-50.63,18.4a7.79,7.79,0,0,1-10-10Zm138.82-4.72L105.83,58.29A7.79,7.79,0,0,0,93,61.14l-14.9,41,75.82,75.82,41-14.9A7.79,7.79,0,0,0,197.71,150.17Z"), phVec("ConfettiLine", "M111.49,52.63a15.8,15.8,0,0,0-26,5.77L33,202.78A15.83,15.83,0,0,0,47.76,224a16,16,0,0,0,5.46-1l144.37-52.5a15.8,15.8,0,0,0,5.78-26Zm-8.33,135.21-35-35,13.16-36.21,58.05,58.05Zm-55,20,14-38.41,24.45,24.45ZM156,168.64,87.36,100l13-35.87,91.43,91.43ZM160,72a37.8,37.8,0,0,1,3.84-15.58C169.14,45.83,179.14,40,192,40c6.7,0,11-2.29,13.65-7.21A22,22,0,0,0,208,23.94,8,8,0,0,1,224,24c0,12.86-8.52,32-32,32-6.7,0-11,2.29-13.65,7.21A22,22,0,0,0,176,72.06,8,8,0,0,1,160,72ZM136,40V16a8,8,0,0,1,16,0V40a8,8,0,0,1-16,0Zm101.66,82.34a8,8,0,1,1-11.32,11.31l-16-16a8,8,0,0,1,11.32-11.32Zm4.87-42.75-24,8a8,8,0,0,1-5.06-15.18l24-8a8,8,0,0,1,5.06,15.18Z")) }
    val NotePencil by lazy { PhIcon(phVec("NotePencilTone", "M200,88l-72,72H96V128l72-72Z"), phVec("NotePencilLine", "M229.66,58.34l-32-32a8,8,0,0,0-11.32,0l-96,96A8,8,0,0,0,88,128v32a8,8,0,0,0,8,8h32a8,8,0,0,0,5.66-2.34l96-96A8,8,0,0,0,229.66,58.34ZM124.69,152H104V131.31l64-64L188.69,88ZM200,76.69,179.31,56,192,43.31,212.69,64ZM224,128v80a16,16,0,0,1-16,16H48a16,16,0,0,1-16-16V48A16,16,0,0,1,48,32h80a8,8,0,0,1,0,16H48V208H208V128a8,8,0,0,1,16,0Z")) }
    val ChatText by lazy { PhIcon(phVec("ChatTextTone", "M224,64V192a8,8,0,0,1-8,8H80L45.15,230.11A8,8,0,0,1,32,224V64a8,8,0,0,1,8-8H216A8,8,0,0,1,224,64Z"), phVec("ChatTextLine", "M216,48H40A16,16,0,0,0,24,64V224a15.85,15.85,0,0,0,9.24,14.5A16.13,16.13,0,0,0,40,240a15.89,15.89,0,0,0,10.25-3.78l.09-.07L83,208H216a16,16,0,0,0,16-16V64A16,16,0,0,0,216,48ZM40,224h0ZM216,192H80a8,8,0,0,0-5.23,1.95L40,224V64H216ZM88,112a8,8,0,0,1,8-8h64a8,8,0,0,1,0,16H96A8,8,0,0,1,88,112Zm0,32a8,8,0,0,1,8-8h64a8,8,0,1,1,0,16H96A8,8,0,0,1,88,144Z")) }
    val Plus by lazy { PhIcon(phVec("PlusTone", "M216,56V200a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V56A16,16,0,0,1,56,40H200A16,16,0,0,1,216,56Z"), phVec("PlusLine", "M224,128a8,8,0,0,1-8,8H136v80a8,8,0,0,1-16,0V136H40a8,8,0,0,1,0-16h80V40a8,8,0,0,1,16,0v80h80A8,8,0,0,1,224,128Z")) }
    val Trash by lazy { PhIcon(phVec("TrashTone", "M200,56V208a8,8,0,0,1-8,8H64a8,8,0,0,1-8-8V56Z"), phVec("TrashLine", "M216,48H176V40a24,24,0,0,0-24-24H104A24,24,0,0,0,80,40v8H40a8,8,0,0,0,0,16h8V208a16,16,0,0,0,16,16H192a16,16,0,0,0,16-16V64h8a8,8,0,0,0,0-16ZM96,40a8,8,0,0,1,8-8h48a8,8,0,0,1,8,8v8H96Zm96,168H64V64H192ZM112,104v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Zm48,0v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Z")) }
    val DotsThreeVertical by lazy { PhIcon(phVec("DotsThreeVerticalTone", "M176,32V224a16,16,0,0,1-16,16H96a16,16,0,0,1-16-16V32A16,16,0,0,1,96,16h64A16,16,0,0,1,176,32Z"), phVec("DotsThreeVerticalLine", "M140,128a12,12,0,1,1-12-12A12,12,0,0,1,140,128ZM128,72a12,12,0,1,0-12-12A12,12,0,0,0,128,72Zm0,112a12,12,0,1,0,12,12A12,12,0,0,0,128,184Z")) }
    val CaretRight by lazy { PhIcon(phVec("CaretRightTone", "M176,128,96,208V48Z"), phVec("CaretRightLine", "M181.66,122.34l-80-80A8,8,0,0,0,88,48V208a8,8,0,0,0,13.66,5.66l80-80A8,8,0,0,0,181.66,122.34ZM104,188.69V67.31L164.69,128Z")) }
    val CaretLeft by lazy { PhIcon(phVec("CaretLeftTone", "M160,48V208L80,128Z"), phVec("CaretLeftLine", "M163.06,40.61a8,8,0,0,0-8.72,1.73l-80,80a8,8,0,0,0,0,11.32l80,80A8,8,0,0,0,168,208V48A8,8,0,0,0,163.06,40.61ZM152,188.69,91.31,128,152,67.31Z")) }
    val Check by lazy { PhIcon(phVec("CheckTone", "M232,56V200a16,16,0,0,1-16,16H40a16,16,0,0,1-16-16V56A16,16,0,0,1,40,40H216A16,16,0,0,1,232,56Z"), phVec("CheckLine", "M205.66,85.66l-96,96a8,8,0,0,1-11.32,0l-40-40a8,8,0,0,1,11.32-11.32L104,164.69l90.34-90.35a8,8,0,0,1,11.32,11.32Z")) }
    val User by lazy { PhIcon(phVec("UserTone", "M192,96a64,64,0,1,1-64-64A64,64,0,0,1,192,96Z"), phVec("UserLine", "M230.92,212c-15.23-26.33-38.7-45.21-66.09-54.16a72,72,0,1,0-73.66,0C63.78,166.78,40.31,185.66,25.08,212a8,8,0,1,0,13.85,8c18.84-32.56,52.14-52,89.07-52s70.23,19.44,89.07,52a8,8,0,1,0,13.85-8ZM72,96a56,56,0,1,1,56,56A56.06,56.06,0,0,1,72,96Z")) }
    val Tag by lazy { PhIcon(phVec("TagTone", "M237.66,153,153,237.66a8,8,0,0,1-11.31,0L42.34,138.34A8,8,0,0,1,40,132.69V40h92.69a8,8,0,0,1,5.65,2.34l99.32,99.32A8,8,0,0,1,237.66,153Z"), phVec("TagLine", "M243.31,136,144,36.69A15.86,15.86,0,0,0,132.69,32H40a8,8,0,0,0-8,8v92.69A15.86,15.86,0,0,0,36.69,144L136,243.31a16,16,0,0,0,22.63,0l84.68-84.68a16,16,0,0,0,0-22.63Zm-96,96L48,132.69V48h84.69L232,147.31ZM96,84A12,12,0,1,1,84,72,12,12,0,0,1,96,84Z")) }
    val X by lazy { PhIcon(phVec("XTone", "M216,56V200a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V56A16,16,0,0,1,56,40H200A16,16,0,0,1,216,56Z"), phVec("XLine", "M205.66,194.34a8,8,0,0,1-11.32,11.32L128,139.31,61.66,205.66a8,8,0,0,1-11.32-11.32L116.69,128,50.34,61.66A8,8,0,0,1,61.66,50.34L128,116.69l66.34-66.35a8,8,0,0,1,11.32,11.32L139.31,128Z")) }
}

/** A duotone icon: the soft fill at 20% of [tone], the outline in [tint]. */
@Composable internal fun DuoIcon(ic: PhIcon, size: Dp, tint: Color, tone: Color = tint) = Box(Modifier.size(size)) {
    Icon(ic.tone, null, Modifier.fillMaxSize(), tint = tone.copy(alpha = 0.2f))
    Icon(ic.line, null, Modifier.fillMaxSize(), tint = tint)
}


/** The list's two-tone style: a black outline over the colour fill. */
@Composable internal fun InkDuo(ic: PhIcon, size: Dp, fill: Color) = Box(Modifier.size(size)) {
    Icon(ic.tone, null, Modifier.fillMaxSize(), tint = fill)
    Icon(ic.line, null, Modifier.fillMaxSize(), tint = ZColor.Ink)
}

// ---------- Revamp pieces for the Payment page, Split and Events: black, gold and greys, never the theme accent ----------

/** The filled black button colour (light grey in dark mode) and the text on it. */
internal val RvPrimary get() = if (ZTheme.dark) Color(0xFFEDEDED) else Color(0xFF141414)
internal val RvOnPrimary get() = if (ZTheme.dark) Color(0xFF141414) else Color.White
/** Gold, for progress and small accents only. */
internal val RvGold get() = if (ZTheme.dark) Color(0xFFD4B06A) else Color(0xFFC8A04E)

/** A white card on the grey page, soft shadow in light mode. */
internal fun Modifier.rvCard(r: Dp = 20.dp): Modifier = this
    .shadow(if (ZTheme.dark) 0.dp else 2.dp, RoundedCornerShape(r), ambientColor = Color(0x14141414), spotColor = Color(0x14141414))
    .clip(RoundedCornerShape(r)).background(ZColor.Card)

/** A round white button with a duotone icon, 40dp drawn in a 48dp tap area. */
@Composable internal fun RvCircle(ic: PhIcon, label: String, onClick: () -> Unit) = RvCircleSized(ic, label, 40.dp, onClick)

@Composable internal fun RvCircleSized(ic: PhIcon, label: String, inner: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(inner).rvCard(inner / 2), contentAlignment = Alignment.Center) { DuoIcon(ic, 18.dp, ZColor.Ink) }
    }
}

/** The page top: back, a title, and optional round actions at the end. */
// big: the design's large page title (24, bold) with a 44 back button, as on All events.
@Composable internal fun RvTopBar(title: String, onBack: () -> Unit, big: Boolean = false, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RvCircleSized(DIc.CaretLeft, androidx.compose.ui.res.stringResource(R.string.back), if (big) 44.dp else 40.dp, onBack)
        Spacer(Modifier.width(8.dp))
        Text(title, color = ZColor.Ink, fontSize = if (big) 24.sp else 20.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        actions()
    }
}

/** The one main action of a screen: black, full width, 52dp. */
@Composable internal fun RvPrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(if (enabled) RvPrimary else ZColor.Tile)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) RvOnPrimary else ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** A second action: grey fill, ink text, optional duotone icon. */
@Composable internal fun RvSecondaryButton(text: String, ic: PhIcon? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Tile).clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (ic != null) { DuoIcon(ic, 18.dp, ZColor.Ink); Spacer(Modifier.width(8.dp)) }
        Text(text, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** One line of a card: a grey label, then its value or control at the end; 56dp, tappable when [onClick] is set. */
@Composable internal fun RvLine(label: String, onClick: (() -> Unit)? = null, end: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ZColor.Muted, fontSize = 15.sp)
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

@Composable internal fun RvDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(ZColor.Line))
}

/** A grey value with a small caret, for a line that opens something. */
@Composable internal fun RvValue(text: String, strong: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = if (strong) ZColor.Ink else ZColor.Muted, fontSize = 15.sp, fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(4.dp))
        DuoIcon(DIc.CaretRight, 12.dp, ZColor.Muted)
    }
}

/** A card that opens a list: title, a grey line under it, and a caret. */
@Composable internal fun RvLinkCard(title: String, sub: String?, ic: PhIcon? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().rvCard().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (ic != null) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) { DuoIcon(ic, 20.dp, ZColor.Ink) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DuoIcon(DIc.CaretRight, 16.dp, ZColor.Ink)
    }
}

/** On/off: black track (light grey in dark mode) when on, grey when off; 48dp tap area. */
@Composable internal fun RvSwitch(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 20.dp else 0.dp, label = "knob")
    Box(Modifier.size(width = 56.dp, height = 48.dp).clickable(role = Role.Switch) { onChange(!on) }
        .semantics { contentDescription = label + if (on) ", on" else ", off" }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 44.dp, height = 24.dp).clip(CircleShape).background(if (on) RvPrimary else ZColor.Line).padding(2.dp)) {
            Box(Modifier.offset(x = x).size(20.dp).clip(CircleShape).background(if (on) RvOnPrimary else Color.White))
        }
    }
}

/** A short grey heading over a card. */
@Composable internal fun RvLabel(text: String) {
    Text(text, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
}

/** A card column with lines inside. */
@Composable internal fun RvCardColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().rvCard().padding(vertical = 4.dp), content = content)
}

/** A category's icon at any size: the drawn two-tone icon where there is one, the icon you picked for a category you made,
 *  or else the category's first letter. Never a question mark for a category that has a name. */
@Composable internal fun CatGlyph(cat: String, size: Dp, tint: Color = catColor(cat), ink: Color = ZColor.Ink) {
    val ph = PhMore.forCategory(cat)
    if (ph != null) { InkDuo(ph, size, tint); return }
    val mat = CatIcons.forCategory(cat)
    if (mat != null) { androidx.compose.material3.Icon(mat, null, tint = ink, modifier = Modifier.size(size)); return }
    if (cat.isBlank() || cat == "Unknown" || cat == "Uncategorised") { InkDuo(PhMore.Question, size, tint); return }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Text(cat.take(1).uppercase(), color = ink, fontSize = (size.value * 0.7f).sp, fontWeight = FontWeight.SemiBold)
    }
}
