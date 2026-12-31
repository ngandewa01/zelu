package com.koolicream.zelu

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Home's bank cards: one at a time, swiped sideways, the fullest first in ink. Cards and loans live on Bills.

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun BankRow(s: AppState) {
    val ctx = LocalContext.current; val cash = stringResource(R.string.cash_label); val today = Dates.today()
    var changed by remember { mutableStateOf(0) }
    val cards by produceState<List<BankCard>?>(null, s.rows, s.balances, s.registry, changed, today) {
        value = withContext(Dispatchers.Default) {
            bankCards(s.balances, Storage.typedBalanceTimes(ctx), s.registry.mapValues { it.value.second }, Storage.hiddenAccounts(ctx) + Storage.declinedKeys(ctx), s.rows, cash, today)
        }
    }
    val known = cards ?: return
    var typing by remember { mutableStateOf<String?>(null) }
    // Without bank SMS, or with no bank found, the last card adds one.
    val all: List<BankCard?> = known + if (!s.smsOk || known.isEmpty()) listOf(null) else emptyList()
    val list = rememberLazyListState(); var editing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Accounts", color = Look.colors.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f))
        Box(Modifier.heightIn(min = 48.dp).pressable { editing = true }.testTag("edit-accounts"), contentAlignment = Alignment.Center) { Text("Edit", color = Look.colors.ink, style = Look.text(14f, FontWeight.SemiBold)) }
    }
    if (editing) { var off by remember { mutableStateOf(Storage.hiddenAccounts(ctx)) }
        val every = remember { bankCards(s.balances, Storage.typedBalanceTimes(ctx), s.registry.mapValues { it.value.second }, Storage.declinedKeys(ctx), s.rows, cash, today) }
        HomeAccountsSheet(every, off, { k, on -> Storage.setAccountHidden(ctx, k, !on); off = Storage.hiddenAccounts(ctx); changed++ }, { }) { editing = false } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = ((maxWidth - 32.dp) * 0.84f).coerceAtMost(320.dp)
        // Every card is as high as the one whose last line needs two lines, so the dots stay put while swiping.
        val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val footStyle = Look.text(13f)
        val footLines = remember(all, wide, footStyle, density) {
            val room = androidx.compose.ui.unit.Constraints(maxWidth = with(density) { (wide - 48.dp).roundToPx() }.coerceAtLeast(1))
            all.maxOfOrNull { measurer.measure(evenAmounts(it?.foot ?: ADD_BANK_FOOT), footStyle, constraints = room).lineCount }?.coerceIn(1, 2) ?: 1
        }
        LazyRow(state = list, flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().testTag("home-banks")) {
            itemsIndexed(all, key = { _, b -> b?.key ?: "add-a-bank" }) { i, b ->
                BankLeaf(b, first = i == 0, footLines, Modifier.width(wide)) { at -> if (b == null) typing = "" else { AccountNav.from = at; s.open(Page.Account(b.key)) } }
            }
        }
    }
    if (all.size > 1) {
        val at by remember(all.size) { derivedStateOf {
            val info = list.layoutInfo
            if (!list.canScrollForward && list.canScrollBackward) all.size - 1
            else info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.index ?: 0
        } }
        val c = Look.colors
        Row(Modifier.fillMaxWidth().height(24.dp).clearAndSetSemantics { }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            all.indices.forEach { i ->
                val k by animateFloatAsState(if (i == at) 1.34f else 1f, tween(260, easing = Look.easeOut), label = "dot")
                Box(Modifier.size(6.dp).graphicsLayer { scaleX = k; scaleY = k }.background(if (i == at) c.dotOn else c.dot, CircleShape))
            }
        }
    }
    typing?.let { start -> TypedBalanceSheet(s, start, known.map { it.key }) { typing = null; changed++ } }
}

/** One card: a perforated left edge, fine rings like a passbook's print, and a footer that says where the balance is from. Null is "Add a bank". */
@Composable private fun BankLeaf(b: BankCard?, first: Boolean, footLines: Int, modifier: Modifier, onClick: (androidx.compose.ui.geometry.Rect) -> Unit) {
    val c = Look.colors
    val blank = b?.balance == null
    val hero = first && !blank
    val ink = if (hero) c.onHero else c.ink
    val soft = if (hero) c.onHero.copy(alpha = 0.72f) else c.ink2
    val trace = if (hero) c.onHero.copy(alpha = 0.16f) else c.ink.copy(alpha = 0.10f)
    val shape = RoundedCornerShape(24.dp)
    val name = b?.name ?: "Add a bank"; val sub = b?.sub ?: "Savings or current"; val foot = (b?.foot ?: ADD_BANK_FOOT).let { if (Privacy.hideBalance) withoutAmounts(it) else it }; val about = b?.about == true
    val turn = rememberEyeTurn(if (first) 6 else 7)
    val sum = if (b?.balance == null) "₹ —" else if (turn.hidden) HOME_MASK else money(b.balance)
    val big = (LocalConfiguration.current.screenWidthDp * 0.076f).coerceIn(26f, 30f)
    Box(modifier.growsFrom(0.98f, onClick = onClick).semantics(mergeDescendants = true) {
            contentDescription = "$name, $sub, " + (if (blank) "balance not known yet" else if (Privacy.hideBalance) "balance hidden" else (if (about) "about " else "") + sum) + ", $foot" }
        .then(if (blank) Modifier.clip(shape).background(c.card.copy(alpha = 0.55f)) else Modifier.raised(shape, c.mid, if (hero) c.hero else c.card))
        .drawBehind {
            val px = 1.dp.toPx()
            drawLine(trace, Offset(15 * px, 16 * px), Offset(15 * px, size.height - 16 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
            if (blank) {
                drawRoundRect(c.ink.copy(alpha = 0.28f), Offset(0.75f * px, 0.75f * px), Size(size.width - 1.5f * px, size.height - 1.5f * px), CornerRadius(23.25f * px),
                    Stroke(1.5f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * px, 3f * px))))
            } else {
                // Rings every 8, fading out towards the edge of a 200 wide circle in the corner.
                val centre = Offset(size.width - 60 * px, 60 * px)
                for (k in 0..11) { val r = 7.5f + 8 * k; val fade = (1f - (r - 42.4f) / 56.6f).coerceIn(0f, 1f); if (fade > 0f) drawCircle(trace, r * px, centre, trace.alpha.let { 0.55f * fade }, Stroke(px)) }
            }
        }.padding(start = 32.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Column(Modifier.clearAndSetSemantics { }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(name, color = ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, color = soft, style = Look.text(13f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.width(8.dp))
                if (b == null) Box(Modifier.size(36.dp).background(trace, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(LineIcons.PLUS, ink, size = 16.dp) }
                else BankTile(b.key, b.letters, 36.dp, trace, ink)
            }
            Spacer(Modifier.height(24.dp))
            // "about" stands before a figure Zelu counted itself, as on the account's page.
            Row {
                if (about) Text("about", color = soft, style = Look.text(big * 0.46f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().padding(end = 6.dp))
                FitText(sum, if (blank) c.ink3 else ink, big.sp, style = Look.text(big, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em), minScale = 0.5f, modifier = Modifier.alignByBaseline().weight(1f, fill = false).then(turn.modifier))
            }
            Text(evenAmounts(foot), color = soft, style = Look.text(13f), minLines = footLines, maxLines = 2, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** Type a bank balance: which account (a known one, or a name you type) and the amount on a keypad. */
@Composable private fun TypedBalanceSheet(s: AppState, start: String, known: List<String>, onDone: () -> Unit) {
    val ctx = LocalContext.current; val c = Look.colors
    var name by remember { mutableStateOf(start) }
    var sum by remember { mutableStateOf("") }
    val askSms = rememberSmsAsk(s)
    LookSheet(if (start.isBlank()) "Add a bank" else "Bank balance", "Payments you add after this are taken off it", onDismiss = onDone) {
        if (known.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            known.forEach { k -> val on = k == name
                Box(Modifier.heightIn(min = 48.dp).pressable { name = k }.clip(CircleShape).background(if (on) c.ink else c.key).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(accountSaid(k), color = if (on) c.page else c.ink, style = Look.text(14f, FontWeight.SemiBold)) } }
        }
        if (name !in known) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(c.key).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            BasicTextField(name, { name = it.take(30) }, singleLine = true, textStyle = Look.text(16f, FontWeight.Medium).copy(color = c.ink), cursorBrush = SolidColor(c.ink), modifier = Modifier.fillMaxWidth().testTag("bank-name"),
                decorationBox = { inner -> if (name.isEmpty()) Text("Bank name, like HDFC savings", color = c.ink3, style = Look.text(16f)); inner() })
        }
        FitText("₹" + sum.ifEmpty { "0" }, if (sum.isEmpty()) c.ink3 else c.ink, 44.sp, style = Look.text(44f, FontWeight.SemiBold, Look.fonts.figure), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
        listOf("123", "456", "789", ".0<").forEach { line -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            line.forEach { k -> Box(Modifier.weight(1f).height(52.dp).pressable { sum = AmountCalc.key(sum, k) }.semantics { contentDescription = if (k == '<') "Delete" else "$k" }
                .clip(RoundedCornerShape(16.dp)).background(c.key), contentAlignment = Alignment.Center) {
                Text(if (k == '<') "⌫" else "$k", color = c.ink, style = Look.text(21f, FontWeight.SemiBold), modifier = Modifier.clearAndSetSemantics { }) } }
        } }
        val value = sum.toDoubleOrNull() ?: 0.0
        WideButton("Save balance", solid = true, Modifier.padding(top = 8.dp), enabled = value > 0 && name.isNotBlank()) {
            val key = name.trim()
            s.scope.launch { withContext(Dispatchers.IO) { Storage.saveTypedBalance(ctx, key, value) }; s.reload(); onDone() }
        }
        if (!s.smsOk) WideButton("Fill it in from bank SMS", solid = false, Modifier.padding(top = 8.dp)) { onDone(); askSms() }
    }
}
