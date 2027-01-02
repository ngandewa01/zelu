@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.koolicream.zelu

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Add a person (the + on the split screen): the phone's contacts, asked for the first time this opens, with one line on why.
// The people you split with or paid by UPI stay on top; everyone has their animal and their name in normal case. Typing searches,
// and a name that isn't there is added as typed, so a split works without the contacts too.

/** Whether Zelu has asked for the contacts once already (Android then shows its own question no more than twice). */
internal object ContactsAsk {
    private fun p(c: Context) = c.getSharedPreferences("zelu_contacts", Context.MODE_PRIVATE)
    fun asked(c: Context) = p(c).getBoolean("asked", false)
    fun mark(c: Context) { p(c).edit().putBoolean("asked", true).apply() }
}

private tailrec fun Context.activity(): ComponentActivity? = when (this) { is ComponentActivity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** What the list shows for [q]: the typed name to add (when no one has it), the people you pay, then the contacts under their letters. */
internal class PeopleOffer(val typed: String?, val known: List<String>, val contacts: List<Pair<Char, List<String>>>)

internal fun peopleOffer(q: String, known: List<String>, contacts: List<String>): PeopleOffer {
    val t = q.trim()
    val k = known.map { displayName(it) }.filter { it.contains(t, ignoreCase = true) }.distinctBy { it.lowercase() }
    val seen = k.mapTo(HashSet()) { it.lowercase() }
    val cs = contacts.map { displayName(it) }.filter { it.contains(t, ignoreCase = true) && seen.add(it.lowercase()) }
    val typed = displayName(t).takeIf { t.isNotEmpty() && !it.equals("You", true) && (k + cs).none { n -> n.equals(it, ignoreCase = true) } }
    return PeopleOffer(typed, k, cs.groupBy { n -> n.first().uppercaseChar().let { if (it.isLetter()) it else '#' } }.toList())
}

@Composable internal fun AddPersonSheet(known: List<String>, inSplit: (String) -> Boolean, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var granted by remember { mutableStateOf(PhoneContacts.granted(ctx)) }
    // What Android holds now, not only what the question returned (it may come back empty, as when the question could not show).
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it || PhoneContacts.granted(ctx) }
    // Back from Android's settings, where the contacts may have been allowed.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = PhoneContacts.granted(ctx) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    // The first time: Android's question, a moment after the sheet is up, so the line on why is seen behind it.
    LaunchedEffect(Unit) { if (!granted && !ContactsAsk.asked(ctx)) { delay(450); ContactsAsk.mark(ctx); ask.launch(Manifest.permission.READ_CONTACTS) } }
    val contacts by produceState<List<String>?>(null, granted) { value = if (granted) withContext(Dispatchers.IO) { PhoneContacts.names(ctx) } else emptyList() }
    var q by remember { mutableStateOf(TextFieldValue()) }
    val added = remember { mutableStateListOf<String>() }
    fun add(n: String) { val t = displayName(n); if (t.isEmpty() || inSplit(t) || added.any { it.equals(t, true) }) return; onAdd(t); added += t }
    fun close() { scope.launch { state.hide(); onDismiss() } }
    fun allow() {
        val a = ctx.activity()
        // Said no twice: Android asks no more, so its settings page is where the contacts are allowed.
        if (ContactsAsk.asked(ctx) && a != null && !ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.READ_CONTACTS))
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }
        else { ContactsAsk.mark(ctx); ask.launch(Manifest.permission.READ_CONTACTS) }
    }
    val offer = remember(q.text, known, contacts) { peopleOffer(q.text, known, contacts.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet, contentColor = c.ink, tonalElevation = 0.dp, scrimColor = SheetScrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), contentWindowInsets = { WindowInsets(0) },
        dragHandle = { ClockInk(false); Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(c.quiet, RoundedCornerShape(2.dp))) } }) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).belowClock().imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).testTag("add-person")) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Add a person", color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).semantics { heading() })
                Box(Modifier.offset(x = 12.dp)) { PIconButton(LineIcons.CLOSE, "Close", { close() }, tag = "sheet-close") }
            }
            InkField(q, { if (it.text.length <= 40) q = it }, "Search or type a name", c.card, Modifier.padding(top = 8.dp, bottom = 12.dp).testTag("split-name")) {
                offer.typed?.let { add(it); q = TextFieldValue() }
            }
            if (!granted) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(c.card, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp).testTag("contacts-why"),
                verticalAlignment = Alignment.CenterVertically) {
                LineIcon(LineIcons.PEOPLE, c.ink2, size = 20.dp); Spacer(Modifier.width(12.dp))
                Text("Allow contacts to pick people by name", color = c.ink2, style = Look.text(14f), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(c.ink).pressable(0.96f, label = "Allow contacts") { allow() }.padding(horizontal = 16.dp).testTag("contacts-allow"),
                    contentAlignment = Alignment.Center) { Text("Allow", color = c.page, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1) }
            }
            @Composable fun head(t: String) = Text(t, color = c.ink3, style = Look.text(13f, FontWeight.SemiBold),
                modifier = Modifier.fillMaxWidth().background(c.sheet).padding(start = 4.dp, top = 12.dp, bottom = 8.dp))
            @Composable fun person(n: String, tag: String) {
                val on = inSplit(n) || added.any { it.equals(n, true) }
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).pressable(0.985f, enabled = !on, label = "Add $n") { add(n) }.padding(horizontal = 4.dp).testTag(tag),
                    verticalAlignment = Alignment.CenterVertically) {
                    AnimalFace(n, 40.dp); Spacer(Modifier.width(12.dp))
                    Text(n, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (on) Box(Modifier.size(24.dp).background(c.moneyIn, CircleShape), contentAlignment = Alignment.Center) { LineIcon(LineIcons.CHECK, c.card, size = 16.dp, stroke = 2.5f) }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                offer.typed?.let { t -> item(key = "typed") {
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).pressable(0.985f, label = "Add $t") { add(t); q = TextFieldValue() }.padding(horizontal = 4.dp).testTag("split-name-add"),
                        verticalAlignment = Alignment.CenterVertically) {
                        AnimalFace(t, 40.dp); Spacer(Modifier.width(12.dp))
                        Text("Add “$t”", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        LineIcon(LineIcons.PLUS, c.ink, size = 20.dp)
                    }
                } }
                if (offer.known.isNotEmpty()) {
                    stickyHeader(key = "hk") { head("People you pay") }
                    items(offer.known, key = { "k$it" }) { person(it, "split-offer-$it") }
                }
                offer.contacts.forEach { (letter, names) ->
                    stickyHeader(key = "h$letter") { head(letter.toString()) }
                    items(names, key = { "c$it" }) { person(it, "contact-$it") }
                }
                if (granted && contacts == null) item(key = "wait") { Text("Reading contacts…", color = c.ink3, style = Look.text(14f), modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)) }
            }
            if (added.isNotEmpty()) PButton("Done", PFill.INK, Modifier.padding(top = 12.dp), tag = "split-people-done") { close() }
        }
    }
}
