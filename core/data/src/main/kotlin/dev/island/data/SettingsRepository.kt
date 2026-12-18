package dev.island.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.island.model.IslandSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.islandStore: DataStore<Preferences> by preferencesDataStore(name = "island_settings")

/** Stores [IslandSettings] as one JSON document in DataStore, so new fields get defaults automatically. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.islandStore
    private val key = stringPreferencesKey("settings_json")

    val settings: Flow<IslandSettings> = store.data
        .map { IslandSettings.decode(it[key]) }
        .distinctUntilChanged()

    suspend fun update(transform: (IslandSettings) -> IslandSettings) {
        store.edit { prefs ->
            val next = transform(IslandSettings.decode(prefs[key]))
            prefs[key] = IslandSettings.encode(next)
        }
    }

    /** Current settings as a backup file's text. */
    suspend fun exportBackup(): String = IslandSettings.exportBackup(settings.first())

    /** Replaces settings from a backup; onboarding stays as it is on this device. */
    suspend fun importBackup(text: String): Result<Unit> = IslandSettings.importBackup(text).map { imported ->
        update { current -> imported.copy(onboardingDone = current.onboardingDone) }
    }

    /** Resets everything except the onboarding flag. */
    suspend fun reset() = update { IslandSettings(onboardingDone = it.onboardingDone) }
}
