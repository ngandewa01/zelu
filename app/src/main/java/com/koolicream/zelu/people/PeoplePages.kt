package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch

// People: who owes you, whom you owe, each person's page, settling up, a group's page and the empty state (approved People mock).
// Pages are pushed from the right like the card and loan pages, with no tab bar; Back closes a menu or sheet, then the page.

/** Drawn by MainActivity over every tab while People is open. */
@Composable internal fun PeopleLayer(s: AppState) {
    val stack = PeopleUi.stack
    if (stack.isEmpty()) return
    val still = noMotion(); val scope = rememberCoroutineScope(); val c = Look.colors; val today = Dates.today()
    val book = remember(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf) { peopleBook(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf, today) }
    fun push(r: PeopleRoute) { if (!PeopleUi.busy) stack += PeopleEntry(r, still) }
    fun pop() {
        if (PeopleUi.busy) return; val top = stack.lastOrNull() ?: return; PeopleUi.busy = true
        scope.launch { if (!still) top.slide.animateTo(0f, tween(260, easing = PeopleEaseIn)); stack.remove(top); PeopleUi.busy = false; if (stack.isEmpty()) PeopleUi.close() }
    }
    fun replace(e: PeopleEntry, r: PeopleRoute) { val i = stack.indexOf(e); if (i >= 0) stack[i] = PeopleEntry(r, true) }
    BackHandler { pop() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val first = stack.first()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = first.slide.value }.background(SheetScrim.copy(alpha = 0.18f)))
        stack.forEachIndexed { i, e -> key(e) {
            LaunchedEffect(e) { if (e.slide.value < 1f) { PeopleUi.busy = true; e.slide.animateTo(1f, tween(340, easing = Look.easeDrawer)); PeopleUi.busy = false } }
            val above = stack.getOrNull(i + 1); val gone = i < stack.size - 2
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - e.slide.value) * w - (above?.let { 0.24f * w * it.slide.value } ?: 0f); alpha = if (gone) 0f else 1f }
                .background(c.page).drawWithContent { drawContent(); if (above != null) drawRect(SheetScrim.copy(alpha = 0.18f * above.slide.value)) }
                .pointerInput(Unit) { detectTapGestures { } }.then(if (above != null) Modifier.clearAndSetSemantics { } else Modifier)) {
                when (val r = e.route) {
                    PeopleRoute.Home -> PeopleHome(s, book, today, onBack = { pop() }, open = { push(it) })
                    is PeopleRoute.Person -> PersonPage(s, book, r.key, today, onBack = { pop() }, open = { push(it) }, renamed = { replace(e, PeopleRoute.Person(it)) })
                    is PeopleRoute.Group -> GroupPage(s, book, r.name, today, onBack = { pop() }, renamed = { replace(e, PeopleRoute.Group(it)) })
                }
            }
        } }
        LookToast(PeopleUi.message, Modifier.align(Alignment.BottomCenter), bottom = 24.dp) { PeopleUi.message = null }
    }
    if (PeopleUi.picking) NewSplitSheet(s) { PeopleUi.picking = false }
}

/** New split, from People: the latest spending payments; the one picked opens on its page straight into the split with people. */
@Composable private fun NewSplitSheet(s: AppState, onDismiss: () -> Unit) {
    val all = rememberPayItems(s); val accounts = rememberPayAccounts(s); val today = Dates.today()
    val from = remember(today) { Dates.shiftDays(today, -60) }
    val list = remember(all, from) { all.filter { canSplit(it) && it.ways <= 1 && it.partOf == 0L && it.date >= from }.take(30) }
    val c = Look.colors
    LookSheet("New split", sub = "Pick the payment to split", onDismiss = onDismiss) {
        val go = sheetGo { }
        if (list.isEmpty()) Text("No spending in the last two months to split.", color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(vertical = 16.dp))
        else Column(Modifier.fillMaxWidth().background(c.card, RoundedCornerShape(24.dp)).padding(horizontal = 12.dp, vertical = 8.dp).testTag("new-split-list")) {
            list.forEachIndexed { n, i ->
                PayLine(i, accounts, up = n > 0, down = n < list.lastIndex, date = payDayShort(i.date, today)) { go { onDismiss(); s.openSplit(i.row, people = true) } }
            }
        }
    }
}

// ---- 1. People ----

@Composable private fun PeopleHome(s: AppState, book: PeopleBook, today: String, onBack: () -> Unit, open: (PeopleRoute) -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current; val still = noMotion()
    if (book.empty) { EmptyPeople(onBack) { PeopleUi.close(); s.showPayments() }; return }
    val clock = remember { Animatable(if (still) 1000f else 0f) }
    LaunchedEffect(Unit) { clock.animateTo(1000f, tween(1000, easing = LinearEasing)) }
    val hidden = Privacy.hideBalance
    PPage("people-page", top = {
        PTop("People", "Back", onBack) {
            PIconButton(LineIcons.PLUS, "New split", { PeopleUi.picking = true }, tag = "people-new-split")
            Box(Modifier.size(48.dp).clip(CircleShape).pressable(0.92f) { Privacy.setBalance(ctx, !hidden) }.semantics { contentDescription = if (hidden) "Show amounts" else "Hide amounts" }.testTag("people-eye"),
                contentAlignment = Alignment.Center) { EyeIcon(hidden, c.ink, size = 24.dp) }
        }
    }) {
        var step = 0
        Column(Modifier.padding(top = 8.dp).rise(clock, step++)) {
            val net = book.net
            Text(if (net > 0.5) "Owed to you" else if (net < -0.5) "You owe" else "People", color = c.ink2, style = Look.text(14f))
            if (kotlin.math.abs(net) > 0.5) BigMoney(kotlin.math.abs(net), c.figure, Modifier.padding(top = 4.dp).testTag("people-net"))
            else Text("All square", color = c.figure, style = Look.text(52f, FontWeight.SemiBold, Look.fonts.figure, line = 1.08.em, spacing = (-0.025f).em), modifier = Modifier.padding(top = 4.dp))
            val other = if (net > 0.5) book.toGive else if (net < -0.5) book.toGet else 0.0
            if (other > 0.5) Text(evenAmounts(if (net > 0) "after " + pMoney(other) + " you owe" else "after " + pMoney(other) + " owed to you"), color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 4.dp))
        }
        fun sub(p: PersonBook): String {
            val l = p.lines.firstOrNull()
            return when {
                p.settled -> "Settled " + pMid(p.lastDate, today)
                l == null -> ""
                l.kind == PeopleKind.BACK_IN -> "Paid back " + pMoney(l.amount) + ", " + pMid(l.date, today)
                l.kind == PeopleKind.BACK_OUT -> "You paid back " + pMoney(l.amount) + ", " + pMid(l.date, today)
                else -> l.title + ", " + pMid(l.date, today)
            }
        }
        @Composable fun person(p: PersonBook, i: Int) {
            val nudge = book.nudge?.takeIf { it.first == p.key }
            PRow({ AnimalFace(p.name, 44.dp) }, niceName(p.name), if (nudge != null) "Nothing back in " + nudge.second + " days" else sub(p),
                if (p.settled) null else pMoney(kotlin.math.abs(p.net)), if (p.owesYou) c.moneyIn else c.ink, divider = i > 0, quietName = p.settled, nudge = nudge != null,
                tag = "person-row") { open(PeopleRoute.Person(p.key)) }
        }
        val owe = book.owe; val owed = book.owed; val done = book.settled
        if (owe.isNotEmpty()) { PHeading("Owe you", Modifier.rise(clock, step++)); PCard(Modifier.rise(clock, step++)) { owe.forEachIndexed { i, p -> key(p.key) { person(p, i) } } } }
        if (owed.isNotEmpty()) { PHeading("You owe", Modifier.rise(clock, step++)); PCard(Modifier.rise(clock, step++)) { owed.forEachIndexed { i, p -> key(p.key) { person(p, i) } } } }
        if (book.groups.isNotEmpty()) {
            PHeading("Groups", Modifier.rise(clock, step++))
            PCard(Modifier.rise(clock, step++)) { book.groups.forEachIndexed { i, g -> key(g.name) {
                val n = g.net
                PRow({ IconTile(PIc.GROUP) }, g.name, plural(g.members.size + 1, "person", "people") + ", " + pMid(g.lastDate, today),
                    if (n > 0.5) pMoney(n) else "Square", if (n > 0.5) c.moneyIn else c.ink2, divider = i > 0, quietAmount = n <= 0.5, tag = "group-row") { open(PeopleRoute.Group(g.name)) }
            } } }
        }
        if (done.isNotEmpty()) Column(Modifier.rise(clock, step++)) {
            val turn by animateFloatAsState(if (PeopleUi.fold) 180f else 0f, tween(if (still) 0 else 240, easing = Look.easeOut), label = "fold")
            Row(Modifier.padding(top = 32.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).pressable(0.985f) { PeopleUi.fold = !PeopleUi.fold }
                .padding(horizontal = 4.dp).testTag("people-fold").semantics { contentDescription = "Settled, " + plural(done.size, "person", "people") + if (PeopleUi.fold) ", open" else ", closed" },
                verticalAlignment = Alignment.CenterVertically) {
                Text("Settled", color = c.ink2, style = Look.text(16f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                Text(plural(done.size, "person", "people"), color = c.ink2, style = Look.text(14f, FontWeight.Medium))
                Spacer(Modifier.width(8.dp))
                LineIcon(LineIcons.DOWN, c.ink2, Modifier.graphicsLayer { rotationZ = turn }, size = 20.dp)
            }
            AnimatedVisibility(PeopleUi.fold, enter = fadeIn(tween(220, easing = Look.easeOut)) + slideInVertically(tween(260, easing = Look.easeOut)) { -it / 12 }, exit = fadeOut(tween(160))) {
                PCard { done.forEachIndexed { i, p -> key(p.key) { person(p, i) } } }
            }
        }
    }
}

// ---- 5. Empty ----

@Composable private fun EmptyPeople(onBack: () -> Unit, onPayments: () -> Unit) {
    val c = Look.colors; val still = noMotion()
    val k = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(200); k.animateTo(1f, tween(900, easing = Look.easeOut)) }
    val measurer = rememberTextMeasurer()
    PPage("people-empty", top = { PTop("People", "Back", onBack) { PIconButton(LineIcons.PLUS, "New split", { PeopleUi.picking = true }, tag = "people-new-split") } }) {
        Column(Modifier.fillMaxWidth().padding(top = 96.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val you = measurer.measure("You", Look.text(15f, FontWeight.SemiBold)); val ask = measurer.measure("?", Look.text(15f, FontWeight.SemiBold))
            Canvas(Modifier.size(176.dp, 104.dp).semantics { contentDescription = "You, a coin, and someone to split with" }) {
                val u = size.width / 176f; val st = Stroke(2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                fun tile(x: Float) = drawRoundRect(c.ink, Offset(x * u, 30 * u), Size(44 * u, 44 * u), CornerRadius(14 * u), style = st)
                tile(8f); tile(124f)
                drawText(you, c.ink, Offset(30 * u - you.size.width / 2f, 52 * u - you.size.height / 2f))
                drawText(ask, c.ink, Offset(146 * u - ask.size.width / 2f, 52 * u - ask.size.height / 2f))
                drawLine(c.ink, Offset(60 * u, 52 * u), Offset(116 * u, 52 * u), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 6 * u)))
                val dx = -10 * u * (1f - k.value)
                drawArc(c.accent, -90f, 180f, true, Offset(74 * u + dx, 38 * u), Size(28 * u, 28 * u), alpha = k.value)
                drawCircle(c.ink, 14 * u, Offset(88 * u + dx, 52 * u), style = Stroke(2 * u), alpha = k.value)
            }
            Text("No splits yet", color = c.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp))
            Text("Split a payment from its page and the people you split with show up here.", color = c.ink2, style = Look.text(15f), textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 280.dp))
            Box(Modifier.padding(top = 24.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).pressable(0.97f, onClick = onPayments).background(c.ink).padding(horizontal = 24.dp).testTag("people-to-payments"),
                contentAlignment = Alignment.Center) { Text("Open Payments", color = c.page, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1) }
        }
    }
}

// ---- 2. Person ----

@Composable private fun PersonPage(s: AppState, book: PeopleBook, key: String, today: String, onBack: () -> Unit, open: (PeopleRoute) -> Unit, renamed: (String) -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current
    val p = book.person(key)
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    val name = niceName(p.name)
    var menu by remember { mutableStateOf(false) }; var settle by remember { mutableStateOf(false) }; var fully by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }; var merging by remember { mutableStateOf(false) }
    val wasSettled = remember { p.settled }
    val seen = remember { Seen() }
    PPage("person-page", top = { PTop(null, "Back to People", onBack) { PIconButton(LineIcons.DOTS, "More for $name", { menu = true }, tag = "person-more") } }) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimalFace(p.name, 64.dp)
            Text(name, color = c.ink, style = Look.text(24f, FontWeight.SemiBold, Look.fonts.title, spacing = (-0.01f).em), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text(if (p.owesYou) "Owes you" else if (p.youOwe) "You owe" else "Settled " + pMid(p.lastDate, today), color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 4.dp))
            Box(Modifier.padding(top = 8.dp), contentAlignment = Alignment.Center) {
                BigMoney(if (p.settled) 0.0 else kotlin.math.abs(p.net), c.ink, Modifier.testTag("person-net"))
                if (p.settled) SettledStamp(land = !wasSettled)
            }
        }
        AnimatedVisibility(!p.settled, exit = fadeOut(tween(200)) + shrinkVertically(tween(300, easing = Look.easeOut))) {
            Dock(buildList {
                add(DockAct("Settle up", true, "person-settle", swap = true) { settle = true })
                add(DockAct("Fully paid", false, "person-full", icon = PIc.CHECK) { fully = true })
                if (p.owesYou) add(DockAct("Remind", false, "person-remind", icon = PIc.MSG) { ctx.remind(p) })
            })
        }
        RepaidBox(p.repaid, p.repaidOf)
        PHeading("Between you")
        PCard(timeline = true) {
            p.lines.forEachIndexed { i, l -> key(l.id) {
                val fresh = remember { seen.ready && l.id !in seen.ids }
                Appear(fresh) { PersonLine(s, l, today, i == 0, i == p.lines.lastIndex) { open(PeopleRoute.Group(it)) } }
            } }
        }
        SeenAfter(seen, p.lines.map { it.id })
    }
    if (menu) PMenu(listOf("Rename" to { renaming = true }, "Merge with another name" to { merging = true })) { menu = false }
    if (settle) SettleSheet(SettleAsk(if (p.owesYou) "$name paid you" else "You paid $name", kotlin.math.abs(p.net), "$name moves to Settled") { v, note -> s.settlePerson(p, v, p.owesYou, note) }) { settle = false }
    if (fully) FullySheet(p, onYes = { s.markFullyPaid(p) }) { fully = false }
    if (renaming) NameSheet("Rename", name, onSave = { to -> s.renamePerson(p, to, merge = false); renamed(personKey(to)) }) { renaming = false }
    if (merging) PSheet("Merge with another name", onDismiss = { merging = false }) { away ->
        Text("Pick the name to keep.", color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        book.people.filter { it.key != p.key }.sortedBy { niceName(it.name) }.forEachIndexed { i, o ->
            PRow({ AnimalFace(o.name, 44.dp) }, niceName(o.name), if (o.settled) "Settled" else (if (o.owesYou) "Owes you " else "You owe ") + pMoney(kotlin.math.abs(o.net)), null, c.ink, divider = i > 0) {
                away { s.renamePerson(p, o.name, merge = true); renamed(o.key) }
            }
        }
    }
}

@Composable private fun PersonLine(s: AppState, l: PeopleLine, today: String, first: Boolean, last: Boolean, openGroup: (String) -> Unit) {
    val c = Look.colors
    val day = pDay(l.date, today)
    when (l.kind) {
        PeopleKind.SPLIT -> TRow(day, first, last, { ShopMark(niceName(l.title), 44.dp, 14.dp, 15f) }, niceName(l.title), "You paid " + pMoney(l.whole), pMoney(l.amount), c.ink) { l.row?.let { s.openPayment(it) } }
        PeopleKind.GROUP -> TRow(day, first, last, { IconTile(PIc.GROUP) }, l.title, "Group share", pMoney(l.amount), c.ink) { l.group?.let(openGroup) }
        PeopleKind.LENT -> TRow(day, first, last, { IconTile(PIc.OUT) }, "Lent", l.row?.account?.takeIf { it.isNotBlank() }?.let(::accountLabel) ?: "Added by you", pMoney(l.amount), c.ink) { l.row?.let { s.openPayment(it) } }
        PeopleKind.BORROWED -> TRow(day, first, last, { IconTile(PIc.IN, ink = true) }, "Borrowed", l.row?.account?.takeIf { it.isNotBlank() }?.let(::accountLabel) ?: "Added by you", pMoney(l.amount), c.ink) { l.row?.let { s.openPayment(it) } }
        PeopleKind.BACK_IN -> TRow(day, first, last, { IconTile(PIc.IN, ink = true) }, l.title, l.note ?: l.group ?: "Added by you", pMoney(l.amount, plus = true), c.moneyIn, null)
        PeopleKind.BACK_OUT -> TRow(day, first, last, { IconTile(PIc.OUT) }, l.title, l.note ?: "Added by you", pMoney(l.amount), c.ink, null)
    }
}

// ---- 4. Group ----

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun GroupPage(s: AppState, book: PeopleBook, name: String, today: String, onBack: () -> Unit, renamed: (String) -> Unit) {
    val c = Look.colors
    val g = book.group(name)
    if (g == null) { LaunchedEffect(Unit) { onBack() }; return }
    var menu by remember { mutableStateOf(false) }; var settle by remember { mutableStateOf<GroupFlow?>(null) }
    var renaming by remember { mutableStateOf(false) }; var editing by remember { mutableStateOf(false) }
    val seen = remember { Seen() }
    val n = g.net
    PPage("group-page", top = { PTop(null, "Back", onBack) { PIconButton(LineIcons.DOTS, "More for ${g.name}", { menu = true }, tag = "group-more") } }) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(PIc.GROUP, size = 64.dp)
            Text(g.name, color = c.ink, style = Look.text(24f, FontWeight.SemiBold, Look.fonts.title, spacing = (-0.01f).em), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text(if (n > 0.5) "You get back" else "All square", color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 4.dp))
            if (n > 0.5) BigMoney(n, c.ink, Modifier.padding(top = 8.dp).testTag("group-net"))
        }
        if (g.flows.isNotEmpty()) {
            PHeading("Who owes whom")
            PCard { g.flows.forEachIndexed { i, f -> key(f.key) {
                PRow({ AnimalFace(f.name, 44.dp) }, niceName(f.name), "Pays you", pMoney(f.amount), c.moneyIn, divider = i > 0, tag = "group-flow") { settle = f }
            } } }
            val square = g.square.map { niceName(it) }
            if (square.isNotEmpty()) Text(square.joinToString(" and ") + if (square.size == 1) " is square" else " are square", color = c.ink2, style = Look.text(14f),
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
        }
        PHeading("Who paid what")
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(20.dp), c.low, c.card).padding(16.dp)) {
            Text(evenAmounts(pMoney(g.total) + " spent" + (g.share?.let { ", " + pMoney(it) + " each" } ?: "")), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(bottom = 16.dp))
            PaidBars(g, book)
        }
        PHeading("Payments")
        PCard(timeline = true) {
            g.lines.forEachIndexed { i, l -> key(l.id) {
                val fresh = remember { seen.ready && l.id !in seen.ids }
                Appear(fresh) {
                    val day = pDay(l.date, today); val first = i == 0; val last = i == g.lines.lastIndex
                    if (l.kind == PeopleKind.BACK_IN) TRow(day, first, last, { IconTile(PIc.IN, ink = true) }, l.title, l.note ?: "Added by you", pMoney(l.amount, plus = true), c.moneyIn, null)
                    else TRow(day, first, last, { ShopMark(niceName(l.title), 44.dp, 14.dp, 15f) }, niceName(l.title), "You paid", pMoney(l.amount), c.ink) { l.row?.let { s.openPayment(it) } }
                }
            } }
        }
        SeenAfter(seen, g.lines.map { it.id })
    }
    if (menu) PMenu(listOf("Rename group" to { renaming = true }, "Edit people" to { editing = true })) { menu = false }
    settle?.let { f -> val who = niceName(f.name); val person = book.person(f.key)
        if (person != null) SettleSheet(SettleAsk("$who paid you", f.amount, "This one is then square") { v, note -> s.settlePerson(person, v, true, note, g.name) }) { settle = null } }
    if (renaming) NameSheet("Rename group", g.name, onSave = { to -> s.renameGroup(g.name, to); renamed(to.trim()) }) { renaming = false }
    if (editing) {
        val chosen = remember { mutableStateListOf<String>().apply { addAll(g.members.map { book.nameOf(it) }) } }
        PSheet("Edit people", onDismiss = { editing = false }) { away ->
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (book.people.map { it.name } + chosen).distinctBy { personKey(it) }.sortedBy { niceName(it) }.forEach { who ->
                    val on = chosen.any { personKey(it) == personKey(who) }
                    LookChip(niceName(who), on) { if (on) chosen.removeAll { personKey(it) == personKey(who) } else chosen += who }
                }
            }
            PButton("Save", PFill.INK, Modifier.padding(top = 24.dp)) { val list = chosen.toList(); away { s.groupPeople(g.name, list) } }
        }
    }
}

/** One bar per person for what they have put in, a dotted line at the share, and an amber dot on your own bar. */
@Composable private fun PaidBars(g: GroupBook, book: PeopleBook) {
    val c = Look.colors; val still = noMotion()
    val grow = remember { Animatable(if (still || PaidGrown.names.contains(g.name)) 1f else 0f) }
    LaunchedEffect(Unit) { PaidGrown.names += g.name; grow.animateTo(1f, tween(1000, easing = LinearEasing)) }
    val top = (g.paid.map { it.second } + listOfNotNull(g.share)).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val measurer = rememberTextMeasurer(); val word = measurer.measure("Share", Look.text(13f))
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            g.paid.forEach { (k, v) ->
                val you = k.isEmpty(); val frac = (v / top).toFloat().coerceIn(0f, 1f)
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (you) "You" else niceName(book.nameOf(k)), color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Canvas(Modifier.weight(1f).height(14.dp)) {
                        val px = 1.dp.toPx(); val y = (size.height - 12 * px) / 2; val r = CornerRadius(6 * px)
                        drawRoundRect(trackColor(), Offset(0f, y), Size(size.width, 12 * px), r)
                        val k1 = Look.easeOut.transform((grow.value * 1000f / 800f).coerceIn(0f, 1f))
                        if (frac > 0f) drawRoundRect(c.ink, Offset(0f, y), Size(size.width * frac * k1, 12 * px), r)
                        if (you) { val pop = Look.easeOut.transform(((grow.value - 0.7f) / 0.3f).coerceIn(0f, 1f)); val at = Offset(size.width * frac, size.height / 2)
                            drawCircle(c.card, 9 * px * (0.6f + 0.4f * pop), at, alpha = pop); drawCircle(c.accent, 7 * px * (0.6f + 0.4f * pop), at, alpha = pop) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(pMoney(v), color = c.ink, style = Look.text(14f, even = true), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp))
                }
            }
        }
        val share = g.share
        if (share != null) Canvas(Modifier.matchParentSize().padding(horizontal = 76.dp)) {
            val px = 1.dp.toPx(); val x = size.width * (share / top).toFloat()
            drawText(word, c.ink2, Offset(x - word.size.width / 2f, 0f))
            drawLine(c.ink2, Offset(x, 24 * px), Offset(x, size.height + 4 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 2 * px)))
        }
    }
}

/** Groups whose bars have grown once already: they don't grow again when the page is drawn anew. */
private object PaidGrown { val names = HashSet<String>() }
