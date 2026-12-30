package com.koolicream.zelu

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Revamp module: the card wallet (mock "Zelu revamp: card wallet"). Self-contained; a page plugs it in by
 * building [WalletCard]s and passing callbacks. Nothing here reads storage on its own.
 */
internal data class WalletCard(
    val account: String,          // key passed back in callbacks
    val name: String,             // big title on the card ("HDFC")
    val bank: String,             // small line under it ("HDFC BANK")
    val credit: Boolean,
    val last4: String,
    val network: String,          // "Visa", "RuPay"… or ""
    val amountLabel: String,      // "Used" / "Balance"
    val amount: Double,
    val limit: Double? = null,    // credit limit, if known
    val used: Double? = null,
    val dueAmount: Double? = null,
    val dueDate: String? = null,  // YYYY-MM-DD
    val spentThisMonth: Double = 0.0,
    val paymentsThisMonth: Int = 0,
    val recent: List<Row> = emptyList(),
    val finish: Int = 0,          // which of FINISHES, kept per card
)

/** One card's three switches under "Card settings". */
internal data class WalletSettings(val remind: Boolean = true, val countInBudget: Boolean = true, val showOnHome: Boolean = false)

internal data class Finish(val stops: List<Color>, val light: Boolean, val line: Color, val mid: Float = 0.55f)
internal val FINISHES = listOf(
    Finish(listOf(Color(0xFF5A3A22), Color(0xFF8A5A34), Color(0xFF3E2716)), false, Color(0xFFF3D9B0), 0.45f),   // copper
    Finish(listOf(Color(0xFF252525), Color(0xFF444444), Color(0xFF1C1C1C)), false, Color(0xFFD8D8D8)),   // charcoal
    Finish(listOf(Color(0xFFE9E4DA), Color(0xFFCFC6B6), Color(0xFFF4F0E8)), true, Color(0xFF8C7B62)),    // pearl
    Finish(listOf(Color(0xFF1B1D22), Color(0xFF3A3D46), Color(0xFF121317)), false, Color(0xFFC9CCD6)),   // graphite
)

/** Text sits in the middle of its line, as on the design page. */
internal val MidLine = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)

/** The design's shadows: (down, blur, strength) in dp, one or two under each other. */
internal fun Modifier.softShadow(shape: androidx.compose.ui.graphics.Shape, vararg layers: Triple<Float, Float, Float>, ink: Color = Color(0xFF0F141E)): Modifier = drawBehind {
    val path = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    // Only outside the shape, so nothing pale shows at the edge of a dark card.
    clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) { drawIntoCanvas { c -> layers.forEach { (y, blur, a) ->
        val p = androidx.compose.ui.graphics.Paint().apply { color = Color.White }
        p.asFrameworkPaint().setShadowLayer(blur.dp.toPx() * 0.85f, 0f, y.dp.toPx(), ink.copy(alpha = a).toArgb())
        c.drawPath(path, p)
    } } }
}

internal const val STEP = 62     // dp between stacked cards
internal const val CARD_H = 194  // dp

@Composable internal fun CardWalletScreen(
    cards: List<WalletCard>,
    settings: Map<String, WalletSettings>,
    onSettings: (String, WalletSettings) -> Unit,
    onRowClick: (Row) -> Unit,
    onBack: () -> Unit,
    startAccount: String? = null,
) {
    if (cards.isEmpty()) return
    val scope = rememberCoroutineScope()
    val still = rememberReduceMotion()
    // order[p] = card index at stack position p; the last one is the front card.
    // Kept while the same cards are shown: a new payment on one doesn't put the stack back or close the open card.
    val ids = cards.map { it.account }
    val order = remember(ids) { mutableStateListOf<Int>().apply {
        addAll(cards.indices); startAccount?.let { a -> cards.indexOfFirst { it.account == a }.takeIf { it >= 0 }?.let { remove(it); add(it) } } } }
    var openIdx by remember(ids) { mutableIntStateOf(-1) }
    val xs = remember(ids) { cards.map { Animatable(0f) } }
    val tapRot = remember(ids) { mutableStateMapOf<Int, Boolean>() }       // sideways offset (px) while sliding or swiping
    var lifted by remember { mutableIntStateOf(-1) }                  // card drawn on top during a move
    val shineKeys = remember(ids) { mutableStateMapOf<Int, Int>() }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val shineDelay = remember(ids) { mutableStateMapOf<Int, Int>() }
    fun shine(i: Int, d: Int) { shineDelay[i] = d; shineKeys[i] = (shineKeys[i] ?: 0) + 1 }
    fun shineAll() { order.forEachIndexed { p, i -> shine(i, p * 90) } }
    LaunchedEffect(ids) { delay(300); shineAll() }

    // Light: follows the finger and the phone's tilt, gliding rather than jumping.
    var target by remember { mutableStateOf(Offset(0.3f, 0.2f)) }
    val lx by animateFloatAsState(target.x, tween(600, easing = ZEaseOut), label = "lx")
    val ly by animateFloatAsState(target.y, tween(600, easing = ZEaseOut), label = "ly")
    val ctx = LocalContext.current
    DisposableEffect(still) {
        val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as? SensorManager
        val g = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { target = Offset((0.5f - e.values[0] / 12f).coerceIn(0f, 1f), (0.9f - e.values[1] / 12f).coerceIn(0f, 1f)) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (!still && g != null) sm?.registerListener(l, g, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }

    androidx.activity.compose.BackHandler { if (openIdx >= 0) { openIdx = -1; scope.launch { delay(250); shineAll() } } else onBack() }

    val creditUsed = cards.filter { it.credit }.sumOf { it.used ?: it.amount }
    val n = cards.size
    val step = stackStep()
    val stackH by animateDpAsState(if (openIdx >= 0) CARD_H.dp else ((n - 1) * step + CARD_H).dp, tween(500, easing = ZEaseOut), label = "stackH")
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize().background(ZColor.Paper)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (!still) e.changes.firstOrNull()?.let { target = Offset(it.position.x / size.width, it.position.y / size.height * 1.6f - 0.3f) }
        } } }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)) {
            // Header: back arrow only while a card is open.
            Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (openIdx >= 0) Box(Modifier.size(44.dp).clip(CircleShape).clickable { openIdx = -1; scope.launch { delay(250); shineAll() } }
                    .buttonLabel("Back to all cards"), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(22.dp)) { Icon(PhMore.ArrowLeft.tone, null, tint = ZColor.Ink.copy(alpha = 0.2f), modifier = Modifier.fillMaxSize()); Icon(PhMore.ArrowLeft.line, null, tint = ZColor.Ink, modifier = Modifier.fillMaxSize()) }
                }
                Text("Cards", color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)
            }
            AnimatedVisibility(openIdx < 0, enter = fadeIn(), exit = fadeOut()) {
                Text("$n cards" + (if (creditUsed > 0) " · ${money(creditUsed)} used on credit" else ""), color = ZColor.Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
            // The stack.
            Box(Modifier.fillMaxWidth().height(stackH)) {
                // Keyed by card, so each card glides to its new place instead of swapping places at once.
                order.forEachIndexed { p, i -> androidx.compose.runtime.key(i) {
                    val c = cards[i]
                    val front = p == n - 1
                    val isOpen = openIdx == i
                    val y by animateDpAsState(when { openIdx < 0 -> (p * step).dp; isOpen -> 0.dp; else -> 900.dp }, tween(if (still) 0 else 500, easing = ZEaseOut), label = "y$i")
                    val fade by animateFloatAsState(if (openIdx >= 0 && !isOpen) 0f else 1f, tween(350), label = "a$i")
                    Box(Modifier.zIndex(if (lifted == i || isOpen) 50f else p.toFloat())
                        .offset(y = y).graphicsLayer {
                            translationX = xs[i].value; rotationZ = if (tapRot[i] == true) xs[i].value / with(density) { 330.dp.toPx() } * 6f else xs[i].value / with(density) { 30.dp.toPx() }; alpha = fade }
                        .pointerInput(i, front, openIdx) {
                            detectTapGestures {
                                if (openIdx >= 0) return@detectTapGestures
                                if (front) { openIdx = i; shine(i, 250) }
                                else scope.launch {
                                    // The tapped card slides out, comes in at the front; the old front card moves back to second.
                                    lifted = i; tapRot[i] = true; order.remove(i); order.add(i)
                                    xs[i].animateTo(with(density) { 330.dp.toPx() }, tween(if (still) 0 else 280, easing = ZEaseOut))
                                    shine(i, 200)
                                    xs[i].animateTo(0f, tween(if (still) 0 else 500, easing = ZEaseOut))
                                    if (lifted == i) lifted = -1
                                    tapRot[i] = false
                                }
                            }
                        }
                        .then(if (front && openIdx < 0) Modifier.pointerInput(i) {
                            var vx = 0f; var lastT = 0L
                            detectHorizontalDragGestures(
                                onDragStart = { lifted = i; lastT = System.currentTimeMillis() },
                                onDragEnd = {
                                    val x = xs[i].value
                                    scope.launch {
                                        if (kotlin.math.abs(x) > with(density) { 100.dp.toPx() } || kotlin.math.abs(vx) > 0.6f * density.density) {
                                            // Swiped away: it tucks in at the back; the card behind comes to the front.
                                            val dir = if (x != 0f) kotlin.math.sign(x) else kotlin.math.sign(vx)
                                            xs[i].animateTo(dir * with(density) { 360.dp.toPx() }, tween(220, easing = ZEaseOut))
                                            order.remove(i); order.add(0, i); lifted = -1
                                            shine(order.last(), 100)
                                            xs[i].animateTo(0f, tween(500, easing = ZEaseOut))
                                        } else { xs[i].animateTo(0f, tween(240, easing = ZEaseOut)); if (lifted == i) lifted = -1 }
                                    }
                                },
                                onDragCancel = { scope.launch { xs[i].animateTo(0f, tween(240)); if (lifted == i) lifted = -1 } },
                            ) { ch, dx -> ch.consume(); val now = System.currentTimeMillis(); vx = dx / (now - lastT).coerceAtLeast(1); lastT = now
                                scope.launch { xs[i].snapTo(xs[i].value + dx) } }
                        } else Modifier)) {
                        WalletCardFace(c, FINISHES[c.finish % FINISHES.size], lx, ly, shineKeys[i] ?: 0, shineDelay[i] ?: 0, c.account in hidden, still)
                    }
                } }
            }
            // Details of the open card.
            val oc = cards.getOrNull(openIdx)
            AnimatedVisibility(oc != null, enter = fadeIn(tween(300, 150)) + slideInVertically(tween(400, 150, ZEaseOut)) { it / 12 }, exit = fadeOut(tween(150))) {
                val c = oc ?: cards.firstOrNull() ?: return@AnimatedVisibility
                CardDetails(c, settings[c.account] ?: WalletSettings(), c.account in hidden,
                    onHide = { hidden = if (c.account in hidden) hidden - c.account else hidden + c.account },
                    onSettings = { onSettings(c.account, it) }, onRowClick = onRowClick)
            }
        }
    }
}

@Composable internal fun WalletCardFace(c: WalletCard, f: Finish, lx: Float, ly: Float, shineKey: Int, shineDelay: Int, hidden: Boolean, still: Boolean) {
    val ink = if (f.light) Color(0xFF1A1A1A) else Color.White
    val sheen = remember { Animatable(-1f) }
    LaunchedEffect(shineKey) { if (shineKey > 0 && !still) { sheen.snapTo(-1f); delay(shineDelay.toLong()); sheen.animateTo(2f, tween(1100, easing = ZEaseOut)) } }
    val shape = RoundedCornerShape(20.dp)
    val canBlur = android.os.Build.VERSION.SDK_INT >= 31
    // A card has a card's fixed shape, so its words grow with the phone's text size only up to 1.3 times; beyond that
    // the name ran into the chip and the amount onto the card number. The rest of the page still follows the setting.
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
        androidx.compose.ui.unit.Density(d.density, minOf(d.fontScale, 1.3f))) {
    androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(letterSpacing = 0.013.em, lineHeightStyle = MidLine)) {
    Box(Modifier.fillMaxWidth().height(CARD_H.dp)
        .softShadow(shape, Triple(2f, 4f, 0.14f), Triple(14f, 30f, 0.22f), ink = Color.Black)
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .clip(shape)
        .drawWithCache {
            val w = size.width; val h = size.height; val px = 1.dp.toPx()
            // The design's 140 degree wash, corner to corner whatever the card's size and the phone's sharpness.
            val half = (w * 0.643f + h * 0.766f) / 2
            val wash = Brush.linearGradient(0f to f.stops[0], f.mid to f.stops[1], 1f to f.stops[2],
                start = Offset(w / 2 - 0.643f * half, h / 2 - 0.766f * half), end = Offset(w / 2 + 0.643f * half, h / 2 + 0.766f * half))
            // Eighteen fine wavy lines in the finish's own light colour, drawn on the design's 308 by 194 card.
            val sx = w / 308f; val sy = h / 194f
            val waves = androidx.compose.ui.graphics.Path().apply { for (k in 0 until 18) { val y = 10f + k * 11
                moveTo(-10 * sx, y * sy); cubicTo(80 * sx, (y - 18 - k) * sy, 160 * sx, (y + 22) * sy, 330 * sx, (y - 6 + k) * sy) } }
            val thin = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7f * sx)
            // A brushed-metal grain: thin upright lines, one light, one dark, one plain.
            // Drawn as lines on whole pixels: a tiny repeating gradient leaves black seams on real phones.
            val lite = Color.White.copy(alpha = 0.035f); val dim = Color.Black.copy(alpha = 0.035f); val step = px.toInt().coerceAtLeast(1).toFloat()
            val liteLines = androidx.compose.ui.graphics.Path(); val dimLines = androidx.compose.ui.graphics.Path(); var gx0 = 0f
            while (gx0 < w) {
                liteLines.addRect(androidx.compose.ui.geometry.Rect(gx0, 0f, gx0 + step, h)); dimLines.addRect(androidx.compose.ui.geometry.Rect(gx0 + step, 0f, gx0 + 2 * step, h))
                gx0 += 3 * step
            }
            // Light that follows the finger / tilt.
            val gx = 1.6f * w * lx; val gy = 1.6f * h * ly
            val at = Offset(gx - 0.3f * w, gy - 0.3f * h)
            val gr = 0.4f * kotlin.math.hypot(maxOf(gx, 1.6f * w - gx), maxOf(gy, 1.6f * h - gy))
            val glow = Brush.radialGradient(0f to Color.White.copy(alpha = 0.85f), 0.45f to Color.White.copy(alpha = 0.25f), 1f to Color.White.copy(alpha = 0f), center = at, radius = gr)
            val over = androidx.compose.ui.graphics.BlendMode.Overlay
            onDrawWithContent {
                drawRect(wash)
                drawPath(waves, f.line.copy(alpha = 0.35f), style = thin)
                drawPath(liteLines, lite, blendMode = over); drawPath(dimLines, dim, blendMode = over)
                drawCircle(glow, gr, at, blendMode = over)
                drawContent()
                // A faint light edge along the bottom.
                drawRect(Color.White.copy(alpha = 0.12f), Offset(0f, h - px), androidx.compose.ui.geometry.Size(w, px))
                // Shine sweep.
                val s = sheen.value
                if (s > -1f && s < 2f) {
                    val bx = s * w
                    drawRect(Brush.linearGradient(0.35f to Color.Transparent, 0.48f to Color.White.copy(alpha = 0.8f), 0.52f to Color.White.copy(alpha = 0.1f), 0.62f to Color.Transparent,
                        start = Offset(bx - w * 0.5f, -h * 0.13f), end = Offset(bx + w * 0.5f, h * 1.13f)), blendMode = over)
                }
            }
        }
        .padding(horizontal = 18.dp, vertical = 16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(c.name, color = ink, fontSize = 17.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (c.credit) "CREDIT" else "DEBIT", color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = Modifier.padding(bottom = 2.dp))
            }
            Text(c.bank.uppercase(), color = ink.copy(alpha = 0.7f), fontSize = 11.sp, letterSpacing = 1.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
        }
        // Chip and amount.
        Row(Modifier.offset(y = 66.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 4.dp).size(44.dp, 34.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(0f to Color(0xFFF7E7B5), 0.45f to Color(0xFFB8964F), 0.6f to Color(0xFFF2DC9C), 1f to Color(0xFFA8843F)))
                .border(1.dp, Color.Black.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                .padding(horizontal = 13.dp, vertical = 8.dp).border(1.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(c.amountLabel, color = ink.copy(alpha = 0.75f), fontSize = 11.sp)
                // Phones before Android 12 can't blur, so a hidden amount is masked there. A long amount shrinks to fit the card.
                FitText(if (hidden && !canBlur) Privacy.MASK else money(c.amount), ink, 24.sp, if (hidden && canBlur) Modifier.blur(6.dp) else Modifier, FontWeight.SemiBold,
                    androidx.compose.material3.LocalTextStyle.current.copy(letterSpacing = (-0.24).sp, lineHeight = 33.6.sp))
            }
        }
        Text("•••• •••• •••• " + if (hidden && !canBlur) "••••" else c.last4, color = ink.copy(alpha = 0.9f), fontSize = 13.sp, letterSpacing = 1.56.sp, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).then(if (hidden && canBlur) Modifier.blur(6.dp) else Modifier))
        if (c.network.isNotBlank()) Text(c.network, color = ink, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic,
            maxLines = 1, modifier = Modifier.align(Alignment.BottomEnd).offset(y = 3.dp))
    }
    }
    }
}


@Composable private fun CardDetails(
    c: WalletCard, s: WalletSettings, hidden: Boolean,
    onHide: () -> Unit, onSettings: (WalletSettings) -> Unit, onRowClick: (Row) -> Unit,
) {
    val plays = remember(c.account) { mutableStateMapOf<String, Int>() }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        // Actions.
        data class Act(val label: String, val icon: PhIcon, val color: Color, val move: PhMove, val on: Boolean)
        val acts = listOf(
            Act("Limit", PhMore.Gauge, Color(0xFF2F80ED), PhMove.RISE, false),
            Act("Statement", PhMore.CalendarDot, Color(0xFF7048E8), PhMove.DROP, false),
            Act("Remind", PhMore.BellRinging, Color(0xFFE0A100), PhMove.POP, s.remind),
            Act("Hide", PhMore.EyeSlash, Color(0xFF6B7280), PhMove.POP, hidden),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            acts.forEachIndexed { k, a ->
                Column(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    plays[a.label] = (plays[a.label] ?: 0) + 1
                    when (a.label) { "Hide" -> onHide(); "Remind" -> onSettings(s.copy(remind = !s.remind)) }
                }.buttonLabel(a.label), horizontalAlignment = Alignment.CenterHorizontally) {
                    PhTile(a.icon, a.color, a.move, play = c.account to (plays[a.label] ?: 0), delayMs = if ((plays[a.label] ?: 0) == 0) 250 + k * 50 else 0,
                        tileColor = if (a.on) null else ZColor.Card)
                    Spacer(Modifier.height(6.dp))
                    Text(a.label, color = if (a.on) ZColor.Ink else ZColor.Muted, fontSize = 12.sp, fontWeight = if (a.on) FontWeight.SemiBold else FontWeight.Normal, modifier = Unspoken)
                }
            }
        }
        // Limit or month.
        Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(horizontal = 16.dp, vertical = 14.dp)) {
            val lim = c.limit; val used = c.used
            if (c.credit && lim != null && lim > 0 && used != null) {
                val frac = (used / lim).toFloat().coerceIn(0f, 1f)
                val grow = remember(c.account) { Animatable(0f) }
                LaunchedEffect(c.account) { delay(300); grow.animateTo(1f, tween(700, easing = ZEaseOut)) }
                Text("${Math.round(frac * 100)}% of ${money(lim)} limit used", color = ZColor.Muted, fontSize = 12.sp)
                Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Line)) {
                    Box(Modifier.fillMaxWidth(frac * grow.value).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (frac > 0.75f) ZColor.Warn else ZColor.Ink))
                }
                Row(Modifier.fillMaxWidth()) {
                    if (c.dueAmount != null && c.dueDate != null) {
                        Text("Due ${dayMonth(c.dueDate)} ", color = ZColor.Ink, fontSize = 13.sp)
                        Text(money(c.dueAmount), color = ZColor.Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Available ${money(lim - used)}", color = ZColor.Muted, fontSize = 13.sp)
                }
            } else {
                Text("Spent this month", color = ZColor.Muted, fontSize = 12.sp)
                Row(Modifier.padding(top = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(money(c.spentThisMonth), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("across ${c.paymentsThisMonth} payment" + (if (c.paymentsThisMonth == 1) "" else "s"), color = ZColor.Muted, fontSize = 13.sp)
                }
            }
        }
        // Settings.
        Text("Card settings", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card)) {
            // Only the switch that works today is shown; "Count in my monthly budget" and "Show on Home" come back when
            // Zelu can act on them, so no switch on this page does nothing.
            SettingRow("Remind me before the due date", s.remind) { onSettings(s.copy(remind = it)) }
        }
        // Recent payments.
        if (c.recent.isNotEmpty()) {
            Text("Recent on this card", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            c.recent.forEachIndexed { k, r ->
                Row(Modifier.padding(bottom = 6.dp).fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Card)
                    .clickable { onRowClick(r) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ic = PhMore.forCategory(r.category)
                    if (ic != null) PhTile(ic, catColor(r.category), PhMove.RISE, play = c.account, delayMs = 300 + k * 50, tileSize = 38.dp, iconSize = 22.dp, corner = 12.dp)
                    else CatDot(r.category, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.counterparty ?: r.category, color = ZColor.Ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${r.category} · ${dayMonth(r.date)}", color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    val out = r.direction == Dir.DEBIT
                    Text((if (out) "−" else "+") + money(r.amount), color = if (out) ZColor.Ink else WGood, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable private fun SettingRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onChange(!on) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        val k by animateFloatAsState(if (on) 1f else 0f, tween(200, easing = ZEaseOut), label = "tg")
        Box(Modifier.size(46.dp, 28.dp).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.lerp(ZColor.Line, WGood, k)).padding(3.dp)) {
            Box(Modifier.offset(x = (18 * k).dp).size(22.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
        }
    }
}
private val WGood get() = ZColor.Income
