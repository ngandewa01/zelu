package com.koolicream.zelu

// A whole read (a new reader version, the first read, "Read everything again") goes through the inbox newest first, then through the
// stored copies of messages no longer there (Rebuild.plan), and saves once at the end. Left halfway (the app closed, the phone
// stopped), it used to start over on every later start. Now it keeps a mark of where it got to, with what it had read so far
// (Ingest.rebuild), and the next start carries on from there: first what came since, then the rest. Nothing is saved to the payments
// until the end, so a read that stops never leaves half a list.

/** Where a whole read got to. [newest]: every inbox message from [at] up to this was read; [phase] 0 the inbox, 1 the stored copies;
 * [keysAt]: the messages at exactly [at] that were read (several can share a time). [done] counts what was read, for progress. */
internal data class ReadMark(val parser: Int, val startedAt: Long, val newest: Long, val phase: Int, val at: Long, val keysAt: Set<String>, val done: Int)

/** One message to read, from the inbox (phase 0) or a stored copy (phase 1). [arrival]: came after the mark was made. */
internal class ReadItem(val msg: RawSms, val phase: Int, val arrival: Boolean = false)

internal object ReadResume {
    /** A mark is worth carrying on from for three days, with the same reader. */
    const val KEEP_MS = 3L * 86_400_000L

    fun key(m: RawSms): String = m.address.uppercase() + "|" + m.date + "|" + m.body.hashCode()

    /** Newest first, as the inbox is read: the only order a mark can be kept in. */
    fun newestFirst(list: List<RawSms>): Boolean = (1 until list.size).all { list[it - 1].date >= list[it].date }

    fun usable(mark: ReadMark?, parser: Int, now: Long): ReadMark? = mark?.takeIf { it.parser == parser && now - it.startedAt in 0..KEEP_MS }

    /** What is left to read, in order: messages that came since the mark, then the rest of the inbox past it, then the stored copies past it. */
    fun plan(inbox: List<RawSms>, copies: List<RawSms>, mark: ReadMark?): List<ReadItem> {
        if (mark == null) return inbox.map { ReadItem(it, 0) } + copies.map { ReadItem(it, 1) }
        fun past(m: RawSms, phase: Int) = when {
            mark.phase > phase -> false
            mark.phase < phase -> true
            else -> m.date < mark.at || (m.date == mark.at && key(m) !in mark.keysAt)
        }
        val arrivals = inbox.filter { it.date > mark.newest }.map { ReadItem(it, 0, arrival = true) }
        return arrivals + inbox.filter { it.date <= mark.newest && past(it, 0) }.map { ReadItem(it, 0) } + copies.filter { past(it, 1) }.map { ReadItem(it, 1) }
    }

    /** The mark once [read] (everything read in this run, in order) is behind us. [inbox] as read at the start of this run. */
    fun markAfter(prev: ReadMark?, parser: Int, now: Long, inbox: List<RawSms>, read: List<ReadItem>): ReadMark {
        val newest = maxOf(prev?.newest ?: Long.MIN_VALUE, inbox.maxOfOrNull { it.date } ?: Long.MIN_VALUE)
        val last = read.lastOrNull { !it.arrival }
        val started = prev?.startedAt ?: now
        val done = (prev?.done ?: 0) + read.size
        if (last == null) return prev?.copy(newest = newest, done = done) ?: ReadMark(parser, started, newest, 0, Long.MAX_VALUE, emptySet(), done)
        val keys = read.filter { !it.arrival && it.phase == last.phase && it.msg.date == last.msg.date }.map { key(it.msg) }.toSet() +
            (if (prev != null && prev.phase == last.phase && prev.at == last.msg.date) prev.keysAt else emptySet())
        return ReadMark(parser, started, newest, last.phase, last.msg.date, keys, done)
    }
}
