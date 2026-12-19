package dev.island.integrations

import dev.island.data.HabitDao
import dev.island.data.HabitEntity
import dev.island.data.HabitLogEntity
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Manages user habits and 35-day streak grids backed by Room. */
@Singleton
class HabitProvider @Inject constructor(
    private val dao: HabitDao,
) {
    data class HabitItem(val id: Long, val title: String, val doneToday: Boolean)

    data class Snapshot(
        val items: List<HabitItem>,
        val dayCompletionFractions: List<Float>, // oldest -> today (up to 35 days)
        val todayDone: Int,
        val total: Int,
    ) {
        val todayProgress: Float get() = if (total > 0) todayDone.toFloat() / total else 0f
    }

    suspend fun addHabit(title: String): Long? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null
        return dao.insertHabit(HabitEntity(title = trimmed))
    }

    suspend fun deleteHabit(habitId: Long) {
        val target = dao.allHabits().firstOrNull { it.id == habitId } ?: return
        dao.deleteHabit(target)
    }

    suspend fun toggleToday(habitId: Long) {
        val today = LocalDate.now().toEpochDay()
        val cur = dao.logFor(habitId, today)
        dao.upsertLog(HabitLogEntity(habitId = habitId, epochDay = today, completed = !(cur?.completed ?: false)))
    }

    suspend fun snapshot(days: Int = 35): Snapshot {
        val today = LocalDate.now().toEpochDay()
        val from = today - (days - 1)
        val habits = dao.allHabits()
        val logs = dao.logsFrom(from)
        val byDay = logs.filter { it.completed }.groupBy { it.epochDay }
        val todayDoneIds = byDay[today]?.map { it.habitId }?.toSet().orEmpty()
        val items = habits.map { HabitItem(it.id, it.title, it.id in todayDoneIds) }
        val fractions = (from..today).map { day ->
            if (habits.isEmpty()) 0f else ((byDay[day]?.size ?: 0).toFloat() / habits.size).coerceIn(0f, 1f)
        }
        return Snapshot(items, fractions, items.count { it.doneToday }, items.size)
    }
}
