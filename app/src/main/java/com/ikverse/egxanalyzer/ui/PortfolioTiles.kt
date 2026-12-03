package com.ikverse.egxanalyzer.ui

import com.ikverse.egxanalyzer.model.IndexPoint

import com.ikverse.egxanalyzer.model.PortfolioOrder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.IntrinsicSize
import com.ikverse.egxanalyzer.model.BookDrag
import com.ikverse.egxanalyzer.model.BookMovers
import com.ikverse.egxanalyzer.model.DayBar
import com.ikverse.egxanalyzer.model.Dividend
import com.ikverse.egxanalyzer.model.LevelReach
import com.ikverse.egxanalyzer.model.TickerMove
import com.ikverse.egxanalyzer.model.biggestDrag
import com.ikverse.egxanalyzer.model.bookMove
import com.ikverse.egxanalyzer.model.bookMovers
import com.ikverse.egxanalyzer.model.closestLevels
import com.ikverse.egxanalyzer.model.heldDividends
import com.ikverse.egxanalyzer.ui.kit.KitProgress
import com.ikverse.egxanalyzer.model.DayPoint
import com.ikverse.egxanalyzer.model.bookDayLine
import com.ikverse.egxanalyzer.model.dayLine
import com.ikverse.egxanalyzer.model.marketAlongDay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.ikverse.egxanalyzer.model.NeedReason
import com.ikverse.egxanalyzer.model.NeedsYouItem
import com.ikverse.egxanalyzer.model.Portfolio
import com.ikverse.egxanalyzer.model.PositionView
import com.ikverse.egxanalyzer.model.ReturnPoint
import com.ikverse.egxanalyzer.model.ReturnRange
import com.ikverse.egxanalyzer.model.ScheduleClock
import com.ikverse.egxanalyzer.model.needsYou
import com.ikverse.egxanalyzer.model.targetPath
import com.ikverse.egxanalyzer.model.weeklyHitRates
import com.ikverse.egxanalyzer.model.within
import com.ikverse.egxanalyzer.model.wonLost
import com.ikverse.egxanalyzer.model.PortfolioStats
import com.ikverse.egxanalyzer.model.PositionStatus
import com.ikverse.egxanalyzer.ui.kit.TileSignals
import com.ikverse.egxanalyzer.ui.kit.tileSignals
import androidx.compose.ui.graphics.Color
import com.ikverse.egxanalyzer.ui.kit.ButtonKind
import com.ikverse.egxanalyzer.ui.kit.ButtonSize
import com.ikverse.egxanalyzer.ui.kit.Kit
import com.ikverse.egxanalyzer.ui.kit.KitButton
import com.ikverse.egxanalyzer.ui.kit.SegmentedControl
import com.ikverse.egxanalyzer.ui.kit.TargetProgress
import com.ikverse.egxanalyzer.ui.kit.Tile
import com.ikverse.egxanalyzer.ui.kit.TileTone
import com.ikverse.egxanalyzer.ui.kit.popIn
import com.ikverse.egxanalyzer.ui.kit.rememberDrawIn
import com.ikverse.egxanalyzer.ui.theme.palette
import java.time.LocalDate

/**
 * The top of the Portfolio page: how your trades have done, which of them are late, and - unless
 * [compact] - the small tiles about the open trades (the session's movers among them, the ones
 * closest to a level, dividends coming, the biggest drag on the average) and the feed. The trades
 * themselves follow, drawn by the screen.
 *
 * Nothing here is about the market at large or the sources: the session's breadth, the best source
 * and the AI's last read were here until 2026-12-03 and are Home's and Insights' alone now.
 *
 * Every figure is a percentage. No trade size is recorded, so nothing here is money; averages weight
 * every trade the same, as "Your record" always has.
 *
 * @param heroHeight the hero tile's height in tabletop posture, sized to end at the crease so the
 *   chart sits on the upright half and everything pressed sits on the flat one. Null elsewhere.
 * @param compact the book list and tabletop: the top tile without its chart, and nothing after it -
 *   those postures draw Needs you and the trades themselves.
 */
@Composable
internal fun ColumnScope.PortfolioRecord(
    appState: AppState,
    portfolio: Portfolio,
    heroHeight: Dp?,
    compact: Boolean,
) {
    val today = remember { LocalDate.now(ScheduleClock.ZONE) }
    val positions = portfolio.positions
    val openTickers = remember(positions) { positions.filter { it.open }.map { it.ticker }.distinct() }
    val day = rememberBookDay(
        appState,
        openTickers,
        wanted = !compact && appState.pages.portfolioReturnRange.value == ReturnRange.DAY,
    )
    HeroTile(appState.returnByDay, appState.indexByDay, portfolio, today, heroHeight, appState.pages.portfolioReturnRange, compact, Modifier.popIn(0), day)
    if (compact) return
    NeedsYouTile(
        late = remember(positions) { overdueRoster(positions) },
        appState = appState,
        onOpen = { appState.pages.portfolioSelectedTrade.value = it },
        oneLine = false,
        modifier = Modifier.popIn(1),
    )
    BookTiles(appState, positions, today)
    FeedFooter(appState)
}

/**
 * The cobalt tile: how far the trades' line moved over the range the chart shows, set beside what
 * the EGX30 did over the same days, then the two lines, and how many trades are open, won and lost.
 *
 * The figure follows the range control since 2026-12-03. It used to be the all-time average per
 * trade whatever the range, beside an index move that did follow it - two figures that were not
 * like for like, reported from the owner's phone as a number that made no sense. The all-time
 * average is still here, named, as the fourth of the counts. With no line to measure (fewer than
 * two points) the tile falls back to that average and says which it is.
 *
 * The tile is about a fifth shorter than it was, the chart giving up most of it.
 *
 * [compact] is the book list's and tabletop's: no chart and no range control, the counts on one
 * line, and the all-time average as its figure - there is no range on show for it to follow.
 */
@Composable
private fun HeroTile(
    points: List<ReturnPoint>,
    index: List<IndexPoint>,
    portfolio: Portfolio,
    today: LocalDate,
    height: Dp?,
    rangeState: androidx.compose.runtime.MutableState<ReturnRange>,
    compact: Boolean,
    modifier: Modifier = Modifier,
    /** The 1D range's two lines. Null while they are being fetched, and on every other range. */
    day: BookDay? = null,
) {
    val p = palette
    val stats = portfolio.stats
    var range by rangeState
    val isDay = range == ReturnRange.DAY
    // On 1D the line is the open trades' move through the newest session, in the same shape the
    // daily line has so one drawing serves both.
    val shown = remember(points, range, today, day) {
        if (isDay) {
            day?.book.orEmpty().map { ReturnPoint(it.at.atZone(ScheduleClock.ZONE).toLocalDate(), it.changePct, 0) }
        } else {
            points.within(range, today)
        }
    }
    val market = remember(shown, index, day) {
        if (isDay) day?.let { marketAlongDay(it.book, it.index) }.orEmpty() else marketAlong(shown, index)
    }
    val (won, lost) = remember(portfolio) { wonLost(portfolio.positions) }
    // What the line did over the range: on 1D its last point is already "since the open".
    val lead = when {
        compact -> null
        isDay -> shown.takeIf { it.size >= 2 }?.last()?.averageReturnPct
        else -> bookMove(shown)
    }
    Tile(
        modifier = modifier.fillMaxWidth().then(if (height != null && !compact) Modifier.height(height) else Modifier),
        tone = TileTone.HERO,
        contentPadding = PaddingValues(vertical = if (compact) 18.dp else 14.dp),
    ) {
        Text(
            when {
                lead == null -> "Your trades so far"
                isDay -> "Your open trades today"
                range == ReturnRange.ALL -> "Your trades, all time"
                else -> "Your trades over ${range.label}"
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Text(
            formatPercent(lead ?: stats.averageReturnPct),
            style = (if (compact) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayLarge)
                .copy(fontFamily = TabularFigures),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        val move = when {
            market.isEmpty() -> null
            isDay -> market.last().second
            else -> indexMove(shown, index)
        }
        val index = move?.let { "EGX30 did ${formatPercent(it)} over ${range.label}" }
        val caption = when {
            compact -> "average per trade" + (index?.let { " · $it" } ?: "")
            lead == null -> "average per trade, all time"
            else -> listOfNotNull("since the open".takeIf { isDay }, index).joinToString(" · ")
        }
        if (caption.isNotEmpty()) {
            Text(caption, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp))
        }
        if (compact) {
            Text(
                "$won won · $lost lost · ${stats.openCount} open",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = TabularFigures),
                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp),
            )
            return@Tile
        }
        ReturnLine(
            shown,
            market,
            Modifier
                .fillMaxWidth()
                .then(if (height != null) Modifier.weight(1f) else Modifier.height(60.dp))
                .padding(top = 8.dp),
            key = range,
            unit = if (isDay) "five-minute bars" else "days",
        )
        if (market.isNotEmpty()) ChartLegend()
        SegmentedControl(
            options = ReturnRange.entries,
            selected = range,
            onSelect = { range = it },
            label = ReturnRange::label,
            modifier = Modifier.padding(horizontal = 14.dp).padding(top = 8.dp).fillMaxWidth(),
        )
        if (shown.isEmpty()) {
            Text(
                when {
                    !isDay -> "The line starts once a held stock has a stored close."
                    day == null -> "Fetching the newest session…"
                    else -> "No open trade has five-minute bars for the newest session."
                },
                style = MaterialTheme.typography.bodySmall,
                color = p.onHero.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp)) {
            HeroCount(stats.openCount.toString(), "open now", Modifier.weight(1f))
            HeroCount(won.toString(), "won", Modifier.weight(1f))
            HeroCount(lost.toString(), "lost", Modifier.weight(1f))
            // The all-time average per trade, once the figure above is the range's and not this.
            if (lead != null && stats.averageReturnPct != null) {
                HeroCount(formatPercent(stats.averageReturnPct), "avg, all time", Modifier.weight(1.3f))
            }
        }
    }
}

/** The Portfolio chart's 1D range: the open trades' average move through a session, and the index's. */
internal class BookDay(val book: List<DayPoint>, val index: List<DayPoint>)

/**
 * The two lines of the 1D range, asked for only while [wanted] - which is "1D is selected".
 *
 * One request per open trade the feed has intraday bars for, plus one for the EGX30, side by side.
 * Null until they have all answered. Asked again when the prices are refreshed, as the daily line
 * is rebuilt then; the app reuses a stock's bars for a minute, so that is not a request each time.
 */
@Composable
private fun rememberBookDay(appState: AppState, tickers: List<String>, wanted: Boolean): BookDay? {
    var value by remember(tickers) { mutableStateOf<BookDay?>(null) }
    LaunchedEffect(tickers, wanted, appState.performance) {
        if (!wanted) return@LaunchedEffect
        value = coroutineScope {
            val stocks = tickers.filter(appState::hasDayBars).map { async { appState.dayBars(it) } }
            val index = async { appState.dayBars(DayBar.INDEX) }
            BookDay(bookDayLine(stocks.awaitAll()), index.await().dayLine())
        }
    }
    return value
}

@Composable
private fun HeroCount(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, maxLines = 1, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = TabularFigures))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * How far the EGX30 moved across the shown days: its change on the last of them against the first,
 * compounded off the same base [marketAlong] starts the line from. Null without two such days.
 */
internal fun indexMove(shown: List<ReturnPoint>, index: List<IndexPoint>): Double? {
    val byDay = index.associate { it.date to it.changePct }
    val placed = shown.mapNotNull { byDay[it.date] }
    if (placed.size < 2) return null
    val base = 1.0 + placed.first() / 100.0
    if (base <= 0.0) return null
    return ((1.0 + placed.last() / 100.0) / base - 1.0) * 100.0
}

/**
 * The return line on the hero tile, in the highlight, over a dashed zero line. Draws itself in on
 * first show and again when the range changes - a market event's motion, not an arrival's.
 */
@Composable
private fun ReturnLine(
    points: List<ReturnPoint>,
    market: List<Pair<Int, Double>>,
    modifier: Modifier,
    key: Any,
    /** What one point is: a day on every range but 1D, where it is a five-minute bar. */
    unit: String = "days",
) {
    val p = palette
    val drawn = rememberDrawIn(key = key to points.size)
    val last = points.lastOrNull()
    Canvas(
        modifier.semantics {
            contentDescription = if (last == null) "No return line yet" else
                "Average return, ${points.size} $unit, latest ${formatPercent(last.averageReturnPct)}"
        },
    ) {
        if (points.size < 2) return@Canvas
        val values = points.map { it.averageReturnPct } + market.map { it.second }
        val lo = minOf(values.min(), 0.0)
        val hi = maxOf(values.max(), 0.0)
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (size.height - ((v - lo) / span * size.height)).toFloat()
        val zero = y(0.0)
        drawLine(
            p.onHero.copy(alpha = 0.45f),
            Offset(0f, zero),
            Offset(size.width, zero),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
        )
        val step = size.width / (points.size - 1)
        val visible = (points.size * drawn.value).toInt().coerceAtLeast(1)
        // The market first, thin and under the trades' line, so where they cross the trades win.
        if (market.size >= 2) {
            val index = Path()
            market.filter { it.first <= visible }.forEachIndexed { i, (at, value) ->
                if (i == 0) index.moveTo(at * step, y(value)) else index.lineTo(at * step, y(value))
            }
            drawPath(index, p.onHero.copy(alpha = 0.7f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
        }
        val path = Path()
        points.take(visible + 1).forEachIndexed { i, point ->
            val x = i * step
            if (i == 0) path.moveTo(x, y(point.averageReturnPct)) else path.lineTo(x, y(point.averageReturnPct))
        }
        drawPath(path, p.highlight, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * The EGX30 along the shown days, as (day's place on the line, value) pairs.
 *
 * Started on the trades' own first point and moved by the index's change from there, so the two
 * lines leave one spot and the gap that opens is the trades against the market over the range shown.
 * A day the index has no figure for is skipped rather than drawn at zero.
 */
internal fun marketAlong(shown: List<ReturnPoint>, index: List<IndexPoint>): List<Pair<Int, Double>> {
    if (shown.size < 2 || index.isEmpty()) return emptyList()
    val byDay = index.associate { it.date to it.changePct }
    val placed = shown.mapIndexedNotNull { i, point -> byDay[point.date]?.let { i to it } }
    val first = placed.firstOrNull() ?: return emptyList()
    val base = 1.0 + first.second / 100.0
    if (base <= 0.0) return emptyList()
    val start = shown[first.first].averageReturnPct
    return placed.map { (i, change) -> i to (((1.0 + change / 100.0) / base - 1.0) * 100.0 + start) }
}

/** What the two lines on the hero are. */
@Composable
private fun ChartLegend() {
    val p = palette
    Row(
        Modifier.padding(horizontal = 20.dp).padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 14.dp, height = 3.dp).background(p.highlight, Kit.Capsule))
        Text("Your trades", style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(width = 14.dp, height = 2.dp).background(p.onHero.copy(alpha = 0.7f), Kit.Capsule))
        Text("EGX30", style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * The trades that are late, and what to do about each: the coral tile, one ink card per trade, a
 * sentence saying what happened and two buttons. Fed by [overdueRoster] - the whole portfolio,
 * unfiltered, so a date picked on the page cannot hide a trade that is late. Absent with none.
 *
 * Close-to-a-level used to be here too; it is a tag on the trade's own card now, where the reader
 * is already looking at the trade it is about.
 *
 * @param oneLine book posture's form: each trade's title and one question, and a press selects it
 *   into the pane beside the list rather than offering the buttons here.
 */
@Composable
internal fun NeedsYouTile(
    late: List<PositionView>,
    appState: AppState,
    onOpen: (String) -> Unit,
    oneLine: Boolean,
    modifier: Modifier = Modifier,
) {
    if (late.isEmpty()) return
    // The ink tile swaps lightness with the theme, so its money colours come from tileSignals: the
    // dark theme's red on it was 2.7:1.
    val signals = tileSignals(TileTone.INK)
    Tile(modifier = modifier.fillMaxWidth(), tone = TileTone.ALERT) {
        Text("Needs you · ${late.size}", style = MaterialTheme.typography.headlineSmall)
        late.forEach { view ->
            val (title, sentence) = lateWords(view)
            Tile(
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                tone = TileTone.INK,
                contentPadding = PaddingValues(14.dp),
                onClick = if (oneLine) ({ onOpen(view.position.id) }) else null,
                onClickLabel = if (oneLine) "Open this trade" else null,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (!oneLine) {
                        Text(
                            formatPercent(view.returnPct),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = TabularFigures),
                            color = returnTone(view.returnPct, signals),
                        )
                    }
                }
                Text(
                    if (oneLine) "Sold it, or keep it open?" else sentence,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.75f),
                )
                if (!oneLine) {
                    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitButton(
                            "I sold it",
                            // The entrance the Record sale notification action uses.
                            onClick = { appState.openPositionToSell(view.position.id) },
                            kind = ButtonKind.DANGER,
                            size = ButtonSize.SMALL,
                            modifier = Modifier.weight(1f),
                        )
                        if (view.keptOpen) {
                            KitButton(
                                LetItClose,
                                onClick = { appState.setKeepOpen(view.position, keepOpen = false) },
                                kind = ButtonKind.ON_TONE,
                                size = ButtonSize.SMALL,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            KitButton(
                                "Keep it open",
                                onClick = {
                                    appState.pages.portfolioDialog.value =
                                        TradeDialogRequest(view.position.id, TradeDialogKind.KEEP_OPEN)
                                },
                                kind = ButtonKind.ON_TONE,
                                size = ButtonSize.SMALL,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** What a late trade's card says: a title, and the sentence under it. */
internal fun lateWords(view: PositionView): Pair<String, String> {
    val ticker = view.ticker
    if (view.keptOpen) {
        return "$ticker is ${view.overdueDays} ${if (view.overdueDays == 1L) "day" else "days"} past its deadline" to
            "You are keeping it open."
    }
    val ended = view.deadlineDate?.let { " ended ${shortDate(it)}" } ?: " ended"
    val window = view.position.windowSessions
    val how = if (view.marketStatus == PositionStatus.PARTIAL_TARGET_HIT || view.status == PositionStatus.PARTIAL_TARGET_HIT) {
        " after reaching target 1."
    } else {
        " without reaching a target or the stop."
    }
    return "$ticker has run out of time" to "Its $window trading days$ended$how"
}

/** A return's colour on a tile, from that tile's own signals. */
internal fun returnTone(ret: Double?, signals: TileSignals): Color =
    if ((ret ?: 0.0) < 0) signals.loss else signals.gain

/** Unfolded only: the best and the worst trade, each with when and how much. */
@Composable
internal fun BestWorstTile(stats: PortfolioStats, modifier: Modifier = Modifier) {
    val best = stats.best
    val worst = stats.worst
    if (best == null && worst == null) return
    Tile(modifier = modifier.fillMaxWidth()) {
        Text("Best and worst", style = MaterialTheme.typography.titleSmall)
        listOfNotNull(best, worst.takeIf { it !== best }).forEach { view ->
            val on = view.position.exitDate ?: view.settledOn ?: view.currentPriceOn
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                StockLogo(view.ticker, LogoSize.Row, Modifier.padding(end = 8.dp))
                Column(Modifier.weight(1f)) {
                    Text(view.ticker, style = MaterialTheme.typography.titleSmall)
                    on?.let { Text(shortDate(it), style = MaterialTheme.typography.labelSmall, color = palette.muted) }
                }
                Text(
                    formatPercent(view.returnPct),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = TabularFigures),
                    color = PriceRole.forReturn(view.returnPct),
                )
            }
        }
    }
}

/**
 * The small tiles under Needs you, all about the open trades: the session's gainers beside its
 * losers, the trades closest to a level beside the dividends coming, and the biggest drag on the
 * average across the page.
 *
 * A tile with nothing to say is absent, and its partner then takes the row; with neither, the row
 * is not there. Compact on purpose - three rows each at most - because they sit above the trades
 * themselves, which are what the page is for.
 */
@Composable
private fun ColumnScope.BookTiles(appState: AppState, positions: List<PositionView>, today: LocalDate) {
    val open = remember(positions) { positions.filter { it.open } }
    val held = remember(open) { open.map { it.ticker }.toSet() }
    val quotes = appState.tapeQuotes
    val movers = remember(held, quotes) {
        bookMovers(held, quotes.mapNotNull { q -> q.on?.let { TickerMove(q.ticker, q.changePercent, it) } })
    }
    // The price beside each mover, as the strip prints it, so a refresh is seen to move the row.
    val prices = remember(quotes) { quotes.associate { it.ticker to it.price } }
    val levels = remember(positions) { closestLevels(positions) }
    val dividends = remember(appState.dividends, held, today) { heldDividends(appState.dividends.dividends, held, today) }
    val drag = remember(positions) { biggestDrag(positions) }
    // A mover is a stock; the trade it opens is the open one on it, the first where there are two.
    val openTrade: (String) -> Unit = { ticker ->
        open.firstOrNull { it.ticker == ticker }?.let { appState.openPosition(it.position.id) }
    }
    TilePair(
        left = movers?.gainers?.takeIf { it.isNotEmpty() }?.let { list ->
            { m -> MoversTile("Gainers", movers.date, today, list, prices, openTrade, m.popIn(2)) }
        },
        right = movers?.losers?.takeIf { it.isNotEmpty() }?.let { list ->
            { m -> MoversTile("Losers", movers.date, today, list, prices, openTrade, m.popIn(3)) }
        },
    )
    val levelsTile: (@Composable (Modifier) -> Unit)? = levels.takeIf { it.isNotEmpty() }?.let { list ->
        { m -> LevelsTile(list, { appState.openPosition(it) }, m.popIn(4)) }
    }
    val unfolded = com.ikverse.egxanalyzer.ui.kit.LocalFoldPosture.current is com.ikverse.egxanalyzer.model.FoldPosture.Unfolded
    if (dividends.isNotEmpty()) {
        TilePair(left = levelsTile, right = { m -> HeldDividendsTile(dividends, m.popIn(5)) })
        // Across the row under the pair; a list in the narrow unfolded column.
        drag?.let { DragTile(it, { id -> appState.openPosition(id) }, wide = !unfolded, Modifier.fillMaxWidth().popIn(6)) }
    } else {
        // No dividend to sit beside the levels, so the drag does: a tile alone on a row is twice
        // the size of what it has to say.
        TilePair(
            left = levelsTile,
            right = drag?.let { d -> { m -> DragTile(d, { id -> appState.openPosition(id) }, wide = false, m.popIn(5)) } },
        )
    }
}

/**
 * Two small tiles side by side at one height, or whichever of them exists across the row.
 *
 * Unfolded they stack instead: the record is the narrow column there (two fifths of the page,
 * about 280dp), and half of that is too little for a ticker, a level's name and a figure on a line.
 *
 * The shared height is an intrinsic, which is safe only because nothing a small tile draws is a
 * `SubcomposeLayout` - text, rows and a bar. Keep it that way: see `AdaptivePanes` for what
 * happened when a pane measured this way acquired a `BoxWithConstraints`.
 */
@Composable
private fun TilePair(left: (@Composable (Modifier) -> Unit)?, right: (@Composable (Modifier) -> Unit)?) {
    if (left == null && right == null) return
    if (left == null || right == null) {
        (left ?: right)!!(Modifier.fillMaxWidth())
        return
    }
    if (com.ikverse.egxanalyzer.ui.kit.LocalFoldPosture.current is com.ikverse.egxanalyzer.model.FoldPosture.Unfolded) {
        left(Modifier.fillMaxWidth())
        right(Modifier.fillMaxWidth())
        return
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(Kit.TileGap),
    ) {
        left(Modifier.weight(1f).fillMaxHeight())
        right(Modifier.weight(1f).fillMaxHeight())
    }
}

/**
 * The quiet text of a small tile: the page's muted grey on the plain card, and the tile's own text
 * colour on a coloured one, where the grey is tuned for neither the pale fills nor the deep ones.
 */
@Composable
private fun quietOnTile(): Color {
    val content = LocalContentColor.current
    return if (content == palette.ink) palette.muted else content
}

private val SmallTilePadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)

@Composable
private fun SmallTileTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = quietOnTile(), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One line of a small tile: a name, an optional quiet word after it, and a figure at the right. */
@Composable
private fun SmallTileRow(
    name: String,
    figure: String,
    figureColor: Color,
    onClick: () -> Unit,
    onClickLabel: String,
    note: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(
            note.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = quietOnTile(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
        )
        Text(
            figure,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = TabularFigures),
            color = figureColor,
            maxLines = 1,
        )
    }
}

/**
 * The open trades that moved most one way on the newest session: each stock's price and its move
 * from the close before. "today" while that session is today's, its date otherwise, so a Friday
 * does not call Thursday's moves today's. A row opens its trade.
 */
@Composable
private fun MoversTile(
    word: String,
    date: LocalDate,
    today: LocalDate,
    moves: List<TickerMove>,
    prices: Map<String, String>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Tile(modifier, contentPadding = SmallTilePadding) {
        SmallTileTitle(if (date == today) "$word today" else "$word · ${shortDate(date)}")
        moves.forEach { move ->
            SmallTileRow(
                name = move.ticker,
                note = prices[move.ticker],
                figure = formatPercent(move.changePercent),
                figureColor = PriceRole.forReturn(move.changePercent),
                onClick = { onOpen(move.ticker) },
                onClickLabel = "Open this trade",
            )
        }
    }
}

/**
 * The open trades closest to a level: which level, how far the price still has to go, and a bar
 * for how much of the way from the entry it has covered - green toward a target, red toward the stop.
 */
@Composable
private fun LevelsTile(levels: List<LevelReach>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val signals = tileSignals(TileTone.TILE1_SOFT)
    Tile(modifier, tone = TileTone.TILE1_SOFT, contentPadding = SmallTilePadding) {
        val track = LocalContentColor.current.copy(alpha = 0.18f)
        SmallTileTitle("Closest to a level")
        levels.forEach { reach ->
            val tone = if (reach.level.isStop) signals.loss else signals.gain
            SmallTileRow(
                name = reach.view.ticker,
                note = reach.level.label,
                figure = formatPercent(reach.distancePercent, signed = false),
                figureColor = tone,
                onClick = { onOpen(reach.view.position.id) },
                onClickLabel = "Open this trade",
            )
            KitProgress(
                reach.progress,
                Modifier.padding(bottom = 6.dp).semantics {
                    contentDescription = "${reach.view.ticker} is ${formatPercent(reach.distancePercent, signed = false)} from its ${reach.level.label}"
                },
                fill = tone,
                track = track,
                height = 5.dp,
            )
        }
    }
}

/**
 * Cash dividends coming on stocks held: pounds per share, the last day to buy and the day it is
 * paid from. "~" marks a last day counted back from the payment day, as Home's tile does. A row
 * opens the stock's sheet, which carries the announcement.
 */
@Composable
private fun HeldDividendsTile(dividends: List<Dividend>, modifier: Modifier = Modifier) {
    val openStock = LocalOpenStock.current
    Tile(modifier, tone = TileTone.TILE3, contentPadding = SmallTilePadding) {
        SmallTileTitle("Dividends coming")
        dividends.forEach { d ->
            SmallTileRow(
                name = d.code,
                figure = d.amount?.let { "EGP " + String.format(java.util.Locale.US, "%.2f", it) } ?: Dash,
                figureColor = LocalContentColor.current,
                onClick = { openStock(d.code) },
                onClickLabel = "Open ${d.code}",
            )
            val about = if (d.lastCumEstimated) "~" else ""
            Text(
                listOfNotNull(
                    d.lastCumDay?.let { "buy by $about${AppDates.DayMonth.format(it)}" },
                    d.paymentDay?.let { "paid ${AppDates.DayMonth.format(it)}" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = quietOnTile(),
                maxLines = 2,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
}

/**
 * The losing trades that weigh most on the average, and the average without them.
 *
 * Two shapes. A list, one trade a line, where the tile is half a row or the unfolded column. And
 * [wide], across a whole row: each trade a cell with its ticker over its figure, because three
 * name-and-figure pairs on one line read as a crowded strip.
 */
@Composable
private fun DragTile(drag: BookDrag, onOpen: (String) -> Unit, wide: Boolean, modifier: Modifier = Modifier) {
    val signals = tileSignals(TileTone.TILE2)
    Tile(modifier, tone = TileTone.TILE2, contentPadding = SmallTilePadding) {
        SmallTileTitle("Biggest drag")
        if (wide) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                drag.worst.forEach { view ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable(role = Role.Button, onClickLabel = "Open this trade") { onOpen(view.position.id) }
                            .padding(vertical = 4.dp),
                    ) {
                        Text(view.ticker, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(
                            formatPercent(view.returnPct),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = TabularFigures),
                            // Every one here is a loss: the drag is the trades below zero.
                            color = signals.loss,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            drag.worst.forEach { view ->
                SmallTileRow(
                    name = view.ticker,
                    figure = formatPercent(view.returnPct),
                    figureColor = signals.loss,
                    onClick = { onOpen(view.position.id) },
                    onClickLabel = "Open this trade",
                )
            }
            // The average sits at the foot, level with the last line of the tile beside it.
            Spacer(Modifier.weight(1f))
        }
        drag.averageWithout?.let {
            Text(
                "without them ${formatPercent(it)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = TabularFigures),
                color = quietOnTile(),
                maxLines = 1,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Whether every stock the record names is priced, and when the prices came. */
@Composable
private fun FeedFooter(appState: AppState) {
    val p = palette
    val health = appState.priceHealth
    val text = if (health.clean) "Every stock priced" else "${health.faults.size} of ${health.stocksNamed} stocks have no usable price"
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (health.clean) p.muted else p.loss,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
    )
}
