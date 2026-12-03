package com.ikverse.egxanalyzer.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rules behind the Portfolio page's small tiles. */
class BookTilesTest {

    private val day = LocalDate.of(2026, 12, 3)

    private fun view(
        ticker: String,
        entry: Double,
        now: Double?,
        stop: Double? = null,
        t1: Double? = null,
        t2: Double? = null,
        open: Boolean = true,
        scaleChanged: Boolean = false,
    ) = PositionView(
        position = Position(
            ticker = ticker, recommendationDate = day, entryPrice = entry, entryDate = day,
            stopLoss = stop, target1 = t1, target2 = t2,
        ),
        status = PositionStatus.OPEN, marketStatus = PositionStatus.OPEN, open = open,
        currentPrice = now, exitPrice = now, realized = !open,
        returnPct = now?.let { (it - entry) / entry * 100 }, sessionsElapsed = 1, sessionsRemaining = 9,
        deadlineDate = null, settledOn = null, ranOutOfTime = false, overdueDays = 0,
        priceScaleChanged = scaleChanged,
    )

    @Test
    fun `movers are the held stocks on the newest session, strongest first`() {
        val movers = bookMovers(
            held = setOf("A", "B", "C", "D"),
            moves = listOf(
                TickerMove("A", 1.0, day), TickerMove("B", 2.5, day), TickerMove("C", -0.4, day),
                TickerMove("D", -3.0, day), TickerMove("X", 9.0, day),
            ),
        )!!
        assertEquals(day, movers.date)
        assertEquals(listOf("B", "A"), movers.gainers.map { it.ticker })
        assertEquals(listOf("D", "C"), movers.losers.map { it.ticker })
    }

    @Test
    fun `a held stock whose newest session is older is not one of today's movers`() {
        val movers = bookMovers(
            held = setOf("A", "B"),
            moves = listOf(TickerMove("A", 1.0, day), TickerMove("B", -8.0, day.minusDays(6))),
        )!!
        assertEquals(listOf("A"), movers.gainers.map { it.ticker })
        assertEquals(emptyList<String>(), movers.losers.map { it.ticker })
    }

    @Test
    fun `a move that prints as nothing is in neither list, and no movers is no tile`() {
        assertNull(bookMovers(setOf("A"), listOf(TickerMove("A", 0.04, day))))
        assertNull(bookMovers(setOf("A"), listOf(TickerMove("B", 4.0, day))))
        assertNull(bookMovers(emptySet(), emptyList()))
    }

    @Test
    fun `movers stop at the limit`() {
        val moves = (1..5).map { TickerMove("T$it", it.toDouble(), day) }
        assertEquals(listOf("T5", "T4", "T3"), bookMovers(moves.map { it.ticker }.toSet(), moves)!!.gainers.map { it.ticker })
    }

    @Test
    fun `a trade is listed for its nearest level with the way covered from the entry`() {
        // 98 on the way from 90 to target 1 at 100: 2.04% away, 80% of the way there.
        val reach = closestLevels(listOf(view("A", 90.0, 98.0, stop = 80.0, t1 = 100.0, t2 = 120.0))).single()
        assertEquals(ReachLevel.TARGET1, reach.level)
        assertEquals(100.0, reach.price, 0.0)
        assertEquals(2.04, reach.distancePercent, 0.01)
        assertEquals(0.8f, reach.progress, 0.001f)
    }

    @Test
    fun `a level already reached is passed over for the next one`() {
        val reach = closestLevels(listOf(view("A", 90.0, 101.0, stop = 80.0, t1 = 100.0, t2 = 104.0))).single()
        assertEquals(ReachLevel.TARGET2, reach.level)
    }

    @Test
    fun `a falling trade is listed for its stop, and the nearest trade leads`() {
        val list = closestLevels(
            listOf(
                view("FAR", 100.0, 100.0, stop = 80.0, t1 = 130.0),
                view("NEAR", 100.0, 91.0, stop = 90.0, t1 = 120.0),
            ),
        )
        assertEquals(listOf("NEAR", "FAR"), list.map { it.view.ticker })
        assertEquals(ReachLevel.STOP, list.first().level)
        assertEquals(0.9f, list.first().progress, 0.001f)
    }

    @Test
    fun `closed, unpriced, rescaled and level-less trades have no level to be close to`() {
        assertEquals(
            emptyList<LevelReach>(),
            closestLevels(
                listOf(
                    view("SHUT", 100.0, 99.0, stop = 98.0, open = false),
                    view("DARK", 100.0, null, stop = 98.0),
                    view("SPLIT", 100.0, 99.0, stop = 98.0, scaleChanged = true),
                    view("BARE", 100.0, 99.0),
                    view("BROKEN", 100.0, 97.0, stop = 98.0),
                ),
            ),
        )
    }

    @Test
    fun `the drag is the lowest losing returns and the average of everything else`() {
        val drag = biggestDrag(
            listOf(
                view("A", 100.0, 60.0), view("B", 100.0, 90.0), view("C", 100.0, 95.0), view("D", 100.0, 99.0),
                view("E", 100.0, 110.0), view("F", 100.0, null),
            ),
        )!!
        assertEquals(listOf("A", "B", "C"), drag.worst.map { it.ticker })
        // D at -1 and E at +10.
        assertEquals(4.5, drag.averageWithout!!, 1e-9)
    }

    @Test
    fun `with nothing losing there is no drag, and with only losers no average without them`() {
        assertNull(biggestDrag(listOf(view("A", 100.0, 110.0), view("B", 100.0, 100.0))))
        assertNull(biggestDrag(listOf(view("A", 100.0, 90.0)))!!.averageWithout)
    }

    @Test
    fun `dividends coming are the held stocks' only, soonest first`() {
        val list = heldDividends(
            dividends = listOf(
                Dividend("LATE", 1.0, lastCumDay = day.plusDays(20)),
                Dividend("SOON", 2.0, lastCumDay = day.plusDays(2)),
                Dividend("OTHER", 3.0, lastCumDay = day.plusDays(1)),
                Dividend("GONE", 4.0, lastCumDay = day.minusDays(1)),
            ),
            held = setOf("LATE", "SOON", "GONE"),
            today = day,
        )
        assertEquals(listOf("SOON", "LATE"), list.map { it.code })
    }

    @Test
    fun `the book's move is the line's last point against its first`() {
        assertEquals(
            -2.5,
            bookMove(listOf(ReturnPoint(day.minusDays(2), 1.5, 3), ReturnPoint(day.minusDays(1), 4.0, 3), ReturnPoint(day, -1.0, 3)))!!,
            1e-9,
        )
        assertNull(bookMove(listOf(ReturnPoint(day, 1.0, 1))))
    }

    @Test
    fun `the last move carries the session its close belongs to`() {
        val sessions = listOf(
            DailySession("A", day.minusDays(1), null, null, 80.0, null),
            DailySession("A", day, null, null, null, null),
        )
        assertEquals(day.minusDays(1), lastMove(sessions)!!.date)
    }
}
