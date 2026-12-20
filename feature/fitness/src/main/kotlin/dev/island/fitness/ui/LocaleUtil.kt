package dev.island.fitness.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/**
 * Observable replacement for [Locale.getDefault] inside composables.
 *
 * Reading [Locale.getDefault] directly is not observable, so date formats would
 * not update when the user changes the system language while the app is open.
 */
@Composable
fun rememberLocale(): Locale = LocalConfiguration.current.locales[0]
