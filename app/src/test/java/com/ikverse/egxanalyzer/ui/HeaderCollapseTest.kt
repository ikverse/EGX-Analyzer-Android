package com.ikverse.egxanalyzer.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ikverse.egxanalyzer.model.ThemeMode
import com.ikverse.egxanalyzer.ui.preview.FakeAppState
import com.ikverse.egxanalyzer.ui.theme.EgxAnalyzerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The header's two sizes, and what happens between them (2026-12-03).
 *
 * Reported from the Fold: swiping between a page read into and a page at its top lagged and
 * shattered, because the arriving header started at its own size and everything about the row
 * jumped in one frame. The size now travels with the tab change, and is read off the page's scroll
 * instead of being eaten out of the gesture. The same day the session line left the header, which
 * put the cover screen's buttons over the end of the tab row for good - so a name must never run
 * under them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class HeaderCollapseTest {

    @get:Rule
    val compose = createComposeRule()

    /** How tall the selected tab's name is drawn, which is the header's size as a reader sees it. */
    private fun nameHeight(label: String): Int =
        compose.onNode(hasText(label) and isSelected()).fetchSemanticsNode().size.height

    @Test
    fun `an arriving header starts at the size the one left showed`() = kotlinx.coroutines.test.runTest {
        val travel = TabTravel(AppDestination.PORTFOLIO)

        // Portfolio has been read into; its header is small.
        assertEquals(1f, travel.collapse(AppDestination.PORTFOLIO, own = 1f))
        // Results is at its top, but for the frame before the travel hears of it it is drawn as
        // Portfolio's was - small - rather than at its own size.
        assertEquals(1f, travel.collapse(AppDestination.RESULTS, own = 0f))

        travel.goTo(AppDestination.RESULTS, still = true)

        // Held still, it is at its own size at once.
        assertEquals(0f, travel.collapse(AppDestination.RESULTS, own = 0f))
    }

    /** The other direction, and the middle: part-way along the travel the size is part-way too. */
    @Test
    fun `the size travels with the tab change and lands on the page's own`() {
        val travel = TabTravel(AppDestination.PORTFOLIO)
        lateinit var scope: CoroutineScope
        compose.setContent { scope = rememberCoroutineScope() }
        // Portfolio at its top: large.
        assertEquals(0f, travel.collapse(AppDestination.PORTFOLIO, own = 0f))

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { scope.launch { travel.goTo(AppDestination.RESULTS, still = false) } }
        // The frame that composes, the held one, then into the spring until it has moved.
        var midway = 0f
        var frames = 0
        while (midway == 0f && frames++ < 30) {
            compose.mainClock.advanceTimeByFrame()
            midway = travel.collapse(AppDestination.RESULTS, own = 1f)
        }
        assertTrue("the header jumped instead of travelling: $midway", midway > 0f && midway < 1f)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1f, travel.collapse(AppDestination.RESULTS, own = 1f))
    }

    private fun collapsesWithTheScroll(width: WindowWidth) {
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalWindowWidth provides width) {
                    Screen(appState = FakeAppState(destination = AppDestination.HOME), destination = AppDestination.HOME) {
                        Spacer(Modifier.height(4000.dp))
                    }
                }
            }
        }
        val large = nameHeight("Home")

        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        val small = nameHeight("Home")
        assertTrue("the name did not shrink: $large then $small", small < large)

        // From the middle of the page: the top of the window is the header, which does not scroll.
        repeat(6) { compose.onRoot().performTouchInput { swipeDown(startY = centerY) } }
        compose.waitForIdle()
        assertEquals(large, nameHeight("Home"))
    }

    @Test
    fun `the header shrinks as the page is read and grows back at its top, on the cover screen`() =
        collapsesWithTheScroll(WindowWidth.COMPACT)

    @Test
    @Config(qualifiers = "w750dp-h891dp")
    fun `and on the unfolded Fold`() = collapsesWithTheScroll(WindowWidth.EXPANDED)

    @Test
    @Config(qualifiers = "w818dp-h1245dp")
    fun `and on the tablet`() = collapsesWithTheScroll(WindowWidth.EXPANDED)

    /**
     * On the cover screen the buttons lie over the end of the tab row. Whatever the page, the
     * collapse and the font size, the page's own name ends before they begin - and the row has not
     * been scrolled past the name's own start to manage it.
     */
    @Test
    fun `no tab's name runs under the buttons on the cover screen`() {
        var destination by mutableStateOf(AppDestination.HOME)
        var collapse by mutableFloatStateOf(0f)
        var fontScale by mutableFloatStateOf(1f)
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    key(fontScale) {
                        PageHeader(
                            destination = destination,
                            collapse = { collapse },
                            search = StockBox(),
                            current = true,
                            filters = mutableStateOf(false),
                            filtered = false,
                            stocksOnPage = { emptySet() },
                        )
                    }
                }
            }
        }
        for (scale in listOf(1f, 1.3f)) for (c in listOf(0f, 1f)) for (page in AppDestination.entries) {
            fontScale = scale
            collapse = c
            destination = page
            compose.waitForIdle()
            val name = compose.onNode(hasText(page.label) and isSelected()).fetchSemanticsNode()
            val buttons = compose.onNodeWithContentDescription("Filter by stock").fetchSemanticsNode()
            val nameEnd = name.positionInRoot.x + name.size.width
            val where = "${page.label} at collapse $c, font scale $scale"
            assertTrue("$where ends at $nameEnd, under the buttons at ${buttons.positionInRoot.x}", nameEnd <= buttons.positionInRoot.x + 1f)
            assertTrue("$where was scrolled past its own start", name.positionInRoot.x >= 0f)
        }
    }

    /**
     * Reported from the cover screen on 2026-12-11: on Home, which draws neither button, the tab row
     * still stopped short of where they would have been, and "Analyze" was cut off before an empty
     * corner. With no buttons the names run to the page's edge.
     */
    @Test
    fun `a page with no buttons gives the tab row the whole width on the cover screen`() {
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalWindowWidth provides WindowWidth.COMPACT) {
                    PageHeader(
                        destination = AppDestination.HOME,
                        collapse = { 0f },
                        search = null,
                        current = true,
                        filters = null,
                        filtered = false,
                        stocksOnPage = { emptySet() },
                    )
                }
            }
        }
        compose.waitForIdle()
        // `boundsInRoot` is clipped by the row, `size` is not: equal means the name is whole.
        val analyze = compose.onNode(hasText(AppDestination.ANALYZE.label)).fetchSemanticsNode()
        val shown = analyze.boundsInRoot.width
        assertTrue("Analyze shows $shown of ${analyze.size.width}", shown >= analyze.size.width - 1f)
    }
}
