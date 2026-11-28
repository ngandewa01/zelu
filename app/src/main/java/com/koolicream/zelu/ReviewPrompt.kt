package com.koolicream.zelu

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.google.android.play.core.review.ReviewManagerFactory

// Google Play's own rating pop-up, shown on Home after a week of use and five opens. It is asked once per install.
// Google decides whether the pop-up actually appears and limits how often; the rating happens inside Play's dialog, not
// in Zelu, and Zelu never sees what the person rated. Sample data uses its own preferences, so it never prompts.
object ReviewPrompt {
    private const val PREFS = "zelu_review"
    private const val WEEK = 7L * 24 * 60 * 60 * 1000
    private fun sp(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordOpen(c: Context) {
        val s = sp(c)
        if (!s.contains("first")) s.edit().putLong("first", System.currentTimeMillis()).apply()
        s.edit().putInt("opens", s.getInt("opens", 0) + 1).apply()
    }

    fun maybeAsk(c: Context) {
        if (Demo.on) return   // sample data never asks for a rating
        val s = sp(c)
        if (s.getBoolean("asked", false)) return
        val enough = System.currentTimeMillis() - s.getLong("first", System.currentTimeMillis()) >= WEEK &&
            s.getInt("opens", 0) >= 5
        if (!enough) return
        val act = generateSequence(c) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull() ?: return
        s.edit().putBoolean("asked", true).apply()
        val manager = ReviewManagerFactory.create(act)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (task.isSuccessful) manager.launchReviewFlow(act, task.result)
        }
    }
}
