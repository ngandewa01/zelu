package com.koolicream.zelu

// The privacy policy shown in Menu, then Help. Short points, not paragraphs. Keep it in step with the published policy page.
object PrivacyText {
    const val UPDATED = "12 November 2026"
    const val SUMMARY = "Your messages and payments stay on your phone and are never sent anywhere. Zelu shows a few small ads, which never see your money data."

    class Section(val title: String, val points: List<String>)

    /** The three things people most want to know, shown as tiles at the top. */
    val facts: List<Pair<String, String>> = listOf(
        "On your phone" to "Your data stays here",
        "Private ads" to "Never see your data",
        "No login" to "No account, no server",
    )

    val sections: List<Section> = listOf(
        Section("What Zelu reads", listOf(
            "Asks to read and receive SMS.",
            "Looks only at messages from banks, cards, UPI apps and billers.",
            "Picks out the amount, payee, account and due date.",
            "Skips one-time passwords and personal chats.",
        )),
        Section("Where your data is kept", listOf(
            "Payments, categories, budgets and settings sit in the app's private storage on your phone.",
            "No account, no login, no server.",
            "Your messages and payments are shared with no one.",
        )),
        Section("What leaves your phone, only when you choose", listOf(
            "Backup: saved to Downloads/Zelu, locked with a password you set. Zelu cannot recover a forgotten password.",
            "CSV export: a plain file in Downloads/Zelu. Delete it in your Files app when done.",
            "Report a problem: opens an email draft. You see everything in it and send it yourself. Long numbers and UPI names are hidden first.",
        )),
        Section("Ads", listOf(
            "Zelu shows one ad, marked Ad, at the very bottom of Home, Spend, Payees and the Menu, from Google AdMob. None on a payment, in Dues or in notifications. The one on Spend may be a muted video.",
            "Ads are not personalised. Zelu does not use your advertising ID.",
            "The ad library gets no messages, payees, amounts or accounts. Like any ad, it receives basic device and app information (such as device type and IP address) from Google's own code.",
            "Internet is used only for these ads. Zelu sends nothing of yours over it.",
            "Remove ads: a one-time purchase through Google Play turns them off for good.",
        )),
        Section("Notifications", listOf(
            "Payment alerts, daily and weekly summaries, bill reminders.",
            "Made on your phone. Switch off in Menu, then Notifications.",
        )),
        Section("Deleting your data", listOf(
            "Menu, then Backup and privacy, then Erase everything clears all Zelu data.",
            "Uninstalling the app does the same.",
            "Your original text messages are never changed or deleted.",
            "Backup and export files already in Downloads/Zelu stay until you delete them.",
        )),
        Section("Children", listOf("Zelu is not directed at children under 13.")),
        Section("Changes to this policy", listOf("A new version will appear here with a new date.")),
    )
}
