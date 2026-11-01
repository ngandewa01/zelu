package com.koolicream.zelu

import org.junit.Assert.assertTrue
import org.junit.Test

class ReportMailTest {
    private val r = Row("a1", "2026-05-11", 7289400, Dir.DEBIT, "BE PAID IN 312 MONTHS", null, "Rs 72894 debited from A/c 1234567890", "JK-UNIONB-S", "UNION 2166", Kind.IGNORE, "EMI")
    @Test fun subjectStartsWithTag() {
        val s = ReportMail.subject(r, "1.4")
        assertTrue(s, s.startsWith("[Zelu][Misread] UNIONB | ignore/EMI | v1.4"))
    }
    @Test fun bodyHasKeys() {
        val b = ReportMail.body(r, "1.4", 503, 34, "")
        listOf("app_version: 1.4 (503)", "sender: JK-UNIONB-S", "read_kind: ignore", "read_category: EMI", "amount: 72894.00", "message:").forEach { assertTrue(it, b.contains(it)) }
    }
}
