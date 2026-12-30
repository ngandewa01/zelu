package com.koolicream.zelu

import androidx.compose.runtime.Composable

/** Asked when Back is pressed on the start tab. Stay is the safe, main choice; Leave closes Zelu. */
@Composable internal fun LeaveSheet(onStay: () -> Unit, onLeave: () -> Unit) =
    ConfirmSheet("Leave Zelu?", "Everything you added is saved.", keep = "Stay", go = "Leave", danger = false, onGo = onLeave, onDismiss = onStay)
