package com.koolicream.zelu

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The next build's three asks: Split first asks with people or by category; Add a person asks for the contacts (one line on why),
// lists them with the people you pay on top, everyone with their own cartoon animal, names in normal case; Note opens and closes
// its box while it is empty. Light (contacts never asked: Android's question, then "no", then Allow) and dark (contacts allowed).
// Made-up names and payments only; every account number is zeros. The phone's contacts are made up by run.sh. Date Sat 2 Jan 2027.
@RunWith(AndroidJUnit4::class)
class QaContactsTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "contacts"
    private val k = QaKit(v).apply { png = true }
    private var n = 0
    private fun ms(date: String, h: Int = 12, m: Int = 0): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(id: String, date: String, who: String?, amount: Double, cat: String = "Food", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, raw: String? = null) =
        Row(id, date, paiseOf(amount), dir, who, null, raw ?: ((if (dir == Dir.DEBIT) "Rs.%.2f debited from A/c XX0000 to " else "Rs.%.2f credited to A/c XX0000 from ").format(amount) + who + " on $date."),
            "AX-HDFCBK-S", HD, kind, cat, ms(date, 10 + (n % 9), (n++ * 7) % 60))

    private fun fill(c: Context) {
        val out = ArrayList<Row>()
        out += row("bbq", "2027-01-02", "Barbeque Nation", 1864.0).copy(ms = ms("2027-01-02", 9, 10))
        out += row("dm", "2026-12-30", "DMart", 2000.0, "Groceries")
        out += row("chai", "2027-01-01", "Chai Point", 240.0)
        // An older split with three friends (in capitals, as banks write names), and two people paid by UPI.
        out += row("cafe#1", "2026-12-12", "Third Wave Coffee", 150.0)
        for ((i, p) in listOf("MEERA K", "Rahul", "Priya S").withIndex()) out += row("cafe#${i + 2}", "2026-12-12", p, 150.0, "Lent", Kind.LENT)
        out += row("u1", "2026-12-20", "KIRAN RAO", 500.0, "Other", raw = "Rs.500.00 debited from A/c XX0000 via UPI to KIRAN RAO on 20-12-2026.")
        out += row("u2", "2026-12-27", "KIRAN RAO", 300.0, "Other", raw = "Rs.300.00 debited from A/c XX0000 via UPI to KIRAN RAO on 27-12-2026.")
        out += row("u3", "2026-12-28", "Sana Sheikh", 120.0, "Other", raw = "Rs.120.00 debited from A/c XX0000 via UPI to Sana Sheikh on 28-12-2026.")
        out += row("sal", "2026-12-01", "Acme Technologies", 98000.0, "Salary", Kind.INCOME, Dir.CREDIT)
        Storage.saveRows(c, out)
        Storage.saveTypedBalance(c, HD, 41250.0)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); PeopleUi.close(); Privacy.setBalance(k.app, false); k.launch(); k.settle(2000) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    private fun tagged(t: String) = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    private fun page(id: String) { val r = k.s.rows.first { it.id == id || it.id.substringBefore('#') == id }; k.ui { k.s.openPayment(r) }; k.settle(1500) }
    private fun shut() { k.ui { k.s.detailRow = null; k.s.message = null; k.s.undo = null }; k.settle(600) }
    private val granted get() = PhoneContacts.granted(k.app)

    @Test fun contacts() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} contacts on the phone: ${k.sh2("content query --uri content://com.android.contacts/contacts --projection display_name").lines().count { it.contains("display_name") }}")
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            k.step("seed $t") { k.seed(emptyList()) { c -> fill(c) }; if (!dark) k.prefs("zelu_contacts").edit().clear().commit() }
            k.step("ask $t") {
                open(dark)
                page("bbq"); press("Split"); k.settle(900)
                check(k.allText().contains("With people") && k.allText().contains("By category") && !k.has("split-page"), "SPLIT first asks with people or by category")
                k.picture("1_split_ask_$t")
                press("With people"); k.settle(1400)
                check(k.has("split-page") && k.has("split-with"), "WITH PEOPLE opens the split with people")
                k.picture("2_split_new_$t")
                k.tapTag("split-add"); k.settle(if (dark) 1400 else 2600)
                check(k.has("add-person"), "ADD A PERSON sheet")
                if (!dark) {
                    check(!granted, "CONTACTS not allowed before")
                    // The test stops Android's own question and notes it; the answer comes back as no.
                    check(k.external.any { it.contains("READ_CONTACTS") }, "ASKED Android for the contacts when the sheet opened: " + k.external.lastOrNull())
                    check(k.has("contacts-why") && k.has("contacts-allow"), "NOT ALLOWED: the line on why and Allow")
                    k.picture("3_contacts_why_$t")
                    k.type("split-name", "kir"); k.settle(900)
                    check(k.allText().contains("Kiran Rao") && k.allText().contains("Add “Kir”"), "TYPING without contacts: Kiran Rao (paid by UPI) and the typed name")
                    k.picture("3b_contacts_off_typing_$t")
                    k.type("split-name", ""); k.settle(500)
                    k.inst.uiAutomation.grantRuntimePermission(k.app.packageName, android.Manifest.permission.READ_CONTACTS); k.settle(500)
                    k.tapTag("contacts-allow"); k.settle(2000)
                }
                check(granted, "CONTACTS allowed")
                check(k.waitFor(4000) { tagged("contact-Amit Menon").isNotEmpty() }, "CONTACTS listed: Amit Menon")
                val txt = k.allText()
                check(txt.contains("People you pay") && txt.contains("Meera K") && !txt.contains("MEERA K") && txt.contains("Kiran Rao") && !txt.contains("KIRAN RAO"), "PEOPLE YOU PAY on top, names in normal case")
                check(tagged("contact-Meera K").isEmpty(), "MEERA K (a contact too) not listed twice")
                k.picture("4_contacts_list_$t")
                val W = k.app.resources.displayMetrics.widthPixels / 2f; val H = k.app.resources.displayMetrics.heightPixels.toFloat()
                k.drag(W, H * 0.85f, H * 0.3f); k.settle(900); k.picture("4c_contacts_more_$t"); k.drag(W, H * 0.4f, H * 0.95f); k.settle(500); k.drag(W, H * 0.4f, H * 0.95f); k.settle(700)
                k.type("split-name", "zoya"); k.settle(800)
                check(k.allText().contains("Zoya Khan") && !k.allText().contains("ZOYA KHAN"), "SEARCH finds a contact saved in capitals, shown in normal case")
                k.type("split-name", ""); k.settle(600)
                for (p in listOf("Meera K", "Rahul", "Priya S")) { k.tapTag("split-offer-$p"); k.settle(300) }
                k.type("split-name", "anil"); k.settle(700); k.tapTag("contact-Anil Kumar"); k.settle(500); k.type("split-name", ""); k.settle(700)
                check(tagged("split-offer-Meera K").any { k.words(it).isNotEmpty() }, "ADDED people keep their place with a tick")
                k.picture("4b_contacts_picked_$t")
                k.tapTag("split-people-done"); k.settle(1400)
                check(k.allText().contains("5 people"), "FIVE people in the split")
                k.picture("5_split_animals_$t")
                k.tapTag("split-save"); k.settle(2600)
                val lent = k.s.rows.filter { it.id.startsWith("bbq#") && it.kind == Kind.LENT }.map { it.counterparty }
                check(lent == listOf("Meera K", "Rahul", "Priya S", "Anil Kumar"), "SAVED shares with $lent")
                check(k.has("collected-page"), "COLLECTED view after saving"); k.settle(900); k.picture("6_collected_animals_$t")
                k.back(); k.settle(1200)
                // An existing split opens its collected view, not the question.
                press("Split"); k.settle(1200); check(k.has("collected-page") && !k.allText().contains("By category"), "EXISTING split opens the collected view"); k.back(); k.settle(1200)
                shut()
            }
            k.step("category $t") {
                open(dark); page("dm"); press("Split"); k.settle(900); press("By category"); k.settle(1400)
                check(k.has("split-cats"), "BY CATEGORY opens the category split"); k.picture("7_split_by_category_$t")
                k.back(); k.settle(1200); shut()
            }
            k.step("note $t") {
                open(dark); page("chai")
                press("Note"); k.settle(900); check(k.has("pay-note"), "NOTE opens the box"); k.picture("8_note_open_$t")
                press("Note"); k.settle(900); check(!k.has("pay-note"), "NOTE again closes the empty box"); k.picture("8b_note_closed_$t")
                press("Note"); k.settle(900); k.type("pay-note", "Tea with the team"); k.settle(500)
                press("Note"); k.settle(900); check(k.has("pay-note") && k.allText().contains("Tea with the team"), "NOTE with words stays open")
                k.type("pay-note", ""); k.settle(400); press("Note"); k.settle(900); check(!k.has("pay-note"), "EMPTIED note closes")
                shut()
            }
            k.step("people $t") {
                open(dark); k.ui { k.s.openPeople(still = true) }; k.settle(2200)
                check(k.has("people-page"), "PEOPLE page"); check(!k.allText().contains("MEERA K"), "PEOPLE names in normal case")
                k.picture("9_people_animals_$t")
                k.tapTag("person-row"); k.settle(1500); k.picture("9b_person_animal_$t")
                k.ui { PeopleUi.close() }; k.settle(600)
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val HD = "HDFC 0000" }
}
