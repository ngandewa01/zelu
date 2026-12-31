package com.koolicream.zelu

// Names as people say them, shared by every screen: the spending categories in the mock's order, and the banks.

/** The mock's eight first, in its order, then the app's other spending categories. Nothing is sorted into Family or Other by itself. */
internal fun spendCategories(): List<String> = (listOf("Food", "Groceries", "Travel", "Shopping", "Bills", "Health", "Family", "Other") + Classifier.CATEGORIES.keys).distinct()

/** A bank as people say it. The app keeps short codes, and some of those are ordinary words: "YES 1234" is Yes Bank, "BOI 1234" Bank of India. */
internal fun bankSaid(code: String): String = BANKS_SAID[code.trim().uppercase()]
    ?: code.takeIf { it.length <= 4 || it != it.uppercase() || it == "ICICI" } ?: code.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

/** A bank's card as said: "HDFC card", "Yes Bank card", "OneCard". */
internal fun cardSaid(code: String): String = bankSaid(code).let { if (it.contains("card", ignoreCase = true)) it else "$it card" }

/** An account with its number, as said: "Yes Bank 1234", "HDFC card 9065", "Account ending 76". A name you typed stays as you typed it. */
internal fun accountSaid(key: String): String {
    val bank = AccountBook.bankOf(key) ?: return AccountBook.displayName(key)
    val whole = AccountBook.displayName(key).trim(); val rest = whole.removePrefix(bank)
    return if (rest == whole) whole else if (AccountBook.guessType(key) == "card") cardSaid(bank) + rest.replaceFirst(" CC", "") else bankSaid(bank) + rest
}

private val BANKS_SAID = mapOf("YES" to "Yes Bank", "UNION" to "Union Bank", "INDIAN" to "Indian Bank", "CENTRAL" to "Central Bank", "FEDERAL" to "Federal Bank", "CANARA" to "Canara Bank",
    "BOI" to "Bank of India", "BOB" to "Bank of Baroda", "BOM" to "Bank of Maharashtra", "AU" to "AU Bank", "AXIS" to "Axis", "INDUSIND" to "IndusInd", "BANDHAN" to "Bandhan Bank",
    "SARASWAT" to "Saraswat Bank", "SURYODAY" to "Suryoday Bank", "UTKARSH" to "Utkarsh Bank", "NAINITAL" to "Nainital Bank", "DHANLAXMI" to "Dhanlaxmi Bank", "ONECARD" to "OneCard", "UCO" to "UCO Bank",
    "SCB" to "Standard Chartered", "SIB" to "South Indian Bank", "CUB" to "City Union Bank", "JKB" to "J&K Bank", "CSB" to "CSB Bank", "NESFB" to "slice", "AMEX" to "Amex")
