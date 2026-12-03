package com.ikverse.egxanalyzer.model

import java.time.LocalDate
import kotlin.math.abs

/**
 * The rules behind the Portfolio page's small tiles: which open trades moved most on the newest
 * session, which are closest to a level, which trades weigh most on the average, and which held
 * stocks have a dividend coming. Pure, like the rest of `model`, so each is tested without a screen.
 *
 * Everything here is about the reader's own trades. The market's movers, its breadth and the best
 * source are Home's and Insights', and were taken off Portfolio on 2026-12-03 for that reason.
 */

/** One stock's move on its newest stored session. */
data class TickerMove(val ticker: String, val changePercent: Double, val date: LocalDate)

/** The open trades that rose and fell most on [date], each list strongest first. */
data class BookMovers(val date: LocalDate, val gainers: List<TickerMove>, val losers: List<TickerMove>)

/**
 * The held stocks' biggest moves on the newest session any of them has.
 *
 * A held stock whose newest session is older than that is left out: its move is a different day's,
 * and listing it beside the others would call a week-old change today's. A move that prints as
 * `0.0%` is in neither list - the same line `bookMood` draws, so a figure never sits under a heading
 * it contradicts. Null when no held stock moved.
 */
fun bookMovers(held: Set<String>, moves: List<TickerMove>, limit: Int = 3): BookMovers? {
    val mine = moves.filter { it.ticker in held }
    val date = mine.maxOfOrNull { it.date } ?: return null
    val onDay = mine.filter { it.date == date }.distinctBy { it.ticker }
    val gainers = onDay.filter { it.changePercent >= FLAT_BELOW }.sortedByDescending { it.changePercent }.take(limit)
    val losers = onDay.filter { it.changePercent <= -FLAT_BELOW }.sortedBy { it.changePercent }.take(limit)
    if (gainers.isEmpty() && losers.isEmpty()) return null
    return BookMovers(date, gainers, losers)
}

/** Under this either way a move prints as 0.0%. */
private const val FLAT_BELOW = 0.05

/** A level an open trade can still reach. */
enum class ReachLevel(val label: String, val isStop: Boolean) {
    STOP("stop", true),
    TARGET1("target 1", false),
    TARGET2("target 2", false),
}

/**
 * The level an open trade is closest to.
 *
 * @param distancePercent how far the price still has to go, in percent of the price - the figure
 *   the approach notification prints.
 * @param progress how much of the way from the entry to the level the price has covered, 0 to 1.
 */
data class LevelReach(
    val view: PositionView,
    val level: ReachLevel,
    val price: Double,
    val distancePercent: Double,
    val progress: Float,
)

/**
 * The open trades closest to one of their levels, nearest first.
 *
 * Each trade appears once, for whichever of its stop, target 1 and target 2 is nearest. A level the
 * price has already reached or broken is not "close" - the rule `needsYou` follows - and a trade
 * whose prices changed scale is not measured against levels printed in the old money.
 *
 * There is deliberately no threshold: the tag on a trade's card and the notification say when a
 * trade is *close*, by the reader's own setting; this is a ranking, so it has something to show
 * while nothing is close.
 */
fun closestLevels(positions: List<PositionView>, limit: Int = 3): List<LevelReach> =
    positions.filter { it.open && !it.priceScaleChanged }.mapNotNull { view ->
        val price = view.currentPrice?.takeIf { it > 0.0 } ?: return@mapNotNull null
        val entry = view.position.entryPrice
        listOf(
            ReachLevel.STOP to view.position.stopLoss,
            ReachLevel.TARGET1 to view.position.target1,
            ReachLevel.TARGET2 to view.position.target2,
        ).mapNotNull { (level, at) ->
            at ?: return@mapNotNull null
            if (at != entry && (price - at) * (at - entry) >= 0.0) return@mapNotNull null
            val progress = if (at == entry) 1f else ((price - entry) / (at - entry)).toFloat().coerceIn(0f, 1f)
            LevelReach(view, level, at, abs(at - price) / price * 100.0, progress)
        }.minByOrNull { it.distancePercent }
    }.sortedWith(compareBy<LevelReach> { it.distancePercent }.thenBy { it.view.ticker }).take(limit)

/**
 * The trades pulling the average return down most, and what the average is without them.
 *
 * @param averageWithout the average of every other trade with a return; null when there is none.
 */
data class BookDrag(val worst: List<PositionView>, val averageWithout: Double?)

/**
 * The losing trades with the lowest returns, lowest first, over the same trades the page's average
 * is taken over: every one with a return, open or finished. Null when no trade is losing.
 */
fun biggestDrag(positions: List<PositionView>, limit: Int = 3): BookDrag? {
    val measured = positions.filter { it.returnPct != null }
    val worst = measured.filter { it.returnPct!! < 0.0 }
        .sortedWith(compareBy<PositionView> { it.returnPct }.thenBy { it.ticker })
        .take(limit)
    if (worst.isEmpty()) return null
    val rest = measured.filter { view -> worst.none { it === view } }.map { it.returnPct!! }
    return BookDrag(worst, rest.takeIf { it.isNotEmpty() }?.average())
}

/** Upcoming cash dividends on the stocks held, soonest last-day-to-buy first. */
fun heldDividends(dividends: List<Dividend>, held: Set<String>, today: LocalDate, limit: Int = 3): List<Dividend> {
    val mine = held.map(Scoring::normalizeTicker).toSet()
    return DividendBook.upcoming(dividends, today).filter { Scoring.normalizeTicker(it.code) in mine }.take(limit)
}

/**
 * How far the trades' line moved across the shown points: its last value against its first, in
 * percentage points. The figure the hero leads with, and the one the EGX30's move over the same
 * points sits beside. Null without two points.
 */
fun bookMove(shown: List<ReturnPoint>): Double? =
    if (shown.size < 2) null else shown.last().averageReturnPct - shown.first().averageReturnPct
