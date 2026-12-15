package com.koolicream.zelu

/** One detent of a picker: a short vibration plus the system click sound. Both follow the phone's own touch
 *  vibration and touch sound settings. KEYBOARD_TAP is used because CLOCK_TICK is ignored on many phones. */
internal fun pickerTick(view: android.view.View) {
    val fx = if (android.os.Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        else android.view.HapticFeedbackConstants.KEYBOARD_TAP
    if (!view.performHapticFeedback(fx)) view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
}
