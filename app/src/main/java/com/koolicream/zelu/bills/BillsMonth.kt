package com.koolicream.zelu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.abs

// The parts of Bills' month under way that the approved "Zelu, all screens" page (4) adds: three or more bills in one row that slides
// sideways, the list of every bill to pay, and what is paid in one card that opens in groups.

/** How wide a ticket is in the sideways row, and how far one is from the next. */
private val ROW_TICKET = 300.dp
private val ROW_GAP = 12.dp

/**
 * Three or more bills: one row, most urgent first. The heading and the dots say which part of the month the ticket in front is in.
 * [ticket] draws one ticket, the same one as in the list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun TicketRow(left: List<BillFace>, lit: String?, partOf: (BillFace) -> String, onAll: () -> Unit, ticket: @Composable (BillFace, Modifier) -> Unit) {
    val c = Look.colors; val list = rememberLazyListState(); val screen = LocalConfiguration.current.screenWidthDp.dp; val still = noMotion()
    // A bill asked for (a tap on the bar, a new one, an Undo) comes to the front of the row too, not only into sight on the page.
    LaunchedEffect(lit) { val i = left.indexOfFirst { it.id == lit }; if (i >= 0) { if (still) list.scrollToItem(i) else list.animateScrollToItem(i) } }
    val at by remember(left) { derivedStateOf {
        if (!list.canScrollForward && list.canScrollBackward) left.lastIndex
        else list.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) }?.index ?: 0 } }
    val front = left.getOrNull(at) ?: left.first()
    Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Crossfade(partOf(front), Modifier.weight(1f), animationSpec = tween(if (noMotion()) 0 else 200), label = "part") { t ->
            Text(t, color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title, line = (32f / 18f).em), modifier = Modifier.semantics { heading() })
        }
        Box(Modifier.heightIn(min = 48.dp).pressable(onClick = onAll).padding(start = 20.dp).testTag("bills-see-all"), contentAlignment = Alignment.Center) {
            Text("See all ${left.size}", color = c.ink, style = Look.text(14f, FontWeight.SemiBold))
        }
    }
    // The tickets run to the edges of the screen, past the page's own sides.
    LazyRow(state = list, flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(ROW_GAP),
        modifier = Modifier.layout { m, k -> val out = minOf(screen.roundToPx(), k.maxWidth + 32.dp.roundToPx()); val p = m.measure(k.copy(minWidth = out, maxWidth = out)); layout(k.maxWidth, p.height) { p.place((k.maxWidth - out) / 2, 0) } }
            .semantics { contentDescription = "Bills to pay, swipe sideways"; stateDescription = "${at + 1} of ${left.size}" }.testTag("bill-row")) {
        // Moved by the row itself: a ticket that leaves lets the others slide up (animateItem), and nothing else moves them, so they stay
        // under the finger and stop where the snap puts them.
        itemsIndexed(left, key = { _, f -> f.id }) { _, f ->
            ticket(f, Modifier.width(ROW_TICKET).animateItem(fadeInSpec = null, placementSpec = if (still) null else tween(380, easing = Look.easeOut), fadeOutSpec = null)) }
    }
    Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) { Dots(left.size, at, most = ROW_DOTS) }
}

/** Every bill still to pay this month, in the parts of the month, from "See all". */
@Composable internal fun AllBillsSheet(left: List<BillFace>, month: String, today: String, partOf: (BillFace) -> String, onOpen: (BillFace) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val go = sheetGo(onDismiss)
    LookSheet(plural(left.size, "bill", "bills") + " to pay", billAmount(left.sumOf { it.bill.amount }) + " left in " + Dates.monthLong(month), onDismiss = onDismiss) {
        left.groupBy(partOf).forEach { (part, l) ->
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(part, color = c.ink, style = Look.text(17f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).semantics { heading() })
                Text(evenAmounts(billAmount(l.sumOf { it.bill.amount })), color = c.ink2, style = Look.text(14f, FontWeight.Medium))
            }
            l.forEach { f ->
                val days = Dates.daysBetween(today, f.bill.dueDate)
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).divided().pressable(0.985f) { go { onOpen(f) } }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.title, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(dueWord(f.bill.dueDate, today), color = if (days < 0) c.warn else c.ink2, style = Look.text(13f, if (days < 0) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.padding(top = 1.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(evenAmounts(billAmount(f.bill.amount)), color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
                }
            }
        }
    }
}

/** A thin line over a row, as between the rows of a list. */
@Composable private fun Modifier.divided(): Modifier { val line = Look.colors.line
    return drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) } }

/** The bills paid this month, in one card: tap it for the groups, and a group for its bills. [month]: "2026-12". */
@Composable internal fun PaidBox(paid: List<BillFace>, month: String, lit: String?, onLit: () -> Unit, onOpen: (BillFace, Rect?) -> Unit) {
    val c = Look.colors; val still = noMotion()
    // A bill that the bar or an Undo asks for opens its group, so it can be lit up where it is.
    val wanted = lit?.let { id -> paid.firstOrNull { it.id == id } }
    var open by rememberSaveable { mutableStateOf(false) }; var group by rememberSaveable { mutableStateOf<String?>(null) }
    if (wanted != null) { open = true; group = paidGroup(wanted.bill).name }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (still) 0 else 300, easing = Look.easeOut), label = "paid")
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).testTag("bills-paid")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 92.dp).pressable(0.99f, label = if (open) "Close Paid" else "Open Paid") { open = !open }.padding(start = 20.dp, end = 18.dp)
            .semantics(mergeDescendants = true) { stateDescription = if (open) "Open" else "Closed" }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(end = 18.dp).graphicsLayer { rotationZ = -12f }.border(1.5.dp, c.ink3, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 4.dp).clearAndSetSemantics { }) {
                Text("PAID", color = c.ink3, style = Look.text(13f, FontWeight.SemiBold, Look.fonts.word, spacing = 0.06f.em), maxLines = 1, softWrap = false)
            }
            Column(Modifier.weight(1f)) {
                Text(plural(paid.size, "bill", "bills"), color = c.ink, style = Look.text(19f, FontWeight.SemiBold, Look.fonts.title, line = 1.3.em))
                Text(evenAmounts(billAmount(paid.sumOf { it.bill.amount }) + " in " + Dates.monthLong(month)), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 3.dp))
            }
            LineIcon(LineIcons.DOWN, c.ink2, Modifier.graphicsLayer { rotationZ = turn })
        }
        AnimatedVisibility(open, enter = if (still) fadeIn(tween(0)) else expandVertically(tween(360, easing = Look.easeOut)) + fadeIn(tween(240)), exit = if (still) fadeOut(tween(0)) else shrinkVertically(tween(260, easing = BillsEaseIn)) + fadeOut(tween(200))) {
            Column(Modifier.fillMaxWidth()) {
                paidGroups(paid) { it.bill }.forEach { (g, l) ->
                    val on = group == g.name
                    val spin by animateFloatAsState(if (on) 180f else 0f, tween(if (still) 0 else 260, easing = Look.easeOut), label = "group")
                    Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().divided()) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).pressable(0.99f, label = g.title) { group = if (on) null else g.name }, verticalAlignment = Alignment.CenterVertically) {
                            IconTile(billLine(g.icon))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(g.title, color = c.ink, style = Look.text(15.5f, FontWeight.SemiBold))
                                Text(plural(l.size, "bill", "bills"), color = c.ink2, style = Look.text(13f))
                            }
                            Text(evenAmounts(billAmount(l.sumOf { it.bill.amount })), color = c.ink, style = Look.text(15.5f, FontWeight.SemiBold), modifier = Modifier.padding(horizontal = 12.dp))
                            LineIcon(LineIcons.DOWN, c.ink2, Modifier.graphicsLayer { rotationZ = spin }, size = 16.dp)
                        }
                        AnimatedVisibility(on, enter = if (still) fadeIn(tween(0)) else expandVertically(tween(320, easing = Look.easeOut)) + fadeIn(tween(200)), exit = if (still) fadeOut(tween(0)) else shrinkVertically(tween(220, easing = BillsEaseIn)) + fadeOut(tween(160))) {
                            Column(Modifier.padding(start = 56.dp, bottom = 10.dp)) {
                                l.forEach { f -> var at by remember { mutableStateOf<Rect?>(null) }
                                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).lit(lit == f.id, RoundedCornerShape(12.dp), onLit)
                                        .onBounds { at = it }.pressable(0.985f, label = "Open " + f.title) { onOpen(f, at) }, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(f.title, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(f.line.paidOn?.let { "Paid " + dayMonth(it) } ?: paidLine(f.line, f.outOfBudget), color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 1.dp))
                                        }
                                        Text(evenAmounts(billAmount(f.bill.amount)), color = c.ink2, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.padding(start = 12.dp, end = 28.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Where on the screen it is, for a page that grows out of it. */
internal fun Modifier.onBounds(seen: (Rect) -> Unit): Modifier = onGloballyPositioned { if (it.isAttached) seen(it.boundsInRoot()) }

/** A month with bills, every one of them paid: only the month's name and its arrows stay at the top. */
@Composable internal fun MonthOnly(month: String, canBack: Boolean, canGo: Boolean, onStep: (Int) -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Dates.monthLong(month), color = c.ink, style = Look.text(32f, FontWeight.SemiBold, Look.fonts.title, line = 1.em, spacing = (-0.0125f).em), maxLines = 1, modifier = Modifier.weight(1f).semantics { heading() })
        StepArrows("Previous month", "Next month", canBack, canGo, onStep = onStep)
    }
}

/** Frozen cards leave the stack; this line, only then, says how many and brings them back. */
@Composable internal fun FrozenCards(cards: List<CreditCard>, today: String, since: (CreditCard) -> FrozenAt?, onThaw: (CreditCard) -> Unit) {
    if (cards.isEmpty()) return
    val c = Look.colors; var open by rememberSaveable { mutableStateOf(false) }; val still = noMotion()
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (still) 0 else 200, easing = Look.easeOut), label = "frozen")
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(50.dp).pressable(0.99f, label = if (open) "Hide frozen cards" else "Show frozen cards") { open = !open }.testTag("cards-frozen"),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        LineIcon(LineIcons.SNOW, c.ink, size = 16.dp)
        Text("${cards.size} frozen", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        LineIcon(LineIcons.DOWN, c.ink, Modifier.graphicsLayer { rotationZ = turn }, size = 16.dp)
    }
    AnimatedVisibility(open, enter = if (still) fadeIn(tween(0)) else expandVertically(tween(300, easing = Look.easeOut)) + fadeIn(tween(200)), exit = if (still) fadeOut(tween(0)) else shrinkVertically(tween(220, easing = BillsEaseIn)) + fadeOut(tween(160))) {
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).padding(vertical = 4.dp)) {
            cards.forEach { k ->
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Box(Modifier.alpha(0.55f)) { AcctLogo(k.key) }
                    Column(Modifier.weight(1f)) {
                        Text(k.name, color = c.ink2, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(k.last4?.let { "•• $it" }, since(k)?.let { frozenWords(it, today).replaceFirstChar { ch -> ch.lowercase() } }).joinToString(", "), color = c.ink2, style = Look.text(14f), maxLines = 1)
                    }
                    Box(Modifier.heightIn(min = 40.dp).pressable(0.96f, label = "Unfreeze " + k.name) { onThaw(k) }.background(c.chip, RoundedCornerShape(20.dp)).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                        Text("Unfreeze", color = c.ink, style = Look.text(14f, FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}
