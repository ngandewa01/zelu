package com.koolicream.zelu

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// TEST BRANCH ONLY: a phone with about three years of made-up bank messages, in the phone's own inbox and read into Zelu,
// for the start-up measurements. Every name, number and reference is invented.
@RunWith(AndroidJUnit4::class)
class QaPerfTest {
    private val c: Context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val days = InstrumentationRegistry.getArguments().getString("days")?.toInt() ?: 1100

    private fun life(now: Long = System.currentTimeMillis()): List<RawSms> {
        val rnd = java.util.Random(11); val out = ArrayList<RawSms>()
        val shops = listOf("SWIGGY", "ZOMATO", "UBER INDIA", "BLINKIT", "BIGBASKET", "APOLLO PHARMACY", "PVR CINEMAS", "RK TRADERS", "ZEPTO", "RAPIDO",
            "SHREE GANESH STORES", "MEERA GENERAL STORE", "DMART", "CHAI POINT", "KFC", "DOMINOS PIZZA", "TATA 1MG", "BOOKMYSHOW", "IRCTC", "MAKEMYTRIP",
            "AJIO", "MYNTRA", "FLIPKART", "AMAZON PAY IN", "STARBUCKS", "DECATHLON", "CROMA", "INDIAN OIL PETROL", "HP PETROL PUMP", "LOCAL VEGETABLE VENDOR")
        for (back in 0 until days) {
            val c = java.util.Calendar.getInstance(Dates.IST).apply { timeInMillis = now; add(java.util.Calendar.DAY_OF_MONTH, -back) }
            repeat(1 + rnd.nextInt(4)) { out += QaData.upi(shops[rnd.nextInt(shops.size)], (40 + rnd.nextInt(2400)).toDouble(), QaData.at(back, 7 + rnd.nextInt(15), rnd.nextInt(60), now)) }
            if (rnd.nextInt(3) == 0) out += QaData.card(shops[rnd.nextInt(shops.size)], (200 + rnd.nextInt(5000)).toDouble(), QaData.at(back, 12 + rnd.nextInt(9), rnd.nextInt(60), now))
            if (rnd.nextInt(5) == 0) out += QaData.hdfcCard(shops[rnd.nextInt(shops.size)], (300 + rnd.nextInt(2500)).toDouble(), QaData.at(back, 17, rnd.nextInt(60), now))
            // Not payments: an OTP and an offer now and then, as a real inbox has.
            if (rnd.nextInt(2) == 0) out += RawSms("AX-HDFCBK-S", "${100000 + rnd.nextInt(899999)} is your OTP for txn of Rs ${100 + rnd.nextInt(900)}.00 at MERCHANT. Valid for 5 mins. Do not share.", QaData.at(back, 9 + rnd.nextInt(10), rnd.nextInt(60), now))
            if (rnd.nextInt(2) == 0) out += RawSms("VM-OFFERS-P", "Big sale! Up to 60% off on everything this weekend. Visit your nearest store. T&C apply.", QaData.at(back, 11, rnd.nextInt(60), now))
            when (c.get(java.util.Calendar.DAY_OF_MONTH)) {
                1 -> out += QaData.salary(125000.0, QaData.at(back, 10, 5, now))
                2 -> out += QaData.upi("RAMESH KULKARNI RENT", 18000.0, QaData.at(back, 9, 30, now))
                5 -> { out += QaData.upi("MSEDCL", 1440.0 + rnd.nextInt(700), QaData.at(back, 11, 12, now)); out += QaData.emi(8450.0, QaData.at(back, 6, 10, now)) }
                7 -> out += QaData.upi("AIRTEL POSTPAID", 649.0, QaData.at(back, 19, 2, now))
                10 -> out += QaData.card("NETFLIX", 649.0, QaData.at(back, 23, 1, now))
                12 -> out += QaData.inFrom("Meera Rao", 1200.0, QaData.at(back, 18, 40, now))
            }
        }
        return out.filter { it.date <= now }.sortedByDescending { it.date }
    }

    @Test fun big() {
        Storage.eraseAll(c); MonthCycle.load(c)
        val msgs = life()
        val at = android.net.Uri.parse("content://sms/inbox")
        val put = try {
            var n = 0
            for (part in msgs.chunked(500)) n += c.contentResolver.bulkInsert(at, part.map { m -> android.content.ContentValues().apply {
                put("address", m.address); put("body", m.body); put("date", m.date); put("read", 1) } }.toTypedArray())
            n
        } catch (e: Exception) { android.util.Log.i("ZQA", "SMS insert failed: $e"); -1 }
        val t = System.currentTimeMillis()
        Ingest.rebuild(c, msgs)
        android.util.Log.i("ZQA", "BIG messages=${msgs.size} inbox+=$put rows=${Storage.loadRows(c).size} read in ${System.currentTimeMillis() - t}ms")
        Storage.setDataVersion(c, Storage.PARSER_VERSION); Storage.confirmShownAccounts(c); Storage.setAccountsConfirmed(c)
        Storage.saveMonthlyBudget(c, 61000.0); Storage.setBudget(c, "Food", 6100.0)
        Storage.addManualReminder(c, "Gym", 1500.0, Dates.shiftDays(Dates.today(), 2), true)
        Profile.save(c, "Asha")
        for (k in listOf("name", "month", "backup")) c.getSharedPreferences("zelu_setup", 0).edit().putBoolean(k, true).commit()
        c.getSharedPreferences("zelu_ui", 0).edit().putBoolean("onboarded", true).commit()
    }
}
