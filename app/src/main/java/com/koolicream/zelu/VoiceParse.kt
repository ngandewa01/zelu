package com.koolicream.zelu

// Voice entry: turns what was said ("chai 30, samosa 40, auto 60", "kal petrol 1.5k cash", "received 5 lakh from Ravi")
// into payments to check before saving. Plain text in, a list out; nothing here touches the phone, so it is unit tested.

internal data class VoiceEntry(val name: String, val amount: Double, val category: String, val income: Boolean, val cash: Boolean, val date: String)

internal object VoiceParse {
    private val SMALL = mapOf("zero" to 0, "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90)
    private val SCALE = mapOf("hundred" to 100.0, "thousand" to 1_000.0, "k" to 1_000.0, "lakh" to 100_000.0, "lakhs" to 100_000.0,
        "lac" to 100_000.0, "lacs" to 100_000.0, "crore" to 10_000_000.0, "crores" to 10_000_000.0, "cr" to 10_000_000.0)
    // Words that say the money came in.
    private val IN_WORDS = Regex("""\b(received|receive|got|get|credited|salary|refund|returned|gave me|paid me|sent me)\b""", RegexOption.IGNORE_CASE)
    private val YESTERDAY = Regex("""\b(kal|yesterday)\b""", RegexOption.IGNORE_CASE)
    private val CASH = Regex("""\b(cash|nakad)\b""", RegexOption.IGNORE_CASE)
    // Words that are not the name of what was paid for.
    private val FILLER = setOf("i", "spent", "spend", "paid", "pay", "for", "on", "to", "at", "and", "the", "rs", "rupees", "rupee", "inr", "of",
        "cash", "kal", "yesterday", "today", "aaj", "my", "a", "an", "received", "receive", "got", "get", "credited", "from", "bought", "buy",
        "was", "were", "is", "me", "gave", "sent", "worth", "about", "around", "only", "upi", "by", "with", "rupaye", "rupay")
    // Everyday spoken words that the bank-message keywords don't cover.
    private val SPOKEN = mapOf(
        "chai" to "Food", "tea" to "Food", "coffee" to "Food", "samosa" to "Food", "lunch" to "Food", "dinner" to "Food", "breakfast" to "Food",
        "snacks" to "Food", "snack" to "Food", "food" to "Food", "biryani" to "Food", "pizza" to "Food", "juice" to "Food",
        "auto" to "Travel", "rickshaw" to "Travel", "cab" to "Travel", "taxi" to "Travel", "uber" to "Travel", "ola" to "Travel", "rapido" to "Travel",
        "metro" to "Travel", "bus" to "Travel", "train" to "Travel", "flight" to "Travel", "parking" to "Travel",
        "petrol" to "Fuel", "diesel" to "Fuel", "fuel" to "Fuel", "cng" to "Fuel",
        "milk" to "Groceries", "sabzi" to "Groceries", "vegetables" to "Groceries", "groceries" to "Groceries", "grocery" to "Groceries", "fruits" to "Groceries",
        "rent" to "Rent", "movie" to "Entertainment", "movies" to "Entertainment", "medicine" to "Health", "medicines" to "Health", "doctor" to "Health",
        "gym" to "Fitness", "haircut" to "Personal care", "salon" to "Personal care", "maid" to "Domestic help", "electricity" to "Bills",
        "recharge" to "Bills", "school" to "Education", "fees" to "Education", "clothes" to "Shopping", "shoes" to "Shopping")

    /** One number at the start of [w] (a list of words), with the count of words it used, or null. "1.5k", "5 lakh", "two thousand five hundred". */
    internal fun number(w: List<String>, at: Int): Pair<Double, Int>? {
        if (at >= w.size) return null
        val t = w[at].lowercase().trimStart('₹').replace(",", "")
        // Digits, maybe with a unit stuck on: "1.5k", "2lakh", "500rs".
        Regex("""^(\d+(?:\.\d+)?)(k|lakh|lakhs|lac|cr|crore)?(?:rs|/-)?$""").matchEntire(t)?.let { m ->
            var v = m.groupValues[1].toDouble(); var used = 1
            val stuck = m.groupValues[2]
            if (stuck.isNotEmpty()) v *= SCALE.getValue(stuck)
            else if (at + 1 < w.size) SCALE[w[at + 1].lowercase().trimEnd('.', ',')]?.let { v *= it; used = 2 }
            return v to used
        }
        // Spoken in words: "five hundred", "two thousand five hundred", "one lakh".
        var total = 0.0; var part = 0.0; var used = 0; var any = false
        var i = at
        while (i < w.size) {
            val x = w[i].lowercase().trimEnd('.', ',')
            when {
                x in SMALL && !(x == "a" || x == "an") || ((x == "a" || x == "an") && i + 1 < w.size && w[i + 1].lowercase() in SCALE) -> { part += SMALL.getValue(x); any = true }
                x == "hundred" && any -> part = (if (part == 0.0) 1.0 else part) * 100
                x in SCALE && x != "k" && x != "cr" && any -> { total += (if (part == 0.0) 1.0 else part) * SCALE.getValue(x); part = 0.0 }
                x == "and" && any && i + 1 < w.size && w[i + 1].lowercase() in SMALL -> {}
                else -> break
            }
            i++; used++
        }
        return if (any && total + part > 0) (total + part) to used else null
    }

    /** What was said, split into payments. [today] is yyyy-MM-dd. */
    fun parse(text: String, today: String): List<VoiceEntry> {
        val day = if (YESTERDAY.containsMatchIn(text)) Dates.shiftDays(today, -1) else today
        val cash = CASH.containsMatchIn(text)
        // One payment per part: commas, "and", "then", full stops (not the dot inside 1.5).
        val parts = text.split(Regex("""\s*(?:,(?!\d)|;|\band then\b|\bthen\b|\band\b|\.(?!\d))\s*""", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<VoiceEntry>()
        var carry = ""   // words before an amount in a part that had none: "chai and samosa 70" keeps "chai" for the next amount
        for (p in parts) {
            val words = p.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var amount: Double? = null; val rest = ArrayList<String>()
            var i = 0
            while (i < words.size) {
                val n = if (amount == null) number(words, i) else null
                // "a" or "one" alone is a word, not an amount, unless a scale follows ("a lakh").
                if (n != null && !(n.second == 1 && words[i].lowercase() in SMALL && words[i].lowercase() in setOf("a", "an", "one"))) { amount = n.first; i += n.second }
                else { rest += words[i]; i++ }
            }
            if (amount == null || amount <= 0) { carry = (carry + " " + p).trim(); continue }
            val income = IN_WORDS.containsMatchIn(p)
            // "received 5 lakh from Ravi": the name is who it came from; "paid Ravi 500": the name is who got it.
            val from = Regex("""\bfrom\s+([A-Za-z][A-Za-z .]*)$""", RegexOption.IGNORE_CASE).find(p)?.groupValues?.get(1)?.trim()
            val nameWords = (carry.split(Regex("\\s+")) + rest).map { it.trim('.', ',', '₹') }
                .filter { it.isNotEmpty() && it.lowercase() !in FILLER && !it.any { c -> c.isDigit() } }
            carry = ""
            val raw = if (income && !from.isNullOrBlank()) from else nameWords.joinToString(" ")
            val name = raw.trim().replaceFirstChar { it.uppercase() }.ifEmpty { if (income) "Money in" else "Payment" }
            out += VoiceEntry(name, Math.round(amount * 100) / 100.0, category(name, income), income, cash, day)
        }
        return out
    }

    /** A category for what was said: spoken words first ("chai", "auto"), then the shop names Zelu knows from bank messages. */
    fun category(name: String, income: Boolean): String {
        val words = name.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (income) return if ("salary" in words) "Salary" else "Income"
        words.firstNotNullOfOrNull { SPOKEN[it] }?.let { return it }
        val n = " " + name.lowercase() + " "
        Classifier.CATEGORIES.forEach { (cat, keys) -> if (keys.any { k -> n.contains(" $k ") }) return cat }
        return "Unknown"
    }
}

/**
 * The Add page's keypad sum: "120+30×2" is 180. × and ÷ before + and −. A sign at the end is left out while typing.
 * Never throws; anything it can't read is 0.
 */
internal object AmountCalc {
    val OPS = setOf('+', '−', '×', '÷')
    fun eval(s: String): Double {
        val t = s.trimEnd { it in OPS }
        if (t.isEmpty()) return 0.0
        val nums = ArrayList<Double>(); val ops = ArrayList<Char>()
        var cur = StringBuilder()
        for (c in t) if (c in OPS) { nums += cur.toString().toDoubleOrNull() ?: return 0.0; ops += c; cur = StringBuilder() } else cur.append(c)
        nums += cur.toString().toDoubleOrNull() ?: return 0.0
        // × and ÷ first
        val n2 = arrayListOf(nums[0]); val o2 = ArrayList<Char>()
        for (i in ops.indices) when (ops[i]) {
            '×' -> n2[n2.size - 1] = n2.last() * nums[i + 1]
            '÷' -> n2[n2.size - 1] = if (nums[i + 1] == 0.0) 0.0 else n2.last() / nums[i + 1]
            else -> { o2 += ops[i]; n2 += nums[i + 1] }
        }
        var v = n2[0]
        for (i in o2.indices) v = if (o2[i] == '+') v + n2[i + 1] else v - n2[i + 1]
        return Math.round(v * 100) / 100.0
    }

    /** One key pressed on [v]. Up to two decimals and eight digits per number; a second sign replaces the first. */
    fun key(v: String, k: Char): String {
        val last = v.lastOrNull()
        val seg = v.split('+', '−', '×', '÷').last()
        return when {
            k == '<' -> v.dropLast(1)
            k in OPS -> if (v.isEmpty()) v else if (last in OPS) v.dropLast(1) + k else v + k
            k == '.' -> if ('.' in seg) v else v + (if (seg.isEmpty()) "0." else ".")
            Regex("""\.\d\d$""").containsMatchIn(seg) || seg.replace(".", "").length >= 8 -> v
            seg == "0" -> v.dropLast(1) + k
            else -> v + k
        }
    }
}
