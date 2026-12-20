package dev.island

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.island.designsystem.IslandTheme
import dev.island.model.SmartStackConfig
import dev.island.model.WidgetKind
import dev.island.ui.screens.SmartStackEditor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmartStackEditorTest {
    @get:Rule val rule = createComposeRule()

    @Test fun addDistinctCardsMoveAndRemoveAtMinimum() {
        val first = WidgetKind.NOTHING_DAILY
        val second = WidgetKind.MUSIC_ARTWORK
        val extra = WidgetKind.BATTERY_EARBUDS
        var config by mutableStateOf(SmartStackConfig(listOf(first.name, second.name), smartRotate = true))
        rule.setContent {
            IslandTheme(dark = true) {
                SmartStackEditor(config, { config = it }, Modifier.width(328.dp))
            }
        }
        rule.onNodeWithText("Smart Rotate").performClick().assertIsOff()
        rule.onNodeWithContentDescription("Remove ${first.title}").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Move ${first.title} up").assertDoesNotExist()
        rule.onNodeWithContentDescription("Move ${first.title} down").assertDoesNotExist()
        rule.onNodeWithText("Touch and hold a card, then drag to reorder.").assertExists()
        rule.onNodeWithText("ADD CARD").performClick()
        val search = rule.onNode(hasSetTextAction())
        search.performTextInput(second.title)
        rule.onNodeWithText("No more matching widgets.").assertExists()
        search.performTextReplacement(WidgetKind.SMART_STACK.title)
        rule.onNodeWithText("No more matching widgets.").assertExists()
        search.performTextReplacement("earbuds")
        rule.onNodeWithText(extra.title).performClick()
        rule.runOnIdle { assertEquals(listOf(first, second, extra), config.kinds()) }
        rule.onNodeWithContentDescription("Reorder ${extra.title}").performTouchInput {
            down(center)
            advanceEventTime(800)
            repeat(4) { moveBy(Offset(0f, -height / 4f), delayMillis = 16) }
            up()
        }
        rule.runOnIdle { assertEquals(listOf(first, extra, second), config.kinds()) }
        rule.onNodeWithContentDescription("Remove ${second.title}").performClick()
        rule.runOnIdle { assertEquals(listOf(first, extra), config.kinds()) }
        rule.onNodeWithContentDescription("Remove ${extra.title}").assertIsNotEnabled()
        rule.onNodeWithText("Smart Rotate").assertIsOff()
    }

    @Test fun dragAcrossTwoRowsCommitsOnceInScrollableEditor() {
        val cards = WidgetKind.entries.filterNot { it == WidgetKind.SMART_STACK }.take(SmartStackConfig.MAX_CARDS)
        var config by mutableStateOf(SmartStackConfig(cards.map { it.name }))
        var changes = 0
        rule.setContent {
            IslandTheme(dark = false) {
                SmartStackEditor(
                    config,
                    { config = it; changes++ },
                    Modifier.width(328.dp).verticalScroll(rememberScrollState()),
                )
            }
        }
        rule.onNodeWithText("Stack full").assertExists()
        rule.onNodeWithContentDescription("Reorder ${cards[2].title}").performTouchInput {
            down(center)
            advanceEventTime(800)
            repeat(8) { moveBy(Offset(0f, -height / 4f), delayMillis = 16) }
            up()
        }
        rule.runOnIdle {
            assertEquals(1, changes)
            assertEquals(listOf(cards[2], cards[0], cards[1]) + cards.drop(3), config.kinds())
        }
    }
}
