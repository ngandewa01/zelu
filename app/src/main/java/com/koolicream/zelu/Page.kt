package com.koolicream.zelu

// A page opened over Home. [route] is how it is kept in the saved state.
sealed class Page(val route: String) {
    data class Card(val account: String) : Page("card:$account")
    data class Payee(val name: String) : Page("payee:$name")
    /** Money that keeps coming from one place (salary, rent, interest): its months, usual amount and usual day. */
    data class Income(val name: String) : Page("income:$name")
    data class Category(val name: String) : Page("category:$name")
    /** A wedding, a trip: its total, budget, split by category and payments. */
    data class Event(val name: String) : Page("event:$name")
    /** The fixed plan: monthly, quarterly and yearly money-outs, and what to set aside for them. */
    object Fixed : Page("fixed")

    companion object {
        fun of(route: String): Page? = when {
            route.startsWith("card:") -> Card(route.removePrefix("card:"))
            route.startsWith("payee:") -> Payee(route.removePrefix("payee:"))
            route.startsWith("income:") -> Income(route.removePrefix("income:"))
            route.startsWith("category:") -> Category(route.removePrefix("category:"))
            route.startsWith("event:") -> Event(route.removePrefix("event:"))
            route == "fixed" -> Fixed
            else -> null
        }
    }
}

/**
 * The pages open over Home, newest last, kept as one string of routes (one per line) so the screen's saved state can
 * hold it. A route never spans lines: a name with a line break in it is kept on one line.
 */
object PageStack {
    private fun routes(saved: String) = saved.lines().filter { it.isNotEmpty() }

    fun top(saved: String): Page? = routes(saved).lastOrNull()?.let { Page.of(it) }

    fun push(saved: String, p: Page): String = (routes(saved) + p.route.replace(LINE_BREAK, " ")).joinToString("\n")

    /** The stack without its top page, or null when nothing is open (Back then leaves Home). */
    fun pop(saved: String): String? = routes(saved).takeIf { it.isNotEmpty() }?.dropLast(1)?.joinToString("\n")

    private val LINE_BREAK = Regex("""[\r\n]+""")
}
