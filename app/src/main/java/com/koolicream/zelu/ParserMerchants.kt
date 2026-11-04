package com.koolicream.zelu


// Known merchants under one name ("ZOMATO LTD" and "Zomato Media Pvt Ltd" are Zomato), and payments-bank names
// that must not be read as a payee.
// Part of Parser: these read the same normalised message text and share its patterns.

// Canonical merchant names, so "ZOMATO LTD" / "Zomato Media Pvt Ltd" group as one payee.
internal val MERCHANT_MAP: List<Pair<Regex, String>> = listOf(
    Regex("""jio\s*fiber|jiofiber|jiohome""", RegexOption.IGNORE_CASE) to "JioFiber",
    Regex("""\bjio\b""", RegexOption.IGNORE_CASE) to "Jio",
    Regex("""zomato""", RegexOption.IGNORE_CASE) to "Zomato",
    Regex("""instamart""", RegexOption.IGNORE_CASE) to "Swiggy Instamart",
    // Swiggy's company is Bundl Technologies; "bundle" is not Swiggy.
    Regex("""swiggy|\bbundl\b""", RegexOption.IGNORE_CASE) to "Swiggy",
    Regex("""blinkit|grofers|blink\s*commerce""", RegexOption.IGNORE_CASE) to "Blinkit",
    Regex("""zepto""", RegexOption.IGNORE_CASE) to "Zepto",
    Regex("""bigbasket|big ?basket|bbnow|innovative retail""", RegexOption.IGNORE_CASE) to "BigBasket",
    Regex("""avenue supermart|\bdmart\b|d mart""", RegexOption.IGNORE_CASE) to "DMart",
    Regex("""q ?mart retail|\bqmart\b""", RegexOption.IGNORE_CASE) to "Q Mart",
    Regex("""pure o natural""", RegexOption.IGNORE_CASE) to "Pure O Natural",
    Regex("""eatsure""", RegexOption.IGNORE_CASE) to "EatSure",
    Regex("""jubilant food|\bdominos\b|domino's""", RegexOption.IGNORE_CASE) to "Domino's",
    Regex("""pizza ?hut""", RegexOption.IGNORE_CASE) to "Pizza Hut",
    Regex("""\badobe\b""", RegexOption.IGNORE_CASE) to "Adobe",
    Regex("""olamoney|ola money""", RegexOption.IGNORE_CASE) to "OlaMoney",
    Regex("""nobroker""", RegexOption.IGNORE_CASE) to "NoBroker",
    Regex("""propelld""", RegexOption.IGNORE_CASE) to "Propelld",
    Regex("""tier\s?1|tier\s?2|\bnps\b|\bpran\b""", RegexOption.IGNORE_CASE) to "NPS",
    Regex("""\bepf\b|epfo|provident fund|\bpf\s+passbook|\buan\b""", RegexOption.IGNORE_CASE) to "EPF",
    Regex("""amazon""", RegexOption.IGNORE_CASE) to "Amazon",
    Regex("""flipkart""", RegexOption.IGNORE_CASE) to "Flipkart",
    Regex("""myntra""", RegexOption.IGNORE_CASE) to "Myntra",
    Regex("""urban\s*company|urbanclap""", RegexOption.IGNORE_CASE) to "Urban Company",
    Regex("""country\s*delight""", RegexOption.IGNORE_CASE) to "Country Delight",
    Regex("""mother\s*dairy""", RegexOption.IGNORE_CASE) to "Mother Dairy",
    Regex("""netflix""", RegexOption.IGNORE_CASE) to "Netflix",
    Regex("""spotify""", RegexOption.IGNORE_CASE) to "Spotify",
    Regex("""hotstar""", RegexOption.IGNORE_CASE) to "Hotstar",
    Regex("""\bcred\b""", RegexOption.IGNORE_CASE) to "CRED",
    Regex("""\buber\b""", RegexOption.IGNORE_CASE) to "Uber",
    Regex("""\bola\b""", RegexOption.IGNORE_CASE) to "Ola",
    Regex("""rapido""", RegexOption.IGNORE_CASE) to "Rapido",
    Regex("""snabbit""", RegexOption.IGNORE_CASE) to "Snabbit",
    Regex("""\bairtel\b""", RegexOption.IGNORE_CASE) to "Airtel",
)

fun Parser.canonicalMerchant(text: String): String? {
    val t = withoutPaymentsBank(text)
    return MERCHANT_MAP.firstOrNull { it.first.containsMatchIn(t) }?.second
}

// "Airtel Payments Bank", "Jio Payments Bank": the bank a payment left from. Airtel and Jio are also billers, so the
// bank's name must not make the payee "Airtel" or the category Bills.
private val PAYMENTS_BANK = Regex("""\b(?:airtel|jio|paytm|fino|nsdl|india\s+post)\s+payments?\s+bank\b""", RegexOption.IGNORE_CASE)

fun Parser.withoutPaymentsBank(text: String): String = PAYMENTS_BANK.replace(text, " ")
