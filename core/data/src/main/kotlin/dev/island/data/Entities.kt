package dev.island.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Per-app notification rule. Only the package name is stored, never notification content. */
@Entity(tableName = "app_rules")
data class AppRule(
    @PrimaryKey val packageName: String,
    val allowed: Boolean = false,
    val blocked: Boolean = false,
)

enum class TimerState { IDLE, RUNNING, PAUSED, RINGING }

/**
 * A native timer. While running, [endAtElapsed] (monotonic) is the source of truth; [endAtWall] and
 * [bootCount] let us recover after a reboot, when the monotonic clock restarts.
 */
@Entity(tableName = "timers")
data class TimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val durationMs: Long,
    val state: TimerState = TimerState.IDLE,
    val endAtElapsed: Long = 0,
    val endAtWall: Long = 0,
    val bootCount: Int = 0,
    val remainingMs: Long = durationMs,
    val createdAt: Long = System.currentTimeMillis(),
)

/** The single stopwatch (row id 1). */
@Entity(tableName = "stopwatch")
data class StopwatchEntity(
    @PrimaryKey val id: Int = 1,
    val running: Boolean = false,
    val startAtElapsed: Long = 0,
    val accumulatedMs: Long = 0,
    val bootCount: Int = 0,
)

@Entity(tableName = "laps")
data class LapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: Int,
    val lapMs: Long,
    val totalMs: Long,
)

/** A user-defined countdown to a date and time, shown as a live activity. */
@Entity(tableName = "countdowns")
data class CountdownEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val targetWall: Long,
    val showInIsland: Boolean = true,
)

/** Diagnostic log line. Holds event kinds and package names only, never notification text. */
@Entity(tableName = "diagnostics")
data class DiagnosticEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long = System.currentTimeMillis(),
    val kind: String,
    val detail: String = "",
)

/** A user-defined daily habit tracked in the habit completion widget. */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Per-day habit completion status keyed by (habitId, LocalDate.toEpochDay()). */
@Entity(tableName = "habit_logs", primaryKeys = ["habitId", "epochDay"])
data class HabitLogEntity(
    val habitId: Long,
    val epochDay: Long,
    val completed: Boolean = true,
)

/** Per-day hardware step counter delta keyed by LocalDate.toEpochDay(). */
@Entity(tableName = "daily_steps")
data class DailyStepsEntity(
    @PrimaryKey val epochDay: Long,
    val steps: Int,
    val baselineRaw: Float,
    val lastRaw: Float,
)
