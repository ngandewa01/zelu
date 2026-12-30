package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// Once, for people who installed before the name step existed. A full-screen page, like the first-launch name step:
// saving or skipping both count as answered, so it never comes back.
@Composable internal fun NamePromptDialog(open: Boolean) {
    val context = LocalContext.current
    if (!open) return
    fun finish() { Profile.markAsked(context); SetupAsk.open = null }
    // Same question, same look as the first-launch name step: the coin, the big centred field and the black button.
    Dialog(onDismissRequest = { finish() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Box(Modifier.fillMaxSize().background(if (ZTheme.dark) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White)
            .statusBarsPadding().padBarGap().imePadding().padding(top = 12.dp)) {
            FlName(onNext = { finish() })
        }
    }
}
