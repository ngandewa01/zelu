package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
@Composable internal fun NamePromptDialog(onHome: Boolean) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(onHome) { if (onHome && !Demo.on && Profile.needsAsk(context)) open = true }
    if (!open) return
    var name by remember { mutableStateOf("") }
    fun finish() { Profile.markAsked(context); open = false }
    Dialog(onDismissRequest = { finish() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(stringResource(R.string.skip_label), color = ZColor.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { finish() }.padding(horizontal = 8.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(64.dp))
            Text(stringResource(R.string.name_ask_title), color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, lineHeight = 38.sp)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.name_ask_sub), color = ZColor.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(40.dp))
            Text(stringResource(R.string.your_name), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            BasicTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Medium),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (name.isEmpty()) Text(stringResource(R.string.name_example), color = ZColor.Muted, fontSize = 22.sp)
                        inner()
                    }
                })
            Box(Modifier.fillMaxWidth().height(2.dp).background(ZColor.Accent))
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp))
                .background(ZColor.Accent).clickable {
                    if (name.isNotBlank()) Profile.save(context, name)
                    finish()
                },
                contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.continue_label), color = ZColor.AccentInk, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
