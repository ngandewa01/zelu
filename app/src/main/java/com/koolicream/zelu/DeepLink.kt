package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where a tapped notification wants to go: Dues, or one payment. Set from the activity's intent, used once by the screen. */
object DeepLink {
    const val EXTRA_OPEN = "zelu_open"
    const val EXTRA_ROW = "zelu_row"
    const val DUES = "dues"
    var open by mutableStateOf<String?>(null)
    var rowId by mutableStateOf<String?>(null)

    fun read(intent: android.content.Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_OPEN)?.let { open = it }
        intent.getStringExtra(EXTRA_ROW)?.let { rowId = it }
        intent.removeExtra(EXTRA_OPEN); intent.removeExtra(EXTRA_ROW)
    }
}
