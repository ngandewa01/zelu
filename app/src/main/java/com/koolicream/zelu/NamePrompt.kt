package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// Once, for people who installed before the name step existed: asks for a name on the home screen. Saving or skipping
// both count as answered, so it never comes back.
@Composable internal fun NamePromptDialog(onHome: Boolean) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(onHome) { if (onHome && !Demo.on && Profile.needsAsk(context)) open = true }
    if (!open) return
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = { Profile.markAsked(context); open = false }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(20.dp)) {
            Text(stringResource(R.string.name_ask_title), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.name_ask_old_sub), color = ZColor.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                label = { Text(stringResource(R.string.your_name)) },
                placeholder = { Text(stringResource(R.string.name_example)) },
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Cta(stringResource(R.string.continue_label)) {
                if (name.isNotBlank()) Profile.save(context, name)
                Profile.markAsked(context)
                open = false
            }
            Text(stringResource(R.string.skip_label), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally).clip(RoundedCornerShape(10.dp))
                    .clickable { Profile.markAsked(context); open = false }.padding(horizontal = 18.dp, vertical = 8.dp))
        }
    }
}
