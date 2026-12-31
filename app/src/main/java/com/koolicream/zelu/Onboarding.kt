package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable internal fun LockScreen(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().zPage(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(72f)
            Spacer(Modifier.height(18.dp))
            // The app's own font and the design's main button: black, 52 tall, 16 corners.
            Text(stringResource(R.string.zelu_is_locked), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = FlFont)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.use_your_phone_s_pin), color = ZColor.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, fontFamily = FlFont,
                modifier = Modifier.padding(horizontal = 32.dp))
            Spacer(Modifier.height(24.dp))
            RvPrimaryButton(stringResource(R.string.unlock), modifier = Modifier.padding(horizontal = 32.dp), onClick = onUnlock)
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable internal fun OnboardFlow(
    stage: Stage, refused: SmsRefusal?, scanDone: Int, scanTotal: Int, scanFound: Int,
    onBack: () -> Unit, onNext: () -> Unit, onAllow: (sms: Boolean, notif: Boolean) -> Unit, onRestore: () -> Unit = {}, onDemo: () -> Unit = {}, onSavePassword: (String) -> Unit = {},
    smsGiven: Boolean = false, notifGiven: Boolean = false, onSettings: () -> Unit = {},
) {
    val denied = refused == SmsRefusal.ONLY_SETTINGS
    // First launch: the coin carries you through name, month, messages and reminders on a plain page.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Only on a phone where the first questions were never answered: later starts without messages access go straight to Home.
    val fresh = stage == Stage.SPLASH && !ctx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getBoolean("onboarded", false) && androidx.core.content.ContextCompat.checkSelfPermission(ctx,
        android.Manifest.permission.READ_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED
    if (fresh || stage in FIRST_LAUNCH) {
        androidx.compose.runtime.SideEffect { Opening.done = true }
        FirstLaunchFlow(stage) { s ->
            when (s) {
                Stage.SPLASH -> FlIntro(onNext)
                Stage.NAME -> FlName(onNext)
                Stage.MONTH -> FlMonth(onNext)
                Stage.PERM -> FlSms(refused, smsGiven, { onAllow(true, false) }, onSettings, onNext, onDemo, onRestore)
                Stage.NOTIF -> FlNudge(notifGiven, { onAllow(false, true) }, onNext)
                Stage.SCAN -> FlScan(scanDone, scanTotal, scanFound)
                else -> Box(Modifier.fillMaxSize())
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().zPage().systemBarsPadding().imePadding().padding(horizontal = 24.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
        if (stage == Stage.SCAN) SettingUp(scanDone, scanTotal, notifGiven) { onAllow(false, true) }
        // One screen glides out as the next glides in, so the first run reads as one movement.
        else AnimatedContent(
            targetState = stage,
            modifier = Modifier.fillMaxSize(),
            // Both screens are drawn from the same middle. Without this they are lined up top-left while the box resizes,
            // which slides the icon down and to the right as one screen hands over to the next.
            contentAlignment = Alignment.Center,
            transitionSpec = {
                // The opening screen holds the icon in the middle and Welcome keeps it there, so it dissolves rather than
                // sliding away; from Welcome on, each screen glides out as the next glides in.
                // One screen leaves before the next arrives. Overlapping them put two half-faded screens on top of each
                // other, which read as a mess; this hands over cleanly.
                val handover = initialState == Stage.SPLASH || targetState == Stage.SPLASH
                val leaving = if (handover) 220 else 190
                val comesIn = if (handover) fadeIn(tween(260, delayMillis = leaving))
                    else slideInHorizontally(tween(320, delayMillis = leaving, easing = ZEaseOut)) { it / 5 } +
                        fadeIn(tween(260, delayMillis = leaving))
                val goesOut = if (handover) fadeOut(tween(leaving))
                    else slideOutHorizontally(tween(leaving, easing = ZEaseOut)) { -it / 6 } + fadeOut(tween(leaving))
                // Nothing is clipped while the box grows from one screen's size to the next.
                ContentTransform(comesIn, goesOut,
                    sizeTransform = SizeTransform(clip = false) { _, _ -> tween(320, delayMillis = leaving, easing = ZEaseOut) })
            },
            label = "onboarding",
        ) { shownStage ->
            // Short screens sit in the middle; a tall one (large text) scrolls, starting under the progress bar.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewH = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().heightIn(min = viewH).padding(top = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
            when (shownStage) {
                Stage.PRIVACY -> {
                    // A picture, not a list: every message stays inside the phone, which is locked, and the cloud is crossed out.
                    PrivacyPicture()
                    Text(stringResource(R.string.nothing_leaves_your_phone), color = ZColor.Ink, fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Cta(stringResource(R.string.continue_label), onNext)
                    // A new install of Zelu: bring back what was set up before (categories, accounts, budgets...).
                    Text(stringResource(R.string.restore_from_backup), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable { onRestore() }.padding(horizontal = 18.dp, vertical = 8.dp))
                }
                Stage.PERM -> {
                    // The ask shows the thing it is asking to do: messages fall into the icon and come out as payments.
                    WelcomeScene()
                    Text(stringResource(R.string.welcome_headline), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center)
                    // The privacy promise, which had its own screen, now sits under the headline.
                    Text(stringResource(R.string.perm_sub), color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
                    // The written disclosure Google asks for: what is read, where it stays, what is ignored.
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp))
                        .border(1.dp, ZColor.Line, zRound(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        listOf(R.string.sms_why_1, R.string.sms_why_2, R.string.sms_why_3).forEach { id ->
                            Row(Modifier.padding(vertical = 4.dp)) {
                                Box(Modifier.size(20.dp).clip(zRound(10.dp)).background(ZColor.Line), contentAlignment = Alignment.Center) {
                                    ZGlyph("✓", color = ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(id), color = ZColor.Ink, fontSize = 13.5.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                    if (denied) Text(stringResource(R.string.sms_is_needed_to_read),
                        color = ZColor.Warn, fontSize = 13.sp, textAlign = TextAlign.Center)
                    // Denied once: ask again. Denied twice, Android won't show the question, so the button opens Settings.
                    Cta(stringResource(when { smsGiven -> R.string.continue_label; denied -> R.string.open_settings; else -> R.string.allow_sms_access })) {
                        when { smsGiven -> onNext(); denied -> onSettings(); else -> onAllow(true, false) }
                    }
                    if (denied) QuietButton(stringResource(R.string.allow_sms_access)) { onAllow(true, false) }
                    if (!smsGiven) QuietButton(stringResource(R.string.try_sample_data)) { onDemo() }
                    if (!smsGiven) QuietButton(stringResource(R.string.restore_from_backup)) { onRestore() }
                }
                Stage.NAME -> NameAsk(onNext)
                Stage.MONTH -> MonthAsk(onNext)
                Stage.BACKUP -> BackupAsk(onSavePassword, onNext)
                Stage.NOTIF -> {
                    // The same again: the nudges drop in the way they really will, then you say yes or not now.
                    NudgeScene()
                    Text(stringResource(R.string.nudge_headline), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Cta(stringResource(if (notifGiven) R.string.continue_label else R.string.allow_notifications)) {
                        if (notifGiven) onNext() else onAllow(false, true)
                    }
                    Text(stringResource(R.string.not_now), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable { onNext() }.padding(horizontal = 18.dp, vertical = 8.dp))
                }
                // While saved data loads the phone's own launch picture still stands (see Opening).
                else -> {}
            }
            }
            }
            }
        }
        }
    }
}

// The privacy promise as a picture: the cloud is crossed out, and every message there is sits inside the phone, locked.
@Composable private fun PrivacyPicture() {
    val lines = listOf(
        Triple("HDFCBK", R.string.welcome_sms_swiggy, true),
        Triple("MESSAGE", R.string.welcome_sms_otp, false),
        Triple("MUM", R.string.welcome_sms_chat, false),
    )
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { repeat(lines.size) { delay(620); shown++ } }
    val closed by animateFloatAsState(if (shown >= lines.size) 1f else 0f,
        tween(600, easing = ZEaseOut), label = "privacy-lock")
    Column(Modifier.fillMaxWidth().spoken(stringResource(R.string.privacy_picture_description)),
        horizontalAlignment = Alignment.CenterHorizontally) {
        // Nothing goes up to the cloud; it fades back as the phone closes.
        Icon(Icons.Rounded.CloudOff, null, tint = ZColor.Muted,
            modifier = Modifier.size(40.dp).graphicsLayer { alpha = 1f - 0.55f * closed })
        Spacer(Modifier.height(12.dp))
        Column(Modifier.width(200.dp).zCard(zRound(28.dp))
            .border(2.dp, ZColor.Ink, zRound(28.dp)).padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(44.dp).height(4.dp).clip(zRound(2.dp)).background(ZColor.Line))
            Spacer(Modifier.height(12.dp))
            lines.forEachIndexed { i, (sender, text, bank) ->
                val a by animateFloatAsState(if (shown > i) 1f else 0f, tween(450, easing = ZEaseOut), label = "privacy-line$i")
                Column(Modifier.padding(bottom = 7.dp).graphicsLayer { alpha = a; translationY = (1f - a) * 12.dp.toPx() }
                    .fillMaxWidth().clip(zRound(11.dp)).background(ZColor.Tile)
                    .border(1.dp, if (bank) ZColor.Accent else ZColor.Line, zRound(11.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp).then(Unspoken)) {
                    Text(sender, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(text), color = ZColor.Ink, fontSize = 12.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            // The lock closes under them, on its own line, once they are all in.
            Spacer(Modifier.height(5.dp))
            Box(Modifier.graphicsLayer { alpha = closed; scaleX = 0.6f + 0.4f * closed; scaleY = 0.6f + 0.4f * closed }
                .size(40.dp).zFill(CircleShape, ZColor.Accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, null, tint = ZColor.AccentInk, modifier = Modifier.size(21.dp))
            }
        }
    }
}

// The first read: an honest count with a bar at the top, and the rest of the screen says what the app does while you wait.
@Composable private fun SettingUp(done: Int, total: Int, notifGiven: Boolean, onNotif: () -> Unit) {
    val notifCtx = androidx.compose.ui.platform.LocalContext.current
    var notifAsked by remember { mutableStateOf(false) }
    val askNotif = !notifGiven && !notifAsked && android.os.Build.VERSION.SDK_INT >= 33 && !Notifier.enabled(notifCtx)
    val frac by animateFloatAsState(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f, tween(300), label = "read")
    Column(Modifier.fillMaxSize().padding(top = 26.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.setup_reading), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.setup_count, groupIndian(done.toLong()), groupIndian(total.toLong())), color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        ReadingBar(frac)
        SetupTips(Modifier.weight(1f).padding(top = 20.dp, bottom = 10.dp))
        // Asked while Zelu reads, so it costs no extra screen. The buttons sit at the bottom, above the phone's bar.
        if (askNotif) Column(Modifier.fillMaxWidth().zCard(zRound(20.dp), outline = true).padding(16.dp)) {
            Text(stringResource(R.string.setup_nudge_t), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.setup_nudge_s), color = ZColor.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuietButton(stringResource(R.string.not_now)) { notifAsked = true }
                Spacer(Modifier.width(8.dp))
                PrimaryButton(stringResource(R.string.setup_nudge_on), true, Modifier.weight(1f)) { notifAsked = true; onNotif() }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// The bar fills with the theme's accent. It holds still: a moving highlight would read as a loading spinner.
@Composable private fun ReadingBar(frac: Float) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(11.dp)) {
        val round = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
        drawRoundRect(ZColor.Line, cornerRadius = round)
        val done = size.width * frac
        if (done <= 0.5f) return@Canvas
        drawRoundRect(ZColor.Accent, size = androidx.compose.ui.geometry.Size(done, size.height), cornerRadius = round)
    }
}

// Three slides that change by themselves while the messages are read.
@Composable private fun SetupTips(modifier: Modifier = Modifier) {
    val tips = listOf(
        Triple(Icons.Rounded.AccountBalanceWallet, R.string.setup_tip1_title, R.string.setup_tip1_sub),
        Triple(Icons.Rounded.Receipt, R.string.setup_tip2_title, R.string.setup_tip2_sub),
        Triple(Icons.Rounded.PieChart, R.string.setup_tip3_title, R.string.setup_tip3_sub),
    )
    var at by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3400); at = (at + 1) % tips.size } }
    Column(modifier.fillMaxWidth().zCard(zRound(20.dp))
        .border(1.dp, ZColor.Line, zRound(20.dp)).padding(vertical = 28.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Spacer(Modifier.weight(1f))
        // A filmstrip: one slide moves out to the left exactly as the next moves in from the right, both whole, both the
        // same height. No fading and no resizing, so nothing drifts up or down on the way.
        AnimatedContent(
            targetState = at,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
            transitionSpec = {
                ContentTransform(
                    slideInHorizontally(tween(320, easing = ZEaseOut)) { it },
                    slideOutHorizontally(tween(320, easing = ZEaseOut)) { -it },
                    sizeTransform = SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() },
                )
            },
            label = "tip",
        ) { i ->
            val (_, title, sub) = tips[i]
            Column(Modifier.fillMaxWidth().height(248.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                TipArt(i)
                Spacer(Modifier.height(14.dp))
                Text(stringResource(title), color = ZColor.Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(sub), color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tips.indices.forEach { i ->
                Box(Modifier.height(6.dp).width(if (i == at) 16.dp else 6.dp).clip(CircleShape).background(if (i == at) ZColor.Accent else ZColor.Line))
            }
        }
    }
}

// ---- the welcome scene ----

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

@Composable private fun WelcomeScene() {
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
        Box(Modifier.fillMaxWidth().height(72.dp).fadeEdge(top = true)) {
            msgs.forEach { m -> androidx.compose.runtime.key(m.id) { FallingMessage(m) { msgs.remove(m) } } }
        }
        LogoMark(76f)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().height(110.dp).fadeEdge(top = false)) {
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
            .zCard(zRound(13.dp))
            .border(1.dp, if (m.bank) ZColor.Accent else ZColor.Line, zRound(13.dp)).padding(horizontal = 12.dp, vertical = 7.dp)
            .then(Unspoken)) {
            Text(m.sender, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(m.text), color = ZColor.Ink, fontSize = 12.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

// A payment the icon found: its logo, who, how much. It grows into the list.
@Composable private fun WelcomeCardRow(c: WelcomeCard) {
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.animation.AnimatedVisibility(shown, enter = androidx.compose.animation.expandVertically(tween(300, easing = ZEaseOut)) + androidx.compose.animation.fadeIn(tween(260))) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(44.dp).zCard(zRound(14.dp))
            .border(1.dp, ZColor.Line, zRound(14.dp)).padding(horizontal = 12.dp).then(Unspoken), verticalAlignment = Alignment.CenterVertically) {
            if (c.brand != null) BrandTile(c.brand, 30.dp)
            else Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.Income), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Payments, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(c.name?.let { stringResource(it) } ?: c.label, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text((if (c.income) "+" else "\u2212") + money(c.amount), color = if (c.income) ZColor.Income else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
@Composable private fun TipArt(which: Int) {
    Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
        when (which) {
            0 -> Column(Modifier.fillMaxWidth(0.82f).clip(zRound(16.dp)).background(ZColor.Tile).padding(14.dp).then(Unspoken)) {
                Text(stringResource(R.string.setup_art_safe), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(money(1240.0), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.a_day), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Line)) {
                    Box(Modifier.weight(0.44f).fillMaxHeight().background(ZColor.Accent))
                    Box(Modifier.weight(0.16f).fillMaxHeight().background(Color(0xFFEAB308)))
                    Box(Modifier.weight(0.40f).fillMaxHeight())
                }
            }
            1 -> Column(Modifier.fillMaxWidth(0.82f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Tile).padding(12.dp).then(Unspoken),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).zCard(CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Notifications, null, tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.nudge_bill), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(money(649.0), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.fillMaxWidth(0.84f).height(34.dp).clip(zRound(14.dp)).background(ZColor.Tile.copy(alpha = 0.45f))
                    .align(Alignment.CenterHorizontally))
            }
            else -> Column(Modifier.fillMaxWidth(0.82f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(
                    Triple(R.string.cat_food, 0xFFF97316, 0.34f), Triple(R.string.cat_shopping, 0xFFF59E0B, 0.22f),
                    Triple(R.string.cat_bills, 0xFF3B82F6, 0.18f), Triple(R.string.cat_travel, 0xFF8B5CF6, 0.14f),
                ).forEach { (name, colour, share) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(name), color = ZColor.InkSoft, fontSize = 12.sp, modifier = Modifier.width(66.dp))
                        Row(Modifier.weight(1f).height(8.dp).clip(zRound(4.dp)).background(ZColor.Line)) {
                            // The biggest category fills the whole bar, so the rest of it is only drawn when there is some.
                            val filled = (share / 0.34f).coerceIn(0.01f, 1f)
                            Box(Modifier.weight(filled).fillMaxHeight().background(Color(colour)))
                            if (filled < 0.999f) Box(Modifier.weight(1f - filled).fillMaxHeight())
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("${(share * 100).toInt()}%", color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

@Composable private fun NudgeScene() {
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
        enter = androidx.compose.animation.expandVertically(tween(300, easing = ZEaseOut)) +
            androidx.compose.animation.slideInVertically(tween(300, easing = ZEaseOut)) { -it / 2 } + fadeIn(tween(260)),
    ) {
        Row(Modifier.fillMaxWidth().height(58.dp).zCard(zRound(20.dp))
            .border(1.dp, ZColor.Line, zRound(20.dp))
            .padding(horizontal = 12.dp).then(Unspoken), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(zRound(9.dp)), contentAlignment = Alignment.Center) { LogoMark(32f) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), color = ZColor.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(stringResource(sub), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nudge_now), color = ZColor.Muted, fontSize = 12.sp)
        }
    }
}

// The first question after the privacy notice: what to call the person. Skipping keeps the Zelu name on the home screen.
@Composable private fun NameAsk(onNext: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember { mutableStateOf(Profile.name(context)) }
    Box(Modifier.size(84.dp).clip(zIconShape()).background(ZColor.Tile), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Person, null, tint = ZColor.Accent, modifier = Modifier.size(40.dp))
    }
    Text(stringResource(R.string.name_ask_title), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Text(stringResource(R.string.name_ask_sub), color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    // An underlined field, the same as the name prompt for people who already use Zelu.
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.your_name), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.text.BasicTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Medium),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (name.isEmpty()) Text(stringResource(R.string.name_example), color = ZColor.Muted, fontSize = 22.sp)
                    inner()
                }
            })
        Box(Modifier.fillMaxWidth().height(2.dp).background(ZColor.Accent))
    }
    Cta(stringResource(R.string.continue_label)) {
        Profile.save(context, name)
        Profile.markAsked(context)
        onNext()
    }
    Text(stringResource(R.string.skip_label), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(zRound(10.dp)).clickable { Profile.markAsked(context); onNext() }.padding(horizontal = 18.dp, vertical = 8.dp))
}

// A rule chip: grey with a dot until the rule is met, then green with a tick that draws in.
@Composable private fun PwRule(ok: Boolean, text: String) {
    val t by animateFloatAsState(if (ok) 1f else 0f, tween(if (noMotion()) 0 else 240, easing = ZEaseOut), label = "rule")
    val fg = androidx.compose.ui.graphics.lerp(ZColor.Muted, ZColor.Income, t)
    Row(Modifier.clip(zRound(16.dp)).background(androidx.compose.ui.graphics.lerp(ZColor.Tile, ZColor.Income.copy(alpha = 0.14f), t))
        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
            val w = size.width
            if (t < 0.5f) drawCircle(fg, radius = w * 0.17f * (1f - t * 2f))
            if (t > 0f) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.12f, w * 0.52f); lineTo(w * 0.4f, w * 0.78f); lineTo(w * 0.9f, w * 0.24f)
                }
                val m = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
                val part = androidx.compose.ui.graphics.Path()
                m.getSegment(0f, m.length * t, part, true)
                drawPath(part, fg, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.16f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

// A lock that acts out the state: the shackle stands open until both passwords match, then drops shut and turns green.
@Composable private fun BackupLock(locked: Boolean) {
    val t by animateFloatAsState(if (locked) 1f else 0f, tween(if (noMotion()) 0 else 380, easing = ZEaseOut), label = "lock")
    val tone = androidx.compose.ui.graphics.lerp(ZColor.Accent, ZColor.Income, t)
    Box(Modifier.size(84.dp).clip(zIconShape()).background(androidx.compose.ui.graphics.lerp(ZColor.Tile, ZColor.Income.copy(alpha = 0.16f), t)),
        contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(40.dp)) {
            val w = size.width
            val lift = (1f - t) * w * 0.14f
            val shackle = androidx.compose.ui.graphics.Path().apply {
                // Open: the right leg lifts clear of the body; shut: both legs sit inside it.
                moveTo(w * 0.32f, w * 0.48f - lift * 0.2f)
                lineTo(w * 0.32f, w * 0.32f - lift)
                cubicTo(w * 0.32f, w * 0.12f - lift, w * 0.68f, w * 0.12f - lift, w * 0.68f, w * 0.32f - lift)
                lineTo(w * 0.68f, w * 0.48f - lift * 1.6f)
            }
            drawPath(shackle, tone, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.09f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawRoundRect(tone, topLeft = androidx.compose.ui.geometry.Offset(w * 0.2f, w * 0.44f),
                size = androidx.compose.ui.geometry.Size(w * 0.6f, w * 0.44f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.1f))
            drawCircle(ZColor.Card, radius = w * 0.055f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, w * 0.64f))
        }
    }
}

// A filled password field: tinted surface, a purple edge while typing in it, and an optional trailing slot.
@Composable private fun PwField(value: String, onChange: (String) -> Unit, label: String, shown: Boolean, error: Boolean,
                                trailing: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(16.dp)).background(ZColor.Paper)
            .border(if (focused || error) 1.5.dp else 1.dp, when { error -> ZColor.Warn; focused -> ZColor.Accent; else -> Color.Transparent }, zRound(16.dp))
            .padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(value = value, onValueChange = onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent),
                visualTransformation = if (shown) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                modifier = Modifier.weight(1f).padding(vertical = 16.dp).onFocusChanged { focused = it.isFocused })
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { trailing() }
        }
    }
}

// The last question: a password for the weekly backup. A backup is what lets a new phone, or a new install, get everything
// back, and it is locked with this password, which Zelu cannot recover.
@Composable private fun BackupAsk(onSave: (String) -> Unit, onSkip: () -> Unit) {
    BackupPasswordForm(stringResource(R.string.backup_ask_title), stringResource(R.string.not_now), onSave, onSkip)
}

/** The password form shared by onboarding and the menu: the lock, title, one card with both fields, the strength bar and
 *  rule chips, the can't-reset note, Save, and a quiet second action (Not now or Cancel). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun BackupPasswordForm(title: String, secondary: String, onSave: (String) -> Unit, onSkip: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    var shown by remember { mutableStateOf(false) }
    val hasNumber = pw.any { it.isDigit() }
    val hasSymbol = pw.any { !it.isLetterOrDigit() }
    val longEnough = pw.length >= BackupCrypto.MIN_PASSWORD
    val score = listOf(longEnough, hasNumber, hasSymbol, pw.length >= 12).count { it }
    val matches = longEnough && again == pw
    val mismatch = again.isNotEmpty() && !pw.startsWith(again) && again != pw
    BackupLock(matches)
    Text(title, color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Text(stringResource(R.string.backup_ask_sub), color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    Column(Modifier.fillMaxWidth().lift(zRound(24.dp), 1).zCard(zRound(24.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PwField(pw, { pw = it; problem = null }, stringResource(R.string.password), shown, problem == R.string.use_at_least_characters) {
            androidx.compose.material3.IconButton(onClick = { shown = !shown }) {
                Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    stringResource(if (shown) R.string.hide_password else R.string.show_password), tint = ZColor.Muted)
            }
        }
        // One bar that fills as the password gets stronger, with the level beside it.
        val fill by animateFloatAsState(if (pw.isEmpty()) 0f else (score.coerceAtLeast(1) / 4f), tween(if (noMotion()) 0 else 300, easing = ZEaseOut), label = "bar")
        val tone = when { score >= 3 -> ZColor.Income; score == 2 -> ZColor.Accent; else -> ZColor.Warn }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(6.dp).clip(zRound(3.dp)).background(ZColor.Line)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(zRound(3.dp)).background(tone))
            }
            if (pw.isNotEmpty()) {
                Spacer(Modifier.width(16.dp))
                Text(stringResource(if (score >= 3) R.string.pw_strength_strong else if (score == 2) R.string.pw_strength_fair else R.string.pw_strength_weak),
                    color = tone, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PwRule(longEnough, stringResource(R.string.pw_rule_length, BackupCrypto.MIN_PASSWORD))
            PwRule(hasNumber, stringResource(R.string.pw_rule_number))
            PwRule(hasSymbol, stringResource(R.string.pw_rule_symbol))
        }
        // The second field opens only once the first one is long enough, so the screen starts calm.
        androidx.compose.animation.AnimatedVisibility(longEnough || again.isNotEmpty(),
            enter = androidx.compose.animation.expandVertically(tween(if (noMotion()) 0 else 260, easing = ZEaseOut)) + fadeIn(tween(if (noMotion()) 0 else 200)),
            exit = androidx.compose.animation.shrinkVertically(tween(if (noMotion()) 0 else 200)) + fadeOut(tween(if (noMotion()) 0 else 150))) {
            Column {
                PwField(again, { again = it; problem = null }, stringResource(R.string.type_it_again), shown, mismatch || problem == R.string.the_two_passwords_don_t) {
                    if (matches) Icon(Icons.Rounded.Check, stringResource(R.string.passwords_match), tint = ZColor.Income)
                }
                if (mismatch || problem == R.string.the_two_passwords_don_t)
                    Text(stringResource(R.string.pw_no_match_yet), color = ZColor.Warn, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (problem == R.string.use_at_least_characters)
            Text(stringResource(R.string.use_at_least_characters, BackupCrypto.MIN_PASSWORD), color = ZColor.Warn, fontSize = 13.sp)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Icon(Icons.Rounded.Info, null, tint = ZColor.Muted, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.pw_cant_reset), color = ZColor.Muted, fontSize = 13.sp)
    }
    // Save stays dimmed until both fields are valid; a tap while dimmed says what is missing.
    val ready = matches
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = if (ready) 1f else 0.45f }.lift(zRound(26.dp), if (ready) 2 else 0)
        .zFill(zRound(26.dp), ZColor.Accent).clickable {
            when {
                !longEnough -> problem = R.string.use_at_least_characters
                pw != again -> problem = R.string.the_two_passwords_don_t
                else -> onSave(pw)
            }
        }.padding(vertical = 15.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.save_password), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
    Text(secondary, color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(zRound(10.dp)).clickable { onSkip() }.padding(horizontal = 18.dp, vertical = 8.dp))
}
