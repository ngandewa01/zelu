package com.koolicream.zelu

import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// The payment page: everything about one payment, and what you can do with it.

@Composable internal fun TxnDetailDialog(t: Row, onReclassify: (Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
    onReclassifyOnly: ((Kind, String) -> Unit)? = null,
    onRetitle: (String) -> Unit = {}, onSplit: (() -> Unit)? = null,
    refundOf: Row? = null, onRefundAnswer: (Boolean) -> Unit = {},
    copyOf: Row? = null, onSameCopy: () -> Unit = {}, onTwoPayments: () -> Unit = {},
    visits: Int = 0, onOpenPayee: (() -> Unit)? = null, income: Boolean = false,
    sameSuggest: String? = null, sameAlso: List<String> = emptyList(), samePickList: List<Pair<String, Int>> = emptyList(), closeCount: Int = 0,
    onSame: ((String) -> Unit)? = null, onNotSame: (String) -> Unit = {},
    onDelete: (() -> Unit)? = null, onRemoveSplit: (() -> Unit)? = null,
    onLink: ((String) -> Unit)? = null, splitParts: List<Row> = emptyList(),
    onCount: (Boolean) -> Unit = {},
    note: String? = null, onNote: (String) -> Unit = {},
    event: String? = null, onEvent: (String) -> Unit = {}, onOpenEvent: (String) -> Unit = {},
    onDismiss: () -> Unit) {
    val titleIdeas = remember(t.id) { Parser.suggestTitles(t.raw, t.counterparty) }
    val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
    val unsorted = t.kind == Kind.EXPENSE && t.category == "Unknown"
    var samePicking by remember { mutableStateOf(false) }
    var eventPicking by remember { mutableStateOf(false) }
    // A page of its own, not a small box: it fills the screen and Back closes it.
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(ZColor.Paper).systemBarsPadding().imePadding()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = if (Picking.active) 150.dp else 32.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TopIcon(stringResource(R.string.back), onClick = onDismiss) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.payment), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        if (t.account.isNotBlank()) MutedText(t.account, 12)
                    }
                    // More: take a split apart, or delete the payment (undo is offered after either).
                    // Report: send us this message when Zelu read it wrong. The email is filled in for you; you press Send.
                    if (t.raw.isNotBlank()) {
                        val ctx = LocalContext.current
                        TopIcon(stringResource(R.string.report_this_message), onClick = {
                            val v = BuildConfig.VERSION_NAME
                            val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                                .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(ctx)))
                                .putExtra(android.content.Intent.EXTRA_SUBJECT, ReportMail.subject(t, v))
                                .putExtra(android.content.Intent.EXTRA_TEXT, ReportMail.body(t, v, BuildConfig.VERSION_CODE.toLong(), android.os.Build.VERSION.SDK_INT, ""))
                            runCatching { ctx.startActivity(mail) }.onFailure {
                                android.widget.Toast.makeText(ctx, ctx.getString(R.string.no_email_app), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            androidx.compose.material3.Icon(Icons.Rounded.Flag, null, tint = ZColor.Warn, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (onDelete != null || onRemoveSplit != null || onLink != null || onSame != null) Box {
                        var more by remember { mutableStateOf(false) }
                        TopIcon(stringResource(R.string.more_options), onClick = { more = true }) { Text("⋮", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Unspoken) }
                        androidx.compose.material3.DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            if (onRemoveSplit != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.remove_split)) },
                                onClick = { more = false; onRemoveSplit() })
                            // Match by hand what Zelu did not: a refund and its purchase, or the same payment told twice.
                            if (onLink != null) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(if (t.direction == Dir.DEBIT) R.string.link_refund else R.string.link_purchase)) },
                                    onClick = { more = false; onLink(if (t.direction == Dir.DEBIT) "refund" else "purchase") })
                                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.link_duplicate)) },
                                    onClick = { more = false; onLink("dup") })
                            }
                            androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.add_to_event)) },
                                onClick = { more = false; eventPicking = true })
                            if (event != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_event, event)) },
                                onClick = { more = false; onEvent("") })
                            if (onSame != null && samePickList.isNotEmpty()) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.same_as_another)) },
                                onClick = { more = false; samePicking = true })
                            if (onDelete != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.delete_payment), color = ZColor.Warn) },
                                onClick = { more = false; onDelete() })
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                var retitling by remember { mutableStateOf(false) }
                var newTitle by remember { mutableStateOf(t.counterparty ?: "") }
                var saved by remember { mutableStateOf<String?>(null) }
                var editing by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    // Who, when and how much.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        MerchantTile(t.counterparty ?: t.category, if (unsorted) "" else t.category, 34.dp, kind = t.kind)
                        Spacer(Modifier.width(10.dp))
                        Text(rowTitle(t), color = ZColor.Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(8.dp)).clickable { retitling = !retitling })
                        // The pencil says the name can be changed; tapping it (or the name) edits the title.
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Icon(Icons.Rounded.Edit, stringResource(R.string.edit_title), tint = ZColor.Accent,
                            modifier = Modifier.size(28.dp).clip(CircleShape).clickable { retitling = !retitling }.padding(5.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    MutedText(prettyDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) " · $it" else "" }), 13)
                    Spacer(Modifier.height(8.dp))
                    // A split with people shows the whole payment; your share is in the split card below.
                    Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount),
                        color = if (t.kind == Kind.IGNORE) ZColor.Muted else if (moneyIn) ZColor.Income else ZColor.Ink, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                        // Not counted: the amount is struck through.
                        textDecoration = if (t.kind == Kind.IGNORE) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    // Paid in another currency: shown as charged ("🌐 $25.00"), the rupee figure above being Zelu's estimate.
                    Parser.foreign(t.raw)?.let { fx ->
                        Spacer(Modifier.height(4.dp))
                        Text(Fx.label(fx) + " · " + stringResource(R.string.international_payment), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(ZColor.Accent.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    // One switch, one fixed label: Spending (money out) or Income (money in). Off leaves the payment out of every
                    // total and keeps its type and category; on counts it again exactly as it was.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (t.direction == Dir.DEBIT) R.string.spending else R.string.income_label), color = ZColor.Muted, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.material3.Switch(
                            checked = t.kind != Kind.IGNORE, onCheckedChange = { next -> onCount(next) },
                            modifier = Modifier.scale(0.8f),
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedTrackColor = ZColor.Accent, checkedThumbColor = ZColor.Paper,
                                uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted, uncheckedBorderColor = ZColor.Line),
                        )
                    }
                    saved?.let { Spacer(Modifier.height(4.dp)); Text("✓ $it", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                    if (retitling) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.who_was_this)) })
                        if (titleIdeas.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            MutedText(stringResource(R.string.names_in_the_message), 11)
                            Spacer(Modifier.height(4.dp))
                            ChipScroll { titleIdeas.forEach { n -> Chip(n, newTitle.equals(n, ignoreCase = true)) { newTitle = n } } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                            .clickable {
                                if (newTitle.isNotBlank()) { onRetitle(newTitle.trim()); retitling = false; saved = "Title saved: ${newTitle.trim()}" }
                            }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                            Text(stringResource(R.string.save_title), color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // The category is one button (red when nothing sorted it), and how often this payee was paid is another.
                    val catLabel = if ((t.kind == Kind.EXPENSE || t.kind == Kind.IGNORE) && t.category in CustomCats.names) customLabel(t.category) else if (t.kind == Kind.IGNORE) t.category else subtitleFor(t)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.clip(RoundedCornerShape(26.dp)).background(ZColor.Tile).clickable { editing = !editing }
                            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (unsorted) {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.WarnSoft), contentAlignment = Alignment.Center) {
                                    Text("!", color = ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Unspoken)
                                }
                                Spacer(Modifier.width(8.dp))
                            } else {
                                // The category's own icon in its colour, as in the category menu.
                                val ic = CatIcons.forCategory(t.category) ?: when (t.kind) {
                                    Kind.TRANSFER -> CatIcons.forCategory("Transfer"); Kind.REFUND -> CatIcons.forCategory("Refund")
                                    Kind.LENT -> Icons.AutoMirrored.Rounded.Send; else -> null
                                }
                                if (ic != null) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.Paper), contentAlignment = Alignment.Center) {
                                        androidx.compose.material3.Icon(ic, null, tint = catColor(t.category), modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                } else Spacer(Modifier.width(10.dp))
                            }
                            Text(if (unsorted) stringResource(R.string.unknown_label) else catLabel, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 5.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (editing) "▴" else "▾", color = ZColor.Muted, fontSize = 11.sp, modifier = Unspoken)
                        }
                        if (onOpenPayee != null && visits >= 1) Row(Modifier.clip(RoundedCornerShape(26.dp)).background(ZColor.Tile)
                            .clickable { onOpenPayee() }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((if (income) stringResource(R.string.n_times, visits) else if (visits == 1) stringResource(R.string.one_visit) else stringResource(R.string.n_visits, visits)) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    // The event it belongs to, beside its category: tap to see the whole event.
                    if (event != null) Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Tile)
                        .clickable { onOpenEvent(event) }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(Icons.Rounded.Celebration, null, tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("$event ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (editing) {
                        // Picking a category saves it, closes the picker and says so; the payment above shows the new label.
                        // Your choice, every time: when this payee has other payments, ask whether they move too.
                        val payee = t.counterparty?.takeIf { it.isNotBlank() }
                        var asking by remember(t.id) { mutableStateOf<Pair<Kind, String>?>(null) }
                        fun apply(kind: Kind, c: String, all: Boolean) {
                            if (all || onReclassifyOnly == null) onReclassify(kind, c) else onReclassifyOnly(kind, c)
                            editing = false; asking = null
                            saved = "Moved to ${if (c in CustomCats.names) customLabel(c) else c}" + (if (all && payee != null) ", and ${niceName(payee)}'s other payments too" else "")
                        }
                        fun pick(kind: Kind, c: String) {
                            val canAll = payee != null && onReclassifyOnly != null && visits > 1 && kind != Kind.INCOME && kind != Kind.IGNORE
                            if (canAll) asking = kind to c else apply(kind, c, false)
                        }
                        asking?.let { (k, c) ->
                            Dialog(onDismissRequest = { asking = null }) {
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)) {
                                    Text(stringResource(R.string.move_all_q, visits - 1, niceName(payee!!), if (c in CustomCats.names) customLabel(c) else c),
                                        color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(16.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).clickable { apply(k, c, false) }
                                            .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(stringResource(R.string.only_this_payment), color = ZColor.Ink, fontWeight = FontWeight.SemiBold)
                                        }
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Ink).clickable { apply(k, c, true) }
                                            .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(stringResource(R.string.all_of_them), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(12.dp))
                            PickList(buildList {
                                // Money out picks a spending category; money in picks what kind of income it was.
                                if (t.direction == Dir.DEBIT) add(stringResource(R.string.pick_spending) to (
                                    Classifier.CATEGORIES.keys.map { c -> catPick(c, t.category == c) { pick(if (c == "Investment") Kind.INVEST else Kind.EXPENSE, c) } } +
                                        CustomCats.names.map { c -> catPick(c, t.category == c) { pick(Kind.EXPENSE, c) } } +
                                        kindPick("new", stringResource(R.string.new_label), false) { onNewCat { c -> pick(Kind.EXPENSE, c) } }))
                                if (t.direction == Dir.CREDIT) add(stringResource(R.string.pick_money_in) to (IncomeCats.all.map { c -> catPick(c, t.category == c) { pick(Kind.INCOME, c) } } +
                                    kindPick("income", stringResource(R.string.other_income), t.kind == Kind.INCOME && t.category == "Income") { pick(Kind.INCOME, "Income") }))
                                // Only what fits the direction: money out can be a transfer or a loan you gave; money in can be
                                // a refund, a transfer or a loan you took. Leaving it out of every total is the switch below.
                                val out = t.direction == Dir.DEBIT
                                add(stringResource(if (out) R.string.pick_not_spending else R.string.pick_not_income) to buildList {
                                    // Money back for something you bought: it nets against that spend once matched.
                                    if (!out) add(kindPick("refund", stringResource(R.string.refund), t.kind == Kind.REFUND) { pick(Kind.REFUND, "Refund") })
                                    add(kindPick("transfer", stringResource(R.string.transfer), t.kind == Kind.TRANSFER && t.category != "Card bill") { pick(Kind.TRANSFER, "Transfer") })
                                    // Paying your card's bill: kept out of spending, since the card's own payments are counted already.
                                    if (t.direction == Dir.DEBIT) add(catPick("Card bill", t.kind == Kind.TRANSFER && t.category == "Card bill") { pick(Kind.TRANSFER, "Card bill") })
                                    if (out) add(kindPick("lent", stringResource(R.string.lent), t.kind == Kind.LENT) { pick(Kind.LENT, "Lent") })
                                    if (!out) add(kindPick("borrowed", stringResource(R.string.borrowed), t.kind == Kind.BORROWED) { pick(Kind.BORROWED, "Borrowed") })
                                })
                            })
                        }
                    }
                }
                // Your note: a reminder of what it was for. A dashed line until there is one, then a sticky note.
                run {
                    var writing by remember(t.id) { mutableStateOf(false) }
                    var draft by remember(t.id, note) { mutableStateOf(note ?: "") }
                    val noteBg = if (ZTheme.dark) Color(0xFF3A3320) else Color(0xFFFFF6D6)
                    val noteInk = if (ZTheme.dark) Color(0xFFF1D98C) else Color(0xFF6B5418)
                    Spacer(Modifier.height(10.dp))
                    when {
                        writing -> Column(Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.text.BasicTextField(
                                value = draft, onValueChange = { draft = it.take(200) },
                                textStyle = androidx.compose.ui.text.TextStyle(color = noteInk, fontSize = 15.sp),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(noteInk),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(noteBg).padding(14.dp).heightIn(min = 44.dp),
                                decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.note_hint), color = noteInk.copy(alpha = 0.6f), fontSize = 15.sp); inner() },
                            )
                            val chips = Notes.recent().filter { !it.equals(draft, ignoreCase = true) }
                            if (chips.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                ChipScroll { chips.forEach { c -> Chip(c, false) { draft = c } } }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { writing = false; draft = note ?: "" }.padding(10.dp))
                                Spacer(Modifier.width(6.dp))
                                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Ink).clickable { writing = false; onNote(draft) }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                        !note.isNullOrBlank() -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 14.dp))
                            .background(noteBg).clickable { writing = true }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(note, color = noteInk, fontSize = 15.sp, lineHeight = 21.sp)
                            Text(stringResource(R.string.note_tap_to_change), color = noteInk.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                        else -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, ZColor.Line, RoundedCornerShape(14.dp))
                            .clickable { writing = true }.padding(12.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.note_add), color = ZColor.Muted, fontSize = 13.sp)
                        }
                    }
                }
                if (eventPicking) EventChooser(stringResource(R.string.add_to_event), event, onDismiss = { eventPicking = false }) { eventPicking = false; onEvent(it) }
                if (samePicking && onSame != null) Dialog(onDismissRequest = { samePicking = false }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
                        Text(stringResource(R.string.same_as_title), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        fun pick(n: String, c: Int) = Pick(Icons.Rounded.Storefront, niceName(n) + "  ·  " + c, ZColor.Accent, false) { samePicking = false; onSame(n) }
                        PickList(buildList {
                            if (closeCount > 0) add(stringResource(R.string.close_names) to samePickList.take(closeCount).map { (n, c) -> pick(n, c) })
                            add(stringResource(R.string.everyone_label) to samePickList.drop(closeCount).map { (n, c) -> pick(n, c) })
                        })
                    }
                }
                // A payee name very close to another one: asked once whether they are the same place.
                if (onSame != null && sameSuggest != null) {
                    var hidden by remember(sameSuggest) { mutableStateOf(false) }
                    if (!hidden) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                        .border(1.5.dp, ZColor.Accent, RoundedCornerShape(18.dp)).padding(14.dp)) {
                        Text(stringResource(R.string.same_as_q, niceName(sameSuggest)), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        if (sameAlso.isNotEmpty()) MutedText(stringResource(R.string.also_seen, sameAlso.joinToString(", ") { niceName(it) }), 12)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).clickable { hidden = true; onNotSame(sameSuggest) }
                                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.no_different), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Ink).clickable { onSame(sameSuggest) }
                                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.yes_same), color = ZColor.Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                // The account is named at the top of the page, so it needs no row of its own here.
                // The split, on the payment itself: who owes what (or which categories), and a way to take it apart.
                if (splitParts.size > 1) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                    .padding(horizontal = 14.dp, vertical = 12.dp)) {
                    val withPeople = splitParts.any { it.kind == Kind.LENT }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(if (withPeople) androidx.compose.material.icons.Icons.Rounded.Group else androidx.compose.material.icons.Icons.AutoMirrored.Rounded.CallSplit,
                            null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories), color = ZColor.Ink, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (onRemoveSplit != null) Text(stringResource(R.string.remove_split), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onRemoveSplit() }.padding(6.dp))
                    }
                    splitParts.forEach { p ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val who = if (p.kind == Kind.LENT) niceName(p.counterparty ?: "") else if (withPeople) stringResource(R.string.you_label) else p.category
                            Text(who, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (p.kind == Kind.LENT) stringResource(R.string.owes_you) + " " else if (withPeople) p.category + " · " else "",
                                color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            Text(money(p.amount), color = if (p.kind == Kind.LENT) ZColor.Income else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                // A refund that may belong to a purchase: the purchase, and a yes or a no.
                if (refundOf != null) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(refundOf.counterparty ?: refundOf.category, refundOf.category, 34.dp, kind = refundOf.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(refundOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(refundOf.date), 12)
                        }
                        Text(money(refundOf.amount), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.same_payment), true, Modifier.weight(1f)) { onRefundAnswer(true) }
                        SettleButton(stringResource(R.string.not_related), false, Modifier.weight(1f)) { onRefundAnswer(false) }
                    }
                }
                // The same message twice: the other one, and which it is.
                // Tap it to read the other message, so you can tell whether it is a copy.
                var showCopy by remember(copyOf?.id) { mutableStateOf(false) }
                if (copyOf != null) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(12.dp)) {
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { showCopy = !showCopy }, verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(copyOf.counterparty ?: copyOf.category, copyOf.category, 34.dp, kind = copyOf.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(copyOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(copyOf.date) + (TxnTime.label(copyOf).let { if (it.isNotEmpty()) ", $it" else "" }), 12)
                        }
                        Text(money(copyOf.amount), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(if (showCopy) "  ▴" else "  ›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
                    }
                    if (showCopy) Column(Modifier.padding(top = 10.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)).background(ZColor.Tile).padding(12.dp)) {
                        MutedText(copyOf.source, 12)
                        Spacer(Modifier.height(6.dp))
                        Text(copyOf.raw, color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.dup_same), true, Modifier.weight(1f)) { onSameCopy() }
                        SettleButton(stringResource(R.string.dup_two), false, Modifier.weight(1f)) { onTwoPayments() }
                    }
                }
                // The message: one tap, and it shows the bubble as the bank sent it, with when it arrived.
                var showMsg by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)) {
                    Row(Modifier.fillMaxWidth().clickable { showMsg = !showMsg }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.message_label), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (showMsg) "▴" else "›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
                    }
                    if (showMsg) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)).background(ZColor.Tile).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Parser.senderCore(t.source).uppercase(), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            Text(fullDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) " · $it" else "" }), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(t.raw.ifBlank { "(no message text stored)" }, color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
                // What can be done to it, as icons in one row.
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onSplit != null) ActionTile(Icons.Rounded.CallSplit, stringResource(if (t.id.contains('#')) R.string.remove_split else R.string.split), Modifier.weight(1f)) { onSplit() }
                }
            }
        }
    }
}

// "23 Oct 2026" from "2026-10-23".
private fun fullDate(iso: String): String = try {
    iso.substring(8, 10).toInt().toString() + " " + MONTH_ABBR[iso.substring(5, 7).toInt() - 1] + " " + iso.take(4)
} catch (_: NumberFormatException) { iso } catch (_: IndexOutOfBoundsException) { iso }

// One action on the payment page: an icon over a short word, on a tile.
@Composable private fun ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Card).clickable { onClick() }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.material3.Icon(icon, null, tint = ZColor.Accent, modifier = Modifier.size(20.dp))
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// A yes or a no under a question on the payment page: the yes is filled, the no is outlined.
@Composable private fun SettleButton(label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(22.dp)).then(if (primary) Modifier.background(ZColor.Accent) else Modifier.border(1.dp, ZColor.Line, RoundedCornerShape(22.dp)))
        .clickable { onClick() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (primary) ZColor.AccentInk else ZColor.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ---------- shared pieces ----------
