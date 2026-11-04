package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The moving pictures of the first run: messages falling into cards, the tips, and the nudges.

private class WelcomeMsg(val id: Int, val sender: String, val text: Int, val bank: Boolean)

private class WelcomeCard(val id: Int, val brand: String?, val name: Int?, val label: String, val amount: Double, val income: Boolean)

// What one sample message is, and the card it becomes (none for an OTP, a chat or an offer).
private class WelcomeSample(val sender: String, val text: Int, val card: WelcomeCard?)

private val WELCOME_SAMPLES = listOf(
    WelcomeSample("HDFCBK", R.string.welcome_sms_swiggy, WelcomeCard(0, "swiggy", null, "Swiggy", 450.0, false)),
    WelcomeSample("MESSAGE", R.string.welcome_sms_otp, null),
    WelcomeSample("SBIUPI", R.string.welcome_sms_uber, WelcomeCard(0, "uber", null, "Uber", 212.0, false)),
    WelcomeSample("MUM", R.string.welcome_sms_chat, null),
    WelcomeSample("ICICIB", R.string.welcome_sms_salary, WelcomeCard(0, null, R.string.welcome_salary, "", 52000.0, true)),
    WelcomeSample("MESSAGE", R.string.welcome_sms_offer, null),
    WelcomeSample("HDFCBK", R.string.welcome_sms_amazon, WelcomeCard(0, "amazon", null, "Amazon", 1299.0, false)),
    WelcomeSample("AXISBK", R.string.welcome_sms_netflix, WelcomeCard(0, "netflix", null, "Netflix", 649.0, false)),
)

@Composable internal fun WelcomeScene() {
    val msgs = remember { androidx.compose.runtime.mutableStateListOf<WelcomeMsg>() }
    val cards = remember { androidx.compose.runtime.mutableStateListOf<WelcomeCard>() }
    LaunchedEffect(Unit) {
        var n = 0
        delay(500)
        while (true) {
            val id = n++
            val s = WELCOME_SAMPLES[id % WELCOME_SAMPLES.size]
            msgs.add(WelcomeMsg(id, s.sender, s.text, s.card != null))
            s.card?.let { c ->
                launch {
                    delay(1900)
                    cards.add(0, WelcomeCard(id, c.brand, c.name, c.label, c.amount, c.income))
                    while (cards.size > 3) cards.removeAt(cards.lastIndex)
                }
            }
            delay(1150)
        }
    }
    // Nothing grows or settles here: the screen slides in whole, so the only movement is sideways.
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(98.dp).fadeEdge(top = true)) {
            msgs.forEach { m -> androidx.compose.runtime.key(m.id) { FallingMessage(m) { msgs.remove(m) } } }
        }
        LogoMark(76f)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().height(150.dp).fadeEdge(top = false)) {
            cards.forEach { c -> androidx.compose.runtime.key(c.id) { WelcomeCardRow(c) } }
        }
    }
}

// A message falls towards the icon. A bank alert is taken in (it shrinks into the icon); the rest fade away on the way.
@Composable private fun FallingMessage(m: WelcomeMsg, onDone: () -> Unit) {
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(if (m.bank) 2600 else 1900, easing = androidx.compose.animation.core.LinearEasing))
        onDone()
    }
    fun lerp(a: Float, b: Float, x: Float) = a + (b - a) * x.coerceIn(0f, 1f)
    val t = p.value
    val y = if (m.bank) (if (t < 0.66f) lerp(-46f, 60f, t / 0.66f) else lerp(60f, 98f, (t - 0.66f) / 0.34f)) else lerp(-46f, 46f, t)
    val a = if (m.bank) (if (t < 0.14f) t / 0.14f else if (t < 0.66f) 1f else 1f - (t - 0.66f) / 0.34f)
        else (if (t < 0.18f) 0.9f * t / 0.18f else lerp(0.9f, 0f, (t - 0.18f) / 0.82f))
    val sc = if (m.bank && t > 0.66f) lerp(1f, 0.3f, (t - 0.66f) / 0.34f) else 1f
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.width(210.dp).graphicsLayer { translationY = y.dp.toPx(); alpha = a; scaleX = sc; scaleY = sc }
            .clip(RoundedCornerShape(13.dp)).background(ZColor.Card)
            .border(1.dp, if (m.bank) ZColor.Accent else ZColor.Line, RoundedCornerShape(13.dp)).padding(horizontal = 12.dp, vertical = 7.dp)
            .then(Unspoken)) {
            Text(m.sender, color = ZColor.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            Text(stringResource(m.text), color = ZColor.Ink, fontSize = 12.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

// A payment the icon found: its logo, who, how much. It grows into the list.
@Composable private fun WelcomeCardRow(c: WelcomeCard) {
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.animation.AnimatedVisibility(shown, enter = androidx.compose.animation.expandVertically(tween(450)) + androidx.compose.animation.fadeIn(tween(450))) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(44.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Card)
            .border(1.dp, ZColor.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp).then(Unspoken), verticalAlignment = Alignment.CenterVertically) {
            if (c.brand != null) BrandTile(c.brand, 30.dp)
            else Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.Income), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Payments, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(c.name?.let { stringResource(it) } ?: c.label, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text((if (c.income) "+" else "\u2212") + money(c.amount), color = if (c.income) ZColor.Income else ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// Fades one edge of what is inside to nothing, so things come and go softly.
private fun Modifier.fadeEdge(top: Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val stops = if (top) arrayOf(0f to Color.Transparent, 0.28f to Color.Black, 1f to Color.Black)
            else arrayOf(0f to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent)
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }

// What each Setting-up slide shows: the daily number, a bill reminder, and where the money went.
@Composable internal fun TipArt(which: Int) {
    Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
        when (which) {
            0 -> Column(Modifier.fillMaxWidth(0.82f).clip(RoundedCornerShape(16.dp)).background(ZColor.Tile).padding(14.dp).then(Unspoken)) {
                Text(stringResource(R.string.setup_art_safe), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(money(1240.0), color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.a_day), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Line)) {
                    Box(Modifier.weight(0.44f).fillMaxHeight().background(ZColor.Accent))
                    Box(Modifier.weight(0.16f).fillMaxHeight().background(Color(0xFFEAB308)))
                    Box(Modifier.weight(0.40f).fillMaxHeight())
                }
            }
            1 -> Column(Modifier.fillMaxWidth(0.82f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(12.dp).then(Unspoken),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(ZColor.Card), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Notifications, null, tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.nudge_bill), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(money(649.0), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth(0.84f).height(34.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Tile.copy(alpha = 0.45f))
                    .align(Alignment.CenterHorizontally))
            }
            else -> Column(Modifier.fillMaxWidth(0.82f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(
                    Triple(R.string.cat_food, 0xFFF97316, 0.34f), Triple(R.string.cat_shopping, 0xFFF59E0B, 0.22f),
                    Triple(R.string.cat_bills, 0xFF3B82F6, 0.18f), Triple(R.string.cat_travel, 0xFF8B5CF6, 0.14f),
                ).forEach { (name, colour, share) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(name), color = ZColor.InkSoft, fontSize = 12.sp, modifier = Modifier.width(66.dp))
                        Row(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Line)) {
                            // The biggest category fills the whole bar, so the rest of it is only drawn when there is some.
                            val filled = (share / 0.34f).coerceIn(0.01f, 1f)
                            Box(Modifier.weight(filled).fillMaxHeight().background(Color(colour)))
                            if (filled < 0.999f) Box(Modifier.weight(1f - filled).fillMaxHeight())
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("${(share * 100).toInt()}%", color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// The nudges, dropping in the way they really will. Three, slowly: a nudge when it matters is not a stream.
private val NUDGES = listOf(
    R.string.nudge_bill to R.string.nudge_bill_sub,
    R.string.nudge_card to R.string.nudge_card_sub,
    R.string.nudge_safe to R.string.nudge_safe_sub,
)

@Composable internal fun NudgeScene() {
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { repeat(NUDGES.size) { delay(if (it == 0) 500L else 1900L); shown++ } }
    Column(Modifier.fillMaxWidth().height(236.dp).fadeEdge(top = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The newest sits on top and pushes the rest down.
        NUDGES.indices.reversed().forEach { i ->
            androidx.compose.runtime.key(i) { NudgeRow(NUDGES[i].first, NUDGES[i].second, shown > i) }
        }
    }
}

@Composable private fun NudgeRow(title: Int, sub: Int, visible: Boolean) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.expandVertically(tween(430, easing = FastOutSlowInEasing)) +
            androidx.compose.animation.slideInVertically(tween(430, easing = FastOutSlowInEasing)) { -it / 2 } + fadeIn(tween(380)),
    ) {
        Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE9E4DD))
            .padding(horizontal = 12.dp).then(Unspoken), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { LogoMark(32f) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), color = Color(0xFF1D1B18), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(stringResource(sub), color = Color(0xFF55504A), fontSize = 12.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nudge_now), color = Color(0xFF77716A), fontSize = 11.sp)
        }
    }
}
