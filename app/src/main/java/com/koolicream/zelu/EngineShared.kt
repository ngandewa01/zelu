package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// Shared, screen-free pieces the engine (alerts, widget, backup, export) needs: brand and bank marks, your own
// categories, the hide-amounts switch, payment names and the bill checks. Lifted out of the old screens when they
// were removed for the rebuild, unchanged.

data class Brand(val key: String, val name: String, val bg: Color, val fg: Color, val mark: String)

val BRANDS = listOf(
    Brand("blinkit", "Blinkit", Color(0xFFF8CB46), Color(0xFF1C1C1C), "B"),
    Brand("swiggy", "Swiggy", Color(0xFFFC8019), Color(0xFFFFFFFF), "S"),
    Brand("zomato", "Zomato", Color(0xFFE23744), Color(0xFFFFFFFF), "Z"),
    Brand("zepto", "Zepto", Color(0xFF5F259F), Color(0xFFFFFFFF), "Z"),
    Brand("amazon", "Amazon", Color(0xFF232F3E), Color(0xFFFF9900), "a"),
    Brand("flipkart", "Flipkart", Color(0xFF2874F0), Color(0xFFFFFFFF), "F"),
    Brand("myntra", "Myntra", Color(0xFFFF3F6C), Color(0xFFFFFFFF), "M"),
    Brand("uber", "Uber", Color(0xFF111111), Color(0xFFFFFFFF), "U"),
    Brand("rapido", "Rapido", Color(0xFFFCC419), Color(0xFF1C1C1C), "R"),
    Brand("netflix", "Netflix", Color(0xFFE50914), Color(0xFFFFFFFF), "N"),
    Brand("pharmeasy", "PharmEasy", Color(0xFF10847E), Color(0xFFFFFFFF), "P"),
    Brand("bookmyshow", "BookMyShow", Color(0xFFC4242B), Color(0xFFFFFFFF), "b"),
    Brand("airtel", "Airtel", Color(0xFFE40000), Color(0xFFFFFFFF), "A"),
    Brand("jio", "Jio", Color(0xFF0A3D91), Color(0xFFFFFFFF), "J"),
    Brand("irctc", "IRCTC", Color(0xFF2B3A9E), Color(0xFFFFFFFF), "IR"),
    Brand("indian railway", "Indian Railways", Color(0xFF2B3A9E), Color(0xFFFFFFFF), "IR"),
    Brand("hpcl", "HPCL", Color(0xFF0B5EA8), Color(0xFFFFFFFF), "H"),
    Brand("urban co", "Urban Company", Color(0xFF111111), Color(0xFFFFFFFF), "UC"),
    Brand("urbanclap", "Urban Company", Color(0xFF111111), Color(0xFFFFFFFF), "UC"),
    Brand("snabbit", "Snabbit", Color(0xFFFF1F7A), Color(0xFFFFFFFF), "S"),
    Brand("karachi bakery", "Karachi Bakery", Color(0xFFE5398A), Color(0xFFFFFFFF), "K"),
    Brand("mcdonald", "McDonald's", Color(0xFFDA291C), Color(0xFFFFC72C), "M"),
    Brand("country delight", "Country Delight", Color(0xFF1E9E4A), Color(0xFFFFFFFF), "C"),
    Brand("mother dairy", "Mother Dairy", Color(0xFF00843D), Color(0xFFFFFFFF), "M"),
)

val CAT_ICON: Map<String, String> = mapOf(
    "Investment" to "🏺",      // amphora / jar
    "FASTag" to "🛣️",    // motorway
    "Education" to "🎓",       // graduation cap
    "Subscriptions" to "🔁",   // repeat
    "Gym" to "🏋️",
    "Fitness" to "🏋️",       // weightlifter
    "Personal care" to "💇",   // haircut
    "ATM / Cash" to "🏧",      // ATM
    "Bank charges" to "💸",    // money flying away
    "Transfer" to "↔️",        // left-right arrow
    "Card bill" to "💳",       // credit card
    "Education" to "🎓",
    "Wallet" to "👛",          // coin purse
    "Donation" to "🙏",        // folded hands
    "Maid" to "🧹",            // broom
    "Domestic help" to "🧹",
    "Laundry" to "🧺",         // basket
    "Home services" to "🔧",   // wrench
    "Milk & Dairy" to "🥛",    // glass of milk
    "Internet" to "🌐",        // globe
    "Mobile" to "📱",          // phone
    "Bills" to "🧾",           // receipt
    "Insurance" to "🛡️",       // shield
    "EMI" to "🏦",             // bank
    "Rent" to "🏠",            // house
)

fun brandFor(name: String): Brand? {
    val n = name.lowercase()
    return BRANDS.firstOrNull { n.contains(it.key) }
}

object CustomCats {
    var map by mutableStateOf<Map<String, Pair<String, Long>>>(emptyMap())
    val names: List<String> get() = map.keys.toList()
}

fun customLabel(c: String): String {
    val e = CustomCats.map[c]?.first
    return if (e == null || e.startsWith("i:")) c else "$e $c"
}

private val BANKS_UI = listOf(
    Triple(listOf("HDFC"), "hdfc", 0xFF004C8F), Triple(listOf("ICICI"), "icic", 0xFFB02A30),
    Triple(listOf("SBI"), "sbin", 0xFF22409A), Triple(listOf("AXIS"), "utib", 0xFF97144D),
    Triple(listOf("KOTAK"), "kkbk", 0xFFD71921), Triple(listOf("UNION"), "ubin", 0xFFD2232A),
    Triple(listOf("YES"), "yesb", 0xFF0B5FA5), Triple(listOf("IDFC"), "idfb", 0xFF9C1D26),
    Triple(listOf("INDUS"), "indb", 0xFF8B1C3A), Triple(listOf("BARODA", "BOB"), "barb", 0xFFEF7D00),
    Triple(listOf("PNB", "PUNJAB"), "punb", 0xFFA6192E), Triple(listOf("CANARA"), "cnrb", 0xFF1B75BB),
    Triple(listOf("BANK OF INDIA", "BOI"), "bkid", 0xFF0A4D8C), Triple(listOf("FEDERAL"), "fdrl", 0xFF1C4E9A),
    Triple(listOf("RBL"), "ratn", 0xFF21409A), Triple(listOf("IDBI"), "ibkl", 0xFF00796B),
    Triple(listOf("KARNATAKA"), "karb", 0xFFB71C1C), Triple(listOf("SOUTH INDIAN", "SIB"), "sibl", 0xFF1E5AA8),
    Triple(listOf("KVB", "VYSYA"), "kvbl", 0xFF7B2D8E), Triple(listOf("STANDARD CHARTERED", "SCB"), "scbl", 0xFF0473EA),
    Triple(listOf("AU "), "aubl", 0xFFE8731A), Triple(listOf("PAYTM"), "pytm", 0xFF0A8FD6),
    Triple(listOf("UCO"), "ucba", 0xFF1F5FA8), Triple(listOf("IOB"), "ioba", 0xFF1B3F8B), Triple(listOf("BANDHAN"), "bdbl", 0xFFC62828),
    Triple(listOf("HSBC"), "hsbc", 0xFFDB0011), Triple(listOf("CITI"), "citi", 0xFF056DAE), Triple(listOf("DBS"), "dbs", 0xFFE31837),
    Triple(listOf("IPPB"), "ippb", 0xFFE2231A), Triple(listOf("NSDL"), "nsdlpb", 0xFF1A5BA6), Triple(listOf("AMEX"), "amex", 0xFF006FCF),
)

private fun bankEntry(account: String) = account.uppercase().let { a ->
    BANKS_UI.firstOrNull { e -> e.first.any { a.startsWith(it) || a.contains(" $it") } }
}

fun bankLogoRes(account: String): Int? = logoFor(bankEntry(account)?.second
    ?: IndianBanks.forAccount(account)?.let { IndianBanks.logoSlug[it.label] })

private fun logoFor(slug: String?): Int? = when (slug) {
    "hdfc" -> R.drawable.bank_hdfc; "icic" -> R.drawable.bank_icic; "sbin" -> R.drawable.bank_sbin
    "utib" -> R.drawable.bank_utib; "kkbk" -> R.drawable.bank_kkbk; "ubin" -> R.drawable.bank_ubin
    "yesb" -> R.drawable.bank_yesb; "idfb" -> R.drawable.bank_idfb; "indb" -> R.drawable.bank_indb
    "barb" -> R.drawable.bank_barb; "punb" -> R.drawable.bank_punb; "cnrb" -> R.drawable.bank_cnrb
    "bkid" -> R.drawable.bank_bkid; "fdrl" -> R.drawable.bank_fdrl; "ratn" -> R.drawable.bank_ratn
    "ibkl" -> R.drawable.bank_ibkl; "karb" -> R.drawable.bank_karb; "sibl" -> R.drawable.bank_sibl
    "kvbl" -> R.drawable.bank_kvbl; "scbl" -> R.drawable.bank_scbl; "aubl" -> R.drawable.bank_aubl
    "pytm" -> R.drawable.bank_pytm
    "ucba" -> R.drawable.bank_ucba; "ioba" -> R.drawable.bank_ioba; "bdbl" -> R.drawable.bank_bdbl
    "mahb" -> R.drawable.bank_mahb; "idib" -> R.drawable.bank_idib; "cbin" -> R.drawable.bank_cbin
    "psib" -> R.drawable.bank_psib; "jaka" -> R.drawable.bank_jaka; "csbk" -> R.drawable.bank_csbk
    "dlxb" -> R.drawable.bank_dlxb; "ciub" -> R.drawable.bank_ciub; "tmbl" -> R.drawable.bank_tmbl
    "ntbl" -> R.drawable.bank_ntbl; "dcbl" -> R.drawable.bank_dcbl; "esmf" -> R.drawable.bank_esmf
    "ujvn" -> R.drawable.bank_ujvn; "fino" -> R.drawable.bank_fino; "airp" -> R.drawable.bank_airp; "mgb" -> R.drawable.bank_mgb
    "hsbc" -> R.drawable.bank_hsbc; "citi" -> R.drawable.bank_citi; "dbs" -> R.drawable.bank_dbs
    "ippb" -> R.drawable.bank_ippb; "nsdlpb" -> R.drawable.bank_nsdlpb; "amex" -> R.drawable.net_amex
    "jiop" -> R.drawable.bank_jiop
    else -> null
}

fun privateMoney(v: Double): String = if (Privacy.hideBalance) Privacy.MASK else money(v)

object Privacy {
    var hideBalance by mutableStateOf(false)
    const val MASK = "₹ ••••"
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE)
    fun load(c: android.content.Context) { hideBalance = sp(c).getBoolean("hide_balance", false) }
    fun setBalance(c: android.content.Context, on: Boolean) { hideBalance = on; sp(c).edit().putBoolean("hide_balance", on).apply() }
}

private val LOAN_NAME = Regex(".*\\bLoan \\d{3,4}$")

internal fun rowTitle(t: Row): String = t.counterparty?.takeIf { it.isNotBlank() }?.let { niceName(it) } ?: when {
    t.kind == Kind.EXPENSE && (t.account.contains(" CC ") || t.account.endsWith(" CC")) -> "Card payment"
    t.kind == Kind.EXPENSE -> "Payment"
    t.kind == Kind.INCOME -> "Money in"
    else -> t.category
}

internal fun emiLenders(rows: Collection<Row>): Set<String> =
    rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && !(it.counterparty ?: "").isBlank() }.groupBy { it.counterparty!! }
        .filter { (_, rs) -> rs.map { it.date.take(7) }.distinct().size >= 2 &&
            rs.map { it.amount }.sorted().let { a -> a[a.size / 2].let { m -> a.all { kotlin.math.abs(it - m) <= m * 0.15 } } } }.keys

internal fun cardDue(account: String, reminders: List<Reminder>, state: Map<String, Boolean>, paid: Set<String>): Reminder? {
    val last4 = account.takeLast(4)
    val from = Dates.shiftDays(Dates.today(), -45)
    return reminders.filter { r -> r.account.takeLast(4) == last4 && r.dueDate >= from && !(state[r.id] ?: (r.done || r.id in paid)) }
        .minByOrNull { it.dueDate }
}

internal fun autoSettledReminders(reminders: List<Reminder>, rows: List<Row>): Set<String> {
    val used = HashSet<String>()
    val matched = HashSet<String>()
    reminders.sortedBy { it.dueDate }.forEach { r ->
        val cp = r.counterparty?.lowercase()?.trim()
        if (cp.isNullOrEmpty()) return@forEach
        val window = (-5..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        // A card bill is paid onto the card itself ("Payment received on your ICICI Credit Card XX1291"),
        // often a couple of weeks before the due date.
        val cardWindow = (-25..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        val debit = rows.firstOrNull { row ->
            row.id !in used &&
                (row.kind == Kind.EXPENSE || row.kind == Kind.TRANSFER || row.kind == Kind.INVEST) &&
                kotlin.math.abs(row.amount - r.amount) < 1.0 && run {
                    val rc = row.counterparty?.lowercase()?.trim()
                    (window.contains(row.date) && !rc.isNullOrEmpty() && (rc == cp || rc.contains(cp) || cp.contains(rc))) ||
                        (cardWindow.contains(row.date) && r.account.isNotBlank() && row.account == r.account && row.category == "Card bill")
                }
        }
        if (debit != null) { used.add(debit.id); matched.add(r.id) }
    }
    // A card's newer statement replaces the older one (it carries over anything unpaid), so an older bill for the
    // same card no longer shows as due or overdue next to it.
    fun isCard(r: Reminder) = r.minAmount != null || r.account.contains(" CC ") || r.account.startsWith("CC ") || r.account.endsWith(" CC")
    reminders.filter { isCard(it) && it.account.isNotBlank() }.groupBy { it.account }.values.forEach { bills ->
        val latest = bills.maxOf { it.dueDate }
        bills.filter { it.dueDate < latest }.forEach { matched.add(it.id) }
    }
    return matched
}

/** A card's switches in the wallet, kept on this phone. "Remind me before the due date" stops that card's bill alerts. */
internal data class WalletSettings(val remind: Boolean = true, val countInBudget: Boolean = true, val showOnHome: Boolean = false)

internal object WalletPrefs {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_cards", android.content.Context.MODE_PRIVATE)
    fun get(c: android.content.Context, a: String) = WalletSettings(remind = sp(c).getBoolean("remind|$a", true))
    fun set(c: android.content.Context, a: String, w: WalletSettings) { sp(c).edit().putBoolean("remind|$a", w.remind).apply() }
    fun remind(c: android.content.Context, a: String): Boolean = a.isBlank() || sp(c).getBoolean("remind|$a", true)
}

/** A category's colour for an alert's round mark. One quiet ink until the alerts get the new look. */
fun catColor(cat: String): Color = CustomCats.map[cat]?.let { Color(it.second) } ?: IncomeCats.color(cat) ?: Color(0xFF585B54)

/** A bank's brand colour, for the alerts' logo stand-in. */
fun bankColor(account: String): Color = bankEntry(account)?.let { Color(it.third) }
    ?: IndianBanks.forAccount(account)?.let { Color(it.color) } ?: Color(0xFF1B1C19)
