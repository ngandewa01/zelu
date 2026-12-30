package com.koolicream.zelu

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

private const val YOU = "\u0000you"

/** Avatar colours: deep enough that a white letter reads at 4.5 to 1 or more, and each person keeps theirs (picked by
 *  name), so the colour tells people apart before and after they are added. Index 0 is always you: black, or light grey
 *  in dark mode, so your circle and your part of the bar never vanish into a dark card. */
private val AvColors = listOf(0xFF8A6A1E, 0xFF3F5F80, 0xFF2F6B4F, 0xFF7A4E8A, 0xFF9A4A2E, 0xFF5E5E5E).map { Color(it) }
private var avNames: List<String> = emptyList()
private fun avColor(i: Int): Color = if (i == 0) RvPrimary else avNames.getOrNull(i)?.let { avColorOf(it) } ?: AvColors[((i % AvColors.size) + AvColors.size) % AvColors.size]
private fun avColorOf(name: String): Color = AvColors[Math.floorMod(name.lowercase().trim().hashCode(), AvColors.size)]

@Composable private fun Avatar(name: String, i: Int, size: androidx.compose.ui.unit.Dp = 36.dp, ring: Boolean = false, byName: Boolean = false) {
    val bg = if (i == 0 && !byName) RvPrimary else if (byName) avColorOf(name) else avColor(i)
    Box(Modifier.size(size).then(if (ring) Modifier.border(2.dp, ZColor.Card, CircleShape) else Modifier).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center) {
        Text(name.trim().firstOrNull()?.uppercase() ?: "?", color = if (i == 0 && !byName) RvOnPrimary else Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Overlapping avatars in one line. */
@Composable private fun AvatarStack(names: List<Pair<String, Int>>, size: androidx.compose.ui.unit.Dp, byName: Boolean = false) {
    Box {
        names.forEachIndexed { k, (n, i) -> Box(Modifier.offset(x = (size.value * 0.72f * k).dp)) { Avatar(n, i, size, ring = true, byName = byName && i != 0) } }
        Spacer(Modifier.width((size.value * (1 + 0.72f * (names.size - 1).coerceAtLeast(0))).dp))
    }
}

/** The stacked bar: one rounded part per person, 3dp apart, widths animated; [rest] is an unassigned grey tail. */
@Composable private fun ShareBar(values: List<Double>, rest: Double) {
    Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        values.forEachIndexed { i, v ->
            val w by animateFloatAsState(v.coerceAtLeast(0.0001).toFloat(), tween(300, easing = FastOutSlowInEasing), label = "seg")
            Box(Modifier.weight(w).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(avColor(i)))
        }
        if (rest > 0.5) {
            val w by animateFloatAsState(rest.toFloat(), tween(300, easing = FastOutSlowInEasing), label = "rest")
            Box(Modifier.weight(w).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(ZColor.Line))
        }
    }
}

@Composable private fun Num(text: String, size: Int = 15, color: Color = ZColor.Ink, weight: FontWeight = FontWeight.SemiBold) =
    Text(text, fontFamily = ZStyle.num, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1)

@Composable private fun CardHead(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, content = content)

// ---------------- Split bill ----------------

// Splitting one payment with people: who (anyone you have shared money with, or picked from contacts), how (equally, by
// amount or by shares). Saving keeps the old storage: your part keeps the category, each person's part is money lent to them.
@Composable internal fun PeopleSplitDialog(s: AppState) {
    val t = s.peopleSplitFor ?: return
    val context = LocalContext.current
    val total = t.amount
    val people = remember(t.id) { mutableStateListOf(YOU) }
    val amounts = remember(t.id) { mutableStateMapOf<String, String>() }
    val shares = remember(t.id) { mutableStateMapOf<String, Int>() }
    var mode by remember(t.id) { mutableStateOf("eq") }
    var pop by remember(t.id) { mutableStateOf(false) }
    var showContacts by remember(t.id) { mutableStateOf(false) }
    val youLabel = stringResource(R.string.you_label)
    val recent = remember(s.rows, s.groups) {
        (s.rows.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } } +
            s.groups.values.flatten()).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(10)
    }
    val extra = remember(t.id) { mutableStateListOf<String>() }
    fun reset() { amounts.clear(); shares.clear() }
    fun addPerson(name: String) { if (name !in people) { people.add(name); reset() }; if (name !in recent && name !in extra) extra.add(name) }
    // Two friends with the same name are two people: the second becomes "Rahul 2", so neither is dropped from the bill.
    fun addMany(names: List<String>) {
        val seen = HashMap<String, Int>()
        names.forEach { n ->
            val k = seen.merge(n.trim().lowercase(), 1, Int::plus) ?: 1
            addPerson(if (k == 1) n else "$n $k")
        }
    }
    fun toggle(name: String) { if (name in people) people.remove(name) else people.add(name); reset() }
    val contactsAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) showContacts = true }
    if (showContacts) ContactsDialog(onPick = { addPerson(it); showContacts = false }, onDismiss = { showContacts = false },
        multi = true, recent = recent, onPickMany = { names -> addMany(names); showContacts = false })

    val n = people.size
    avNames = people.toList()
    // Equal split in whole paise; the odd paise go to the first person so it adds up exactly (₹100 in three: 33.34, 33.33, 33.33).
    val eqBase = Math.floor(total * 100 / n) / 100
    val eqFirst = Math.round((eqBase + (total - eqBase * n)) * 100) / 100.0
    fun shareOf(p: String): Int = shares[p] ?: 1
    val totalShares = people.sumOf { shareOf(it) }
    val part: Map<String, Double> = people.associateWith { p ->
        when (mode) {
            // A box you emptied counts as nothing, not as an equal share you can't see; one never touched starts at the equal split.
            "amt" -> if (p in amounts) amounts[p]?.toDoubleOrNull() ?: 0.0 else if (p == people.first()) eqFirst else eqBase
            "sh" -> Math.round(total * shareOf(p) / totalShares * 100) / 100.0
            else -> if (p == people.first()) eqFirst else eqBase
        }
    }.let { m ->
        // Shares: any rounding paisa goes to you, so it adds up.
        if (mode == "sh") m + (YOU to (m.getValue(YOU) + Math.round((total - m.values.sum()) * 100) / 100.0)) else m
    }
    val left = total - part.values.sum()
    val exact = kotlin.math.abs(left) < 0.005
    val ok = n >= 2 && part.values.all { it >= 0 } && (mode != "amt" || exact)
    val chosenGroup = s.groups.entries.firstOrNull { (_, m) -> m.isNotEmpty() && m.toSet() == people.filter { it != YOU }.toSet() }?.key
    fun label(p: String) = if (p == YOU) youLabel else niceName(p)

    Dialog(onDismissRequest = { s.peopleSplitFor = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                RvTopBar(stringResource(R.string.sb_title), { s.peopleSplitFor = null })
                // Who
                Column(Modifier.fillMaxWidth().rvCard().padding(16.dp)) {
                    CardHead {
                        Text(stringResource(R.string.sb_split_with), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(if (n == 1) "Just you so far" else stringResource(R.string.sb_n_people, n), color = ZColor.Muted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarStack(people.mapIndexed { i, p -> label(p) to i }, 36.dp)
                        Spacer(Modifier.width(8.dp))
                        val addLabel = stringResource(R.string.sb_add_people)
                        Box {
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { pop = !pop }.semantics { contentDescription = addLabel },
                                contentAlignment = Alignment.Center) {
                                val dash = ZColor.Muted
                                Box(Modifier.size(36.dp).drawBehind {
                                    drawRoundRect(dash, cornerRadius = CornerRadius(size.minDimension / 2),
                                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                                }, contentAlignment = Alignment.Center) { DuoIcon(DIc.Plus, 18.dp, ZColor.Ink) }
                            }
                            AddPeoplePopover(pop, onClose = { pop = false },
                                names = (extra + recent).distinct(), chosen = people,
                                indexOf = { p -> people.indexOf(p).takeIf { it >= 0 } ?: -1 },
                                onToggle = { toggle(it) },
                                onContacts = {
                                    pop = false
                                    if (PhoneContacts.granted(context)) showContacts = true
                                    else try { contactsAsk.launch(Manifest.permission.READ_CONTACTS) } catch (e: Exception) { CrashLog.warn("SplitBill.contacts", e) }
                                })
                        }
                    }
                }
                // The bill
                Row(Modifier.fillMaxWidth().rvCard().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(niceName(t.counterparty ?: t.category), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(if (t.date == Dates.today()) stringResource(R.string.sb_today_paid) else stringResource(R.string.sb_date_paid, prettyDate(t.date)),
                            color = ZColor.Muted, fontSize = 13.sp)
                    }
                    Num(moneyExact(total), 28, weight = FontWeight.Bold)
                }
                // How
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ZColor.Tile).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("eq" to R.string.sb_equally, "amt" to R.string.sb_amounts, "sh" to R.string.sb_shares).forEach { (k, l) ->
                        val on = mode == k
                        Box(Modifier.weight(1f).heightIn(min = 40.dp).then(if (on) Modifier.rvCard(8.dp) else Modifier.clip(RoundedCornerShape(8.dp)))
                            .clickable(role = Role.Tab) { mode = k; reset() }.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                            // Drawn smaller at large text rather than losing its last letter.
                            FitText(stringResource(l), if (on) ZColor.Ink else ZColor.Muted, 14.sp, fontWeight = FontWeight.SemiBold, minScale = 0.6f)
                        }
                    }
                }
                // Everyone's part
                Column(Modifier.fillMaxWidth().rvCard().padding(vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        when (mode) {
                            "eq" -> { Text(stringResource(R.string.sb_each_pays), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f)); Num(money(total / n)) }
                            "amt" -> {
                                Text(stringResource(if (exact) R.string.sb_all_assigned else if (left > 0) R.string.sb_left else R.string.sb_over),
                                    color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Num(money(kotlin.math.abs(left)), color = if (exact) ZColor.Ink else RvGold)
                            }
                            else -> { Text(stringResource(R.string.sb_total_shares), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Num(if (totalShares == 1) "1 share" else stringResource(R.string.sb_n_shares, totalShares)) }
                        }
                    }
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ShareBar(people.map { part.getValue(it) }, if (mode == "amt" && left > 0) left else 0.0)
                    }
                    people.forEachIndexed { i, p ->
                        val v = part.getValue(p)
                        if (i > 0) Box(Modifier.padding(start = 64.dp)) { RvDivider() }
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(label(p), i)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label(p), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = if (mode == "sh") shareOf(p).let { k -> if (k == 1) stringResource(R.string.sb_share_amt, k, money(v)) else stringResource(R.string.sb_shares_amt, k, money(v)) }
                                    else stringResource(R.string.sb_pct_of_bill, if (total > 0) Math.round(v / total * 100).toInt() else 0)
                                Text(sub, color = ZColor.Muted, fontSize = 12.sp, fontFamily = ZStyle.num)
                            }
                            when (mode) {
                                "amt" -> AmountField(amounts[p] ?: fmtPlain(Math.round(v * 100) / 100.0), bad = !exact && i == n - 1) { amounts[p] = moneyInput(it) }
                                "sh" -> Stepper(shareOf(p), onMinus = { shares[p] = (shareOf(p) - 1).coerceAtLeast(1) }, onPlus = { shares[p] = shareOf(p) + 1 })
                                else -> Num(money(v))
                            }
                        }
                    }
                }
            }
            // Splitting into categories (the older split) is a link here, so Split goes straight to this page as in the design.
            Text(stringResource(R.string.split_into_categories), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { s.peopleSplitFor = null; s.splitFor = t }.heightIn(min = 48.dp).wrapContentHeight())
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                RvPrimaryButton(stringResource(R.string.sb_split_btn, money(total)), ok) {
                    val saved = t
                    s.savePeopleSplit(t, part.getValue(YOU), people.filter { it != YOU }.map { it to part.getValue(it) }, chosenGroup)
                    s.peopleSplitFor = null
                    s.paidBackFor = saved
                }
            }
        }
    }
}

@Composable private fun AddPeoplePopover(open: Boolean, onClose: () -> Unit, names: List<String>, chosen: List<String>,
                                         indexOf: (String) -> Int, onToggle: (String) -> Unit, onContacts: () -> Unit) {
    val vis = remember { MutableTransitionState(false) }
    vis.targetState = open
    if (!vis.currentState && !vis.targetState) return
    // Opens under the +, kept 16dp inside the screen on both sides, however narrow the phone.
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.roundToPx() }
    val place = remember(margin) { object : androidx.compose.ui.window.PopupPositionProvider {
        override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                                       layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): IntOffset {
            val x = anchorBounds.left.coerceAtMost(windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
            return IntOffset(x, anchorBounds.bottom + margin / 4)
        }
    } }
    Popup(popupPositionProvider = place, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        AnimatedVisibility(vis,
            enter = scaleIn(tween(200, easing = LinearOutSlowInEasing), initialScale = 0.85f, transformOrigin = TransformOrigin(0f, 0f)) + fadeIn(tween(200)),
            exit = scaleOut(tween(150), targetScale = 0.9f, transformOrigin = TransformOrigin(0f, 0f)) + fadeOut(tween(150))) {
            Column(Modifier.widthIn(min = 240.dp, max = 300.dp)
                .shadow(if (ZTheme.dark) 0.dp else 12.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x29141414), spotColor = Color(0x29141414))
                .clip(RoundedCornerShape(16.dp)).background(if (ZTheme.dark) ZColor.Tile else ZColor.Card).padding(vertical = 8.dp)) {
                Text(stringResource(R.string.sb_add_people), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (names.isEmpty()) Text(stringResource(R.string.sb_no_people), color = ZColor.Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    names.forEach { p ->
                        val on = p in chosen
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(niceName(p), 1, 28.dp, byName = true)
                            Spacer(Modifier.width(12.dp))
                            Text(niceName(p), color = ZColor.Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onToggle(p) }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) ZColor.Tile else RvPrimary).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    Text(stringResource(if (on) R.string.sb_remove else R.string.sb_add), color = if (on) ZColor.Ink else RvOnPrimary,
                                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                RvDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onContacts).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    DuoIcon(DIc.UsersThree, 20.dp, ZColor.Ink)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.sb_pick_contacts), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable private fun AmountField(value: String, bad: Boolean, onChange: (String) -> Unit) {
    Row(Modifier.width(112.dp).height(48.dp).clip(RoundedCornerShape(12.dp)).background(ZColor.Tile)
        .border(if (bad) 1.5.dp else 0.dp, if (bad) RvGold else Color.Transparent, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("₹", color = ZColor.Muted, fontSize = 15.sp)
        Spacer(Modifier.width(4.dp))
        BasicTextField(value, onChange, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num, textAlign = TextAlign.End),
            cursorBrush = SolidColor(ZColor.Ink), modifier = Modifier.weight(1f))
    }
}

@Composable private fun Stepper(v: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    val less = stringResource(R.string.sb_fewer); val more = stringResource(R.string.sb_more)
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(ZColor.Tile), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable(enabled = v > 1, role = Role.Button, onClick = onMinus).semantics { contentDescription = less }, contentAlignment = Alignment.Center) {
            Text("−", color = if (v > 1) ZColor.Ink else ZColor.Muted, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Num("$v", modifier = Modifier.widthIn(min = 16.dp))
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onPlus).semantics { contentDescription = more }, contentAlignment = Alignment.Center) {
            Text("+", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable private fun Num(text: String, modifier: Modifier) =
    Text(text, fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = modifier)

// ---------------- Who paid back ----------------

/** One person's part of a split and whether it has come back. */
private class Owed(val name: String, val amount: Double, val paid: Boolean, val left: Double, val `when`: String?)

// Repayments are kept per person, not per payment, so they are counted against that person's lent shares oldest first:
// a share is paid once the repayments reach it.
private fun owedFor(s: AppState, base: String): Pair<List<Owed>, Double> {
    val parts = s.rows.filter { it.id.substringBefore('#') == base && it.id.contains('#') }
    val yours = parts.filter { it.kind != Kind.LENT }.sumOf { it.amount }
    val list = parts.filter { it.kind == Kind.LENT }.map { r ->
        val who = r.counterparty?.takeIf { it.isNotBlank() } ?: "Someone"
        val key = who.lowercase().trim()
        var pool = s.repaid[key] ?: 0.0
        var left = r.amount
        for (o in s.rows.filter { it.kind == Kind.LENT && (it.counterparty ?: "Someone").lowercase().trim() == key }.sortedWith(compareBy({ it.date }, { it.ms }, { it.id }))) {
            val take = minOf(pool, o.amount); pool -= take
            if (o.id == r.id) { left = o.amount - take; break }
        }
        val last = s.repayLog.lastOrNull { it.key == key && it.amount > 0 }?.date
        Owed(who, r.amount, left < 0.5, left.coerceAtLeast(0.0), last)
    }
    return list to yours
}

@Composable internal fun PaidBackDialog(s: AppState) {
    val t = s.paidBackFor ?: return
    val context = LocalContext.current
    val base = t.id.substringBefore('#')
    val payee = niceName(t.counterparty ?: t.category)
    val (owed, yours) = remember(s.rows, s.repaid, s.repayLog, base) { owedFor(s, base) }
    val sent = remember(base) { mutableStateMapOf<String, Boolean>() }
    var snack by remember(base) { mutableStateOf<String?>(null) }
    var marking by remember(base) { mutableStateOf<String?>(null) }
    LaunchedEffect(snack) { if (snack != null) { kotlinx.coroutines.delay(4000); snack = null } }
    val paidN = owed.count { it.paid }
    val all = owed.sumOf { it.amount }
    val got = owed.sumOf { it.amount - it.left }

    Dialog(onDismissRequest = { s.paidBackFor = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Box(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                RvTopBar(payee, { s.paidBackFor = null })
                Column(Modifier.fillMaxWidth().rvCard().padding(16.dp)) {
                    CardHead {
                        Text(stringResource(R.string.pb_title), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        // Green only once someone has paid: "0 of 2 paid" is not done.
                        Text(stringResource(R.string.pb_n_of_m, paidN, owed.size), color = if (paidN > 0) InGreen else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Num(money(got), 36)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.pb_x_of_y, money(all)), color = ZColor.Muted, fontSize = 15.sp, fontFamily = ZStyle.num,
                            modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    val frac by animateFloatAsState(if (all > 0) (got / all).toFloat().coerceIn(0f, 1f) else 0f, tween(300), label = "pb")
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Tile)) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(RvGold))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarStack(owed.mapIndexed { i, o -> niceName(o.name) to i + 1 }, 28.dp, byName = true)
                        Spacer(Modifier.width(12.dp))
                        val waiting = owed.filter { !it.paid }
                        Text(if (waiting.isEmpty()) stringResource(R.string.pb_all_paid) else stringResource(R.string.pb_waiting_on, waiting.joinToString(", ") { niceName(it.name) }),
                            color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.fillMaxWidth().rvCard().padding(vertical = 8.dp)) {
                    owed.forEachIndexed { i, o ->
                        val name = niceName(o.name)
                        Column {
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = !o.paid) { marking = if (marking == o.name) null else o.name }
                                .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(name, i + 1, byName = true)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (o.paid) (o.`when`?.let { stringResource(R.string.pb_paid_when, if (it == Dates.today()) stringResource(R.string.today) else prettyDate(it)) } ?: stringResource(R.string.pb_paid))
                                        else stringResource(R.string.pb_not_paid) + " · " + money(o.left),
                                        color = if (o.paid) ZColor.Income else ZColor.Muted, fontSize = 12.sp, fontFamily = ZStyle.num)
                                }
                                when {
                                    o.paid -> Num(money(o.amount))
                                    sent[o.name] == true -> Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        DuoIcon(DIc.Check, 14.dp, ZColor.Muted); Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.pb_sent), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    else -> {
                                        val msg = stringResource(R.string.pb_message, name, payee, money(o.left))
                                        val toast = stringResource(R.string.pb_sent_to, name)
                                        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) {
                                            try {
                                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), null)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                sent[o.name] = true; snack = toast
                                            } catch (e: Exception) { CrashLog.warn("PaidBack.remind", e) }
                                        }, contentAlignment = Alignment.Center) {
                                            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(RvPrimary).padding(horizontal = 16.dp, vertical = 8.dp)) {
                                                Text(stringResource(R.string.pb_remind), color = RvOnPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                            if (marking == o.name && !o.paid) Box(Modifier.padding(start = 64.dp, end = 16.dp, bottom = 8.dp)) {
                                RvSecondaryButton(stringResource(R.string.pb_mark_paid), DIc.Check) {
                                    val key = o.name.lowercase().trim()
                                    s.setRepayment(key, (s.repaid[key] ?: 0.0) + o.left)
                                    marking = null
                                }
                            }
                        }
                        RvDivider()
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(stringResource(R.string.you_label), 0)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.pb_your_share), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.pb_counted), color = ZColor.Muted, fontSize = 12.sp)
                        }
                        Num(money(yours))
                    }
                }
            }
            AnimatedVisibility(snack != null, Modifier.align(Alignment.BottomCenter).padding(16.dp),
                enter = fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(150))) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).shadow(6.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
                    .background(RvPrimary).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(snack ?: "", color = RvOnPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.heightIn(min = 48.dp).clickable { sent.clear(); snack = null }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.pb_undo), color = RvGold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
