package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What the Bills screen draws, worked out from the one bill list, and what each press does.

/** A bill as the screen shows it: its line on the list with its name, account, reminder and tag. [title]: its name on a ticket. [payTo]: where Pay goes, when that is known. */
internal class BillFace(val line: BillLine, val name: String, val from: String?, val how: String?, val auto: Boolean, val tag: String?, val remind: Boolean, val nudged: Boolean,
                        val title: String = name, val payTo: PayTo? = null) {
    val bill: Reminder get() = line.bill
    val id: String get() = line.bill.id
    val key: String = billKey(line.bill)
    val kind: BillKind = when { line.bill.source == "loan" || isSpottedEmi(line.bill) -> BillKind.LOAN; dueType(line.bill) == DueType.CARD -> BillKind.CARD; else -> BillKind.BILL }
    val outOfBudget: Boolean get() = tag == OUT_OF_BUDGET
}
internal enum class BillKind { BILL, CARD, LOAN }
internal const val OUT_OF_BUDGET = "Out of budget"

/** One month as it is drawn. [off]: 0 is the month under way, -1 the one before, 1 the one to come. [next]: the first bill of the next month. */
internal class BillsFace(val off: Int, val month: String, val sums: BillMonth, val all: List<BillFace>, val head: BillHead, val next: BillLine?) {
    fun of(p: BillPart) = all.filter { it.line.part == p }
    val left get() = all.filter { !it.line.paid }
    val paid get() = all.filter { it.line.paid }
    fun find(keyOrId: String): BillFace? = all.firstOrNull { it.id == keyOrId } ?: all.firstOrNull { it.key == keyOrId }
}

internal fun billAmount(v: Double): String = if (Privacy.hideBalance) HOME_MASK else money(v)

/** Reads every line's account, reminder and tag. Not for the main thread: it looks through all payments. */
internal fun billsFace(d: BillData, off: Int, leaveOutEmis: Boolean, cardSwitch: (String) -> Boolean, now: BillMonth? = null): BillsFace {
    val month = Dates.shiftMonth(Dates.todayMonth(), off)
    fun of(m: String) = MonthCycle.range(m).let { (a, b) -> billsBetween(d, a, b) }
    val m = if (off == 0 && now != null) now else of(month); val titles = ticketNames(m.all.map { it.bill })
    val faces = m.all.map { l ->
        val b = l.bill; val auto = goesByItself(b, d.mandates); val last = lastPaymentOf(b, d); val from = paidFrom(b, d, last)
        val tag = when {
            leaveOutEmis && dueType(b) == DueType.EMI -> OUT_OF_BUDGET
            auto -> if (b.source == "loan" || isSpottedEmi(b)) "Auto-debit" else "Autopay"
            isSubscriptionBill(b) -> "Subscription"
            l.estimate -> "Estimate"
            else -> null
        }
        BillFace(l, billName(b), from, paidHow(b, auto, from, last), auto, tag, remindOn(b, auto, d.extras, b.account.isBlank() || cardSwitch(b.account)), b.id in d.extras.nudged,
            titles[b.id] ?: billName(b), payTo(b, auto, from, last, last?.counterparty?.let { n -> d.paidTo.filterKeys { it.trim().equals(n.trim(), ignoreCase = true) }.values.flatten() }.orEmpty()))
    }
    val head = when { off == 0 -> headOfThisMonth(m, month) { billAmount(it) }; off < 0 -> headOfPastMonth(m, month); else -> headOfNextMonth(m, month) }
    return BillsFace(off, month, m, faces, head, if (off == 0 && m.left.isEmpty()) of(Dates.shiftMonth(month, 1)).left.firstOrNull() else null)
}

/** A bill page that is open, and the part of the screen it grew out of. */
internal class OpenBill(val id: String, val kind: BillKind, val off: Int, val grewFrom: Rect?)

/** What the Bills tab remembers while Zelu is open, shared by the page and what opens over it. */
internal object BillsUi {
    var off by mutableIntStateOf(0)
    var played = false                                      // the parts rise one after another only the first time
    var open by mutableStateOf<OpenBill?>(null)
    var add by mutableStateOf<BillDraft?>(null)
    var pay by mutableStateOf<BillFace?>(null)
    var remove by mutableStateOf<BillFace?>(null)
    /** The bill just marked paid on its card at the top: an Undo then leaves the page where it is. */
    var fromCards: String? = null
    var goBack: String? = null                               // set beside goTo by an Undo of "paid"
    var goTo by mutableStateOf<String?>(null)               // a bill to scroll to and light up, by id or key
    var card by mutableStateOf<String?>(null)               // the credit card in front of the stack
    var message by mutableStateOf<LookMessage?>(null)
    fun say(text: String, undo: (() -> Unit)? = null) { message = LookMessage(text, undo) }
    /** The payments that pay this month's bills, so one of them is never taken for another bill's. */
    var paying: Set<String> = emptySet()
}

/** Reads the bills again after one was added, changed or removed. */
internal suspend fun AppState.rereadBills() { reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } }

/** Bills whose tick was taken back: "not paid" on screen, with nothing stored. */
private val tookBack = HashSet<String>()

/**
 * Ticks a bill, or takes the tick off. The lists change at once; what is stored follows. [paid] null takes your word back
 * altogether, so a payment that comes in later can still tick the bill: it reads as not paid here until everything is read again.
 */
private fun AppState.tick(id: String, paid: Boolean?) {
    if (paid == null) tookBack += id else tookBack -= id
    BillNotes.setMarked(context, id, if (paid == true) Dates.today() else null)
    reminderState = reminderState + (id to (paid == true))
    markReminder(id, paid)
}

/**
 * What "Not paid" stores for a bill: "no" when it would still count as paid without your word (a payment, even one that also
 * fits another bill, your plan, or its age), else nothing at all.
 */
internal fun notPaidMark(l: BillLine, today: String, rows: List<Row>): Boolean? {
    val stillPaid = l.pay != null || (l.bill.done && (!l.ticked || l.bill.source in setOf("plan", "loan", "repeat"))) || Reconcile.paidBy(l.bill, rows) != null
    return if (stillPaid || l.bill.dueDate < Dates.shiftDays(today, -30)) false else null
}

internal fun AppState.payBill(f: BillFace, paid: Boolean, say: Boolean = true) {
    val before = reminderState[f.id].takeUnless { f.id in tookBack }; val onCard = BillsUi.fromCards == f.id; BillsUi.fromCards = null
    tick(f.id, if (paid) true else notPaidMark(f.line, Dates.today(), rows))
    // Not paid after all: what was added to spending for it goes too.
    if (!paid && rows.any { it.id == billSpendId(f.id) }) forget(billSpendId(f.id))
    if (!say) return
    if (paid) BillsUi.message = LookMessage((if (f.kind == BillKind.CARD) "Card bill" else f.name) + " marked paid") { tick(f.id, before); if (!onCard) { BillsUi.goBack = f.id; BillsUi.goTo = f.id } }.also {
        // Cash, or an account Zelu can't read, sends no message: without this the month would look cheaper than it was.
        if (offersBillSpend(f.line, rows, BillsUi.paying, Dates.today(), excludeEmi)) it.offer = ("Add " + (if (Privacy.hideBalance) "it" else moneyExact(f.bill.amount)) + " to spending") to { addBillSpend(f) }
    }
    else BillsUi.say("Marked not paid")
}

/** Counts a ticked bill as money spent today. */
internal fun AppState.addBillSpend(f: BillFace) {
    val cat = billSpendCategory(f.bill, rows) ?: return
    val r = billSpendRow(f.bill, cat, context.getString(R.string.cash_label), context.getString(R.string.added_by_you_note), Dates.today(), System.currentTimeMillis())
    scope.launch {
        // Added before and taken back: the mark that hid it goes.
        withContext(Dispatchers.IO) { Storage.clearOverride(context, r.id); Storage.addManualTxn(context, r, null) }
        refreshRows()
        BillsUi.say((if (Privacy.hideBalance) "Added" else "Added " + moneyExact(f.bill.amount)) + " to spending, " + catName(cat)) { forget(r.id) }
    }
}

internal fun AppState.askBillTomorrow(f: BillFace) = BillNotes.setAsked(context, f.id, Dates.today())
internal fun AppState.sayAskTomorrow(f: BillFace) = BillsUi.say("We’ll ask again tomorrow") { BillNotes.setAsked(context, f.id, null) }

/** "Remind me" on a card's ticket: this bill, the day before. */
internal fun AppState.nudgeBill(f: BillFace) {
    BillNotes.setNudged(context, f.id, true); switchReminder(f, true)
    BillsUi.say("We’ll remind you on " + homeDay(remindDay(f.bill.dueDate, Dates.today())).substringBefore(' '))
    if (notifBlocked) fixNotif()
}

internal fun AppState.switchReminder(f: BillFace, on: Boolean) {
    if (f.kind == BillKind.CARD) WalletPrefs.set(context, f.bill.account, WalletSettings(remind = on))
    BillNotes.setRemind(context, f.key, on)
    if (!on) BillNotes.setNudged(context, f.id, false)
}

internal fun AppState.toggleReminder(f: BillFace) {
    val on = !f.remind; switchReminder(f, on)
    BillsUi.say(if (on) "We’ll remind you the day before" else "Reminder off")
    if (on && notifBlocked) fixNotif()
}

/** Your word on whether a bill is an EMI. Its payments follow, past and new, so spending and bills never disagree. */
internal fun AppState.sayEmi(f: BillFace, yes: Boolean) {
    val name = f.bill.counterparty?.trim() ?: return; val before = BillNotes.load(context).emi[name.lowercase()]
    val mine = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && (it.category == "EMI") != yes && (it.counterparty.equals(name, true) || sameCompany(it.counterparty, name)) && it.amount in f.bill.amount * 0.4..f.bill.amount * 2.5 }
    val was = mine.map { it.id to it.category }; val cat = if (yes) "EMI" else "Bills"
    fun set(word: Boolean?, to: (String) -> String) { BillNotes.setEmi(context, name, word); fileEmi(was.map { (id, old) -> id to to(old) }, name) }
    set(yes) { cat }
    BillsUi.say(if (yes) "Counted as an EMI" else "Not an EMI now") { set(before) { it } }
}

internal fun AppState.removeBill(f: BillFace) {
    fun set(gone: Boolean) { BillNotes.setGone(context, f.key, f.bill.counterparty, gone); scope.launch { rereadBills() } }
    BillsUi.open = null; set(true)
    BillsUi.say(f.name + " removed") { set(false); BillsUi.goTo = f.key }
}
