package com.ikverse.egxanalyzer.model

import java.time.LocalDate

/**
 * A stock's newest stored close and how far it moved from the close before it, in percent.
 *
 * What the header's price strip prints for each held stock. Sessions with no close are skipped
 * rather than read as zero, and a stock with only one priced session has a close and no move - the
 * strip shows it flat rather than inventing a change.
 *
 * [date] is the session that close belongs to, so a reader of the move can tell a stock that traded
 * on the newest session from one whose feed stopped a week ago.
 */
data class LastMove(val close: Double, val changePercent: Double, val date: LocalDate)

fun lastMove(sessions: List<DailySession>): LastMove? {
    val priced = sessions.filter { it.close != null }.sortedBy(DailySession::date)
    val newest = priced.lastOrNull() ?: return null
    val last = newest.close!!
    val before = priced.dropLast(1).lastOrNull()?.close
    val change = if (before == null || before == 0.0) 0.0 else (last - before) / before * 100.0
    return LastMove(last, change, newest.date)
}
