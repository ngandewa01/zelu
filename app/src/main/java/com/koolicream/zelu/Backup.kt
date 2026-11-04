package com.koolicream.zelu

import android.content.Context
import org.json.JSONException
import org.json.JSONObject

// One-file backup of everything you have taught or saved in Zelu (transactions, categories, payee rules,
// budgets, plan, refund answers, settings, theme), so a new phone or a reinstall doesn't lose it.
object Backup {
    // Settings kept as preferences. The app lock is left out on purpose: it belongs to the phone it was set on.
    private val PREF_FILES = listOf("zelu_theme", "zelu_prefs", "zelu_ui", "zelu_notify", "zelu_menu", "zelu_hints")

    fun export(context: Context): String {
        val files = JSONObject()
        // Any file still kept as a file, then everything in the database under the file names older versions used.
        context.filesDir.listFiles()?.filter { it.isFile && (it.name.endsWith(".json") || it.name.endsWith(".txt")) }
            ?.forEach { files.put(it.name, it.readText()) }
        for ((name, text) in Storage.backupFiles(context)) files.put(name, text)
        // Payments live in the database; the backup carries them as transactions.json, the file older versions kept, so
        // a backup still restores on any version (restoring it here takes the file back into the database).
        Storage.transactionsJson(context)?.let { files.put("transactions.json", it) }
        val prefs = JSONObject()
        for (name in PREF_FILES) {
            val o = JSONObject()
            for ((k, v) in context.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
                val t = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"; else -> null }
                if (t != null) o.put(k, JSONObject().put("t", t).put("v", v))
            }
            prefs.put(name, o)
        }
        return JSONObject().put("app", "zelu").put("version", 1).put("files", files).put("prefs", prefs).toString()
    }

    enum class Result { OK, NOT_A_BACKUP, NEEDS_PASSWORD, WRONG_PASSWORD }

    // Checks the file and, if needed, decrypts it; changes nothing on the phone.
    fun open(text: String, password: String?): Pair<Result, String?> {
        if (!BackupCrypto.isEncrypted(text)) {
            val ok = try { JSONObject(text).optString("app") == "zelu" } catch (_: JSONException) { false }
            return if (ok) Result.OK to text else Result.NOT_A_BACKUP to null
        }
        if (password.isNullOrEmpty()) return Result.NEEDS_PASSWORD to null
        val plain = BackupCrypto.decrypt(text, password) ?: return Result.WRONG_PASSWORD to null
        return Result.OK to plain
    }

    // The backup as it is saved to disk: encrypted with the backup password (or null when none is set).
    fun exportEncrypted(context: Context): String? {
        val pw = BackupVault.load(context) ?: return null
        return BackupCrypto.encrypt(export(context), pw)
    }

    fun hasPassword(context: Context): Boolean = BackupVault.has(context)
    fun setPassword(context: Context, password: String) = BackupVault.save(context, password)

    // Restores from a file's text (plain or encrypted). Changes nothing unless the result is OK.
    fun restoreFrom(context: Context, text: String, password: String?): Result {
        val (r, plain) = open(text, password)
        if (r != Result.OK || plain == null) return r
        return if (restore(context, plain)) Result.OK else Result.NOT_A_BACKUP
    }

    // Returns false (and changes nothing) when the file isn't a Zelu backup.
    fun restore(context: Context, text: String): Boolean {
        val root = try { JSONObject(text) } catch (_: JSONException) { return false }
        if (root.optString("app") != "zelu") return false
        val files = root.optJSONObject("files") ?: return false
        val names = files.keys().asSequence().toList()
        if (names.any { it.contains('/') || it.contains("..") || !(it.endsWith(".json") || it.endsWith(".txt")) }) return false
        try {
            for (n in names) java.io.File(context.filesDir, n).writeAtomic(files.getString(n))
            // The restored files replace what the database holds on the next read.
            Storage.filesWritten(context)
            val prefs = root.optJSONObject("prefs")
            if (prefs != null) for (name in PREF_FILES) {
                val o = prefs.optJSONObject(name) ?: continue
                val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                // A backup from before palettes were saved by name: its old "palette" number should win.
                if (o.has("palette") && !o.has("colours")) e.remove("colours")
                for (k in o.keys()) {
                    val item = o.getJSONObject(k)
                    when (item.optString("t")) {
                        "b" -> e.putBoolean(k, item.getBoolean("v"))
                        "i" -> e.putInt(k, item.getInt("v"))
                        "l" -> e.putLong(k, item.getLong("v"))
                        "f" -> e.putFloat(k, item.getDouble("v").toFloat())
                        "s" -> e.putString(k, item.getString("v"))
                    }
                }
                e.apply()
            }
            return true
        } catch (e: Exception) {
            // A backup that is a Zelu file but cannot be put back: leave a trace, the screen says it failed.
            CrashLog.warn("Backup.restore", e)
            return false
        }
    }

    // Once a week the daily check also saves a backup file to Downloads/Zelu (can be switched off in the menu).
    fun autoOn(context: Context): Boolean =
        context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).getBoolean("on", true)

    fun setAutoOn(context: Context, on: Boolean) {
        context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun lastAuto(context: Context): Long =
        context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).getLong("last", 0L)

    fun lastManual(context: Context): Long =
        context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).getLong("manual", 0L)

    fun markManual(context: Context) {
        context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).edit().putLong("manual", System.currentTimeMillis()).apply()
    }

    fun lastAny(context: Context): Long = maxOf(lastAuto(context), lastManual(context))

    fun maybeAuto(context: Context) {
        if (!autoOn(context)) return
        if (!hasPassword(context)) return  // backups are always password-protected; set one under Backup and security
        val now = System.currentTimeMillis()
        if (now - lastAuto(context) < 7L * 86_400_000L) return
        if (Storage.loadRows(context).isEmpty()) return
        val body = exportEncrypted(context) ?: return
        val ok = Exporter.exportText(context, "zelu-backup-" + Dates.today() + ".json", "application/json", body)
        if (ok) {
            context.getSharedPreferences("zelu_backup", Context.MODE_PRIVATE).edit().putLong("last", now).apply()
            Exporter.pruneBackups(context)
        } else throw java.io.IOException("Weekly backup not saved")  // DailyWork tries again
    }
}
