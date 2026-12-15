package com.koolicream.zelu

/** One detent of a picker: a short, crisp vibration plus the system click sound. Uses the vibrator directly because
 *  the view's touch-feedback call is silent on many phones. The click sound follows the phone's "touch sounds" setting. */
internal fun pickerTick(view: android.view.View) {
    val ctx = view.context
    try {
        val vib = if (android.os.Build.VERSION.SDK_INT >= 31)
            ctx.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator)
        if (vib != null && vib.hasVibrator()) {
            when {
                android.os.Build.VERSION.SDK_INT >= 29 -> vib.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK))
                android.os.Build.VERSION.SDK_INT >= 26 -> vib.vibrate(android.os.VibrationEffect.createOneShot(12, 120))
                else -> @Suppress("DEPRECATION") vib.vibrate(12)
            }
        } else view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    } catch (_: Exception) { view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) }
    view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
}
