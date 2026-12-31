package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// What a start reads, with made-up messages in the phone's own inbox. Payments are taken out or bent on purpose; the start has to put them right when it should.
@RunWith(AndroidJUnit4::class)
class QaReadTest {
    private val k = QaKit(InstrumentationRegistry.getArguments().getString("v") ?: "reads")
    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "OK " else "FAILED ") + what + (if (yes) "" else ": $more"))
    private fun stored() = Storage.loadRows(k.app)
    private fun start(): Long { val t = System.currentTimeMillis(); k.launch(); k.settle(1500); k.waitFor(30_000) { !k.s.loading }; k.settle(1500); return System.currentTimeMillis() - t }
    private fun bend(version: Int? = null) { k.scenario?.close(); k.scenario = null; val dao = ZeluDb.get(k.app).txns(); val all = dao.all()
        val gone = all.filter { it.date < "2026-12-01" }.take(7).map { it.id }.toSet(); Storage.clearTransactions(k.app); dao.insertNew(all.filter { it.id !in gone }); version?.let { Storage.setDataVersion(k.app, it) } }
    private fun set(f: (android.content.SharedPreferences.Editor) -> Unit) = k.prefs("zelu_reading").edit().also(f).commit()

    @Test fun reads() {
        k.png = true; var whole = 0
        k.step("seed the first read") { k.wipe(); k.prefs("zelu_profile").edit().putString("name", "Asha").putBoolean("asked", true).commit(); k.prefs("zelu_ui").edit().putBoolean("onboarded", true).commit(); Storage.setAccountsConfirmed(k.app)
            for (x in listOf("name", "month", "backup")) k.prefs("zelu_setup").edit().putBoolean(x, true).commit()
            start(); Storage.confirmShownAccounts(k.app); whole = stored().size; ok("messages allowed later: the first read takes the whole inbox", whole > 80, whole); ok("and remembers it", !WholeRead.due(k.app)); k.prefs("qa").edit().putInt("whole", whole).commit(); k.shot("read") }
        whole = k.prefs("qa").getInt("whole", 0)
        k.step("within the week") { bend(); val left = stored().size; val ms = start(); ok("only new messages are read", stored().size == left && left < whole, "${stored().size} of $whole, $left left"); k.log("TOOK $ms") }
        k.step("a new way of reading") { bend(version = Storage.PARSER_VERSION - 1); val left = stored().size; start(); ok("old rows are put right on the first opening", stored().size == whole && left < whole, "${stored().size} of $whole, $left left"); ok("and it is marked", Storage.dataVersion(k.app) == Storage.PARSER_VERSION) }
        k.step("an update of the app") { bend(); set { it.putLong("whole_by", 1L) }; ok("due", WholeRead.due(k.app)); start(); ok("everything is read again", stored().size == whole, "${stored().size} of $whole") }
        k.step("a week later") { bend(); set { it.putLong("whole_at", System.currentTimeMillis() - 8L * 86_400_000L) }; start(); ok("everything is read again", stored().size == whole, "${stored().size} of $whole") }
        k.step("a restore") { val file = Backup.export(k.app); bend(); val bent = Backup.export(k.app); ok("restores", Backup.restore(k.app, bent)); ok("due after it", WholeRead.due(k.app)); start(); ok("the inbox fills what the backup missed", stored().size == whole, "${stored().size} of $whole"); k.log("backup ${file.length} ${bent.length}") }
        k.step("a slow start") { k.scenario?.close(); k.scenario = null; val lock = Storage::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(Storage)!!
            val held = Thread { synchronized(lock) { Thread.sleep(14_000) } }; held.start(); Thread.sleep(200); Opening.done = false; val t0 = System.currentTimeMillis()
            k.app.startActivity(android.content.Intent(k.app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            fun front() = k.sh2("dumpsys window windows").lines().any { it.contains("Splash Screen") }
            Thread.sleep(2500); k.log("MAIN " + android.os.Looper.getMainLooper().thread.stackTrace.filter { it.className.startsWith("com.kool") || it.className.startsWith("java.lang.Object") }.take(6)); val early = front(); k.picture("slow_2s"); Thread.sleep(4000); val late = front(); k.picture("slow_6s"); k.log("SPLASH at 2.5 s $early, at 6.5 s $late, after ${System.currentTimeMillis() - t0} ms"); ok("the app's own window is there although Home isn't ready", !late && !early)
            held.join(); Thread.sleep(5000); k.picture("slow_19s"); ok("Home comes when it is", k.has("nav-ledger")) }
        k.log("END")
    }
}
