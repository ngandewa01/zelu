package com.koolicream.zelu

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * While this is shown the keyboard lies over the screen instead of pushing all of it up under the clock. What is shown keeps its own
 * field in view: `imePadding()` before `verticalScroll()`. For what is drawn in the app's own window; a [LookSheet] does it by itself.
 */
@Composable internal fun KeysOver() {
    val context = LocalContext.current
    DisposableEffect(context) {
        var c: Context? = context; while (c is ContextWrapper && c !is Activity) c = c.baseContext
        val w = (c as? Activity)?.window; val was = w?.attributes?.softInputMode
        w?.setSoftInputMode(if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING else @Suppress("DEPRECATION") WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { if (was != null) w.setSoftInputMode(was) }
    }
}

/** For a sheet in a window as tall as the phone: never so high that its top slides under the clock; what doesn't fit scrolls. */
internal fun Modifier.belowClock(): Modifier = composed {
    val view = LocalView.current
    layout { m, k ->
        val clock = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val p = m.measure(if (k.hasBoundedHeight) (k.maxHeight - clock - 8.dp.roundToPx()).coerceAtLeast(0).let { k.copy(minHeight = minOf(k.minHeight, it), maxHeight = it) } else k)
        layout(p.width, p.height) { p.place(0, 0) }
    }
}
