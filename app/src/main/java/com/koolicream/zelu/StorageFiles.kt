package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// Your decisions as files: the undo snapshot, and the text a backup carries out and brings back in (under the
// file names earlier versions used, so old backups still restore).
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

fun Storage.snapshot(context: Context): Map<String, String?> = synchronized(lock) {
    UNDO_FILES.associateWith { n -> exportText(context, n) }
}

fun Storage.restoreSnapshot(context: Context, snap: Map<String, String?>): Unit = synchronized(lock) {
    for ((n, t) in snap) importText(context, n, t)
}

// A file's text into its table: a key/value file's JSON object becomes its rows; any other file is kept as it is.
internal fun Storage.writeText(dao: StoreDao, name: String, text: String?) {
    if (name in KV_FILES) {
        dao.clearKv(name)
        if (text == null) return
        val obj = JSONObject(text)
        val rows = ArrayList<KvEntity>()
        for (k in obj.keys()) {
            val parts = obj.getString(k).split("|", limit = 2)
            if (parts.size == 2) rows.add(KvEntity(name, k, parts[0], parts[1]))
        }
        dao.putKv(rows)
    } else if (text == null) dao.removeDoc(name) else dao.putDoc(DocEntity(name, text))
}

/** A saved file's text as the file held it (a key/value file as its JSON object), or null when there is none. */
private fun Storage.exportText(context: Context, name: String): String? {
    val dao = store(context)
    if (name !in KV_FILES) return dao.doc(name)
    val rows = dao.kv(name)
    if (rows.isEmpty()) return null
    val obj = JSONObject()
    for (r in rows) obj.put(r.k, r.a + "|" + r.b)
    return obj.toString()
}

/** Replaces a saved file's content with [text] (null deletes it), as restoring an undo snapshot does. */
private fun Storage.importText(context: Context, name: String, text: String?) {
    val db = ZeluDb.get(context)
    val dao = store(context)
    db.runInTransaction(Runnable { writeText(dao, name, text) })
    bump(name)
}

/** Every saved file's text by its name, for a backup: the files older versions kept, so any version restores it. */
fun Storage.backupFiles(context: Context): Map<String, String> = synchronized(lock) {
    val out = LinkedHashMap<String, String>()
    for (n in KV_FILES + DOC_FILES) exportText(context, n)?.let { out[n] = it }
    out
}

/** The text of one of Zelu's small saved files (income categories, taught messages...), or null. */
fun Storage.docText(context: Context, name: String): String? = synchronized(lock) { store(context).doc(name) }

/** Saves one of Zelu's small files' text. */
fun Storage.putDocText(context: Context, name: String, text: String): Unit = synchronized(lock) {
    store(context).putDoc(DocEntity(name, text)); bump(name)
}
