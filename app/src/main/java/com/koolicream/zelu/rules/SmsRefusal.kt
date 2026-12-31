package com.koolicream.zelu

/** What to do after Android's question about SMS came back with a no. */
internal enum class SmsRefusal { ASK_AGAIN, ONLY_SETTINGS }

/** Android answers by itself, without showing its question, once it won't ask any more: faster than anyone can press. */
private const val NOBODY_PRESSED_MS = 350L

/**
 * Whether Android would show its question once more. [mayBefore] and [mayAfter]: what it said of asking with a reason, before and
 * after the question; [tookMs]: how long the answer took; [again]: the time before ended just as unclear, which on a slow phone means nothing was shown. One "Don't allow" leaves one more question, and so does closing the box
 * without an answer; the second "Don't allow" doesn't.
 */
internal fun smsRefusal(mayBefore: Boolean, mayAfter: Boolean, tookMs: Long, again: Boolean = false): SmsRefusal =
    if (mayAfter) SmsRefusal.ASK_AGAIN else if (mayBefore || again || tookMs < NOBODY_PRESSED_MS) SmsRefusal.ONLY_SETTINGS else SmsRefusal.ASK_AGAIN

/** Whether the question was on screen at all: if not, a press on "Allow" has to lead somewhere else. */
internal fun smsWasAsked(mayBefore: Boolean, mayAfter: Boolean, tookMs: Long, again: Boolean = false): Boolean = mayBefore || mayAfter || (!again && tookMs >= NOBODY_PRESSED_MS)
