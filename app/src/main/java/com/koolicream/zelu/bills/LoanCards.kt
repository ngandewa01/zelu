package com.koolicream.zelu

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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

/** [leftOut]: EMIs are left out of your budget. Nothing is drawn without a loan. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun LoanCards(loans: List<FoundLoan>, leftOut: Boolean, today: String, modifier: Modifier = Modifier, onOpen: (FoundLoan, Rect?) -> Unit) {
    if (loans.isEmpty()) return
    val c = Look.colors
    Column(modifier.fillMaxWidth().padding(bottom = 32.dp).testTag("loans")) {
        Text(if (loans.size == 1) "Loan" else "Loans", color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        if (loans.size == 1) { LoanCard(loans[0], leftOut, today, 1, Modifier.fillMaxWidth()) { onOpen(loans[0], it) }; return@Column }
        val list = rememberLazyListState(); val screen = LocalConfiguration.current.screenWidthDp.dp
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = (maxWidth * 0.86f).coerceAtMost(330.dp)
            // Every card is as high as the one whose last line needs two lines, so what is under them stays put while swiping.
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val small = Look.text(13f)
            val lines = remember(loans, leftOut, wide, small, density) {
                val room = Constraints(maxWidth = with(density) { (wide - 48.dp).roundToPx() }.coerceAtLeast(1)); loans.maxOf { measurer.measure(loanFoot(it, leftOut), small, constraints = room).lineCount }.coerceIn(1, 2) }
            // The cards run to the edges of the screen, past the page's own sides.
            LazyRow(state = list, flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.layout { m, k -> val out = minOf(screen.roundToPx(), k.maxWidth + 32.dp.roundToPx()); val p = m.measure(k.copy(minWidth = out, maxWidth = out)); layout(k.maxWidth, p.height) { p.place((k.maxWidth - out) / 2, 0) } }.testTag("loan-row")) {
                itemsIndexed(loans, key = { _, l -> l.key }) { _, l -> LoanCard(l, leftOut, today, lines, Modifier.width(wide)) { onOpen(l, it) } }
            }
        }
        val at by remember(loans.size) { derivedStateOf { val info = list.layoutInfo
            if (!list.canScrollForward && list.canScrollBackward) loans.lastIndex else info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.index ?: 0 } }
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) { Dots(loans.size, at) }
    }
}

/** One loan: a passbook's perforated edge and print, as on Home's bank cards, and no chip, since it is an account and no card. */
@Composable private fun LoanCard(l: FoundLoan, leftOut: Boolean, today: String, footLines: Int, modifier: Modifier, onOpen: (Rect?) -> Unit) {
    val c = Look.colors; val trace = c.ink.copy(alpha = 0.10f); val word = loanWord(l, today); val foot = loanFoot(l, leftOut)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val sum = l.emi?.let(::billAmount); val strong = l.now == LoanNow.SOON || l.now == LoanNow.LATE; val large = LocalDensity.current.fontScale > 1.2f || LocalConfiguration.current.screenWidthDp < 350
    val when_: @Composable (Modifier) -> Unit = { m -> if (word.isNotEmpty()) Text(word, color = if (l.now == LoanNow.LATE) c.warn else if (strong) c.ink else c.ink2, style = Look.text(14f, if (strong) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, softWrap = false, modifier = m) }
    Box(modifier.onPlaced { place[0] = it }.pressable(0.985f, label = "Open loan") { onOpen(place[0]?.takeIf { it.isAttached }?.boundsInRoot()) }.testTag("loan-card")
        .semantics(mergeDescendants = true) { contentDescription = listOf(l.name, l.sub, if (l.emi == null) "" else (if (Privacy.hideBalance) "EMI hidden" else "EMI $sum a month"), word, foot).filter { it.isNotEmpty() }.joinToString(", ") }
        .raised(RoundedCornerShape(24.dp), c.mid, c.card).drawBehind {
            val px = 1.dp.toPx()
            drawLine(trace, Offset(15 * px, 16 * px), Offset(15 * px, size.height - 16 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
            val centre = Offset(size.width - 60 * px, 60 * px)
            for (k in 0..11) { val r = 7.5f + 8 * k; val fade = (1f - (r - 42.4f) / 56.6f).coerceIn(0f, 1f); if (fade > 0f && centre.y + r * px < size.height) drawCircle(trace, r * px, centre, 0.4f * fade, Stroke(px)) }
        }.padding(start = 32.dp, top = 14.dp, end = 16.dp, bottom = 14.dp)) {
        Column(Modifier.clearAndSetSemantics { }) {
            Row(Modifier.fillMaxWidth()) {
                if (bankLogoRes(l.payee) != null) { BankTile(l.payee, l.letters, 28.dp, trace, c.ink); Spacer(Modifier.width(10.dp)) }
                Text(l.name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
                if (!large) { Spacer(Modifier.width(12.dp)); when_(Modifier.alignByBaseline()) }
            }
            Text(l.sub, color = c.ink2, style = Look.text(13f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            if (large) when_(Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 10.dp)) {
                FitText(sum ?: "₹ —", if (sum == null) c.ink3 else c.ink, 26.sp, Modifier.weight(1f, fill = false).alignByBaseline(), style = Look.text(26f, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em), minScale = 0.5f)
                if (sum != null) Text("a month", color = c.ink2, style = Look.text(13f), maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp).alignByBaseline())
            }
            Text(foot, color = c.ink2, style = Look.text(13f), minLines = footLines, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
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
