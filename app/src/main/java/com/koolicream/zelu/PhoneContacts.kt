@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Search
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

// Contacts in a tall sheet from the bottom: a rounded search field, "Split with before" at the top, then everyone under A, B…
// headings that stay pinned. One at a time, a tap hands the name back; with [multi], each tap ticks and "Add N people" hands them all back.
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun ContactsDialog(onPick: (String) -> Unit, onDismiss: () -> Unit, multi: Boolean = false,
                                        recent: List<String> = emptyList(), onPickMany: (List<String>) -> Unit = {}) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<String>?>(null) }
    var query by remember { mutableStateOf("") }
    val picked = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { PhoneContacts.names(context) } }
    fun tap(name: String) { if (!multi) onPick(name) else if (name in picked) picked.remove(name) else picked.add(name) }
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp)) {
            Text(stringResource(if (multi) R.string.add_people else R.string.contacts_title), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().height(48.dp).clip(zRound(24.dp)).background(ZColor.Tile).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(stringResource(R.string.contacts_search_hint), color = ZColor.Muted, fontSize = 15.sp)
                    androidx.compose.foundation.text.BasicTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent))
                }
            }
            val list = all
            val q = query.trim()
            val shown = list?.filter { it.contains(q, ignoreCase = true) }.orEmpty().map { displayName(it) }.distinct()
            val before = recent.map { displayName(it) }.filter { it.contains(q, ignoreCase = true) }.distinct()
            @Composable fun row(name: String) {
                val on = name in picked
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(12.dp)).clickable { tap(name) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(initials(name), on && multi, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (multi) Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .then(if (on) Modifier.background(ZColor.Income) else Modifier.border(2.dp, ZColor.Line, androidx.compose.foundation.shape.CircleShape)),
                        contentAlignment = Alignment.Center) { if (on) ZGlyph("✓", color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, modifier = Unspoken) }
                }
            }
            @Composable fun head(t: String) = Text(t, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().background(ZColor.Card).padding(start = 8.dp, top = 16.dp, bottom = 8.dp))
            when {
                list == null -> { Spacer(Modifier.height(16.dp)); MutedText(stringResource(R.string.contacts_loading), 13) }
                shown.isEmpty() && before.isEmpty() -> { Spacer(Modifier.height(16.dp)); MutedText(stringResource(R.string.contacts_none), 13) }
                else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
                    if (before.isNotEmpty()) {
                        stickyHeader { head(stringResource(R.string.split_before)) }
                        items(before, key = { "r$it" }) { row(it) }
                    }
                    shown.groupBy { it.first().uppercaseChar().let { c -> if (c.isLetter()) c else '#' } }.forEach { (letter, names) ->
                        stickyHeader(key = "h$letter") { head(letter.toString()) }
                        items(names, key = { "c$it" }) { row(it) }
                    }
                }
            }
            if (multi) Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                val k = picked.size
                PrimaryButton(if (k == 0) stringResource(R.string.add_people)
                    else stringResource(R.string.add_n_people, k, stringResource(if (k == 1) R.string.person_word else R.string.people_word)), k > 0) { onPickMany(picked.toList()) }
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
