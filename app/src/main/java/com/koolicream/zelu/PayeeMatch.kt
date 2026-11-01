package com.koolicream.zelu

/**
 * Payee names that are probably the same place written differently: "Pranaam Hospitals Private", "Pranaam Hospitals
 * Priavte", "Pranaam Hospital 1". Company endings, numbers and plurals are ignored, then the names must share their
 * first word and be nearly the same.
 */
object PayeeMatch {
    private val ENDINGS = setOf("private", "priavte", "pvt", "pvtltd", "ltd", "limited", "llp", "inc", "co", "company", "the",
        "and", "india", "services", "enterprises", "enterprise")

    fun core(name: String): List<String> = name.lowercase().split(Regex("[^a-z]+"))
        .filter { it.length >= 2 && it !in ENDINGS }.map { it.removeSuffix("s") }

    fun close(a: String, b: String): Boolean {
        if (a.equals(b, ignoreCase = true)) return false
        val x = core(a); val y = core(b)
        if (x.isEmpty() || y.isEmpty() || x.first() != y.first() || x.first().length < 4) return false
        val sx = x.joinToString(""); val sy = y.joinToString("")
        if (sx == sy) return true
        if (minOf(sx.length, sy.length) >= 8 && (sx.startsWith(sy) || sy.startsWith(sx))) return true
        return similarity(sx, sy) >= 0.85
    }

    private fun similarity(a: String, b: String): Double {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return 1.0 - d[b.length].toDouble() / maxOf(a.length, b.length)
    }

    /** Names in [others] close to [name], most-used first. [counts] is how many payments each name has. */
    fun closeTo(name: String, counts: Map<String, Int>, skip: Set<String>): List<String> =
        counts.keys.filter { it !in skip && close(name, it) }.sortedByDescending { counts[it] ?: 0 }

    fun pairKey(a: String, b: String): String = listOf(a.lowercase().trim(), b.lowercase().trim()).sorted().joinToString("|")
}
