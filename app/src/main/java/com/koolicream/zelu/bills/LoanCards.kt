package com.koolicream.zelu

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Every loan Zelu found, each as an account card like Home's bank cards: who lent it, its EMI, and when the next one goes.
// LoanCards knows nothing of Bills, so it can stand on another page too.

internal class LoansFace(val loans: List<FoundLoan>) {
    fun find(key: String): FoundLoan? = loans.firstOrNull { it.key == key }
    fun ofBill(id: String): FoundLoan? = loans.firstOrNull { it.line?.bill?.id == id }
    companion object {
        /** Kept while Zelu is open, so Bills opens with its loans in place. */ var last by mutableStateOf<LoansFace?>(null)
        /** Goes up when you say that a loan is paid off or is none. */ var version by mutableIntStateOf(0)
    }
}

/** The page of a loan without a bill opens under this id and the loan's key. */
internal const val LOAN_PAGE = "loan:"

/** The loans, read off the main thread; null only until they are known for the first time. */
@Composable internal fun rememberLoans(s: AppState, book: BillBook?): LoansFace? {
    val ctx = LocalContext.current; val rule = MonthCycle.rule
    val face by produceState(LoansFace.last, book, s.rows, s.reminders, s.excludeEmi, LoansFace.version, rule) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.IO) { try {
            val left = Storage.closedLoans(ctx).keys + LoanExtras.notLoans(ctx)
            LoansFace(foundLoans(b.data, b.now, b.face(ctx, 1, s.excludeEmi).sums, s.rows, s.reminders + b.data.bills, left, { LoanBook.get(ctx, it)?.lender }, { LoanBook.get(ctx, it)?.type })).also { LoansFace.last = it }
        } catch (e: Exception) { CrashLog.warn("LoanCards", e); value ?: LoansFace(emptyList()) } }
    }
    return face
}

/**
 * The loans side by side under the cards, as on the approved page (4): those to pay first. Under them how many there are and what they
 * take in a month together. [leftOut]: EMIs are left out of your budget. Nothing is drawn without a loan.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun LoanCards(loans0: List<FoundLoan>, leftOut: Boolean, today: String, modifier: Modifier = Modifier, onOpen: (FoundLoan, Rect?) -> Unit) {
    if (loans0.isEmpty()) return
    val c = Look.colors; val loans = remember(loans0) { loansInOrder(loans0) }
    val list = rememberLazyListState(); val screen = LocalConfiguration.current.screenWidthDp.dp
    Column(modifier.fillMaxWidth().padding(top = 28.dp).testTag("loans")) {
        // The cards run to the edges of the screen, past the page's own sides.
        LazyRow(state = list, flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.layout { m, k -> val out = minOf(screen.roundToPx(), k.maxWidth + 32.dp.roundToPx()); val p = m.measure(k.copy(minWidth = out, maxWidth = out)); layout(k.maxWidth, p.height) { p.place((k.maxWidth - out) / 2, 0) } }.testTag("loan-row")) {
            itemsIndexed(loans, key = { _, l -> l.key }) { _, l -> LoanCard(l, leftOut, today, Modifier.width(288.dp)) { onOpen(l, it) } }
        }
        val at by remember(loans.size) { derivedStateOf { val info = list.layoutInfo
            if (!list.canScrollForward && list.canScrollBackward) loans.lastIndex else info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.index ?: 0 } }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(plural(loans.size, "loan", "loans"), color = c.ink, style = Look.text(17f, FontWeight.SemiBold, line = 1.25.em))
                Text(evenAmounts(loansTogether(loans) { billAmount(it) }), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
            }
            if (loans.size > 1) { Spacer(Modifier.width(12.dp)); Dots(loans.size, at) }
        }
    }
}

/** One loan: the credit card's layout, on paper. A passbook's perforated edge and faint rings, and no chip, since it is an account. */
@Composable private fun LoanCard(l: FoundLoan, leftOut: Boolean, today: String, modifier: Modifier, onOpen: (Rect?) -> Unit) {
    val c = Look.colors; val trace = c.ink.copy(alpha = if (ZTheme.dark) 0.14f else 0.12f); val ring = c.ink.copy(alpha = 0.3f)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }; val due = loanDue(l, today); val seen = loanSeen(l)
    val sum = l.emi?.let(::billAmount); val foot = loanFoot(l, leftOut)
    Box(modifier.height(152.dp).onPlaced { place[0] = it }.pressable(0.985f, label = "Open loan") { onOpen(place[0]?.takeIf { it.isAttached }?.boundsInRoot()) }.testTag("loan-card")
        .semantics(mergeDescendants = true) { contentDescription = listOf(l.name, seen, if (l.emi == null) "" else (if (Privacy.hideBalance) "EMI hidden" else "EMI $sum a month"), due.words, foot).filter { it.isNotEmpty() }.joinToString(", ") }
        .raised(RoundedCornerShape(20.dp), c.mid, c.card).drawBehind {
            val px = 1.dp.toPx()
            drawLine(trace, Offset(15 * px, 16 * px), Offset(15 * px, size.height - 16 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
            val centre = Offset(size.width - 60 * px, 60 * px)
            for (k in 0..11) { val r = 7.5f + 8 * k; val fade = (1f - (r - 42.4f) / 56.6f).coerceIn(0f, 1f); if (fade > 0f) drawCircle(ring, r * px, centre, 0.4f * fade, Stroke(px)) }
        }.padding(start = 32.dp, top = 18.dp, end = 20.dp, bottom = 18.dp)) {
        Column(Modifier.clearAndSetSemantics { }) {
            Text(l.name, color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title, line = 1.25.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(seen, color = c.ink2, style = Look.text(13f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        Column(Modifier.align(Alignment.BottomStart).clearAndSetSemantics { }) {
            if (due.words.isNotEmpty()) {
                if (due.open) Box(Modifier.height(24.dp).background(if (due.late) c.warn.copy(alpha = 0.16f) else c.chip, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    Text(due.words, color = if (due.late) c.warn else c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
                } else Text(due.words, color = c.ink2, style = Look.text(14f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.height(24.dp).wrapContentHeight())
            }
            Row(Modifier.padding(top = 6.dp)) {
                FitText(sum ?: "₹ —", if (sum == null) c.ink3 else c.ink, 28.sp, Modifier.weight(1f, fill = false).alignByBaseline(), style = Look.text(28f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.02f).em), minScale = 0.5f)
                if (sum != null) Text("a month", color = c.ink2, style = Look.text(13f), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp).alignByBaseline())
            }
        }
    }
}

// ---- after a rate change ----

/** Each loan whose newest EMI took a new amount asks once whether that is its EMI now; the answer sets every EMI sum. */
@Composable internal fun EmiAsks(s: AppState, loans: List<FoundLoan>, today: String) {
    var answered by remember { mutableIntStateOf(0) }
    val asks = remember(loans, answered, today) { loans.mapNotNull { l -> emiChange(l.rows, today)?.let { l to it } } }
    asks.forEach { (l, ch) -> EmiAsk(l, ch) { yes -> s.answerEmi(ch, yes); answered++ } }
}

@Composable private fun EmiAsk(l: FoundLoan, ch: EmiChange, onAnswer: (Boolean) -> Unit) {
    val c = Look.colors; val name = if (l.sub == "EMI") l.name else l.name + " " + l.sub.replaceFirstChar { it.lowercase() }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(20.dp).testTag("emi-ask")) {
        Text(evenAmounts("Is " + billAmount(ch.now) + " the new EMI?"), color = c.ink, style = Look.text(17f, FontWeight.SemiBold, Look.fonts.title, line = 1.25.em), modifier = Modifier.semantics { heading() })
        Text(evenAmounts(name + " took " + billAmount(ch.now) + " on " + dayMonth(ch.on) + ", not " + billAmount(ch.was) + "."), color = c.ink2, style = Look.text(14f, line = 1.4.em), modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
            SmallButton("Yes, new EMI", Fill.INK, Modifier.testTag("emi-yes")) { onAnswer(true) }
            SmallButton("No", Fill.TINT, Modifier.testTag("emi-no")) { onAnswer(false) }
        }
    }
}

/** Yes: this loan's EMI is the new amount from now on. No: it was something else, and the EMI stays. Undo takes either back. */
internal fun AppState.answerEmi(ch: EmiChange, yes: Boolean) {
    fun set(v: Boolean?) { LoanExtras.setNewEmi(context, ch.key, v); LoansFace.version++; scope.launch { rereadBills() } }
    set(yes); BillsUi.say(if (yes) "EMI is now " + billAmount(ch.now) else "EMI stays " + billAmount(ch.was)) { set(null) }
}

// ---- your word on a loan ----

/** It leaves the page and brings no more bills. */
internal fun AppState.closeLoan(l: FoundLoan) { val names = loanNames(l)
    fun set(on: Boolean) { scope.launch { withContext(Dispatchers.IO) { names.forEach { Storage.setLoanClosed(context, it, on) } }; LoansFace.version++; rereadBills() } }
    BillsUi.open = null; set(true); BillsUi.say(l.name + " loan closed") { set(false) }
}

internal fun AppState.notALoan(l: FoundLoan) { val names = loanNames(l)
    fun set(on: Boolean) { scope.launch { withContext(Dispatchers.IO) { names.forEach { LoanExtras.setNotLoan(context, it, on) } }; LoansFace.version++; rereadBills() } }
    BillsUi.open = null; set(true); BillsUi.say("Not a loan now") { set(false) }
}
private fun loanNames(l: FoundLoan) = setOf(l.key, l.payee)
