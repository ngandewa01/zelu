package com.koolicream.zelu

// The bills you can add with one tap, in the mock's groups and order, and what a new or changed bill is made of.

internal data class BillPick(val name: String, val icon: String)

internal val BILL_PICKS: List<Pair<String, List<BillPick>>> = listOf(
    "Home" to "Rent=home Electricity=Bills Cooking gas=flame House help=user Society=build Milk=drop Water=water",
    "Phone & internet" to "Mobile=phone Broadband=wifi DTH=tv",
    "Subscriptions" to "Streaming=play Music app=music Cloud storage=cloud Newspaper=news",
    "Health" to "Gym=gym Insurance=shield Medicines=pill",
    "Family" to "School fees=school Tuition=school Music class=music",
    "Money" to "EMI=bank SIP=trend Credit card=card",
).map { (g, l) -> g to Regex("(\\S[^=]*)=(\\S+)").findAll(l).map { BillPick(it.groupValues[1], it.groupValues[2]) }.toList() }

/** The eight shown to someone with no bills yet. */
internal val BILL_TOP_PICKS: List<BillPick> = listOf("Rent", "Electricity", "Mobile", "Broadband", "Streaming", "Gym", "House help", "EMI").map { n -> BILL_PICKS.flatMap { it.second }.first { it.name == n } }

/** The next day a bill comes due, from [today] on: the [day] of this month or the next, or that day of the week (1 is Monday) for a weekly one. */
internal fun nextDue(day: Int, weekly: Boolean, today: String): String {
    if (weekly) return (0..6).map { Dates.shiftDays(today, it) }.first { weekDay(it) == day }
    val m = today.take(7)
    fun on(ym: String) = ym + "-" + day.coerceIn(1, Dates.daysInMonth(ym)).toString().padStart(2, '0')
    return on(m).takeIf { it >= today } ?: on(Dates.shiftMonth(m, 1))
}

/** 1 for Monday to 7 for Sunday. */
internal fun weekDay(date: String): Int = (Dates.parse(date).get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 + 1

internal val BILL_REPEATS = listOf("month" to "Every month", "week" to "Every week", "year" to "Every year", "once" to "Once")

/** Digits typed on the keypad, at most seven of them. */
internal fun typedAmount(typed: String, key: String): String = if (key == "<") typed.dropLast(1) else (typed + key).trimStart('0').let { if (it.length <= 7) it else typed }
