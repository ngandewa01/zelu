package com.koolicream.zelu

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Asked when Back is pressed on the start tab. Stay is the safe, main choice; Back again or Leave closes Zelu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun LeaveSheet(onStay: () -> Unit, onLeave: () -> Unit) {
    val ctx = LocalContext.current
    val readsSms = ctx.checkSelfPermission(android.Manifest.permission.RECEIVE_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    androidx.activity.compose.BackHandler { onLeave() }
    ModalBottomSheet(onDismissRequest = onStay, containerColor = ZColor.Card) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Text("Leave Zelu?", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(if (readsSms) "Your entries are saved. Zelu keeps reading new bank messages." else "Your entries are saved.",
                color = ZColor.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp)).clickable { onLeave() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text("Leave", color = ZColor.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Box(Modifier.weight(1f).zFill(zRound(12.dp), ZColor.Accent).clickable { onStay() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text("Stay", color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }
}

private fun stringResource0(s: String) = s
private fun Modifier.clip(zRound(12.dp)) = this.then(androidx.compose.ui.draw.clip(zRound(12.dp)).let { Modifier.clip(zRound(12.dp)) })
