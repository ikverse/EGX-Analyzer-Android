package com.ikverse.egxanalyzer.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import com.ikverse.egxanalyzer.ui.kit.popSpring
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.sp
import com.ikverse.egxanalyzer.model.AnalysisProgress
import com.ikverse.egxanalyzer.model.ScheduleClock
import com.ikverse.egxanalyzer.model.SessionState
import com.ikverse.egxanalyzer.ui.kit.LiveDot
import com.ikverse.egxanalyzer.ui.theme.palette
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * The 5.0 header's parts: the tab row and the run's progress. [PageHeader]
 * arranges them; each lives here so it can be read, and tested, on its own.
 */

/** The market's state, re-read every half minute so "open" turns to "closed" at the bell. */
@Composable
internal fun rememberSessionState(): SessionState {
    val state by produceState(ScheduleClock.sessionState()) {
        while (true) {
            delay(SessionTickMillis)
            value = ScheduleClock.sessionState()
        }
    }
    return state
}

private const val SessionTickMillis = 30_000L

/**
 * One change of tab, as the header draws it: which name is growing, which is shrinking, and how
 * far along they are.
 *
 * **Held by the shell and outliving every page**, because a page - header included - is built
 * afresh each time its tab is pressed. The mockups draw the same header on all five pages with
 * only the large name moving, so a tab change has to read as one header holding still while the
 * emphasis passes from one name to another. That needs something that was there before the press
 * and is still there after it: this, and the row's own scroll position, which is kept here for
 * the same reason.
 */
@Stable
internal class TabTravel(start: AppDestination) {
    /** The tab being left, or null before the first change. */
    var from by mutableStateOf<AppDestination?>(null)
        private set

    /** The tab being arrived at. */
    var to by mutableStateOf(start)
        private set
    private val progress = Animatable(1f)

    /** Where the tab row is scrolled to, carried from one page's header to the next. */
    val scroll = ScrollState(0)

    /**
     * Where the row stood at the moment of the last change of tab, which is where its travel
     * starts from.
     *
     * Not the resting place of the tab being left. On the cover screen the far tabs are reached by
     * scrolling the row by hand, so at the press the row is somewhere the leaving tab never put
     * it; starting from that tab's rest snapped the row back to it and then ran it forward again -
     * reported from the Fold on 2026-12-03 as the bar jumping back and forth.
     */
    var leftScroll by mutableStateOf<Int?>(null)
        private set

    /** 0 as the travel starts, 1 once it has landed, and a little past 1 on the way. */
    val fraction: Float get() = progress.value

    /**
     * The neighbour a swipe is heading for while the finger is still down, and how far toward it
     * the emphasis has moved (0 none, 1 all the way). Null when no swipe is under way. See
     * `TabSwipe`.
     */
    var peek by mutableStateOf<AppDestination?>(null)
        private set
    var peekFraction by mutableFloatStateOf(0f)
        private set

    /** Moves the emphasis part of the way toward [destination], following a finger. */
    fun preview(destination: AppDestination?, fraction: Float) {
        peek = destination
        peekFraction = if (destination == null) 0f else fraction
    }

    /**
     * How large [destination]'s name is drawn on the page showing [current]: 0 small, 1 large.
     *
     * A page is composed a frame before [goTo] is told about it. For that frame the row is drawn
     * exactly as the page being left drew it, so the travel starts from what was on screen.
     */
    fun emphasis(destination: AppDestination, current: AppDestination): Float = when {
        // The first frame of a swipe's arrival: the row is drawn where the finger left it.
        to != current && peek == current -> when (destination) {
            current -> peekFraction
            to -> 1f - peekFraction
            else -> 0f
        }
        to != current -> if (destination == to) 1f else 0f
        // A finger is moving the emphasis toward a neighbour.
        peek != null -> when (destination) {
            to -> 1f - peekFraction
            peek -> peekFraction
            else -> 0f
        }
        destination == to -> progress.value
        destination == from -> 1f - progress.value
        else -> 0f
    }

    /** Whether [current]'s page is the one this travel has been told about. */
    fun knows(current: AppDestination): Boolean = to == current

    /**
     * How collapsed the header was last drawn, and what it was on the page being left.
     *
     * Plain fields and not state: written where the header is measured, and read back only by
     * [goTo] and by the next page's first frame.
     */
    private var shownCollapse = 0f
    private var leftCollapse: Float? = null

    /**
     * How collapsed [current]'s header is drawn, given what its own page asks for ([own]: 0 with
     * the page at the top, 1 once it has been read into).
     *
     * **The header's size travels with the emphasis** (2026-12-03). A page is built afresh on a
     * change of tab and its header used to start at its own size, so between a page read into and
     * one at its top the row's height, every name and the row's scroll all jumped in one frame
     * while the emphasis was still on its spring. Here the arriving header starts at the size the
     * leaving one showed and reaches its own along the same progress, so there is one clock and
     * nothing to drift. Held still, the progress is already 1 and this is [own] at once.
     */
    fun collapse(current: AppDestination, own: Float): Float {
        // Not told about this page yet: drawn as the page being left drew it.
        if (to != current) return shownCollapse
        val start = leftCollapse
        // The spring runs a little past 1 on its way; a header does not.
        val along = progress.value.coerceIn(0f, 1f)
        val value = if (start == null || along >= 1f) own else start + (own - start) * along
        shownCollapse = value
        return value
    }

    suspend fun goTo(destination: AppDestination, still: Boolean) {
        if (destination == to) return
        // A swipe that committed has already moved the emphasis part of the way: finish from there.
        val begin = if (peek == destination) peekFraction else 0f
        leftCollapse = shownCollapse
        leftScroll = scroll.value
        from = to
        to = destination
        preview(null, 0f)
        if (still) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(begin)
            // **One frame held before the motion starts** (2026-11-11). The arriving page is built
            // on the press, header and all, and that frame and the next are the slowest the app
            // draws; a spring started on them spent its first steps on frames that never showed.
            withFrameNanos { }
            progress.animateTo(1f, popSpring())
        }
    }
}

/** The shell's [TabTravel], or null where a header is drawn on its own - a test, a preview. */
internal val LocalTabTravel = staticCompositionLocalOf<TabTravel?> { null }

/**
 * The tab row: the page's own name large, the other four small beside it, each pressable.
 *
 * **A change of tab is the emphasis moving along this row** ([TabTravel]): the name pressed grows
 * to the large size and takes the ink while the one being left shrinks and greys, on the spring
 * the tiles arrive on. On the cover screen the row is wider than the window and scrolls sideways;
 * it is scrolled so **the tab before the current one still shows at the row's start**, as the
 * mockups draw it - Results reads `Analyze Results Insights Settings` - and that scroll travels
 * with the emphasis rather than jumping. By its own scroll state and never by `bringIntoView`.
 *
 * Pressing the tab already showing takes that page to the top; pressing another goes there.
 */
@Composable
internal fun HeaderTabs(
    current: AppDestination,
    /** Read where the names are measured and never in composition. See [PageHeader]. */
    collapse: () -> Float,
    onSelect: (AppDestination) -> Unit,
    onReselect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val travel = LocalTabTravel.current
    val scroll = travel?.scroll ?: rememberScrollState()
    // **Each name's width as its text was laid out, small and large**, written by [TabName] once:
    // the text is measured at one size for good, so neither changes with the collapse or a travel.
    // The row is placed from these and the collapse alone, and nothing about it is read back off
    // the screen. Until 2026-12-03 the width reported was the collapsed one, a new figure on every
    // step of a collapse, each of which wrote state from inside a measure pass.
    val smallWidths = remember { mutableStateMapOf<AppDestination, Int>() }
    val largeWidths = remember { mutableStateMapOf<AppDestination, Int>() }
    // How much of the row shows, which on the cover screen stops short of the buttons.
    var viewport by remember { mutableIntStateOf(0) }
    val gap = with(LocalDensity.current) { TabGap.roundToPx() }
    // The effect outlives a recomposition; the lambda it was started with would not.
    val collapseNow by rememberUpdatedState(collapse)
    LaunchedEffect(current, travel) {
        snapshotFlow {
            // Not told about this page yet: hold the row where the last page left it.
            if (travel != null && !travel.knows(current)) return@snapshotFlow null
            val c = collapseNow()
            val smallScale = mix(OtherTab.value, OtherTabCollapsed.value, c) / OtherTab.value
            val largeScale = mix(ExpandedTab.value, CollapsedTab.value, c) / ExpandedTab.value
            fun startOf(destination: AppDestination): Float? {
                var x = 0f
                for (earlier in AppDestination.entries.take(AppDestination.entries.indexOf(destination))) {
                    x += (smallWidths[earlier] ?: return null) * smallScale + gap
                }
                return x
            }
            // Where the row rests with [destination] the page showing: the tab before it at the
            // row's start, as the mockups draw it - unless that would run the page's own name
            // under the row's end, in which case the row goes on until the name is whole. That is
            // the cover screen with a long name or a large font: the buttons sit over the end.
            fun restOf(destination: AppDestination): Float? {
                val before = startOf(tabBefore(destination)) ?: return null
                val own = startOf(destination) ?: return null
                val end = own + (largeWidths[destination] ?: return null) * largeScale
                if (viewport <= 0 || end - before <= viewport) return before
                return (end - viewport).coerceAtMost(own)
            }
            val landing = restOf(current) ?: return@snapshotFlow null
            // A finger heading for a neighbour carries the row with it.
            travel?.peek?.let { peek ->
                val toward = restOf(peek) ?: landing
                return@snapshotFlow (landing + (toward - landing) * travel.peekFraction).roundToInt()
            }
            // From where the row actually stood at the press, which a hand may have moved.
            val leaving = travel?.leftScroll?.toFloat() ?: travel?.from?.let { restOf(it) } ?: landing
            val along = travel?.fraction?.coerceIn(0f, 1f) ?: 1f
            (leaving + (landing - leaving) * along).roundToInt()
        }.collect { target -> if (target != null) scroll.scrollTo(target) }
    }
    // Both at their uncollapsed sizes, and fixed: the collapse and the travel are scales on them.
    val large = MaterialTheme.typography.headlineLarge.copy(fontSize = ExpandedTab, letterSpacing = ExpandedTracking)
    val small = MaterialTheme.typography.titleLarge.copy(fontSize = OtherTab, fontWeight = FontWeight.SemiBold)
    Row(
        modifier
            .onSizeChanged { viewport = it.width }
            .horizontalScroll(scroll)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TabGap),
        verticalAlignment = Alignment.Bottom,
    ) {
        AppDestination.entries.forEach { destination ->
            val selected = destination == current
            TabName(
                label = destination.label,
                small = small,
                large = large,
                collapse = collapse,
                emphasis = { travel?.emphasis(destination, current) ?: if (selected) 1f else 0f },
                onWidths = { smallWidth, largeWidth ->
                    if (smallWidths[destination] != smallWidth) smallWidths[destination] = smallWidth
                    if (largeWidths[destination] != largeWidth) largeWidths[destination] = largeWidth
                },
                modifier = Modifier
                    .then(if (selected) Modifier.semantics { heading() } else Modifier)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (selected) onReselect(destination) else onSelect(destination) },
                    ),
            )
        }
    }
}

/** The tab one place earlier in the row, which is what the row is scrolled to show first. */
private fun tabBefore(destination: AppDestination): AppDestination {
    val all = AppDestination.entries
    return all[(all.indexOf(destination) - 1).coerceAtLeast(0)]
}

/**
 * One tab's name: laid out once, small and large, and moved between the two by a scale and a
 * cross-fade rather than by laying the text out again.
 *
 * **Why it is drawn twice** (2026-11-11). It used to be one `Text` whose style was interpolated
 * from the small to the large on every frame of a tab change and of a swipe, so every frame
 * re-measured and re-shaped five names at a new font size, and recomposed the row to do it - the
 * change of tab read as laggy on the Fold. Here both copies keep one style for good: [emphasis] is
 * read in the measure block and the layer, never in composition, so a travel is a relayout of
 * already-measured text and a change of scale. The small copy is faint and the large one ink, so
 * the cross-fade is also the change of colour. The collapse is the same scale, applied to both.
 *
 * [onWidths] reports the width of each copy as laid out, before any scale, which is what the row's
 * scroll is placed by. See [HeaderTabs]. [collapse] is read in the measure block like [emphasis].
 */
@Composable
private fun TabName(
    label: String,
    small: TextStyle,
    large: TextStyle,
    collapse: () -> Float,
    emphasis: () -> Float,
    onWidths: (small: Int, large: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = palette
    Layout(
        content = {
            // The words are said once, by the large copy; the small one is drawing only.
            Text(label, style = small, color = p.faint, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
            Text(label, style = large, color = p.ink, maxLines = 1, softWrap = false)
        },
        modifier = modifier,
    ) { measurables, _ ->
        val loose = Constraints()
        val smallText = measurables[0].measure(loose)
        val largeText = measurables[1].measure(loose)
        val e = emphasis()
        val c = collapse()
        val smallSize = mix(OtherTab.value, OtherTabCollapsed.value, c)
        val largeSize = mix(ExpandedTab.value, CollapsedTab.value, c)
        val size = mix(smallSize, largeSize, e)
        val smallScale = size / OtherTab.value
        val largeScale = size / ExpandedTab.value
        onWidths(smallText.width, largeText.width)
        val width = mix(smallText.width * smallScale, largeText.width * largeScale, e).roundToInt().coerceAtLeast(0)
        val height = mix(smallText.height * smallScale, largeText.height * largeScale, e).roundToInt().coerceAtLeast(0)
        // Mostly one or the other: the two copies overlap only through the middle of the travel.
        val shown = ((e - 0.2f) / 0.6f).coerceIn(0f, 1f)
        layout(width, height) {
            // Each scaled from its bottom-left corner, so both stand on the row's line.
            smallText.placeWithLayer(0, height - smallText.height) {
                scaleX = smallScale
                scaleY = smallScale
                transformOrigin = BottomStart
                alpha = 1f - shown
            }
            largeText.placeWithLayer(0, height - largeText.height) {
                scaleX = largeScale
                scaleY = largeScale
                transformOrigin = BottomStart
                alpha = shown
            }
        }
    }
}

private val BottomStart = TransformOrigin(0f, 1f)

private fun mix(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

private val TabGap = 18.dp
private val ExpandedTab = 42.sp
private val CollapsedTab = 28.sp
private val ExpandedTracking = (-1.7).sp
private val OtherTab = 20.sp
private val OtherTabCollapsed = 17.sp

/**
 * A run's progress, on every page while an analysis runs: a cobalt bar under the tabs and one line
 * saying what is happening and for how long.
 *
 * **Determinate while the model reads and sweeping while it writes**, as [AnalysisProgress]
 * explains: the batches can be counted, the report cannot.
 */
@Composable
internal fun RunProgress(
    progress: AnalysisProgress?,
    startedAt: Instant?,
    modifier: Modifier = Modifier,
) {
    val p = palette
    val elapsed by produceState(elapsedSince(startedAt), startedAt) {
        while (true) {
            value = elapsedSince(startedAt)
            delay(1_000)
        }
    }
    val fraction = progress?.fraction
    val line = listOfNotNull(progress?.badge() ?: "Reading messages", elapsed).joinToString(" · ")
    val still = LocalReduceMotion.current
    val sweep = if (fraction != null || still) 0f else {
        val t = rememberInfiniteTransition(label = "runSweep")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing)), label = "sweep")
        v
    }
    androidx.compose.foundation.layout.Column(modifier.semantics { contentDescription = "Analysis running: $line" }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveDot(live = true, color = p.hero)
            Text(line, style = MaterialTheme.typography.bodySmall, color = p.ink, maxLines = 1)
        }
        Canvas(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(4.dp),
        ) {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(p.line, size = size, cornerRadius = radius)
            if (fraction != null) {
                drawRoundRect(p.hero, size = Size(size.width * fraction, size.height), cornerRadius = radius)
            } else {
                val band = size.width * 0.3f
                val x = -band + (size.width + band) * sweep
                drawRoundRect(p.hero, topLeft = Offset(x.coerceAtLeast(0f), 0f), size = Size((band + x.coerceAtMost(0f)).coerceAtMost(size.width - x.coerceAtLeast(0f)), size.height), cornerRadius = radius)
            }
        }
    }
}

/** "1:42", or null before a run has a start time. */
internal fun elapsedSince(startedAt: Instant?, now: Instant = Instant.now()): String? {
    if (startedAt == null) return null
    val seconds = Duration.between(startedAt, now).seconds.coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
