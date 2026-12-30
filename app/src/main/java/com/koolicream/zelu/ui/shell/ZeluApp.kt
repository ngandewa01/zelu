package com.koolicream.zelu.ui.shell

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.koolicream.zelu.data.ZeluData
import com.koolicream.zelu.ui.home.HomeOverlays
import com.koolicream.zelu.ui.home.HomeScreen
import com.koolicream.zelu.ui.home.HomeUi
import com.koolicream.zelu.ui.home.MenuSheet
import com.koolicream.zelu.ui.home.billsBadge
import com.koolicream.zelu.ui.kit.HeaderFade
import com.koolicream.zelu.ui.kit.Toast
import com.koolicream.zelu.ui.kit.TopBar
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.palette
import kotlinx.coroutines.delay

/** The whole app: the four tabs, the bottom bar, the menu and the toast, in the theme you picked. */
@Composable
fun ZeluApp(d: ZeluData) {
    val pal = palette(d.skin, d.dark)
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val home = remember { HomeUi() }
    val goTab: (String) -> Unit = { k -> tab = when (k) { "payments" -> Tab.PAYMENTS; "bills" -> Tab.BILLS; "insights" -> Tab.INSIGHTS; else -> Tab.HOME } }
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastSeq by remember { mutableStateOf(0) }
    val toast: (String) -> Unit = { toastText = it; toastSeq++ }
    LaunchedEffect(toastSeq) { if (toastText != null) { delay(3600); toastText = null } }

    // First open: SMS (read and receive) and notifications are asked together, once.
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { d.afterPermission() }
    LaunchedEffect(Unit) {
        d.start()
        if (!d.asked && !d.smsOk) perms.launch(buildList {
            add(Manifest.permission.READ_SMS); add(Manifest.permission.RECEIVE_SMS)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && d.loaded) d.resume() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    BackHandler(tab != Tab.HOME && !menuOpen) { tab = Tab.HOME }

    CompositionLocalProvider(LocalPal provides pal) {
        Box(Modifier.fillMaxSize().background(pal.bg)) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                Crossfade(tab, animationSpec = tween(200), label = "tab") { t ->
                    when (t) {
                        Tab.HOME -> HomeScreen(d, home, onTab = goTab, onMenu = { menuOpen = true }, toast = toast)
                        else -> Placeholder(t.label, d) { menuOpen = true }
                    }
                }
            }
            NavBar(tab, billsBadge(d), { tab = it }, { toast("Adding a payment comes with the Payments screen") },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            if (tab == Tab.HOME) HomeOverlays(d, home, goTab)
            Box(Modifier.fillMaxSize()) { Toast(toastText, null) }
            MenuSheet(menuOpen, d.skin, d.dark, { menuOpen = false }, { d.pickSkin(it) }) { toast("That screen comes in a later step") }
        }
    }
}

/** A tab that isn't built yet: just its title row, so nothing on it says more than it does. */
@Composable
private fun Placeholder(title: String, d: ZeluData, onMenu: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxSize().background(p.bg)) {
        TopBar(title, d.masked, d.dark, d::toggleMask, d::toggleDark, onMenu)
        HeaderFade(Modifier.fillMaxWidth())
    }
}
