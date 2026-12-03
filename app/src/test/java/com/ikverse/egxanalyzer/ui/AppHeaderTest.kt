package com.ikverse.egxanalyzer.ui

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.ikverse.egxanalyzer.model.AnalysisProgress
import com.ikverse.egxanalyzer.model.ScheduleClock
import com.ikverse.egxanalyzer.model.SessionState
import com.ikverse.egxanalyzer.model.ThemeMode
import com.ikverse.egxanalyzer.ui.preview.FakeAppState
import com.ikverse.egxanalyzer.ui.theme.EgxAnalyzerTheme
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The 5.0 header: the tab row that replaced the floating bar, the run's progress and the status
 * line's Undo.
 */
@RunWith(RobolectricTestRunner::class)
class AppHeaderTest {

    @get:Rule
    val compose = createComposeRule()

    private fun cairo(text: String): Instant = LocalDateTime.parse(text).atZone(ScheduleClock.ZONE).toInstant()

    @Test
    fun `the tabs run Home first, then Portfolio`() {
        assertEquals(
            listOf("Home", "Portfolio", "Analyze", "Results", "Insights", "Settings"),
            AppDestination.entries.map(AppDestination::label),
        )
    }

    /**
     * Every tab is reachable at both real widths - the cover screen and the unfolded Fold - and a
     * press on another tab navigates while a press on this one goes back to the top. The width is
     * moved, not re-set, because a rule allows one `setContent` per test.
     */
    @Test
    fun `every tab answers a press at the cover and unfolded widths`() {
        var width by mutableIntStateOf(411)
        val navigated = mutableListOf<AppDestination>()
        var toTop = 0
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                HeaderTabs(
                    current = AppDestination.RESULTS,
                    collapse = { 0f },
                    onSelect = { navigated += it },
                    onReselect = { toTop++ },
                    modifier = Modifier.width(width.dp),
                )
            }
        }
        listOf(411, 750).forEach { w ->
            width = w
            compose.waitForIdle()
            compose.onNodeWithText("Results").assertIsSelected()
            AppDestination.entries.filter { it != AppDestination.RESULTS }.forEach { other ->
                compose.onNodeWithText(other.label).performScrollTo().assertIsNotSelected().performClick()
            }
            compose.onNodeWithText("Results").performScrollTo().performClick()
        }
        assertEquals(10, navigated.size)
        assertEquals(2, toTop)
    }

    /**
     * The row scrolled by hand to a far tab, then that tab pressed: the row goes on from where the
     * hand left it. It used to start the travel from the leaving tab's own resting place, so it
     * snapped back to the start and ran forward again - reported from the Fold on 2026-12-03.
     */
    @Test
    fun `a press on a tab reached by scrolling the row never sends the row back first`() {
        val travel = TabTravel(AppDestination.HOME)
        var current by mutableStateOf(AppDestination.HOME)
        // Every place the row is put, as it is put there.
        val seen = mutableListOf<Int>()
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                androidx.compose.runtime.CompositionLocalProvider(LocalTabTravel provides travel) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        androidx.compose.runtime.snapshotFlow { travel.scroll.value }.collect { seen += it }
                    }
                    androidx.compose.runtime.LaunchedEffect(current) { travel.goTo(current, still = false) }
                    HeaderTabs(
                        current = current,
                        collapse = { 1f },
                        onSelect = { current = it },
                        onReselect = {},
                        modifier = Modifier.width(60.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        assertEquals(0, travel.scroll.value)
        compose.onNodeWithText("Settings").performScrollTo()
        compose.waitForIdle()
        val start = travel.scroll.value
        assertTrue("the row is wider than its window (max ${travel.scroll.maxValue})", start > 0)
        seen.clear()
        current = AppDestination.SETTINGS
        compose.waitForIdle()
        val landed = travel.scroll.value
        val floor = minOf(start, landed)
        assertTrue("the row went back to ${seen.minOrNull()} on its way from $start to $landed", seen.all { it >= floor - 1 })
    }

    @Test
    fun `the run's clock reads minutes and seconds`() {
        val start = cairo("2026-11-09T11:00:00")
        assertEquals("1:42", elapsedSince(start, start.plusSeconds(102)))
        assertEquals("0:00", elapsedSince(start, start.minusSeconds(5)))
        assertNull(elapsedSince(null))
    }

    @Test
    fun `a running analysis says which batch it is on`() {
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                RunProgress(
                    progress = AnalysisProgress(AnalysisProgress.Stage.READING, batchesDone = 2, batches = 5, imagesDone = 16, images = 40),
                    startedAt = null,
                )
            }
        }
        compose.onNodeWithContentDescription("Analysis running: Batch 3 of 5").assertExists()
    }

    @Test
    fun `undo on the status line is a button that runs the undo`() {
        var undone = false
        val state = FakeAppState(
            statusMessage = StatusMessage("TMGH removed", succeeded = true, undo = StatusUndo("Undo") { undone = true }),
        )
        var dismissed by mutableStateOf(false)
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                AppStatusLine(state, onDismiss = { dismissed = true })
            }
        }
        compose.onNodeWithText("TMGH removed").assertExists()
        compose.onNodeWithText("Undo").performClick()
        assertTrue(undone)
        assertTrue(dismissed)
    }
}
