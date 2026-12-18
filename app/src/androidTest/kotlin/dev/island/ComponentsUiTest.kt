package dev.island

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.island.designsystem.ChoiceRow
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.IslandTheme
import dev.island.designsystem.SwitchRow
import dev.island.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the shared settings controls used by every screen. */
@RunWith(AndroidJUnit4::class)
class ComponentsUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun switchRowTogglesWhenRowIsTapped() {
        rule.setContent {
            IslandTheme(dark = true) {
                var on by remember { mutableStateOf(false) }
                IslandScreen("Test", onBack = null) { item { SwitchRow("Haptics", on, { on = it }) } }
            }
        }
        rule.onNodeWithText("Haptics").assertIsOff().performClick()
        rule.onNodeWithText("Haptics").assertIsOn()
    }

    @Test fun choiceRowOpensDialogAndSelects() {
        var picked = ThemeMode.SYSTEM
        rule.setContent {
            IslandTheme(dark = true) {
                var sel by remember { mutableStateOf(ThemeMode.SYSTEM) }
                IslandScreen("Test", onBack = null) {
                    item { ChoiceRow("Theme", ThemeMode.entries, sel, { it.name }, { sel = it; picked = it }) }
                }
            }
        }
        rule.onNodeWithText("Theme").performClick()
        rule.onNodeWithText("DARK").performClick()
        rule.waitForIdle()
        assertEquals(ThemeMode.DARK, picked)
        rule.onNodeWithText("DARK").assertExists()
    }

    @Test fun screenTitleIsUppercase() {
        rule.setContent { IslandTheme(dark = true) { IslandScreen("Gestures", onBack = null) {} } }
        rule.onNodeWithText("GESTURES").assertExists()
    }
}
