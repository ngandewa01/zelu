package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QaRestTest {
    private val k = QaKit(InstrumentationRegistry.getArguments().getString("v") ?: "months")
    @Test fun months() {
        k.step("seed") { k.seed(listOf(RawSms("AX-HDFCBK-S", "Sent Rs.450.00 From HDFC Bank A/C *0001 To SWIGGY On 17/12/26 Ref 636200000118 Not You? Call 18000000000/SMS BLOCK UPI to 7300000000", System.currentTimeMillis() - 3 * 86_400_000L))) { c -> MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)) } }
        for (n in 1..6) k.step("month $n") { if (n % 2 == 1) { k.launch(); k.settle(3000) }; k.ui { k.s.monthCycleOpen = true }; k.settle(5500); k.log("STILL HERE $n"); k.back(); k.settle(1000) }
        k.log("END")
    }
}
