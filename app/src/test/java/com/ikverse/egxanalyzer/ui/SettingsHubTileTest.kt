package com.ikverse.egxanalyzer.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getBoundsInRoot
import com.ikverse.egxanalyzer.model.CloudConfiguration
import com.ikverse.egxanalyzer.model.ThemeMode
import com.ikverse.egxanalyzer.ui.preview.FakeAppState
import com.ikverse.egxanalyzer.ui.theme.EgxAnalyzerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The hub's tiles as redrawn on 2026-12-11: the part's name as the heading, then its state as a
 * main fact and a quieter detail, every line one line, on the cover screen's width.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SettingsHubTileTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(state: FakeAppState) {
        compose.setContent {
            EgxAnalyzerTheme(themeMode = ThemeMode.DARK) { SettingsScreen(state) }
        }
    }

    @Test
    fun `a tile carries its name, its main fact and a capitalised detail`() {
        // The fake syncs through Telegram.
        show(FakeAppState(backupFolder = "content://folder"))
        compose.onNodeWithText("Backup and sync").performScrollTo().assertExists()
        compose.onNodeWithText("0 reports").assertExists()
        compose.onNodeWithText("Telegram · folder backup").assertExists()
        compose.onNodeWithText("Not signed in").assertExists()
    }

    @Test
    fun `a long model name stays on one line`() {
        val model = "qwen3.7-flash-2026-07-15-a-very-long-preview-build"
        show(FakeAppState(cloudConfiguration = CloudConfiguration(model = model, hasCredential = true)))
        compose.onNodeWithText(model).performScrollTo()
        // The tile merges its lines into one pressable node; the line itself is in the unmerged tree.
        val name = compose.onNodeWithText(model, useUnmergedTree = true).getBoundsInRoot()
        // Telegram's main fact is short and set in the same style, so it is one line by any metrics.
        val short = compose.onNodeWithText("Not signed in", useUnmergedTree = true).getBoundsInRoot()
        val height = name.bottom - name.top
        assertTrue("model name wrapped: $height against ${short.bottom - short.top}", height <= short.bottom - short.top + 1.dp)
    }
}
