package com.koolicream.zelu

/** Payees you pay many different things through: one payment's category says nothing about the next. */
object MultiPurpose {
    private val NAMES = listOf("amazon", "paytm", "phonepe", "google pay", "gpay", "flipkart", "razorpay", "billdesk", "cred", "mobikwik",
        "freecharge", "payu", "cashfree", "juspay", "airtel", "jio", "bharatpe", "pine labs", "ccavenue", "instamojo", "smartbuy", "tata neu")
    fun isMulti(payee: String): Boolean = payee.lowercase().let { p -> NAMES.any { p.contains(it) } }
}
