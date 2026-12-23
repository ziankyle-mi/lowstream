package dev.lowstream.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.LowstreamSeekBar
import dev.lowstream.app.ui.components.LowstreamToggle
import dev.lowstream.app.ui.theme.LowstreamTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun filterSelectionIsAnnouncedAndTouchable() {
        val selected = mutableStateOf("All")
        compose.setContent {
            LowstreamTheme(ThemeMode.DARK) {
                ChipRow(listOf("All", "Design"), selected.value, { selected.value = it })
            }
        }
        compose.onNodeWithText("All").assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithText("Design").performClick().assertIsSelected()
        compose.onNodeWithText("All").assertIsNotSelected()
    }

    @Test fun seekActionChangesPosition() {
        var position = 0L
        compose.setContent {
            LowstreamTheme { LowstreamSeekBar(0, 60_000, onSeek = { position = it }) }
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        compose.runOnIdle { assertEquals(30_000L, position) }
    }

    @Test fun switchReportsState() {
        val enabled = mutableStateOf(false)
        compose.setContent {
            LowstreamTheme { LowstreamToggle(enabled.value, "Background audio") { enabled.value = it } }
        }
        compose.onNodeWithContentDescription("Background audio").assertIsOff().performClick().assertIsOn()
    }
}
