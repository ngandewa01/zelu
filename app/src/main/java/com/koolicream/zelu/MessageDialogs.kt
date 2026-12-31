@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Payments
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Dialogs about reading messages: unrecognised senders, reading everything again, the data check, missed messages
// and adding one by hand.

@Composable
internal fun SendersDialog(s: AppState) {
    with(s) {
        if (sendersOpen) Dialog(onDismissRequest = { sendersOpen = false }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp).heightIn(max = 620.dp)) {
                Text(stringResource(R.string.unrecognised_senders), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.senders_that_look_like_payments), 12)
                Spacer(Modifier.height(10.dp))
                val sl = senderList
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    when {
                        sl == null -> MutedText(stringResource(R.string.looking_through_your_messages), 13)
                        sl.isEmpty() -> MutedText(stringResource(R.string.none_every_payment_sender_is), 13)
                        else -> sl.forEach { u ->
                            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(zRound(12.dp)).background(ZColor.Paper).padding(12.dp)) {
                                Text(u.address, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                MutedText(plural(u.count, "message", "messages") + " that look like payments", 11)
                                Spacer(Modifier.height(4.dp))
                                u.samples.forEach { s2 -> Text(s2, color = ZColor.InkSoft, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis); Spacer(Modifier.height(3.dp)) }
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    listOf("bank" to "Bank", "wallet" to "Wallet", "other" to "Other").forEach { (ty, lab) ->
                                        Text(lab, color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { Storage.trustSender(context, u.address, ty) }
                                                senderList = senderList?.filter { it.address != u.address }
                                                rescan(notify = true)
                                            }
                                        })
                                    }
                                    Text(stringResource(R.string.ignore), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                        scope.launch(Dispatchers.IO) { Storage.markSmsHandled(context, "sender|" + u.address.uppercase()) }
                                        senderList = senderList?.filter { it.address != u.address }
                                    })
                                    // Opens an email draft with only the sender id, so the bank can be added for everyone. The user sends it.
                                    Text(stringResource(R.string.tell_zelu), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                                        val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                                            .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(context)))
                                            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Zelu: please add this bank")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, "Sender id: " + u.address + "\nBank name: (please type it here)\n\nNo message text is included.")
                                        try { context.startScreen(android.content.Intent.createChooser(mail, "Tell Zelu")) }
                                        catch (_: Exception) { Toast.makeText(context, context.getString(R.string.no_email_app_found_on), Toast.LENGTH_LONG).show() }
                                    })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.align(Alignment.End).zFill(zRound(24.dp), ZColor.Accent)
                    .clickable { sendersOpen = false }.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.close), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun ReadAgainDialog(s: AppState) {
    with(s) {
        if (fullConfirm) Dialog(onDismissRequest = { fullConfirm = false }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
                Text(stringResource(R.string.read_everything_again), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                MutedText(stringResource(R.string.reads_every_message_again_your), 13)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(24.dp)).clickable { fullConfirm = false }.padding(horizontal = 16.dp, vertical = 14.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable { fullConfirm = false; rescan(full = true, notify = true) }
                        .padding(horizontal = 22.dp, vertical = 14.dp)) { Text(stringResource(R.string.read_again), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
internal fun DataCheckDialog(s: AppState) {
    with(s) {
        if (checkOpen) Dialog(onDismissRequest = { checkOpen = false }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp).heightIn(max = 620.dp)) {
                Text(stringResource(R.string.data_check), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.parser_version_transactions_stored, Storage.PARSER_VERSION, rows.size), 12)
                Spacer(Modifier.height(10.dp))
                val c = check
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (c == null) MutedText(stringResource(R.string.checking_your_bank_alerts), 13) else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Fact(stringResource(R.string.bank_sms), c.bankSms.toString()); Fact(stringResource(R.string.payments), c.txns.toString()); Fact(stringResource(R.string.balances), c.balanceAlerts.toString())
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Fact(stringResource(R.string.reminders), c.reminders.toString())
                            Fact(stringResource(R.string.missed), c.unread.toString(), if (c.unread > 0) ZColor.Warn else ZColor.Income)
                            Fact(stringResource(R.string.hidden_accts), Storage.hiddenAccounts(context).size.toString())
                        }
                        Spacer(Modifier.height(14.dp))
                        Eyebrow(stringResource(R.string.do_balances_add_up))
                        Spacer(Modifier.height(6.dp))
                        if (c.gaps.isEmpty()) MutedText(stringResource(R.string.yes_every_account_s_balances), 13)
                        else {
                            MutedText(stringResource(R.string.a_jump_means_a_message), 12)
                            Spacer(Modifier.height(6.dp))
                            c.gaps.forEach { (a, n) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(a, color = ZColor.Ink, fontSize = 14.sp)
                                    Text(if (n == 1) "1 gap" else "$n gaps", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val last = Backup.lastAuto(context)
                        MutedText(if (last > 0) "Last weekly backup: " + java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US).format(java.util.Date(last))
                        else "No weekly backup saved yet.", 12)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.align(Alignment.End).zFill(zRound(24.dp), ZColor.Accent)
                    .clickable { checkOpen = false }.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.close), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun MissedDialog(s: AppState) {
    with(s) {
        if (unreadOpen) Dialog(onDismissRequest = { unreadOpen = false }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)
                .heightIn(max = 620.dp)) {
                Text(stringResource(R.string.missed_messages), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.money_messages_zelu_couldn_t), 12)
                Spacer(Modifier.height(10.dp))
                val list = unreadList
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    when {
                        list == null -> MutedText(stringResource(R.string.looking_through_your_messages), 13)
                        list.isEmpty() -> MutedText(stringResource(R.string.nothing_missed_every_money_message), 13)
                        else -> list.forEach { m ->
                            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(zRound(12.dp))
                                .background(ZColor.Paper).padding(12.dp)) {
                                MutedText(m.address + " · " + prettyDate(Dates.fmtMs(m.date)), 11)
                                Spacer(Modifier.height(4.dp))
                                Text(m.body, color = ZColor.Ink, fontSize = 12.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(stringResource(R.string.add_as_payment), color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { addFor = m })
                                    Text(stringResource(R.string.not_a_payment), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            scope.launch(Dispatchers.IO) { Storage.markSmsHandled(context, Ingest.smsKey(m)) }
                                            unreadList = unreadList?.filter { it !== m }
                                            noteMissed(unreadList?.size ?: 0)
                                        })
                                    Text(stringResource(R.string.share), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                                .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, m.body)
                                            try { context.startScreen(android.content.Intent.createChooser(send, "Share message")) } catch (e: Exception) { CrashLog.warn("MessageDialogs.MissedDialog", e) }
                                        })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.align(Alignment.End).zFill(zRound(24.dp), ZColor.Accent)
                    .clickable { unreadOpen = false }.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.close), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun AddPaymentDialog(s: AppState) {
    with(s) {
        // Pickers open a window on the screen, so they take the screen's context, not the AppState's.
        val screen = androidx.compose.ui.platform.LocalContext.current
        addFor?.let { sms ->
            val credit = Regex("""(?i)\b(credited|received|deposited|refund(ed)?)\b""").containsMatchIn(sms.body)
            var amtText by remember(sms) { mutableStateOf(Parser.firstAmount(sms.body)?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
            var isIn by remember(sms) { mutableStateOf(credit) }
            val sugg = remember(sms) { Parser.suggestTitles(sms.body, null) }
            var payee by remember(sms) { mutableStateOf(sugg.firstOrNull() ?: "") }
            var day by remember(sms) { mutableStateOf(Dates.fmtMs(sms.date)) }
            var learnIt by remember(sms) { mutableStateOf(true) }
            Dialog(onDismissRequest = { addFor = null }) {
                Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)
                    .heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.add_as_payment), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    MutedText(sms.body.take(160) + if (sms.body.length > 160) "…" else "", 11)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KindTab("spending", stringResource(R.string.spent_3), !isIn) { isIn = false }
                        KindTab("income", stringResource(R.string.received), isIn) { isIn = true }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = amtText, onValueChange = { v -> amtText = moneyInput(v) }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = payee, onValueChange = { payee = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.paid_to_from)) }, modifier = Modifier.fillMaxWidth())
                    if (sugg.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        ChipScroll { sugg.take(6).forEach { sName -> Chip(sName, payee == sName) { payee = sName } } }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.clip(zRound(20.dp)).border(1.dp, ZColor.Line, zRound(20.dp))
                        .clickable { pickDate(screen, day) { day = it } }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        // A calendar and a ▾, so it reads as something to tap to change the date.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.CalendarMonth, null, tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(prettyDate(day), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.ArrowDropDown, null, tint = ZColor.Muted, modifier = Modifier.padding(start = 2.dp).size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).checkRow(learnIt) { learnIt = !learnIt }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(zRound(6.dp)).background(if (learnIt) ZColor.Accent else ZColor.Paper)
                            .border(1.dp, if (learnIt) ZColor.Accent else ZColor.Line, zRound(6.dp)), contentAlignment = Alignment.Center) {
                            if (learnIt) ZGlyph("✓", color = ZColor.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.do_the_same_for_similar), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.zelu_learns_this_message_s), color = ZColor.Muted, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(24.dp)).clickable { addFor = null }.padding(horizontal = 16.dp, vertical = 14.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable {
                            val amount = amtText.toDoubleOrNull() ?: 0.0
                            if (amount > 0) {
                                val dir = if (isIn) Dir.CREDIT else Dir.DEBIT
                                val name = payee.trim().ifBlank { null }
                                val acct = Parser.accountFor(sms.body, sms.address, dir)
                                val id = "man-" + Ingest.smsKey(sms).hashCode().toUInt().toString(16)
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val own = Storage.splitList(Storage.loadSettings(context).ownAccounts)
                                        val c = Classifier.classify(Txn(id, day, paiseOf(amount), dir, name, null, sms.body, sms.address, acct), own)
                                        Storage.addManualTxn(context, Row(id, day, paiseOf(amount), dir, name, null, sms.body, sms.address, acct, c.kind, c.category, sms.date), Ingest.smsKey(sms))
                                        if (learnIt) Taught.learn(context, sms.body, sms.address, name, dir)
                                    }
                                    addFor = null
                                    if (learnIt) rescan()
                                    val l = withContext(Dispatchers.IO) { Ingest.unreadable(context) }
                                    unreadList = l; noteMissed(l.size)
                                    reload()
                                    Toast.makeText(context, context.getString(R.string.added_to_your_payments), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }.padding(horizontal = 22.dp, vertical = 14.dp)) { Text(stringResource(R.string.add), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

// A payment with no message behind it: cash, or anything Zelu never saw. It is kept like a payment added from a missed message.
@Composable
internal fun AddTransactionDialog(s: AppState) {
    with(s) {
        if (!addFull) return
        val screen = androidx.compose.ui.platform.LocalContext.current
        val cash = stringResource(R.string.cash_label)
        // What was typed on the Add sheet comes along.
        val draft = remember { addDraft.also { addDraft = null } }
        var isIn by remember { mutableStateOf(draft?.isIn == true) }
        var amtText by remember { mutableStateOf(draft?.amount ?: "") }
        var payee by remember { mutableStateOf("") }
        var day by remember { mutableStateOf(Dates.today()) }
        var account by remember { mutableStateOf(draft?.account ?: cash) }
        var category by remember { mutableStateOf(draft?.category) }
        var note by remember { mutableStateOf(draft?.note ?: "") }
        var pickAccount by remember { mutableStateOf(false) }
        var catOpen by remember { mutableStateOf(false) }
        var newCat by remember { mutableStateOf(false) }
        // Paid by someone else: a friend paid, and part (or all) of it was yours. No money left your bank.
        var byOther by remember { mutableStateOf(false) }
        var friend by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(false) }   // chosen from chips or contacts: shown as a card
        var shareMode by remember { mutableStateOf("equal") }   // "all", "equal" or "amount"
        var splitCount by remember { mutableStateOf(2) }
        var shareText by remember { mutableStateOf("") }
        var showContacts by remember { mutableStateOf(false) }
        val contactsAsk = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) showContacts = true }
        val scope = rememberCoroutineScope()
        // Every account and card Zelu knows (from payments and balances), as on the Accounts screen; cash first.
        val accountNames = remember(rows, balances) {
            listOf(cash) + (rows.map { it.account } + balances.keys).filter { it.isNotBlank() && it != cash }.distinct().sorted()
        }

        // Your part of what the friend paid.
        fun myShare(total: Double): Double = when (shareMode) {
            "all" -> total
            "amount" -> (shareText.toDoubleOrNull() ?: 0.0).coerceAtMost(total)
            else -> Math.round(total / splitCount.coerceAtLeast(1) * 100) / 100.0
        }

        fun save(another: Boolean) {
            val amount = amtText.toDoubleOrNull() ?: 0.0
            if (amount <= 0) return
            if (!isIn && byOther) {
                val who = friend.trim()
                val share = myShare(amount)
                if (who.isEmpty() || share <= 0) return
                val id = "cash-" + java.util.UUID.randomUUID().toString().take(12)
                val cal = Dates.parse(day).apply {
                    val now = java.util.GregorianCalendar(Dates.IST)
                    set(java.util.Calendar.HOUR_OF_DAY, now.get(java.util.Calendar.HOUR_OF_DAY))
                    set(java.util.Calendar.MINUTE, now.get(java.util.Calendar.MINUTE))
                }
                val ms = cal.timeInMillis
                val name = payee.trim().ifBlank { null }
                val text = context.getString(R.string.paid_by_note, who) + (note.trim().takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val own = Storage.splitList(Storage.loadSettings(context).ownAccounts)
                        val guess = Classifier.classify(Txn(id, day, paiseOf(share), Dir.DEBIT, name, null, text, "manual", cash, ms), own)
                        val cat = category ?: guess.category
                        // Two rows that cancel out: your share as spending, and the same amount as money you owe the friend.
                        // The second is marked "-owe" and kept off the Recent strip.
                        Storage.addManualTxn(context, Row(id, day, paiseOf(share), Dir.DEBIT, name, null, text, "manual", cash,
                            if (cat == "Investment") Kind.INVEST else Kind.EXPENSE, cat, ms), null)
                        Storage.addManualTxn(context, Row("$id-owe", day, paiseOf(share), Dir.CREDIT, who, null, text, "manual", cash,
                            Kind.BORROWED, "Borrowed", ms), null)
                    }
                    reload()
                    Toast.makeText(context, context.getString(R.string.you_owe_saved, who, money(share)), Toast.LENGTH_SHORT).show()
                    if (another) { amtText = ""; payee = ""; note = ""; category = null; shareText = ""; friend = ""; picked = false } else addFull = false
                }
                return
            }
            val dir = if (isIn) Dir.CREDIT else Dir.DEBIT
            val name = payee.trim().ifBlank { note.trim() }.ifBlank { null }   // named by its note, as on the Add sheet
            val id = "cash-" + java.util.UUID.randomUUID().toString().take(12)
            // The chosen day at the time of day it is now, so the row sorts and shows a time like any other.
            val cal = Dates.parse(day).apply {
                val now = java.util.GregorianCalendar(Dates.IST)
                set(java.util.Calendar.HOUR_OF_DAY, now.get(java.util.Calendar.HOUR_OF_DAY))
                set(java.util.Calendar.MINUTE, now.get(java.util.Calendar.MINUTE))
            }
            val ms = cal.timeInMillis
            val acct = if (account == cash) cash else account
            val text = note.trim().ifBlank { context.getString(R.string.added_by_you_note) }
            scope.launch {
                withContext(Dispatchers.IO) {
                    val own = Storage.splitList(Storage.loadSettings(context).ownAccounts)
                    val guess = Classifier.classify(Txn(id, day, paiseOf(amount), dir, name, null, text, "manual", acct, ms), own)
                    val kind = when {
                        isIn -> Kind.INCOME
                        category == "Investment" -> Kind.INVEST
                        else -> Kind.EXPENSE
                    }
                    val cat = category ?: if (isIn) "Income" else guess.category
                    Storage.addManualTxn(context, Row(id, day, paiseOf(amount), dir, name, null, text, "manual", acct, kind, cat, ms), null)
                }
                reload()
                Toast.makeText(context, context.getString(R.string.payment_saved), Toast.LENGTH_SHORT).show()
                if (another) { amtText = ""; payee = ""; note = ""; category = null } else addFull = false
            }
        }

        if (pickAccount) Dialog(onDismissRequest = { pickAccount = false }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(vertical = 16.dp)
                .heightIn(max = 640.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.select_source_account), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                accountNames.forEach { a ->
                    AccountRow(a, cash, Modifier.fillMaxWidth().clickable { account = a; pickAccount = false }.testTag("account-" + a).padding(horizontal = 20.dp, vertical = 10.dp))
                }
            }
        }
        // Something typed: closing asks first, so a slip of the thumb doesn't lose it.
        val dirty = amtText.isNotEmpty() || payee.isNotBlank() || note.isNotBlank() || friend.isNotBlank()
        var askDiscard by remember { mutableStateOf(false) }
        val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        fun clearAll() {
            amtText = ""; payee = ""; note = ""; category = null; day = Dates.today(); account = cash
            byOther = false; friend = ""; picked = false; shareMode = "equal"; splitCount = 2; shareText = ""
        }
        if (askDiscard) ZDialog(stringResource(R.string.discard_q), null, stringResource(R.string.keep_editing), { askDiscard = false; scope.launch { sheet.show() } },
            stringResource(R.string.discard), { askDiscard = false; addFull = false }, onOutside = { askDiscard = false; scope.launch { sheet.show() } })
        ZSheet(onDismiss = { if (dirty) askDiscard = true else addFull = false }, state = sheet) {
          Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
            val formScroll = rememberScrollState()
            Column(Modifier.weight(1f).verticalScroll(formScroll).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.add_a_payment), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    QuietButton(stringResource(R.string.clear), Modifier.testTag("add-reset")) { clearAll() }
                }
                Spacer(Modifier.height(8.dp))
                SegRow(listOf("out" to stringResource(R.string.spent_3), "in" to stringResource(R.string.received)), if (isIn) "in" else "out") {
                    val nowIn = it == "in"; if (nowIn != isIn) { isIn = nowIn; category = null }
                }
                // The amount is the heart of it: large, centred, and the keyboard opens on it.
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { focus.requestFocus() } }
                Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    Text("₹", color = ZColor.Muted, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp, end = 4.dp))
                    androidx.compose.foundation.text.BasicTextField(amtText, { v -> amtText = moneyInput(v).take(10) }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 52.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = 32.dp).focusRequester(focus).testTag("add-amount"),
                        decorationBox = { inner -> Box { if (amtText.isEmpty()) Text("0", color = ZColor.Line, fontSize = 52.sp, fontWeight = FontWeight.SemiBold); inner() } })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    listOf(100, 500, 1000).forEach { q ->
                        Text("+" + fmtPlain(q.toDouble()).let { if (q >= 1000) "1,000" else it }, fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false).zPress().clip(zRound(18.dp)).background(ZColor.Tile).clickable {
                                val sum = (amtText.toDoubleOrNull() ?: 0.0) + q
                                amtText = if (sum % 1.0 == 0.0) sum.toLong().toString() else sum.toString()
                            }.testTag("quick-$q").padding(horizontal = 16.dp, vertical = 8.dp).shrinks(), maxLines = 1, softWrap = false)
                    }
                }
                Spacer(Modifier.height(24.dp))
                // Who, when and from where, as one list. A friend paying means no account of yours was used.
                val showAcct = isIn || !byOther
                SheetGroup {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(Icons.Rounded.Person, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.weight(1f)) {
                            if (payee.isEmpty()) Text(stringResource(if (isIn) R.string.received_from else R.string.paid_to), color = ZColor.Muted, fontSize = 15.sp)
                            androidx.compose.foundation.text.BasicTextField(payee, { payee = it }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("add-payee"),
                                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent))
                        }
                        if (payee.isNotEmpty()) ClearDot { payee = "" }
                    }
                    SheetDivider()
                    ListLine(stringResource(R.string.date_label), Modifier.clickable { pickDate(screen, day) { day = it } }) {
                        Text(prettyDate(day), color = ZColor.Ink, fontSize = 15.sp, maxLines = 1)
                    }
                    if (showAcct) {
                        SheetDivider()
                        ListLine(stringResource(R.string.account_label), Modifier.clickable { pickAccount = true }.testTag("add-account")) {
                            Text(account, color = ZColor.Ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                // Categories as one-tap chips, the ones you use most first; More opens the full list (and New).
                SheetLabel(stringResource(R.string.category))
                val cats = if (isIn) IncomeCats.all else Classifier.CATEGORIES.keys.toList() + CustomCats.names
                val top = remember(rows, isIn) {
                    val used = rows.filter { if (isIn) it.kind == Kind.INCOME else it.kind == Kind.EXPENSE }.groupingBy { it.category }.eachCount()
                    cats.sortedByDescending { used[it] ?: 0 }.take(6)
                }
                val chips = (top + listOfNotNull(category?.takeIf { it !in top })).distinct()
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { c ->
                        val on = category == c
                        Text(if (CatIcons.forCategory(c) == null) customLabel(c) else c, color = if (on) ZColor.AccentInk else ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.zPress().clip(zRound(18.dp)).background(if (on) ZColor.Accent else ZColor.Tile)
                                .clickable { category = if (on) null else c }.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    Text(stringResource(R.string.more_cats) + if (catOpen) " ▴" else " ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.zPress().clip(zRound(18.dp)).border(1.dp, ZColor.Line, zRound(18.dp)).clickable { catOpen = !catOpen }
                            .testTag("add-category").padding(horizontal = 16.dp, vertical = 8.dp))
                }
                AnimatedVisibility(visible = catOpen, enter = expandVertically(), exit = shrinkVertically()) {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        androidx.compose.runtime.key(isIn) {
                            if (!isIn) CategoryRow("+", stringResource(R.string.new_label), false) { newCat = true }
                            cats.forEach { c ->
                                CategoryRow(null, if (CatIcons.forCategory(c) == null) customLabel(c) else c, category == c, c) {
                                    category = if (category == c) null else c; catOpen = false
                                }
                            }
                        }
                    }
                }
                // Someone else paid: your part counts as spending and you owe it to them. One switch opens it.
                val total = amtText.toDoubleOrNull() ?: 0.0
                val share = myShare(total)
                if (!isIn) {
                    SheetLabel(stringResource(R.string.paid_by))
                    SheetGroup {
                        Row(Modifier.fillMaxWidth().clickable { byOther = !byOther }.testTag("seg-other").padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.someone_else_paid), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                Text(stringResource(R.string.someone_else_paid_sub), color = ZColor.Muted, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            ZSwitch(byOther, { byOther = it })
                        }
                        AnimatedVisibility(visible = byOther, enter = expandVertically(), exit = shrinkVertically()) {
                            Column(Modifier.fillMaxWidth()) {
                                SheetDivider(0.dp)
                                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                                    Text(stringResource(R.string.who_paid), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                                    val known = remember(rows) {
                                        rows.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }
                                            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { displayName(it.key) }.distinct().take(10)
                                    }
                                    val list = (listOfNotNull(friend.trim().takeIf { it.isNotEmpty() && known.none { k -> k.equals(it, true) } }) + known)
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ContactsPick(stringResource(R.string.contacts_word)) {
                                            if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
                                                android.content.pm.PackageManager.PERMISSION_GRANTED) showContacts = true
                                            else contactsAsk.launch(android.Manifest.permission.READ_CONTACTS)
                                        }
                                        list.forEach { k ->
                                            val on = friend.trim().equals(k, ignoreCase = true)
                                            PersonPick(k, on) { if (on) { friend = ""; picked = false } else { friend = k; picked = true } }
                                        }
                                    }
                                    Text(stringResource(R.string.your_share), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                                    SegRow(listOf("all" to stringResource(R.string.share_all), "equal" to stringResource(R.string.share_equal),
                                        "amount" to stringResource(R.string.my_amount)), shareMode) { shareMode = it }
                                    if (shareMode == "equal") Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(R.string.split_between), color = ZColor.Ink, fontSize = 15.sp)
                                            MutedText(stringResource(R.string.people_you_included), 12)
                                        }
                                        Stepper(splitCount, 2, 30) { splitCount = it }
                                    }
                                    if (shareMode == "amount") Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp).clip(zRound(12.dp)).background(ZColor.Tile).padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.your_share_amount), color = ZColor.Muted, fontSize = 15.sp)
                                        Spacer(Modifier.width(8.dp))
                                        androidx.compose.foundation.text.BasicTextField(shareText, { v -> shareText = v.filter { c -> c.isDigit() || c == '.' } }, singleLine = true,
                                            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                            cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.weight(1f))
                                    }
                                    // Your part against the whole, then what saving will do in one plain line.
                                    if (total > 0) {
                                        val frac by androidx.compose.animation.core.animateFloatAsState((share / total).toFloat().coerceIn(0f, 1f), label = "share")
                                        Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Tile)) {
                                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(zRound(4.dp)).background(ZColor.Accent))
                                        }
                                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                            MutedText(stringResource(R.string.you_label) + " " + money(share), 12)
                                            Spacer(Modifier.weight(1f))
                                            MutedText((friend.trim().takeIf { it.isNotEmpty() }?.substringBefore(' ') ?: "") + " " + money(total), 12)
                                        }
                                    }
                                    val ready = total > 0 && share > 0 && friend.isNotBlank()
                                    Row(Modifier.padding(top = 16.dp)) {
                                        Box(Modifier.size(20.dp).clip(CircleShape).background(ZColor.Accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                            Text(if (ready) "✓" else "i", color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            if (ready) stringResource(R.string.paid_by_summary, money(share), category?.let { if (CatIcons.forCategory(it) == null) customLabel(it) else it } ?: stringResource(R.string.spending_word), niceName(friend.trim()))
                                            else if (total <= 0) stringResource(R.string.add_amount_first) else stringResource(R.string.pick_who_paid),
                                            color = if (ready) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, lineHeight = 20.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                SheetLabel(stringResource(R.string.note_label))
                SheetGroup {
                    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (note.isEmpty()) Text(stringResource(R.string.note_what_for), color = ZColor.Muted, fontSize = 15.sp)
                        androidx.compose.foundation.text.BasicTextField(note, { note = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent))
                    }
                }
            }
            // The one main action, pinned at the bottom, saying what it will save; Save and add another is the quiet one under it.
            val total = amtText.toDoubleOrNull() ?: 0.0
            val owe = !isIn && byOther
            val canSave = total > 0 && (!owe || (friend.isNotBlank() && myShare(total) > 0))
            // When the form goes on below, a line over Save shows there's more to scroll to.
            if (formScroll.canScrollForward) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton(when {
                    total <= 0 -> stringResource(R.string.save)
                    owe && friend.isNotBlank() -> stringResource(R.string.save_owe, friend.trim().substringBefore(' '), money(myShare(total)))
                    isIn -> stringResource(R.string.save_received, money(total))
                    else -> stringResource(R.string.save_spent, money(total))
                }, canSave, Modifier.testTag("add-save")) { save(false) }
                QuietButton(stringResource(R.string.save_and_add_another), color = ZColor.Accent, enabled = canSave) { save(true) }
            }
          }
        }
        if (showContacts) ContactsDialog(onPick = { friend = displayName(it); picked = true; showContacts = false }, onDismiss = { showContacts = false })
        // Made from the payment sheet; it picks the new category when it is saved.
        if (newCat) NewCategoryDialog(
            onCreate = { name, emoji, color ->
                scope.launch {
                    withContext(Dispatchers.IO) { Storage.addCustomCat(screen, name, emoji, color) }
                    CustomCats.map = withContext(Dispatchers.IO) { Storage.loadCustomCats(screen) }
                    category = name
                    catOpen = false
                    newCat = false
                }
            },
            onDismiss = { newCat = false },
        )
    }
}

// An account as the app shows it elsewhere: its bank's logo, the bank and the number (or "Cash").
@Composable
private fun AccountRow(account: String, cash: String, modifier: Modifier, arrow: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (account == cash) Box(Modifier.size(38.dp).zFill(zRound(11.dp), ZColor.Accent), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Rounded.Payments, null, tint = ZColor.AccentInk, modifier = Modifier.size(22.dp))
        } else AcctLogo(account)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (account == cash) Text(cash, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else {
                val p = account.trim().split(" ")
                val number = p.last().takeIf { p.size > 1 && it.any { c -> c.isDigit() } }
                val bank = if (number != null) p.dropLast(1).joinToString(" ") else account
                Text(bank, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (number != null) MutedText(number, 13)
            }
        }
        if (arrow) androidx.compose.material3.Icon(Icons.Rounded.ArrowDropDown, null, tint = ZColor.Muted)
    }
}

// One row of a list on a sheet: a muted label, its value on the right and a ›, 56dp tall.
@Composable private fun ListLine(label: String, modifier: Modifier, value: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        // At least 80dp so the rows line up, wider when large text needs it, so "Account" is never cut.
        Text(label, color = ZColor.Muted, fontSize = 15.sp, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 80.dp).padding(end = 8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { value() }
        Spacer(Modifier.width(8.dp))
        ZGlyph("›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
    }
}

// One category as a full-width row: its icon (or a plus sign), its name, and a tick when it is the chosen one.
@Composable private fun CategoryRow(plus: String?, label: String, selected: Boolean, cat: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cat != null) CatDot(cat, 24.dp)
        else Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Text(plus ?: "+", color = ZColor.Muted, fontSize = 18.sp) }
        Spacer(Modifier.width(12.dp))
        Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (selected) ZGlyph("✓", color = ZColor.Accent, fontWeight = FontWeight.SemiBold)
    }
}

// A row of equal options, one chosen: used for "Paid by" and "Your share" on the payment sheet.
@Composable internal fun SegRow(options: List<Pair<String, String>>, chosen: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (k, label) ->
            val on = k == chosen
            Box(Modifier.weight(1f).clip(zRound(9.dp)).background(if (on) ZColor.Card else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onPick(k) }.testTag("seg-$k").padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

// A small round × that clears one field.
@Composable private fun ClearDot(onClick: () -> Unit) {
    Box(Modifier.size(24.dp).clip(zIconShape()).background(ZColor.Tile).clickable { onClick() }.testTag("clear"), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(Icons.Rounded.Close, null, tint = ZColor.Muted, modifier = Modifier.size(13.dp))
    }
}

// One "split between" choice.
@Composable private fun WaysChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(zRound(24.dp)).clickable { onClick() }.testTag("ways-$label"), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(zRound(18.dp)).background(if (on) ZColor.Accent else ZColor.Paper)
            .border(1.dp, if (on) ZColor.Accent else ZColor.Line, zRound(18.dp)), contentAlignment = Alignment.Center) {
            Text(label, color = if (on) ZColor.AccentInk else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// "Shital Purushottam" → "SP"; one word → its first letter.
private fun initialsOf(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
