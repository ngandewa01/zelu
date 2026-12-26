package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Events: a wedding, a trip. A payment keeps its own category (the saree stays Shopping) and can also belong to one
 * event, so the event's whole cost adds up across categories. Compose state, so pills and pages redraw on a change.
 */
object Events {
    var byId: Map<String, String> by mutableStateOf(emptyMap())
    /** True once saved events are read, so nothing guesses a trip that is already an event. */
    var ready by mutableStateOf(false)
    var budgets: Map<String, Double> by mutableStateOf(emptyMap())
    fun of(r: Row): String? = byId[r.id] ?: byId[r.id.substringBefore('#')]
    /** Every event, the most used first, with how many payments it has. */
    fun names(): List<Pair<String, Int>> = byId.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
}
