package com.koolicream.zelu

/**
 * What an account holds now, the one figure Home, the account's page and Linked accounts all show. It is the bank's last figure
 * while nothing was paid since; after that Zelu counts on from it and says "about" ([about]). [word]: what the bank, or you, said
 * last, and when.
 */
internal class BankNow(val rupees: Double, val about: Boolean, val word: Double, val wordMs: Long)

/** By the same sums as the account's page (Passbook.kt). Null when no balance is known. */
internal fun bankNow(account: String, said: Pair<Double, Long>?, typed: Boolean, rows: List<Row>, today: String): BankNow? {
    val b = passbook(rows, account, said, typed, today); val w = b.word ?: return null; val now = b.now ?: return null
    return BankNow(now / 100.0, b.state == BookNow.COUNTED, w.paise / 100.0, w.ms)
}
