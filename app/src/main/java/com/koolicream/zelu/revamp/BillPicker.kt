package com.koolicream.zelu

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/* Recurring bills picker (mock: Bills "No SMS: first day"). Shown when there are no bills and SMS reading is off. */


private object PhP {
    val Lightning by lazy { PhIcon(phVec("PkLightningT", "M96,240l16-80L48,136,160,16,144,96l64,24Z"), phVec("PkLightningL", "M215.79,118.17a8,8,0,0,0-5-5.66L153.18,90.9l14.66-73.33a8,8,0,0,0-13.69-7l-112,120a8,8,0,0,0,3,13l57.63,21.61L88.16,238.43a8,8,0,0,0,13.69,7l112-120A8,8,0,0,0,215.79,118.17ZM109.37,214l10.47-52.38a8,8,0,0,0-5-9.06L62,132.71l84.62-90.66L136.16,94.43a8,8,0,0,0,5,9.06l52.8,19.8Z")) }
    val User by lazy { PhIcon(phVec("PkUserT", "M192,96a64,64,0,1,1-64-64A64,64,0,0,1,192,96Z"), phVec("PkUserL", "M230.92,212c-15.23-26.33-38.7-45.21-66.09-54.16a72,72,0,1,0-73.66,0C63.78,166.78,40.31,185.66,25.08,212a8,8,0,1,0,13.85,8c18.84-32.56,52.14-52,89.07-52s70.23,19.44,89.07,52a8,8,0,1,0,13.85-8ZM72,96a56,56,0,1,1,56,56A56.06,56.06,0,0,1,72,96Z")) }
    val Flame by lazy { PhIcon(phVec("PkFlameT", "M208,144A80,80,0,0,1,130.06,224,40,40,0,0,0,168,184c0-40-40-64-40-64s-40,24-40,64A40,40,0,0,0,125.94,224,80,80,0,0,1,48,144c0-72,80-120,80-120S208,72,208,144Z"), phVec("PkFlameL", "M173.79,51.48a221.25,221.25,0,0,0-41.67-34.34,8,8,0,0,0-8.24,0A221.25,221.25,0,0,0,82.21,51.48C54.59,80.48,40,112.47,40,144a88,88,0,0,0,176,0C216,112.47,201.41,80.48,173.79,51.48ZM96,184c0-27.67,22.53-47.28,32-54.3,9.48,7,32,26.63,32,54.3a32,32,0,0,1-64,0Zm77.27,15.93A47.8,47.8,0,0,0,176,184c0-44-42.09-69.79-43.88-70.86a8,8,0,0,0-8.24,0C122.09,114.21,80,140,80,184a47.8,47.8,0,0,0,2.73,15.93A71.88,71.88,0,0,1,56,144c0-34.41,20.4-63.15,37.52-81.19A216.21,216.21,0,0,1,128,33.54a215.77,215.77,0,0,1,34.48,29.27C193.49,95.5,200,125,200,144A71.88,71.88,0,0,1,173.27,199.93Z")) }
    val Buildings by lazy { PhIcon(phVec("PkBuildingsT", "M136,32V216H40V85.35a8,8,0,0,1,3.56-6.66l80-53.33A8,8,0,0,1,136,32Z"), phVec("PkBuildingsL", "M240,208H224V96a16,16,0,0,0-16-16H144V32a16,16,0,0,0-24.88-13.32L39.12,72A16,16,0,0,0,32,85.34V208H16a8,8,0,0,0,0,16H240a8,8,0,0,0,0-16ZM208,96V208H144V96ZM48,85.34,128,32V208H48ZM112,112v16a8,8,0,0,1-16,0V112a8,8,0,1,1,16,0Zm-32,0v16a8,8,0,0,1-16,0V112a8,8,0,1,1,16,0Zm0,56v16a8,8,0,0,1-16,0V168a8,8,0,0,1,16,0Zm32,0v16a8,8,0,0,1-16,0V168a8,8,0,0,1,16,0Z")) }
}

/** A bill you can pick: its own logo (pay_*.png) or a Phosphor icon. */
private class PkItem(val name: String, val logo: Int?, val icon: PhIcon?)

private fun pkGroups(): List<Pair<String, List<PkItem>>> {
    fun l(n: String, r: Int) = PkItem(n, r, null)
    fun i(n: String, ic: PhIcon) = PkItem(n, null, ic)
    return listOf(
        "Watch" to listOf(l("JioHotstar", R.drawable.pay_jiohotstar), l("Prime Video", R.drawable.pay_primevideo), l("Sony LIV", R.drawable.pay_sonyliv), l("ZEE5", R.drawable.pay_zee5)),
        "AI & work" to listOf(l("ChatGPT", R.drawable.pay_openai), l("Claude", R.drawable.pay_claude), l("Google Play", R.drawable.pay_googleplay)),
        "Phone & internet" to listOf(l("Jio", R.drawable.pay_jio), l("Airtel", R.drawable.pay_airtel), l("Vi", R.drawable.pay_vi), l("BSNL", R.drawable.pay_bsnl), i("Broadband", PhMore.WifiHigh)),
        "Home" to listOf(i("Rent", PhMore.House), i("Electricity", PhP.Lightning), i("Cooking gas", PhP.Flame), i("House help", PhP.User), i("Society", PhP.Buildings), i("Milk", PhMore.Drop)),
        "Health" to listOf(i("Gym", PhMore.Barbell), l("Cult.fit", R.drawable.pay_cultfit), i("Insurance", PhMore.ShieldCheck)),
        "Money" to listOf(i("EMI", PhMore.Bank), i("SIP", PhMore.TrendUp), i("School fees", PhMore.GraduationCap)))
}
private val PK_TOP = listOf("Sony LIV", "JioHotstar", "Prime Video", "ChatGPT", "Jio", "Airtel", "Vi", "Cult.fit", "Rent", "Electricity", "EMI", "Insurance")

@Composable private fun PkIcon(icon: PhIcon, size: Int) = Box(Modifier.size(size.dp)) {
    Icon(icon.tone, null, tint = InGold.copy(alpha = 0.3f), modifier = Modifier.size(size.dp)); Icon(icon.line, null, tint = InGold, modifier = Modifier.size(size.dp))
}

// The logo fills its rounded tile, as the design has it, with a thin 8% edge so a white logo doesn't melt into a white card.
// ZEE5's file is only part of its ring, so it is drawn as its wordmark on its purple instead.
@Composable private fun PkMark(p: PkItem, size: Int) =
    Box(Modifier.size(size.dp).clip(zRound((size * 0.28f).dp)).background(if (p.name == "ZEE5") Color(0xFF8230C6) else if (p.logo != null) Color.White else InGold.copy(alpha = 0.14f))
        .border(1.dp, ZColor.Ink.copy(alpha = 0.08f), zRound((size * 0.28f).dp)), contentAlignment = Alignment.Center) {
        if (p.name == "ZEE5") Text("ZEE5", color = Color.White, fontSize = (size / 4).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        else if (p.logo != null) Image(painterResource(p.logo), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else PkIcon(p.icon ?: PhMore.Receipt, size * 5 / 9)
    }

/** The page's one main action: ink, 48dp, as on Bills. Faded and inert until [enabled]. */
@Composable private fun InkButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink.copy(alpha = if (enabled) 1f else 0.35f))
        .clickable(enabled = enabled) { onClick() }.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = ZColor.Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)
    }

/** "monthly on the 29th", "weekly from the 29th", "yearly on 29 Dec", "once on the 29th". */
private fun howOften(r: Reminder): String {
    val d = r.dueDate.substring(8, 10).toInt()
    return when {
        r.raw.endsWith("every week") -> "weekly from the " + dayTh(d)
        r.raw.endsWith("every year") -> "yearly on " + prettyDay(r.dueDate)
        r.recurring -> "monthly on the " + dayTh(d)
        else -> "once on the " + dayTh(d)
    }
}

@Composable private fun PkGrid(items: List<PkItem>, onPick: (PkItem) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { p ->
                    Column(Modifier.weight(1f).clip(zRound(12.dp)).clickable { onPick(p) }.buttonLabel(p.name).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        PkMark(p, 60)
                        Text(p.name, color = ZColor.Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun dayTh(d: Int) = "$d" + ordinal(d)

/** Next date with this day of month, from today (clamped to short months). */
private fun nextDue(day: Int): String {
    val t = java.time.LocalDate.now()
    fun on(ym: java.time.YearMonth) = ym.atDay(day.coerceAtMost(ym.lengthOfMonth()))
    val here = on(java.time.YearMonth.from(t))
    return (if (here.isBefore(t)) on(java.time.YearMonth.from(t).plusMonths(1)) else here).toString()
}

/** The picker page: title, bills added so far, the top 12, See all, and the SMS link. */
@Composable internal fun BillPicker(s: AppState, added: List<Reminder>, onSave: (String, Double, String, String) -> Unit, onAskSms: (() -> Unit)?, onDone: () -> Unit) {
    val groups = remember { pkGroups() }
    val all = remember { groups.flatMap { it.second } }
    var sel by remember { mutableStateOf<PkItem?>(null) }
    var seeAll by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("What do you pay every month?", color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("Tap one. Zelu reminds you the day before it's due.", color = ZColor.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
        }
        if (added.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 16.dp).zCard(zRound(20.dp))) {
            added.forEachIndexed { i, r ->
                // A thin line between bills, as in the design.
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(ZColor.Ink.copy(alpha = 0.07f)))
                // The details go on a line of their own, so a long name keeps its letters.
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(dueName(r), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(money(r.amount) + " · " + howOften(r), color = ZColor.Muted, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        PkGrid(PK_TOP.mapNotNull { n -> all.firstOrNull { it.name == n } }) { sel = it }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink.copy(alpha = 0.08f)).clickable { seeAll = true },
            contentAlignment = Alignment.Center) { Text("See all, or add your own", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            if (onAskSms != null) Text("Or let Zelu find them in bank SMS", color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).clickable { onAskSms() }.padding(horizontal = 8.dp, vertical = 15.dp))
            if (added.isNotEmpty()) Text("Done", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).clickable { onDone() }.padding(horizontal = 8.dp, vertical = 15.dp))
        }
    }
    if (seeAll) PkAll(groups, onClose = { seeAll = false }) { sel = it }
    sel?.let { p -> PkAddSheet(s, p, onClose = { sel = null }) { n, a, d, r -> onSave(n, a, d, r); sel = null; seeAll = false } }
}

/** Full-screen list: search, every group, Add your own. */
@Composable private fun PkAll(groups: List<Pair<String, List<PkItem>>>, onClose: () -> Unit, onPick: (PkItem) -> Unit) {
    var q by remember { mutableStateOf("") }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(PhMore.CaretLeft, "Back", true, onClose)
                Text("All bills", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
            // A magnifier in a grey box, as the design's search.
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink.copy(alpha = 0.06f)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DuoIcon(PaySearchIcon, 20.dp, ZColor.Muted)
                Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (q.isEmpty()) Text("Netflix, rent, gym", color = ZColor.Muted, fontSize = 15.sp)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = SolidColor(ZColor.Ink),
                        modifier = Modifier.fillMaxWidth())
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                var any = false
                groups.forEach { (g, items) ->
                    val shown = items.filter { it.name.contains(q.trim(), ignoreCase = true) }
                    if (shown.isNotEmpty()) {
                        any = true
                        Text(g, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
                        PkGrid(shown, onPick)
                    }
                }
                // Nothing matched: say so, and point at Add your own, instead of a blank page.
                if (!any) Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No bill called \"${q.trim()}\"", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Add it as your own below.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
            InkButton(if (q.isBlank()) "Add your own" else "Add \"${q.trim()}\"", true, Modifier.padding(vertical = 16.dp)) { onPick(PkItem(q.trim().ifEmpty { "New bill" }, null, PhMore.Receipt)) }
        }
    }
}

/** Amount keypad + "Every month on the 29th, from Cash." where each underlined part swaps the keypad for a chooser. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun PkAddSheet(s: AppState, p: PkItem, onClose: () -> Unit, onSave: (String, Double, String, String) -> Unit) {
    val ctx = LocalContext.current
    var amt by remember { mutableStateOf("") }
    var day by remember { mutableIntStateOf(java.time.LocalDate.now().dayOfMonth) }
    var freq by remember { mutableStateOf("Every month") }
    var from by remember { mutableStateOf("Cash") }
    var edit by remember { mutableStateOf<Char?>(null) }
    var name by remember { mutableStateOf(p.name) }
    val custom = p.logo == null && p.icon == PhMore.Receipt
    val accounts = remember(s.rows) {
        val hidden = Storage.hiddenAccounts(ctx)
        listOf("Cash") + s.rows.map { it.account }.filter { it.isNotBlank() && it !in hidden }.distinct().take(6).map { a ->
            niceName(a.trim().split(" ").first()) + a.filter { it.isDigit() }.takeLast(4).let { if (it.isEmpty()) "" else " ··$it" } }.distinct()
    }
    // The sheet is the page's grey, so the white Back circle and the white choosers stand out on it.
    ZSheet(onClose, color = ZColor.Paper) {
        // Scrolls when it doesn't fit (a small phone, large text), so the Add button can always be reached.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(PhMore.CaretLeft, "Back", true, onClose)
                Spacer(Modifier.size(8.dp)); PkMark(p, 36)
                if (custom) BasicTextField(name, { name = it.take(30) }, singleLine = true, cursorBrush = SolidColor(ZColor.Ink),
                    textStyle = TextStyle(color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 8.dp).weight(1f))
                else Text(p.name, color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
            // An empty amount is a pale ₹0, so it doesn't read as already typed.
            Text("₹" + (amt.toLongOrNull()?.let { money(it.toDouble()).removePrefix("₹") } ?: "0"), color = if (amt.isEmpty()) ZColor.Ink.copy(alpha = 0.28f) else ZColor.Ink,
                fontSize = 56.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num, letterSpacing = (-1.6).sp, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
            // The sentence wraps onto a second line when it doesn't fit (a bank picked, a narrow phone, large text).
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalArrangement = Arrangement.Center) {
                // The gold line sits under the words, not through them (the text's own box ends at the bottom of the letters).
                @Composable fun U(t: String, k: Char) = Text(t, color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(8.dp)).clickable { edit = if (edit == k) null else k }.padding(vertical = 12.dp, horizontal = 2.dp)
                        .drawBehind { drawLine(InGold, Offset(0f, size.height + 2.dp.toPx()), Offset(size.width, size.height + 2.dp.toPx()), 2.dp.toPx()) })
                @Composable fun P(t: String) = Text(t, color = ZColor.Muted, fontSize = 22.sp, modifier = Modifier.padding(vertical = 12.dp))
                U(freq, 'f'); P(" on "); U("the " + dayTh(day), 'd'); P(", from "); U(from, 'a'); P(".")
            }
            Text("Zelu reminds you the day before. Nothing is added until you say you paid.", color = ZColor.Muted, fontSize = 12.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp))
            when (edit) {
                'f' -> PkSeg(listOf("Every week" to "Weekly", "Every month" to "Monthly", "Every year" to "Yearly", "Once" to "Once"), freq) { freq = it; edit = null }
                'd' -> {
                    // Opens around the picked day (a lazy row starts there, so the 29th is in view, not off the right edge).
                    val st = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (day - 3).coerceAtLeast(0))
                    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(), state = st, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(31) { i ->
                            val d = i + 1
                            // The picked day in the text colour with the page colour on it: near-black in light, near-white in dark.
                            Box(Modifier.size(48.dp).clip(CircleShape).background(if (d == day) ZColor.Ink else ZColor.Card).choice(d == day) { day = d; edit = null },
                                contentAlignment = Alignment.Center) { Text("$d", color = if (d == day) ZColor.Paper else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                'a' -> Column(Modifier.fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Card)) {
                    accounts.forEach { a ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).choice(a == from) { from = a; edit = null }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (a == from) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            if (a == from) Box(Modifier.size(8.dp).clip(CircleShape).background(InGold))
                        }
                    }
                }
                // Bare numbers, as the design's keypad: no boxes, 24sp, 4dp apart.
                else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("123", "456", "789", " 0<").forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            r.forEach { k ->
                                Box(Modifier.weight(1f).height(52.dp).clip(zRound(14.dp)).then(if (k == ' ') Modifier else Modifier.clickable {
                                    amt = if (k == '<') amt.dropLast(1) else (amt + k).trimStart('0').take(7)
                                }.buttonLabel(if (k == '<') "Delete" else "$k")), contentAlignment = Alignment.Center) {
                                    if (k != ' ') Text(if (k == '<') "⌫" else "$k", color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
            val a = amt.toDoubleOrNull() ?: 0.0
            val label = if (custom) name.trim().ifEmpty { "New bill" } else p.name
            InkButton("Add $label", a > 0, Modifier.padding(top = 16.dp)) {
                onSave(label, a, nextDue(day), when (freq) { "Every week" -> "week"; "Every year" -> "year"; "Once" -> "once"; else -> "month" })
            }
        }
    }
}

@Composable private fun PkSeg(opts: List<Pair<String, String>>, on: String, pick: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Ink.copy(alpha = 0.06f)).padding(4.dp)) {
        opts.forEach { (k, v) ->
            Box(Modifier.weight(1f).height(48.dp).clip(zRound(10.dp)).background(if (k == on) ZColor.Card else Color.Transparent).choice(k == on) { pick(k) },
                contentAlignment = Alignment.Center) { Text(v, color = if (k == on) ZColor.Ink else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

