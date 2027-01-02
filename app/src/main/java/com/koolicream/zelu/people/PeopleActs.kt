package com.koolicream.zelu

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The People pages: where they are, and every change made on them. Each change says what it did in the message bar, with Undo.

internal sealed class PeopleRoute {
    object Home : PeopleRoute()
    class Person(val key: String) : PeopleRoute()
    class Group(val name: String) : PeopleRoute()
}

/** One page on the stack; [slide] is 0 off to the right, 1 in place. */
internal class PeopleEntry(val route: PeopleRoute, still: Boolean) { val slide = Animatable(if (still) 1f else 0f) }

internal object PeopleUi {
    /** The pages open, the People page first. Empty: closed. */
    val stack = mutableStateListOf<PeopleEntry>()
    var message by mutableStateOf<LookMessage?>(null)
    /** The Settled fold on the People page. */
    var fold by mutableStateOf(false)
    /** While a page slides, a second tap waits. */
    var busy = false
    /** The New split sheet: pick a payment to split with people. */
    var picking by mutableStateOf(false)
    val open get() = stack.isNotEmpty()
    fun close() { stack.clear(); message = null; fold = false; busy = false; picking = false }
}

/** Opens the People page over the tab (Payments' filter, the line on Bills). */
internal fun AppState.openPeople(still: Boolean = false) { PeopleUi.close(); PeopleUi.stack += PeopleEntry(PeopleRoute.Home, still) }

/** Saves one change, then reads everything again; the message bar says [words] and Undo puts it all back. */
private fun AppState.peopleChange(words: String?, change: (Context) -> Unit) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.peopleSnapshot(context) }
        withContext(Dispatchers.IO) { change(context) }
        peopleReload()
        if (words != null) PeopleUi.message = LookMessage(words) { scope.launch { withContext(Dispatchers.IO) { Storage.restoreSnapshot(context, snap) }; peopleReload() } }
    }
}

private suspend fun AppState.peopleReload() {
    repaid = withContext(Dispatchers.IO) { Storage.loadRepaid(context) }
    repayLog = withContext(Dispatchers.IO) { Storage.loadRepayLog(context) }
    groups = withContext(Dispatchers.IO) { Storage.loadGroups(context) }
    groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
    refreshRows()
}

/** The amount in the message bar, hidden while the eye is shut. */
private fun said(v: Double) = if (Privacy.hideBalance) HOME_MASK else money(v)

/** [amount] came back: from them to you when [toYou], else from you to them. [group]: settled on that group's page. */
internal fun AppState.settlePerson(p: PersonBook, amount: Double, toYou: Boolean, note: String, group: String? = null, split: String? = null) {
    val key = if (toYou) p.key else "b:" + p.key
    peopleChange(said(amount) + (if (toYou) " from " else " to ") + niceName(p.name) + " saved") { c ->
        Storage.setRepaid(c, key, (Storage.loadRepaid(c)[key] ?: 0.0) + amount, note.ifBlank { null }, group, split)
    }
}

/** Everything open between you counts as paid: they move to Settled. */
internal fun AppState.markFullyPaid(p: PersonBook) {
    val toYou = p.net > 0; val key = if (toYou) p.key else "b:" + p.key; val rest = kotlin.math.abs(p.net)
    peopleChange(niceName(p.name) + " is settled") { c -> Storage.setRepaid(c, key, (Storage.loadRepaid(c)[key] ?: 0.0) + rest, FULLY_PAID) }
}
internal const val FULLY_PAID = "Marked fully paid"

/** [p] is called [to] from now on; with [to] someone already here, the two become one. */
internal fun AppState.renamePerson(p: PersonBook, to: String, merge: Boolean) {
    val ids = rows.filter { (it.kind == Kind.LENT || it.kind == Kind.BORROWED) && !it.id.contains('#') && personKey(it.counterparty) == p.key }.map { it.id }
    peopleChange(if (merge) niceName(p.name) + " is now part of " + niceName(to) else "Renamed to " + to.trim()) { c -> Storage.renamePerson(c, p.name, to, ids) }
}

internal fun AppState.renameGroup(from: String, to: String) = peopleChange("Renamed to " + to.trim()) { c -> Storage.renameGroup(c, from, to) }
internal fun AppState.groupPeople(name: String, members: List<String>) = peopleChange("People in $name saved") { c -> Storage.saveGroup(c, name, members) }

/** A short message the owner sends themselves, from the chat app they pick. Zelu sends nothing. */
internal fun remindText(p: PersonBook): String = "Hi " + niceName(p.name) + ", a reminder that " + money(kotlin.math.abs(p.net)) + " from our splits is still open. Thanks!"
internal fun Context.remind(p: PersonBook) {
    try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, remindText(p)), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: Exception) { CrashLog.warn("People.remind", e) }
}
