package com.koolicream.zelu

// Everything the Insights screen shows for one period, worked out in one go from the payments and bills. Nothing here draws
// or reads the phone: InsightsTab gathers the input off the main thread and hands the result to the parts.

/** What the numbers are worked out from. [rows] are all payments, [spend] the ones that count as spending. */
internal class InsightsInput(val rows: List<Row>, val spend: List<Row>, val period: HomePeriod, val numbers: HomeNumbers, val bills: BillData?, val today: String, val eventOf: (Row) -> String?, val smsOk: Boolean,
    /** This month's bills when they are sorted already: Home and the Bills tab count them too. */ val billsNow: BillMonth? = null)

/** The names beside a comparison: "vs usual" on a heading, "Usual" over a figure. */
internal class Against(val short: String, val long: String)

internal class InsightsNumbers(
    val period: HomePeriod, val view: HomeView,
    /** "December", "Last 3 months". */ val name: String,
    val span: Span, val spending: InsightsData.Spending, val against: Against?,
    /** One month, or your own dates up to 45 days: the desk calendar. Anything longer: a line for each month. */
    val desk: DeskPage?, val lines: List<MonthLine>, val aside: String,
    val events: List<InsightsData.Event>, val allEvents: List<InsightsData.Event>,
    /** The six months a category's chart shows, oldest first. */ val sixMonths: List<Span>,
    /** Typed by hand for less than two weeks: some parts show later. */ val young: Boolean,
) {
    val empty: Boolean get() = spending.payments == 0

    companion object {
        fun monthSpan(m: String): Span = MonthCycle.range(m).let { (a, b) -> Span(a, b, m) }
        private fun monthsOf(from: String, to: String): List<String> { val out = ArrayList<String>(); var m = MonthCycle.monthOf(from); val z = MonthCycle.monthOf(to); while (m <= z) { out += m; m = Dates.shiftMonth(m, 1) }; return out }
        private fun abbr(m: String) = MONTH_ABBR[m.substring(5, 7).toInt() - 1]
        /** "November", or "November 2025" when it isn't this year. */
        fun monthName(m: String, now: String) = Dates.monthLong(m) + if (m.take(4) != now.take(4)) " " + m.take(4) else ""
        /** Home's title without its "Spent in". */
        fun nameOf(title: String) = title.removePrefix("Spent ").removePrefix("in ").replaceFirstChar { it.uppercase() }

        fun of(x: InsightsInput): InsightsNumbers {
            val now = x.numbers.now; val p = x.period; val view = x.numbers.view(p)
            val chart = view.chart
            val span: Span; val month: String?; val shown: List<Span>
            when (chart) {
                is DayChart -> { month = if (p.kind == "m") Dates.shiftMonth(now, -p.off) else null; span = Span(chart.start, chart.end, month); shown = listOf(span) }
                is MonthChart -> { month = null; span = Span(chart.from, chart.to); shown = monthsOf(chart.from, minOf(chart.to, x.today)).map(::monthSpan) }
            }
            // What to compare with: the same days of the three months before, or as many months again just before these.
            var against: Against? = null; var usual: Map<String, Double>? = null
            if (month != null) {
                usual = InsightsData.usualFor(x.spend, (3 downTo 0).map { monthSpan(Dates.shiftMonth(month, -it)) }, x.today)
                if (usual != null) against = Against("vs usual", "Usual")
            } else if (p.kind in setOf("3", "6", "12") && shown.size == p.kind.toInt()) {
                val before = shown.map { monthSpan(Dates.shiftMonth(it.month!!, -shown.size)) }
                InsightsData.beforeFor(x.spend, shown, before, x.today)?.let { (t, _) ->
                    usual = t; val n = abbr(before.first().month!!) + " – " + abbr(before.last().month!!); against = Against("vs $n", n) }
            }
            val spending = InsightsData.spending(x.spend, span, usual)
            val all = InsightsData.events(x.rows, x.today, x.eventOf)
            val firstDay = x.rows.minOfOrNull { it.date } ?: x.today
            val end = maxOf(month ?: now, Dates.shiftMonth(MonthCycle.monthOf(firstDay), 5)).let { if (it > now) now else it }
            val aside = homeDate(span.from, x.today) + " – " + homeDate(span.to, x.today)
            return InsightsNumbers(p, view, nameOf(view.title), span, spending, against,
                if (chart is DayChart) desk(x, view, span, month, all) else null, if (chart is MonthChart) lines(x, shown, now, all) else emptyList(), aside,
                InsightsData.eventsIn(all, span), all, (5 downTo 0).map { monthSpan(Dates.shiftMonth(end, -it)) },
                !x.smsOk && Dates.daysBetween(firstDay, x.today) < 14)
        }

        private fun desk(x: InsightsInput, view: HomeView, span: Span, month: String?, events: List<InsightsData.Event>): DeskPage {
            val now = x.numbers.now
            val due = x.bills?.let { d -> (x.billsNow?.takeIf { month == now } ?: billsBetween(d, span.from, span.to)).dueBetween(span.from, span.to).all.groupBy { it.bill.dueDate } }.orEmpty()
            val days = InsightsData.calendar(x.spend, span, x.today).map { d ->
                DeskDay(d, due[d.date].orEmpty().map { l -> DeskBill(l.bill, l.bill.dueDate + dueName(l.bill), dueName(l.bill), deskIcon(billIcon(l.bill)), l.bill.amount,
                    when (l.state(x.today)) { BillStanding.PAID -> BillMarkState.PAID; BillStanding.LATE -> BillMarkState.LATE; BillStanding.DUE -> BillMarkState.DUE }) },
                    d.date?.let { at -> events.firstOrNull { at in it.from..it.to }?.name })
            }
            val title = if (month != null) monthName(month, now) else homeDate(span.from, x.today) + " – " + homeDate(span.to, x.today)
            fun step(by: Int) = if (month != null) abbr(Dates.shiftMonth(month, by)) else if (by < 0) "Earlier" else "Later"
            return DeskPage(title, dayMonth(span.from) + " – " + dayMonth(span.to), if (view.canPrev) step(-1) else null, view.prevLabel, if (view.canNext) step(1) else null, view.nextLabel, days, month != null)
        }

        private fun lines(x: InsightsInput, shown: List<Span>, now: String, events: List<InsightsData.Event>): List<MonthLine> =
            InsightsData.monthRows(x.spend, shown, x.today).map { (m, days) ->
                val mine = events.filter { it.from in m }
                MonthLine(m.month!!, abbr(m.month) + if (m.month.take(4) != now.take(4)) " ’" + m.month.substring(2, 4) else "",
                    monthName(m.month, now) + mine.joinToString("") { ", " + it.name }, days, mine.isNotEmpty())
            }

        /** A bill's icon in the mock's own names (billIcon), as a line icon. */
        fun deskIcon(n: String): String = when (n) {
            "card" -> LineIcons.CARD; "bank" -> LineIcons.BANK; "shield" -> LineIcons.SHIELD; "gym" -> LineIcons.GYM; "user" -> LineIcons.PERSON; "build" -> LineIcons.BUILDING
            "home" -> LineIcons.HOUSE; "flame" -> LineIcons.FLAME; "drop" -> LineIcons.DROP; "water" -> LineIcons.WATER; "wifi" -> LineIcons.WIFI; "tv" -> LineIcons.TV; "play" -> LineIcons.PLAY
            "music" -> LineIcons.MUSIC; "cloud" -> LineIcons.CLOUD; "news" -> LineIcons.NEWS; "school" -> LineIcons.SCHOOL; "pill" -> LineIcons.PILL; "trend" -> LineIcons.TREND; "phone" -> LineIcons.PHONE
            else -> LineIcons.CAT_BILLS
        }

        private val TRIP = Regex("trip|travel|tour|holiday|vacation|yatra")
        /** An event's icon: a trip travels, anything else shows what most of its payments were for. */
        fun eventIcon(e: InsightsData.Event): String = if (TRIP.containsMatchIn(e.name.lowercase())) LineIcons.CAT_TRANSPORT else LineIcons.ofCategory(e.mostOn)
    }
}
