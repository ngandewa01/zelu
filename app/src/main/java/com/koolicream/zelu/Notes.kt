package com.koolicream.zelu

/** Your notes on payments, by payment id. Read by lists and search; set when payments are loaded. */
object Notes {
    @Volatile var byId: Map<String, String> = emptyMap()
    fun of(r: Row): String? = byId[r.id] ?: byId[r.id.substringBefore('#')]
    /** Short notes you wrote before, most used first: offered as one-tap chips. */
    fun recent(limit: Int = 6): List<String> = byId.values.filter { it.length <= 24 }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }.take(limit)
}
