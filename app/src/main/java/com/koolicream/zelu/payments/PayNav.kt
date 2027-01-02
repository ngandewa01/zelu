package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

// The ways into Payments and its pages, for every tab: one payment, one shop, the naming sheet, and the list with a
// category or a day picked.

/** A shop by the name its payments carry. [into]: the money that came from it, not what was paid to it. */
internal class ShopRef(val name: String, val into: Boolean = false)

/** What is open or picked on Payments. */
internal object PayNav {
    var pick by mutableStateOf(PayPick())
    var searching by mutableStateOf(false)
    /** The day the list should move to (yyyy-MM-dd); Payments clears it once there. */
    var day by mutableStateOf<String?>(null)
    var shop by mutableStateOf<ShopRef?>(null)
    /** Where the pressed row stood on screen: its page grows out of there. */
    var from: Rect? = null
    /** The payment just deleted from its page: its row slides away. */
    var leaving by mutableStateOf<String?>(null)
    /** The day "Later" was pressed on the naming ticket: it stays away until the next one. */
    var later by mutableStateOf<String?>(null)
    /** A payment opened to be split: "ask" shows "With people / By category" first, "people" goes straight to the split screen. */
    var splitAsk by mutableStateOf<String?>(null)
    fun clear() { pick = PayPick(); searching = false; day = null }
}

/** Opens Payments with nothing else picked: a [category] as the payments carry it, only money in, only the ones to name, or moved to a [day]. */
internal fun AppState.showPayments(category: String? = null, day: String? = null, moneyIn: Boolean = false, toName: Boolean = false) {
    PayNav.clear()
    PayNav.pick = PayPick(chip = if (moneyIn) MONEY_IN else category, unnamedOnly = toName)
    PayNav.day = day
    view = Tab.PAYEES
}

/** Opens a payment's page. [from]: the pressed row's place on screen (LayoutCoordinates.boundsInWindow), if it should grow from there. */
internal fun AppState.openPayment(r: Row, from: Rect? = null) { PayNav.from = from; detailRow = r }

/** Opens a payment's page on its split: [people] goes straight to splitting with people, else "With people / By category" comes first. */
internal fun AppState.openSplit(r: Row, people: Boolean = false) { RowOpen.id = null; PayNav.splitAsk = if (people) "people" else "ask"; openPayment(r) }

/** Opens a shop's page: [name] as in Row.counterparty. */
internal fun AppState.openShop(name: String, into: Boolean = false, from: Rect? = null) { PayNav.from = from; PayNav.shop = ShopRef(name, into) }

private const val LATER = "naming_later"
private fun AppState.payPrefs() = context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE)
internal fun AppState.readLater() { PayNav.later = payPrefs().getString(LATER, null) }
/** Hides the naming ticket until tomorrow. It names nothing, and those payments still count. */
internal fun AppState.nameLater() {
    fun keep(day: String?) { PayNav.later = day; payPrefs().edit().putString(LATER, day).apply() }
    keep(Dates.today()); message = LookMessage("Hidden until tomorrow") { keep(null) }
}

/** Opens the naming sheet for these payments, newest first; without a list, for every payment nothing could sort. */
internal fun AppState.namePayments(list: List<Row>? = null) {
    sortIds = (list ?: rows).filter { isUnnamed(it) }.newestFirst().map { it.id }.takeIf { it.isNotEmpty() }
}
