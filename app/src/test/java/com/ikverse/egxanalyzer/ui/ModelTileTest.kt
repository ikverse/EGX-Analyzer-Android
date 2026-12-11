package com.ikverse.egxanalyzer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.ikverse.egxanalyzer.model.CloudConfiguration
import com.ikverse.egxanalyzer.model.CloudProvider
import com.ikverse.egxanalyzer.model.FoldPosture
import com.ikverse.egxanalyzer.model.ThemeMode
import com.ikverse.egxanalyzer.ui.kit.LocalFoldPosture
import com.ikverse.egxanalyzer.ui.preview.FakeAppState
import com.ikverse.egxanalyzer.ui.theme.EgxAnalyzerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The Read by tile on Analyze: closed by default, opened in place, the provider and the model each
 * changed from a sheet. Every action is recorded rather than performed.
 */
@RunWith(RobolectricTestRunner::class)
class ModelTileTest {

    @get:Rule
    val compose = createComposeRule()

    private class Recording(base: AppState) : AppState by base {
        val providers = mutableListOf<CloudProvider>()
        val destinations = mutableListOf<AppDestination>()
        override val destination: AppDestination = AppDestination.ANALYZE
        override fun selectProvider(provider: CloudProvider) { providers += provider }
        override fun navigate(destination: AppDestination) { destinations += destination }
    }

    private fun state(credential: Boolean = true) =
        Recording(FakeAppState(cloudConfiguration = CloudConfiguration(hasCredential = credential)))

    /** Bumped to rebuild the tile from nothing, which is what a fold does to a page. */
    private val generation = mutableIntStateOf(0)

    private fun show(state: AppState, locked: Boolean = false, posture: FoldPosture = FoldPosture.Cover) {
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalFoldPosture provides posture) {
                    key(generation.intValue) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            ModelTile(state, blocker = null, attempted = false, locked = locked)
                        }
                    }
                }
            }
        }
    }

    private fun sheet(title: String) = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title)

    @Test
    fun `the tile starts closed and reads as it always has`() {
        show(state())
        compose.onNodeWithText("Read by").assertExists()
        compose.onNodeWithText("qwen3.5-omni-plus").assertExists()
        compose.onNodeWithContentDescription("Change provider").assertDoesNotExist()
        compose.onNodeWithContentDescription("Change model").assertDoesNotExist()
    }

    @Test
    fun `a press opens it in place and leaves the page where it is`() {
        val state = state()
        show(state)
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change provider").assertExists()
        compose.onNodeWithContentDescription("Change model").assertExists()
        assertTrue(state.destinations.isEmpty())
    }

    @Test
    fun `the provider is changed from its own sheet`() {
        val state = state()
        show(state)
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change provider").performClick()
        compose.onNode(sheet("Provider")).assertExists()
        compose.onNodeWithText("OpenRouter").performClick()
        compose.waitForIdle()
        assertEquals(listOf(CloudProvider.OPENROUTER), state.providers)
        compose.onNode(sheet("Provider")).assertDoesNotExist()
    }

    @Test
    fun `the model is changed from the model sheet`() {
        show(state())
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change model").performClick()
        compose.onNode(sheet("Analysis model")).assertExists()
    }

    @Test
    fun `a provider with no key says so and offers Settings`() {
        val state = state(credential = false)
        show(state)
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithText("No API key saved for Qwen Cloud.").assertExists()
        compose.onNodeWithText("Set up in Settings").performClick()
        assertEquals(listOf(AppDestination.SETTINGS), state.destinations)
        assertEquals(SettingsSection.ANALYSIS, state.pages.settingsSection.value)
    }

    @Test
    fun `a run locks it shut`() {
        show(state(), locked = true)
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change provider").assertDoesNotExist()
    }

    @Test
    fun `a tile left open draws closed with no sheet once a run locks it`() {
        val state = state()
        state.pages.analyzeModelOpen.value = true
        state.pages.analyzePickingModel.value = true
        state.pages.analyzePickingProvider.value = true
        show(state, locked = true)
        compose.onNodeWithContentDescription("Change model").assertDoesNotExist()
        compose.onNode(sheet("Analysis model")).assertDoesNotExist()
        compose.onNode(sheet("Provider")).assertDoesNotExist()
    }

    @Test
    fun `a fold keeps the tile open, the sheet up and what was typed in it`() {
        show(state())
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change model").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("qwen")
        // The rebuild is the whole of what a fold does to this tile.
        generation.intValue++
        compose.waitForIdle()
        compose.onNode(sheet("Analysis model")).assertExists()
        compose.onNodeWithText("qwen").assertExists()
        compose.onNodeWithContentDescription("Change model").assertExists()
    }

    @Test
    fun `unfolded, the provider sheet opens as a panel on the right half`() {
        show(state(), posture = FoldPosture.Unfolded)
        compose.onNodeWithText("Read by").performClick()
        compose.onNodeWithContentDescription("Change provider").performClick()
        val window = compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.width }
        val panel = compose.onNode(sheet("Provider")).fetchSemanticsNode().boundsInRoot.width
        // A bottom sheet spans the window; the panel is the half to the right of the middle.
        assertTrue("panel $panel of window $window", panel < window * 0.6f)
    }
}
