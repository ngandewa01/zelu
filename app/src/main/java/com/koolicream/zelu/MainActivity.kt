package com.koolicream.zelu

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.koolicream.zelu.data.ZeluData
import com.koolicream.zelu.ui.kit.BtnKind
import com.koolicream.zelu.ui.kit.Wordmark
import com.koolicream.zelu.ui.kit.ZButton
import com.koolicream.zelu.ui.shell.ZeluApp
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    // App lock: asks for fingerprint, face or the phone's own PIN / pattern when opening, and again after the app
    // has been away for over 30 seconds. Off by default; switched on from the menu.
    private var locked by mutableStateOf(false)
    private var authShowing = false
    private var stoppedAt = 0L

    private fun securityPrefs() = getSharedPreferences("zelu_security", MODE_PRIVATE)
    private fun lockEnabled() = securityPrefs().getBoolean("lock", false)

    // With the lock on, the Recents screen shows a blank card instead of your balances. Android 13+ can blank just
    // that card; older phones need FLAG_SECURE, which also blocks screenshots.
    private val lockPrefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "lock") applyRecentsPrivacy()
    }

    private fun applyRecentsPrivacy() {
        val hide = lockEnabled()
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
        else if (hide) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    // Made once in onCreate, as the library asks. Android 9+ draws the prompt itself; older phones get the system's
    // PIN / pattern screen, so the library's own fingerprint dialog (which wants an AppCompat theme) is never used.
    private lateinit var prompt: BiometricPrompt
    private lateinit var credentialLauncher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>

    private fun unlocked() { authShowing = false; locked = false; stoppedAt = 0L }

    private fun askUnlock() {
        if (authShowing) return
        val km = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        // No screen lock on the phone: there is nothing to check against, so the app opens (as before).
        if (!km.isDeviceSecure) { locked = false; return }
        if (Build.VERSION.SDK_INT < 28) {
            @Suppress("DEPRECATION")
            val i = km.createConfirmDeviceCredentialIntent("Unlock Zelu", "Confirm it's you")
            if (i == null) { locked = false; return }
            // A prompt that could not be shown leaves the app locked; the lock screen's Unlock button asks again.
            try { authShowing = true; credentialLauncher.launch(i) } catch (e: Exception) { authShowing = false; CrashLog.warn("App lock", e) }
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Zelu")
            .setSubtitle("Confirm it's you")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        try { authShowing = true; prompt.authenticate(info) } catch (e: Exception) { authShowing = false; CrashLog.warn("App lock", e) }
    }

    override fun onStart() {
        super.onStart()
        if (lockEnabled() && !locked && stoppedAt != 0L &&
            android.os.SystemClock.elapsedRealtime() - stoppedAt > 30_000L) locked = true
        if (locked) askUnlock()
    }

    override fun onStop() {
        super.onStop()
        // On older phones the PIN screen is a separate activity: leaving for it is not leaving the app.
        if (!authShowing) stoppedAt = android.os.SystemClock.elapsedRealtime()
        val app = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            try { ZeluWidget.refresh(app) } catch (e: Exception) { CrashLog.warn("Widget", e) }
        }
    }

    override fun onDestroy() {
        securityPrefs().unregisterOnSharedPreferenceChangeListener(lockPrefListener)
        super.onDestroy()
    }

    // A tapped notification while Zelu is open: go where it points (Dues, or that payment).
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        DeepLink.read(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CatNames.uncategorised = getString(R.string.unknown_label)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DeepLink.read(intent)
        MonthCycle.load(this)
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlocked()
            // Cancelled or failed for good: stay on the lock screen, whose Unlock button asks again.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authShowing = false }
        })
        credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode == RESULT_OK) unlocked() else authShowing = false
        }
        locked = lockEnabled()
        applyRecentsPrivacy()
        securityPrefs().registerOnSharedPreferenceChangeListener(lockPrefListener)
        Privacy.load(this)
        IncomeCats.load(this)
        Demo.load(this)
        setContent {
            // One data holder for your data and one for sample data; switching sample data rebuilds the app.
            val d: ZeluData = viewModel(key = if (Demo.on) "zelu-demo" else "zelu")
            val view = LocalView.current
            val pal = palette(d.skin, d.dark)
            SideEffect {
                val c = WindowCompat.getInsetsController(window, view)
                c.isAppearanceLightStatusBars = !d.dark
                c.isAppearanceLightNavigationBars = !d.dark
            }
            // Android 13+: the next launch screen follows Zelu's own dark/light switch, not the phone's.
            androidx.compose.runtime.LaunchedEffect(d.dark) {
                if (Build.VERSION.SDK_INT >= 33) splashScreen.setSplashScreenTheme(
                    if (d.dark) R.style.Theme_Zelu_SplashDark else R.style.Theme_Zelu_SplashLight)
            }
            if (locked) CompositionLocalProvider(LocalPal provides pal) { LockScreen { askUnlock() } }
            else androidx.compose.runtime.key(Demo.on) { ZeluApp(d) }
        }
    }
}

/** With the app lock on: the wordmark and one button that asks for the phone's own unlock. */
@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Wordmark()
            ZButton("Unlock", BtnKind.INK, modifier = Modifier.padding(horizontal = 16.dp), onClick = onUnlock)
        }
    }
}
