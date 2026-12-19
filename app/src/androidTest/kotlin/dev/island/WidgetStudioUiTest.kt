package dev.island

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.island.designsystem.IslandTheme
import dev.island.model.WidgetKind
import dev.island.model.WidgetStudioState
import dev.island.ui.screens.WidgetStudioContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented Compose UI tests for Widget Studio search, favorites, and navigation. */
@RunWith(AndroidJUnit4::class)
class WidgetStudioUiTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun widgetStudioFiltersBySearchCategoryAndFavorites() {
        var studioState by mutableStateOf(WidgetStudioState())
        var customizedKind: WidgetKind? = null

        rule.setContent {
            IslandTheme(dark = true) {
                WidgetStudioContent(
                    studio = studioState,
                    placed = emptyList(),
                    timerLockScreenCard = false,
                    onToggleLockScreenTimer = {},
                    onApplyCollectionToAll = {},
                    onToggleFavorite = { kind ->
                        val next = if (kind.name in studioState.favorites) {
                            studioState.favorites - kind.name
                        } else {
                            studioState.favorites + kind.name
                        }
                        studioState = studioState.copy(favorites = next)
                    },
                    onCustomize = { kind, _ -> customizedKind = kind },
                )
            }
        }

        rule.onNodeWithText("WIDGET STUDIO").assertIsDisplayed()
        rule.onNodeWithText("GALLERY (40)").assertExists()

        // Search filters down to Pomodoro Timer
        rule.onNodeWithText("Search 40 widgets...").performTextInput("pomodoro")
        rule.waitForIdle()
        rule.onNodeWithText("GALLERY (1)").assertExists()
        rule.onNodeWithText("Pomodoro Timer").assertIsDisplayed()

        // Favorite toggle adds Pomodoro to favorites
        rule.onNodeWithContentDescription("Favorite Pomodoro Timer").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(studioState.isFavorite(WidgetKind.PROD_POMODORO))

        // Enabling Favorites filter keeps Pomodoro Timer visible, disabling restores all
        rule.onNodeWithText("FAVORITES").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("GALLERY (1)").assertExists()
        rule.onNodeWithText("FAVORITES: ON").performScrollTo().performClick()
        rule.waitForIdle()

        // Smart Config button routes to SMART_CONTEXT customizer
        rule.onNodeWithText("SMART CONFIG").performScrollTo().performClick()
        assertEquals(WidgetKind.SMART_CONTEXT, customizedKind)
    }
}
