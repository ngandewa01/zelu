package com.koolicream.zelu.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.Scrim
import com.koolicream.zelu.ui.theme.ZPal
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.cssShadow
import com.koolicream.zelu.ui.theme.zStyle

// The mock's shared controls: round buttons, the moon/sun switch, the wordmark, section heads, buttons, sheets, toast.

/** The mock's easing curves (--e-out, --e-in, --e-drawer). */
val EOut = CubicBezierEasing(.23f, 1f, .32f, 1f)
val EIn = CubicBezierEasing(.55f, 0f, 1f, .45f)
val EDrawer = CubicBezierEasing(.32f, .72f, 0f, 1f)

/** Tap with no ripple, shrinking slightly while held (CSS :active scale). */
@Composable
fun Modifier.press(scale: Float = .97f, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down && enabled) scale else 1f, tween(if (down) 100 else 160, easing = EOut), label = "press")
    return this.graphicsLayer { scaleX = k; scaleY = k }.clickable(src, null, enabled = enabled, role = role, onClick = onClick)
}

/** Narrow phones (≤370 wide) get the mock's tighter header. */
@Composable
fun narrow(): Boolean = LocalConfiguration.current.screenWidthDp <= 370

/** 48 round button on the surface colour, with the e1 shadow ("key" colour inside sheets). */
@Composable
fun RoundButton(onClick: () -> Unit, label: String, enabled: Boolean = true, inSheet: Boolean = false, size: Dp = 48.dp, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.size(size).graphicsLayer { alpha = if (enabled) 1f else .35f }
            .then(if (enabled) Modifier.cssShadow(p.e1, CircleShape) else Modifier)
            .clip(CircleShape).background(if (inSheet) p.key else p.surf)
            .press(.94f, enabled, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center, content = content,
    )
}

@Composable
fun EyeButton(masked: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    RoundButton(onClick, if (masked) "Show amounts" else "Hide amounts") {
        IcLayers(buildList {
            add(IcLayer(Ico.eye, p.ink)); add(IcLayer(Ico.pupil, p.ink))
            if (masked) add(IcLayer(Ico.slash, p.ink))
        })
    }
}

/** The moon/sun switch: the spot slides to the side that is on; the sun's rays turn in. */
@Composable
fun ThemeSwitch(dark: Boolean, onToggle: () -> Unit) {
    val p = LocalPal.current
    val x by animateFloatAsState(if (dark) 0f else 44f, tween(360, easing = EDrawer), label = "spot")
    val rays by animateFloatAsState(if (dark) 0f else 1f, tween(360, easing = EOut), label = "rays")
    Box(
        Modifier.width(96.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.chip)
            .press(.97f, role = Role.Switch, onClick = onToggle).semantics { contentDescription = "Dark theme" },
    ) {
        Box(Modifier.offset(x = (4 + x).dp, y = 4.dp).width(44.dp).height(40.dp)
            .cssShadow(p.e1, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(p.surf))
        Row(Modifier.padding(horizontal = 4.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(44.dp).height(40.dp), contentAlignment = Alignment.Center) {
                Ic(Ico.moon, if (dark) p.ink else p.ink3, 20.dp, 1.9f,
                    Modifier.graphicsLayer { rotationZ = -35f * rays; scaleX = 1f - .14f * rays; scaleY = 1f - .14f * rays })
            }
            Box(Modifier.width(44.dp).height(40.dp), contentAlignment = Alignment.Center) {
                val c = if (dark) p.ink3 else p.ink
                Ic(Ico.sunRays, c, 20.dp, 1.9f, Modifier.graphicsLayer {
                    rotationZ = -45f * (1 - rays); val s = .6f + .4f * rays; scaleX = s; scaleY = s; alpha = .4f + .6f * rays })
                Ic(Ico.sunCore, c, 20.dp, 1.9f)
            }
        }
    }
}

/** "zelu" with its dot. */
@Composable
fun Wordmark() {
    val p = LocalPal.current
    val sz = if (narrow()) 24f else 26f
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ZText("zelu", zStyle(p.skin, sz, p.ink, 600, p.wordW, letterEm = -.01f))
        Box(Modifier.padding(bottom = (sz * .26f).dp).size(7.dp).clip(CircleShape).background(p.ink))
    }
}

/** The header row: wordmark or a title on the left, the eye, theme switch and menu on the right. */
@Composable
fun TopBar(title: String?, masked: Boolean, dark: Boolean, onMask: () -> Unit, onDark: () -> Unit, onMenu: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().height(64.dp).background(p.bg).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            if (title == null) Wordmark()
            else ZText(title, zStyle(p.skin, 26f, p.ink, 600, p.titleW, letterEm = -.01f), maxLines = 1, ellipsis = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(if (narrow()) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            EyeButton(masked, onMask)
            ThemeSwitch(dark, onDark)
            RoundButton(onMenu, "Menu") { Ic(Ico.menu, p.ink) }
        }
    }
}

/** The 16px fade under the sticky header. */
@Composable
fun HeaderFade(modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Box(modifier.fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(p.bg, p.bg.copy(alpha = 0f)))))
}

/** Section head: title on the left and an optional link on the right (margin 40 above, 12 below). */
@Composable
fun SectionHeader(title: String, link: String? = null, onLink: () -> Unit = {}) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 12.dp).heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        ZText(title, zStyle(p.skin, 18f, p.ink, 600, p.titleW), maxLines = 1)
        if (link != null) LinkButton(link, onClick = onLink, modifier = Modifier.offset(x = 8.dp))
    }
}

/** A text link: 14px semibold, 48 tall, with an optional small chevron. */
@Composable
fun LinkButton(text: String, chevron: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).press(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ZText(text, zStyle(p.skin, 14f, p.ink, 600))
        if (chevron) Ic(Ico.chevR, p.ink, 16.dp)
    }
}

enum class BtnKind { INK, TINT, TEXT }

/** The mock's buttons: ink (one primary), tint (secondary), text (tertiary). Full width ones are 48 tall. */
@Composable
fun ZButton(text: String, kind: BtnKind, full: Boolean = false, danger: Boolean = false, enabled: Boolean = true,
            modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val h = if (full) 48.dp else 44.dp
    val bg = when (kind) { BtnKind.INK -> p.ink; BtnKind.TINT -> p.chip; BtnKind.TEXT -> Color.Transparent }
    val fg = when { kind == BtnKind.INK -> p.bg; danger -> p.warn; else -> p.ink }
    Box(modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).height(h).clip(RoundedCornerShape(h / 2)).background(bg)
        .graphicsLayer { alpha = if (enabled) 1f else .4f }
        .press(.97f, enabled, onClick = onClick).padding(horizontal = if (kind == BtnKind.TEXT) 12.dp else 16.dp),
        contentAlignment = Alignment.Center) {
        ZText(text, zStyle(p.skin, if (full) 16f else 14f, fg, 600), maxLines = 1)
    }
}

/**
 * A bottom sheet drawn inside the app (so it matches the mock to the pixel): scrim, rounded top, grab bar, a title
 * row with a close button. Back closes it.
 */
@Composable
fun Sheet(open: Boolean, onClose: () -> Unit, title: String? = null, subtitle: String? = null, closeButton: Boolean = true,
          content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    BackHandler(open, onClose)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(open, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Scrim).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
        }
        AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(tween(420, easing = EDrawer)) { it / 6 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(260, easing = EIn)) { it / 6 }) {
            Column(Modifier.fillMaxWidth().wrapContentHeight()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(p.sheet)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line))
                }
                if (title != null) Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).heightIn(min = if (closeButton) 48.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        ZText(title, zStyle(p.skin, 21f, p.ink, 600, p.titleW))
                        if (subtitle != null) ZText(subtitle, zStyle(p.skin, 13f, p.ink2), Modifier.padding(top = 4.dp))
                    }
                    if (closeButton) RoundButton(onClose, "Close", inSheet = true) { Ic(Ico.close, p.ink) }
                }
                content()
            }
        }
    }
}

/** Small grey label above a group in a sheet. */
@Composable
fun SheetLabel(text: String, first: Boolean = false) {
    val p = LocalPal.current
    // CSS margins collapse: right under a sheet's title the label adds no space of its own above.
    ZText(text, zStyle(p.skin, 13f, p.ink3, 500), Modifier.padding(top = if (first) 0.dp else 8.dp, bottom = 8.dp))
}

/** The toast above the bottom bar, with an optional Undo. */
@Composable
fun BoxScope.Toast(text: String?, undo: (() -> Unit)?) {
    val p = LocalPal.current
    AnimatedVisibility(text != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 104.dp),
        enter = fadeIn(tween(200)) + slideInVertically(tween(320, easing = EOut)) { it / 2 },
        exit = fadeOut(tween(200))) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).cssShadow(p.e3, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(p.toast).padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ZText(text ?: "", zStyle(p.skin, 14f, p.toastInk, 500), Modifier.weight(1f))
            if (undo != null) Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).press(onClick = undo).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) { ZText("Undo", zStyle(p.skin, 14f, p.undo, 600)) }
        }
    }
}

/** Shorthand: the palette in a composable. */
val pal: ZPal @Composable get() = LocalPal.current
