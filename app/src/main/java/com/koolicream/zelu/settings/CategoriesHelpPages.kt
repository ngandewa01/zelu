package com.koolicream.zelu

// 7. Categories: the counter, a channel row for each category with a switch to leave it out, income, and the names Zelu
// learned. 8. Help: the printed plate with the version, and keys for the guide, a problem report and the privacy policy.
// Also the sheets these pages and Backup open: password, add a category, report, and the erase confirm.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================ 7. Categories ============================

@Composable internal fun ColumnScope.CategoriesPage(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = LocalContext.current
    val cats = remember(ui.tick, s.rows, s.catOff, CustomCats.map) { spendCategories(s) }
    val inc = remember(ui.tick, s.rows, IncomeCats.custom) { incomeCategories(s) }
    val on = cats.count { it.first !in s.catOff }
    fun flip(cat: String, counts: Boolean) {
        s.catOff = if (counts) s.catOff - cat else s.catOff + cat
        s.scope.launch {
            withContext(Dispatchers.IO) { Storage.setCategoryCounts(s.context, cat, counts) }
            s.catOff = withContext(Dispatchers.IO) { Storage.categoriesOff(s.context) }
            s.refreshRows()
        }
    }
    DeckBody {
        DeckSec(first = true, top = 16.dp) {
            Row(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).drawBehind {
                drawRoundRect(c.acc, Offset(12.dp.toPx(), size.height - 11.dp.toPx()), Size(size.width - 24.dp.toPx(), 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T("${cats.size + inc.size}", figStyle(44f), lines = 1)
                T("$on count as spending, ${inc.size} income", dt(14f), c.ink2, Modifier.padding(bottom = 4.dp))
            }
        }
        DeckSec {
            LegendRow("Spending", right = "Switch off to leave out")
            cats.forEachIndexed { i, (cat, n) ->
                val counts = cat !in s.catOff
                val out by animateFloatAsState(if (counts) 0f else 1f, tween(160), label = "out")
                Row(Modifier.fillMaxWidth().then(if (i > 0) Modifier.drawTopLine(c.line) else Modifier).heightIn(min = 56.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Counter("$n")
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        T(catName(cat), dt(15f, FontWeight.SemiBold, line = 1.25f), if (counts) c.ink else c.ink2, Modifier.weight(1f, fill = false), lines = 1)
                        T("Left out", dt(12f, FontWeight.SemiBold), c.ink2, Modifier.padding(start = 8.dp).graphicsLayer { alpha = out }, lines = 1)
                    }
                    SlideSwitch(counts, catName(cat) + " counts as spending") { flip(cat, it) }
                }
            }
        }
        if (inc.isNotEmpty()) DeckSec {
            LegendRow("Income")
            inc.forEachIndexed { i, (cat, n) ->
                Row(Modifier.fillMaxWidth().then(if (i > 0) Modifier.drawTopLine(c.line) else Modifier).heightIn(min = 56.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Counter("$n"); T(catName(cat), dt(15f, FontWeight.SemiBold, line = 1.25f), modifier = Modifier.weight(1f), lines = 1)
                }
            }
        }
        DeckSec(top = 16.dp) {
            PushKey({ ui.sheet = "addcat" }, Modifier.testTag("cats-add")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { LineIcon(LineIcons.PLUS, c.ink, size = 20.dp); KeyText("Add a category") }
            }
        }
    }
    DeckBody(Modifier.padding(top = 16.dp)) {
        DeckSec(first = true, top = 16.dp) {
            LegendRow("Names Zelu learned", minH = 24.dp)
            T("Rename a payment once and Zelu uses it for the same payee.", dt(13f), c.ink2, Modifier.padding(top = 4.dp))
            var names by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
            LaunchedEffect(ui.tick) { names = withContext(Dispatchers.IO) { Storage.aliases(s.context).entries.sortedBy { it.value.lowercase() }.map { it.key to it.value } } }
            Column(Modifier.padding(top = 4.dp)) {
                val list = names.orEmpty()
                if (names != null && list.isEmpty()) T("No learned names yet.", dt(14f, line = 1.45f), c.ink2, Modifier.padding(vertical = 12.dp))
                list.forEachIndexed { i, (raw, to) ->
                    val cat = s.rows.firstOrNull { it.counterparty == to }?.category
                    Row(Modifier.fillMaxWidth().then(if (i > 0) Modifier.drawTopLine(c.line) else Modifier).heightIn(min = 64.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            T(raw.uppercase(), dt(13f, stretch = 90, print = true), c.ink2, lines = 1)
                            T(to + (if (cat != null) ", " + catName(cat) else ""), dt(15f, FontWeight.SemiBold), modifier = Modifier.padding(top = 2.dp), lines = 1)
                        }
                        TextKey("Forget", {
                            s.scope.launch {
                                withContext(Dispatchers.IO) { Storage.setAlias(s.context, raw, raw) }
                                names = names?.filter { it.first != raw }; s.refreshRows()
                                ui.say("Zelu forgot $to", undo = { s.scope.launch { withContext(Dispatchers.IO) { Storage.setAlias(s.context, raw, to) }; s.refreshRows(); ui.refresh() } })
                            }
                        })
                    }
                }
            }
        }
    }
}

// ============================ 8. Help ============================

@Composable internal fun ColumnScope.HelpPage(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = LocalContext.current
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (_: Exception) { "" } }
    val crashAt = remember { CrashLog.lastAt(s.context) }
    var taps by remember { mutableIntStateOf(0) }; var lastTap by remember { mutableLongStateOf(0L) }
    DeckBody {
        DeckSec(first = true, top = 0.dp, bottom = 0.dp) {
            Column(Modifier.padding(vertical = 16.dp).fillMaxWidth().border(1.5.dp, c.line2, RoundedCornerShape(16.dp)).padding(4.dp).border(1.dp, c.line, RoundedCornerShape(12.dp))
                .padding(12.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T("zelu", dt(32f, FontWeight.SemiBold, 120, line = 1f, spacing = -0.01f), lines = 1)
                    Box(Modifier.padding(bottom = 5.dp).size(8.dp).clip(CircleShape).background(c.ink))
                }
                Row(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(6.dp)).press(0.99f) {
                    // Ten quick taps on the version show sample data (for Play's reviewers and screenshots).
                    val now = System.currentTimeMillis(); taps = if (now - lastTap < 3000) taps + 1 else 1; lastTap = now
                    if (!Demo.on && taps >= 10) { taps = 0; s.settingsOpen = false; Demo.set(ctx, true); android.widget.Toast.makeText(ctx, ctx.getString(R.string.showing_sample_data_menu_help), android.widget.Toast.LENGTH_LONG).show() }
                    else if (!Demo.on && taps >= 7) ui.say("${10 - taps} more taps for sample data")
                }, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    T("Version", dt(13f, stretch = 90, print = true), c.ink2)
                    T(version, dt(13f, FontWeight.SemiBold, 90, print = true))
                }
            }
        }
        DeckSec(top = 16.dp) {
            Tray {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PushKey({ s.helpOpen = true }, kind = KeyKind.TALL) { TallKeyBody("How Zelu works", "Where payments come from, and how months count", icon = "M4 5h6a2 2 0 0 1 2 2v13a2 2 0 0 0-2-2H4zM20 5h-6a2 2 0 0 0-2 2v13a2 2 0 0 1 2-2h6z") }
                    PushKey({ ui.sheet = "report" }, kind = KeyKind.TALL, modifier = Modifier.testTag("help-report")) {
                        TallKeyBody("Report a problem", if (crashAt > 0) "Includes the last crash, " + dayMonth(Dates.fmtMs(crashAt)) else "Tell us what went wrong", icon = "M5 21V4M5 4h11l-2 4 2 4H5",
                            end = { Lamp(c.acc) })
                    }
                    PushKey({ s.privacyOpen = true }, kind = KeyKind.TALL) { TallKeyBody("Privacy policy", "What Zelu reads and keeps", icon = LineIcons.SHIELD) }
                }
            }
        }
    }
}


// ============================ sheets ============================

@Composable internal fun PasswordSheet(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = LocalContext.current
    val first = !Backup.hasPassword(s.context)
    var a by remember(ui.sheet) { mutableStateOf("") }
    var b by remember(ui.sheet) { mutableStateOf("") }
    val min = BackupCrypto.MIN_PASSWORD
    val err = when { a.isNotEmpty() && a.length < min -> (min - a.length).let { "$it more character" + if (it > 1) "s" else "" }; b.isNotEmpty() && a != b -> "These don't match yet"; else -> "" }
    DeckField("Password", a, { a = it }, password = true, tag = "pw-1")
    DeckField("Type it again", b, { b = it }, password = true, tag = "pw-2")
    T(err, dt(13f, FontWeight.SemiBold), c.warn, Modifier.heightIn(min = 18.dp))
    T("Zelu can't recover it, so keep it somewhere safe.", dt(14f, line = 1.45f), c.ink2, Modifier.offset(y = (-12).dp))
    InkPill(if (first) "Save and back up" else "Save", {
        Backup.setPassword(ctx, a)
        ui.sheet = null
        if (first) s.backupNow()
        s.scope.launch { delay(900); ui.refresh() }
        ui.say(if (first) "Password saved. Backing up now" else "Password changed")
    }, enabled = a.length >= min && a == b)
}

@Composable internal fun AddCategorySheet(s: AppState, ui: DeckUi) {
    val ctx = LocalContext.current; val c = deck
    var name by remember(ui.sheet) { mutableStateOf("") }
    var kind by remember(ui.sheet) { mutableIntStateOf(0) }
    var icon by remember(ui.sheet) { mutableStateOf("cart") }
    var hue by remember(ui.sheet) { mutableStateOf<Long?>(null) }
    var more by remember(ui.sheet) { mutableStateOf(false) }
    val kept = hue ?: CatHues.first(name.ifBlank { "Pets" })
    // The tile as it will look everywhere, beside its name.
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (kind == 0) CatTile(icon, CatHues.shown(kept, c.dark), 48.dp, Modifier.testTag("cat-preview"))
        Box(Modifier.weight(1f)) { DeckField("Name", name, { name = it.take(30) }, placeholder = "Pets", words = true, tag = "cat-name") }
    }
    SlideSelect(listOf("Spending", "Income"), kind, "Kind", onSelect = { kind = it })
    if (kind == 0) {
        Column {
            T("Colour", dt(13f, FontWeight.SemiBold), c.ink2, Modifier.padding(bottom = 4.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                CatHues.all.forEach { (light, _, said) -> val on = kept == light
                    Box(Modifier.size(48.dp).clip(CircleShape).press(0.92f, role = androidx.compose.ui.semantics.Role.RadioButton, label = said) { hue = light }
                        .semantics { selected = on; contentDescription = said }.testTag("cat-hue-$said"), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(36.dp).then(if (on) Modifier.border(2.dp, c.ink, CircleShape).padding(4.dp) else Modifier).clip(CircleShape).background(CatHues.shown(light, c.dark))
                            .border(1.dp, c.line, CircleShape))
                    }
                }
            }
        }
        Column {
            T("Icon", dt(13f, FontWeight.SemiBold), c.ink2, Modifier.padding(bottom = 4.dp))
            val keys = if (more) CatHues.firstIcons + CatHues.moreIcons else CatHues.firstIcons
            keys.chunked(6).forEach { six ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    six.forEach { k -> val on = k == icon
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.ink else Color.Transparent)
                            .press(0.92f, role = androidx.compose.ui.semantics.Role.RadioButton, label = k) { icon = k }.semantics { selected = on }.testTag("cat-icon-$k"), contentAlignment = Alignment.Center) {
                            LineIcon(CatHues.icon(k), if (on) c.onInk else c.ink, size = 22.dp)
                        }
                    }
                    repeat(6 - six.size) { Spacer(Modifier.size(48.dp)) }
                }
            }
            if (!more) TextKey("More icons", { more = true }, Modifier.align(Alignment.CenterHorizontally).testTag("cat-more-icons"))
        }
    }
    InkPill("Add category", {
        val nm = name.trim().replaceFirstChar { it.uppercase() }
        if (nm.isEmpty()) return@InkPill
        s.scope.launch {
            if (kind == 0) {
                withContext(Dispatchers.IO) { Storage.addCustomCat(ctx, nm, "i:$icon", kept) }
                CustomCats.map = withContext(Dispatchers.IO) { Storage.loadCustomCats(ctx) }
            } else IncomeCats.add(ctx, nm)
            ui.sheet = null; ui.refresh(); ui.say("$nm added")
        }
    }, enabled = name.isNotBlank(), modifier = Modifier.testTag("cat-save"))
}

/** A category's tile: its icon over its colour. */
@Composable internal fun CatTile(key: String, fill: Color, size: androidx.compose.ui.unit.Dp = 44.dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).clip(RoundedCornerShape(14.dp)).background(fill).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        LineIcon(CatHues.icon(key), CatHues.over(fill), size = 22.dp)
    }

@Composable internal fun ReportSheet(s: AppState, ui: DeckUi) {
    val c = deck
    val crash = remember { CrashLog.last(s.context) }
    val crashAt = remember { CrashLog.lastAt(s.context) }
    var what by remember(ui.sheet) { mutableStateOf("") }
    var withCrash by remember(ui.sheet) { mutableStateOf(crash != null) }
    DeckField("What went wrong?", what, { what = it }, placeholder = "The bill page froze after I marked rent paid", tall = true, tag = "report-text")
    if (crash != null) Column(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
        DeckRow("Add the last crash", dayMonth(Dates.fmtMs(crashAt)) + ", " + DayClock.fmt(DayClock.hourOf(crashAt))) { SlideSwitch(withCrash, "Add the last crash") { withCrash = it } }
    }
    T("Also sends the version, your phone model and counts. No names or amounts.", dt(14f, line = 1.45f), c.ink2)
    InkPill("Send report", { s.scope.launch { if (sendReport(s, what, true, false, if (withCrash) crash else null)) { ui.sheet = null; ui.say("Report ready to send. Thanks") } } })
}

@Composable internal fun ColumnScope.EraseConfirm(s: AppState, ui: DeckUi) {
    val c = deck
    val act = LocalContext.current.let { var x: android.content.Context? = it; while (x is android.content.ContextWrapper && x !is android.app.Activity) x = x.baseContext; x as? android.app.Activity }
    val accounts = s.registry.count { it.value.first == "accepted" }
    T("Erase all Zelu data?", dt(20f, FontWeight.SemiBold, line = 1.2f))
    T(plural(paymentCount(s), "payment", "payments") + (if (accounts > 0) ", " + plural(accounts, "account", "accounts") else "") + ", budgets and settings leave this phone. It can't be undone.",
        dt(14f, line = 1.45f), c.ink2, Modifier.padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        TextKey("Erase", {
            ui.dialog = null
            s.scope.launch {
                withContext(Dispatchers.IO) { Storage.eraseAll(s.context); ZeluWidget.refresh(s.context) }
                android.widget.Toast.makeText(s.context, s.context.getString(R.string.erased_open_zelu_again_to), android.widget.Toast.LENGTH_LONG).show()
                if (act != null) act.finishAffinity() else s.settingsOpen = false
            }
        }, danger = true, modifier = Modifier.testTag("erase-yes"))
        InkPill("Keep my data", { ui.dialog = null }, full = false)
    }
}
