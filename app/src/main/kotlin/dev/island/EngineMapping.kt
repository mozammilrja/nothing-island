package dev.island

import dev.island.engine.EngineSettings
import dev.island.model.ActivityType
import dev.island.model.IslandSettings
import dev.island.model.PriorityOrder

/** The subset of user settings the orchestrator acts on. */
fun IslandSettings.toEngineSettings(): EngineSettings {
    val off = buildSet {
        if (!notificationsEnabled) add(ActivityType.NOTIFICATION)
        if (!musicEnabled) add(ActivityType.MEDIA)
        if (!callsEnabled) addAll(listOf(ActivityType.INCOMING_CALL, ActivityType.ONGOING_CALL, ActivityType.MISSED_CALL))
        if (!missedCalls) add(ActivityType.MISSED_CALL)
        if (!navigationEnabled) add(ActivityType.NAVIGATION)
        if (!bluetoothEnabled) add(ActivityType.BLUETOOTH)
    }
    return EngineSettings(
        enabled = enabled,
        idleVisible = idleVisible,
        priorityOrder = PriorityOrder.parse(priorityOrder),
        disabledTypes = off,
        redactOnLockScreen = redactOnLockScreen,
        privacyMode = privacyMode,
        showOnLockScreen = showOnLockScreen,
        alertsOverFullscreen = alertsOverFullscreen,
        hideInShade = hideInShade,
        expandedTimeoutMs = expandedTimeoutSec * 1000L,
    )
}
