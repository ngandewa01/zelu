package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Your notes on payments, by payment id. Read by lists and search; set when payments are loaded. */
object Notes {
    // Compose state: saving a note leaves the payments themselves unchanged, so the page must redraw from this.
    var byId: Map<String, String> by androidx.compose.runtime.mutableStateOf(emptyMap())
    fun of(r: Row): String? = byId[r.id] ?: byId[r.id.substringBefore('#')]
    /** Short notes you wrote before, most used first: offered as one-tap chips. */
    fun recent(limit: Int = 6): List<String> = byId.values.filter { it.length <= 24 }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }.take(limit)
}
