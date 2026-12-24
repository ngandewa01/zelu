@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.imePadding
import android.content.Context
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Which payments are split with people (the rest of the split ones are split into categories), for the mark on each row. */
object SplitMarks {
    var people by mutableStateOf<Set<String>>(emptySet())
    // The whole payment behind each split, so a split with people still shows as one payment of its full amount.
    var totals by mutableStateOf<Map<String, Long>>(emptyMap())
    fun update(rows: List<Row>) {
        people = rows.filter { it.kind == Kind.LENT && it.id.contains('#') }.map { it.id.substringBefore('#') }.toSet()
        totals = rows.filter { it.id.contains('#') }.groupBy { it.id.substringBefore('#') }.mapValues { (_, rs) -> rs.sumOf { it.paise } }
    }
    /** For lists: a split with people is one row (your share's row, shown with the whole amount); the others' shares stay in People. */
    fun forDisplay(list: List<Row>): List<Row> {
        val shown = list.filter { it.kind == Kind.EXPENSE && it.id.contains('#') && it.id.substringBefore('#') in people }.map { it.id.substringBefore('#') }.toSet()
        return if (shown.isEmpty()) list else list.filterNot { it.kind == Kind.LENT && it.id.contains('#') && it.id.substringBefore('#') in shown }
    }
    /** The whole amount when [r] is your share of a split with people, else null. */
    fun wholeOf(r: Row): Long? = if (r.kind == Kind.EXPENSE && r.id.contains('#') && r.id.substringBefore('#') in people) totals[r.id.substringBefore('#')] else null
}

// Split asks first, in a sheet from the bottom: share it with people, or divide it into categories (the older split).
@Composable internal fun SplitChoiceDialog(s: AppState) {
    val t = s.splitChoice ?: return
    ZSheet(onDismiss = { s.splitChoice = null }) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MerchantTile(t.counterparty ?: t.category, t.category, 40.dp, kind = t.kind)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(stringResource(R.string.split_this_payment), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(niceName(t.counterparty ?: t.category) + " · " + money(t.amount), 13)
                }
            }
            Spacer(Modifier.height(16.dp))
            @Composable fun option(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, go: () -> Unit) {
                Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(zRound(16.dp)).zPress().clickable { go() }.padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(ZColor.Accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(icon, null, tint = ZColor.Accent, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(sub, color = ZColor.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Text("›", color = ZColor.Muted, fontSize = 20.sp, modifier = Unspoken)
                }
            }
            option(androidx.compose.material.icons.Icons.Rounded.Group, stringResource(R.string.split_with_people), stringResource(R.string.split_with_people_sub)) { s.splitChoice = null; s.peopleSplitFor = t }
            SheetDivider(72.dp)
            option(androidx.compose.material.icons.Icons.Rounded.GridView, stringResource(R.string.split_into_categories), stringResource(R.string.split_into_categories_sub)) { s.splitChoice = null; s.splitFor = t }
            Spacer(Modifier.height(8.dp))
            QuietButton(stringResource(R.string.cancel), Modifier.align(Alignment.CenterHorizontally)) { s.splitChoice = null }
        }
    }
}

private const val YOU = "\u0000you"

// Splitting one payment with people: who (recent people, groups, or one picked from contacts), how (equally, by amount or
// by share), and a line that says what you pay and what the others owe. Saving turns their shares into money lent to them.
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PeopleSplitDialog(s: AppState) {
    val t = s.peopleSplitFor ?: return
    val context = LocalContext.current
    val total = t.amount
    val people = remember(t.id) { mutableStateListOf(YOU) }
    val typed = remember(t.id) { mutableStateMapOf<String, String>() }
    var mode by remember(t.id) { mutableStateOf("eq") }
    var groupName by remember(t.id) { mutableStateOf("") }
    var naming by remember(t.id) { mutableStateOf(false) }
    val youLabel = stringResource(R.string.you_label)
    // People you have shared money with before, and everyone in your groups, so a split is a couple of taps.
    val recent = remember(s.rows, s.groups) {
        (s.rows.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } } +
            s.groups.values.flatten()).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(10)
    }
    val extra = remember(t.id) { mutableStateListOf<String>() }
    var showContacts by remember(t.id) { mutableStateOf(false) }
    fun addPerson(name: String) {
        if (name !in people) { people.add(name); typed.clear() }
        if (name !in recent && name !in extra) extra.add(name)
    }
    val contactsAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) showContacts = true }
    fun toggle(name: String) { if (name in people) people.remove(name) else people.add(name); typed.clear() }
    if (showContacts) ContactsDialog(onPick = { addPerson(it); showContacts = false }, onDismiss = { showContacts = false },
        multi = true, recent = recent, onPickMany = { names -> names.forEach { addPerson(it) }; showContacts = false })
    val n = people.size
    // People you haven't typed a figure for share what is left equally, so the split always adds up.
    val setBy = people.filter { typed[it]?.toDoubleOrNull() != null }
    val whole = if (mode == "pct") 100.0 else total
    val restEach = if (people.size > setBy.size) ((whole - setBy.sumOf { typed[it]!!.toDouble() }) / (people.size - setBy.size)).coerceAtLeast(0.0) else 0.0
    fun part(p: String): Double = typed[p]?.toDoubleOrNull() ?: Math.round(restEach * 100) / 100.0
    fun share(p: String): Double = when (mode) {
        "amt" -> part(p)
        "pct" -> total * part(p) / 100.0
        else -> total / n
    }
    val shares = people.associateWith { share(it) }
    val left = total - shares.values.sum()
    val ok = n >= 2 && kotlin.math.abs(left) < 0.5 && shares.values.all { it >= 0 }
    val chosenGroup = s.groups.entries.firstOrNull { (_, m) -> m.isNotEmpty() && m.toSet() == people.filter { it != YOU }.toSet() }?.key

    Dialog(onDismissRequest = { s.peopleSplitFor = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TopIcon(stringResource(R.string.back), onClick = { s.peopleSplitFor = null }) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.split_amount_title, money(total)), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(niceName(t.counterparty ?: t.category) + " · " + prettyDate(t.date), 13)
                }
            }
            SheetLabel(stringResource(R.string.split_with_label))
            // People as round avatars in one sideways row: Contacts first, then your groups, then people you share money with.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ContactsPick(stringResource(R.string.contacts_word)) {
                    if (PhoneContacts.granted(context)) showContacts = true
                    else try { contactsAsk.launch(Manifest.permission.READ_CONTACTS) } catch (e: Exception) { CrashLog.warn("PeopleSplit.contacts", e) }
                }
                s.groups.forEach { (g, members) ->
                    val on = g == chosenGroup
                    PersonPick(g, on, avatar = "👥") {
                        if (on) people.removeAll(members) else members.forEach { if (it !in people) people.add(it) }
                        typed.clear()
                    }
                }
                (extra + recent).distinct().forEach { p -> PersonPick(niceName(p), p in people) { toggle(p) } }
            }
            // A few people picked together can be kept as a group, to pick them in one tap next time.
            if (n >= 3 && chosenGroup == null) {
                Spacer(Modifier.height(8.dp))
                if (!naming) QuietButton(stringResource(R.string.save_as_group), color = ZColor.Accent) { naming = true }
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, singleLine = true, modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.group_name)) })
                    Spacer(Modifier.width(8.dp))
                    QuietButton(stringResource(R.string.save), color = ZColor.Accent) {
                        if (groupName.isNotBlank()) { s.saveGroup(groupName.trim(), people.filter { it != YOU }); naming = false }
                    }
                }
            }
            SheetLabel(stringResource(R.string.split_how))
            Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("eq" to R.string.split_equally, "amt" to R.string.split_by_amount, "pct" to R.string.split_by_share).forEach { (k, label) ->
                    Box(Modifier.weight(1f).height(40.dp).then(if (mode == k) Modifier.zCard(zRound(8.dp)) else Modifier.clip(zRound(8.dp)))
                        .clickable { mode = k; typed.clear() }, contentAlignment = Alignment.Center) {
                        Text(stringResource(label), color = if (mode == k) ZColor.Ink else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // Everyone's share: you first, then each person picked.
            Column(Modifier.fillMaxWidth().zCard(zRound(16.dp))) {
                people.forEachIndexed { i, p ->
                    if (i > 0) SheetDivider(64.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val label = if (p == YOU) youLabel else niceName(p)
                        PersonAvatar(initials(label), false, 36.dp, strong = p == YOU)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(stringResource(if (p == YOU) R.string.counts_as_your_spending else R.string.owes_you_row), 12)
                        }
                        if (mode == "eq") Text(money(shares[p] ?: 0.0), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        else {
                            val shown = typed[p] ?: fmtPlain(part(p))
                            OutlinedTextField(value = shown, onValueChange = { v -> typed[p] = moneyInput(v) }, singleLine = true,
                                modifier = Modifier.width(96.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                suffix = { Text(if (mode == "pct") "%" else "") })
                        }
                    }
                }
            }
        }
        // The one main action, pinned under the thumb, saying what it will do. Above it, what is still missing.
        Column(Modifier.fillMaxWidth().background(ZColor.Card).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val hint = when {
                n < 2 -> stringResource(R.string.split_add_someone)
                kotlin.math.abs(left) >= 0.5 -> if (left > 0) stringResource(R.string.left_to_assign, money(left)) else stringResource(R.string.too_much, money(-left))
                else -> stringResource(R.string.you_pay_amount, money(shares[YOU] ?: 0.0)) + " · " + stringResource(R.string.others_owe_amount, money(total - (shares[YOU] ?: 0.0)))
            }
            Text(hint, color = ZColor.Muted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            val others = n - 1
            PrimaryButton(if (others >= 1) stringResource(R.string.split_with_n, money(total), others, if (others == 1) stringResource(R.string.person_word) else stringResource(R.string.people_word))
                else stringResource(R.string.split_amount_title, money(total)), ok) {
                s.savePeopleSplit(t, shares[YOU] ?: 0.0, people.filter { it != YOU }.map { it to (shares[it] ?: 0.0) }, chosenGroup)
                s.peopleSplitFor = null
                android.widget.Toast.makeText(context, context.getString(R.string.split_saved_people), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        }
    }
}

@Composable private fun SplitChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(zRound(18.dp)).background(if (on) ZColor.Accent.copy(alpha = 0.16f) else ZColor.Tile)
        .border(1.dp, if (on) ZColor.Accent else ZColor.Line, zRound(18.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
