package com.koolicream.zelu

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Names from the phone's contacts, for picking people in a split. Reading them needs READ_CONTACTS, asked for the first time.
internal object PhoneContacts {
    fun granted(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun names(c: Context): List<String> = try {
        c.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY + " COLLATE NOCASE")?.use { cur ->
            val out = LinkedHashSet<String>()
            while (cur.moveToNext()) cur.getString(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            out.toList()
        } ?: emptyList()
    } catch (e: Exception) { CrashLog.warn("PhoneContacts.names", e); emptyList() }
}

// A searchable list of contacts; tapping one hands its name back.
@Composable internal fun ContactsDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<String>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { PhoneContacts.names(context) } }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().background(ZColor.Card, RoundedCornerShape(20.dp)).padding(16.dp)) {
            Text(stringResource(R.string.contacts_title), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.contacts_search)) })
            Spacer(Modifier.height(8.dp))
            val list = all
            val shown = list?.filter { it.contains(query.trim(), ignoreCase = true) }.orEmpty()
            when {
                list == null -> MutedText(stringResource(R.string.contacts_loading), 13)
                shown.isEmpty() -> MutedText(stringResource(R.string.contacts_none), 13)
                // Names in one tidy case; room under the last one, and a soft fade at the edge instead of a hard cut.
                else -> Box(Modifier.fillMaxWidth().height(360.dp)) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                        items(shown) { name ->
                            Text(displayName(name), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clickable { onPick(displayName(name)) }.padding(vertical = 12.dp))
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp).background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, ZColor.Card))))
                }
            }
        }
    }
}

// A person's name in a tidy case: "abhimanyu kawatakwar" and "SHITAL PURU" become "Abhimanyu Kawatakwar" and "Shital Puru".
// Names that already mix cases ("Abhilash VNIT") are left as they are.
internal fun displayName(raw: String): String {
    val n = raw.trim().replace(Regex("\\s+"), " ")
    val letters = n.filter { it.isLetter() }
    if (letters.isEmpty() || (letters != letters.lowercase() && letters != letters.uppercase())) return n
    return n.split(" ").joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.titlecase() } }
}
