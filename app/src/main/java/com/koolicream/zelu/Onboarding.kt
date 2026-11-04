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
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable internal fun LockScreen(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().background(ZColor.Paper), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(72f)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.zelu_is_locked), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MutedText(stringResource(R.string.use_your_phone_s_pin), 13)
            Spacer(Modifier.height(22.dp))
            Cta(stringResource(R.string.unlock), onUnlock)
        }
    }
}

@Composable internal fun OnboardFlow(
    stage: Stage, denied: Boolean, scanDone: Int, scanTotal: Int,
    onBack: () -> Unit, onNext: () -> Unit, onAllow: (sms: Boolean, notif: Boolean) -> Unit, onRestore: () -> Unit = {}, onSavePassword: (String) -> Unit = {},
    smsGiven: Boolean = false, notifGiven: Boolean = false,
) {
    val step = when (stage) { Stage.PRIVACY -> 0; Stage.PERM -> 1; Stage.NOTIF -> 2; Stage.BACKUP -> 3; else -> -1 }
    Box(Modifier.fillMaxSize().background(ZColor.Paper).padding(28.dp)) {
        if (step >= 0) Row(Modifier.align(Alignment.TopCenter).padding(top = 20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable(enabled = step > 0) { onBack() }
                .then(if (step > 0) Modifier.buttonLabel("Back") else Unspoken), contentAlignment = Alignment.Center) {
                if (step > 0) Text("‹", color = ZColor.Ink, fontSize = 24.sp, modifier = Unspoken)
            }
            Spacer(Modifier.width(10.dp))
            (0..3).forEach { i ->
                Box(Modifier.weight(1f).padding(horizontal = 3.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (i <= step) ZColor.Ink else ZColor.Line))
            }
            Spacer(Modifier.width(46.dp))
        }
        if (stage == Stage.SCAN) SettingUp(scanDone, scanTotal)
        // One screen glides out as the next glides in, so the first run reads as one movement.
        else AnimatedContent(
            targetState = stage,
            modifier = Modifier.align(Alignment.Center),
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
                val comesIn = if (handover) fadeIn(tween(420, delayMillis = leaving))
                    else slideInHorizontally(tween(460, delayMillis = leaving, easing = FastOutSlowInEasing)) { it / 5 } +
                        fadeIn(tween(360, delayMillis = leaving))
                val goesOut = if (handover) fadeOut(tween(leaving))
                    else slideOutHorizontally(tween(leaving, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(leaving))
                // Nothing is clipped while the box grows from one screen's size to the next.
                ContentTransform(comesIn, goesOut,
                    sizeTransform = SizeTransform(clip = false) { _, _ -> tween(460, delayMillis = leaving, easing = FastOutSlowInEasing) })
            },
            label = "onboarding",
        ) { shownStage ->
            Column(Modifier.padding(top = 40.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (shownStage) {
                Stage.PRIVACY -> {
                    // A picture, not a list: every message stays inside the phone, which is locked, and the cloud is crossed out.
                    PrivacyPicture()
                    Text(stringResource(R.string.nothing_leaves_your_phone), color = ZColor.Ink, fontSize = 28.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Cta(stringResource(R.string.continue_label), onNext)
                    // A new install of Zelu: bring back what was set up before (categories, accounts, budgets...).
                    Text(stringResource(R.string.restore_from_backup), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onRestore() }.padding(horizontal = 18.dp, vertical = 8.dp))
                }
                Stage.PERM -> {
                    // The ask shows the thing it is asking to do: messages fall into the icon and come out as payments.
                    WelcomeScene()
                    Text(stringResource(R.string.welcome_headline), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Cta(stringResource(if (smsGiven) R.string.continue_label else R.string.allow_messages)) {
                        if (smsGiven) onNext() else onAllow(true, false)
                    }
                    if (denied) Text(stringResource(R.string.sms_is_needed_to_read),
                        color = ZColor.Warn, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Stage.BACKUP -> BackupAsk(onSavePassword, onNext)
                Stage.NOTIF -> {
                    // The same again: the nudges drop in the way they really will, then you say yes or not now.
                    NudgeScene()
                    Text(stringResource(R.string.nudge_headline), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Cta(stringResource(if (notifGiven) R.string.continue_label else R.string.allow_notifications)) {
                        if (notifGiven) onNext() else onAllow(false, true)
                    }
                    Text(stringResource(R.string.not_now), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onNext() }.padding(horizontal = 18.dp, vertical = 8.dp))
                }
                else -> SplashBrand()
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
        tween(600, easing = FastOutSlowInEasing), label = "privacy-lock")
    Column(Modifier.fillMaxWidth().spoken(stringResource(R.string.privacy_picture_description)),
        horizontalAlignment = Alignment.CenterHorizontally) {
        // Nothing goes up to the cloud; it fades back as the phone closes.
        Icon(Icons.Rounded.CloudOff, null, tint = ZColor.Muted,
            modifier = Modifier.size(40.dp).graphicsLayer { alpha = 1f - 0.55f * closed })
        Spacer(Modifier.height(12.dp))
        Column(Modifier.width(200.dp).clip(RoundedCornerShape(28.dp)).background(ZColor.Card)
            .border(2.dp, ZColor.Ink, RoundedCornerShape(28.dp)).padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ZColor.Line))
            Spacer(Modifier.height(12.dp))
            lines.forEachIndexed { i, (sender, text, bank) ->
                val a by animateFloatAsState(if (shown > i) 1f else 0f, tween(450, easing = FastOutSlowInEasing), label = "privacy-line$i")
                Column(Modifier.padding(bottom = 7.dp).graphicsLayer { alpha = a; translationY = (1f - a) * 12.dp.toPx() }
                    .fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(ZColor.Tile)
                    .border(1.dp, if (bank) ZColor.Accent else ZColor.Line, RoundedCornerShape(11.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp).then(Unspoken)) {
                    Text(sender, color = ZColor.Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                    Text(stringResource(text), color = ZColor.Ink, fontSize = 11.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            // The lock closes under them, on its own line, once they are all in.
            Spacer(Modifier.height(5.dp))
            Box(Modifier.graphicsLayer { alpha = closed; scaleX = 0.6f + 0.4f * closed; scaleY = 0.6f + 0.4f * closed }
                .size(40.dp).clip(CircleShape).background(ZColor.Accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, null, tint = ZColor.AccentInk, modifier = Modifier.size(21.dp))
            }
        }
    }
}

// The first read: an honest count with a bar at the top, and the rest of the screen says what the app does while you wait.
@Composable private fun SettingUp(done: Int, total: Int) {
    val frac by animateFloatAsState(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f, tween(300), label = "read")
    Column(Modifier.fillMaxSize().padding(top = 26.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.setup_reading), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.setup_count, "%,d".format(done), "%,d".format(total)), color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        ReadingBar(frac)
        SetupTips(Modifier.weight(1f).padding(top = 20.dp, bottom = 10.dp))
    }
}

// The bar fills with the theme's own colours and a soft light keeps moving along the part that is done, so the screen
// never looks stuck while a long read goes on.
@Composable private fun ReadingBar(frac: Float) {
    val shine = androidx.compose.animation.core.rememberInfiniteTransition(label = "shine")
    val sweep by shine.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(1700, easing = androidx.compose.animation.core.LinearEasing)),
        label = "sweep")
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(11.dp)) {
        val round = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
        drawRoundRect(ZColor.Line, cornerRadius = round)
        val done = size.width * frac
        if (done <= 0.5f) return@Canvas
        val filled = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, done, size.height, round))
        }
        clipPath(filled) {
            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(ZColor.Accent, Color(0xFFEAB308)), endX = size.width),
                size = androidx.compose.ui.geometry.Size(done, size.height))
            // one soft band travelling along what is already read
            val band = size.width * 0.34f
            val x = -band + sweep * (done + band)
            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent), startX = x, endX = x + band),
                size = androidx.compose.ui.geometry.Size(done, size.height))
        }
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
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card)
        .border(1.dp, ZColor.Line, RoundedCornerShape(20.dp)).padding(vertical = 28.dp, horizontal = 20.dp),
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
                    slideInHorizontally(tween(560, easing = FastOutSlowInEasing)) { it },
                    slideOutHorizontally(tween(560, easing = FastOutSlowInEasing)) { -it },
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
                Text(stringResource(title), color = ZColor.Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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

// The last question: a password for the weekly backup. A backup is what lets a new phone, or a new install, get everything
// back, and it is locked with this password, which Zelu cannot recover. Nothing here can be skipped by accident: it is one
// field pair and two buttons.
@Composable private fun BackupAsk(onSave: (String) -> Unit, onSkip: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    val field = Modifier.fillMaxWidth()
    Box(Modifier.size(84.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Lock, null, tint = ZColor.Accent, modifier = Modifier.size(40.dp))
    }
    Text(stringResource(R.string.backup_ask_title), color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(stringResource(R.string.backup_ask_sub), color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    androidx.compose.material3.OutlinedTextField(value = pw, onValueChange = { pw = it; problem = null }, singleLine = true,
        label = { Text(stringResource(R.string.password)) },
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
        modifier = field)
    androidx.compose.material3.OutlinedTextField(value = again, onValueChange = { again = it; problem = null }, singleLine = true,
        label = { Text(stringResource(R.string.type_it_again)) },
        isError = problem != null,
        supportingText = { problem?.let { Text(stringResource(it, BackupCrypto.MIN_PASSWORD)) } },
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
        modifier = field)
    Cta(stringResource(R.string.save_password)) {
        when {
            pw.length < BackupCrypto.MIN_PASSWORD -> problem = R.string.use_at_least_characters
            pw != again -> problem = R.string.the_two_passwords_don_t
            else -> onSave(pw)
        }
    }
    Text(stringResource(R.string.not_now), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onSkip() }.padding(horizontal = 18.dp, vertical = 8.dp))
}
