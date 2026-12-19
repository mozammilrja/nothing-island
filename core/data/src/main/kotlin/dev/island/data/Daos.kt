package dev.island.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppRuleDao {
    @Query("SELECT * FROM app_rules") fun observe(): Flow<List<AppRule>>
    @Query("SELECT * FROM app_rules") suspend fun all(): List<AppRule>
    @Upsert suspend fun upsert(rule: AppRule)
    @Upsert suspend fun upsertAll(rules: List<AppRule>)
    @Query("DELETE FROM app_rules") suspend fun clear()
}

@Dao
interface TimerDao {
    @Query("SELECT * FROM timers ORDER BY createdAt") fun observe(): Flow<List<TimerEntity>>
    @Query("SELECT * FROM timers ORDER BY createdAt") suspend fun all(): List<TimerEntity>
    @Query("SELECT * FROM timers WHERE id = :id") suspend fun get(id: Long): TimerEntity?
    @Insert suspend fun insert(t: TimerEntity): Long
    @Upsert suspend fun upsert(t: TimerEntity)
    @Delete suspend fun delete(t: TimerEntity)
}

@Dao
interface StopwatchDao {
    @Query("SELECT * FROM stopwatch WHERE id = 1") fun observe(): Flow<StopwatchEntity?>
    @Query("SELECT * FROM stopwatch WHERE id = 1") suspend fun get(): StopwatchEntity?
    @Upsert suspend fun upsert(s: StopwatchEntity)
    @Query("SELECT * FROM laps ORDER BY number DESC") fun observeLaps(): Flow<List<LapEntity>>
    @Query("SELECT * FROM laps ORDER BY number DESC") suspend fun laps(): List<LapEntity>
    @Insert suspend fun insertLap(l: LapEntity)
    @Query("DELETE FROM laps") suspend fun clearLaps()
}

@Dao
interface CountdownDao {
    @Query("SELECT * FROM countdowns ORDER BY targetWall") fun observe(): Flow<List<CountdownEntity>>
    @Insert suspend fun insert(c: CountdownEntity): Long
    @Upsert suspend fun upsert(c: CountdownEntity)
    @Delete suspend fun delete(c: CountdownEntity)
}

@Dao
interface DiagnosticsDao {
    @Query("SELECT * FROM diagnostics ORDER BY time DESC LIMIT :limit") fun observe(limit: Int = 200): Flow<List<DiagnosticEvent>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(e: DiagnosticEvent)
    @Query("DELETE FROM diagnostics WHERE time < :before") suspend fun pruneBefore(before: Long): Int
    @Query("DELETE FROM diagnostics WHERE id NOT IN (SELECT id FROM diagnostics ORDER BY time DESC LIMIT :keep)") suspend fun keepLatest(keep: Int)
    @Query("DELETE FROM diagnostics") suspend fun clear()
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY createdAt, id") fun observeHabits(): Flow<List<HabitEntity>>
    @Query("SELECT * FROM habits ORDER BY createdAt, id") suspend fun allHabits(): List<HabitEntity>
    @Insert suspend fun insertHabit(h: HabitEntity): Long
    @Delete suspend fun deleteHabit(h: HabitEntity)
    @Query("SELECT * FROM habit_logs WHERE epochDay >= :fromDay") fun observeLogsFrom(fromDay: Long): Flow<List<HabitLogEntity>>
    @Query("SELECT * FROM habit_logs WHERE epochDay >= :fromDay") suspend fun logsFrom(fromDay: Long): List<HabitLogEntity>
    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND epochDay = :epochDay") suspend fun logFor(habitId: Long, epochDay: Long): HabitLogEntity?
    @Upsert suspend fun upsertLog(log: HabitLogEntity)
}

@Dao
interface DailyStepsDao {
    @Query("SELECT * FROM daily_steps WHERE epochDay >= :fromDay ORDER BY epochDay") fun observeFrom(fromDay: Long): Flow<List<DailyStepsEntity>>
    @Query("SELECT * FROM daily_steps WHERE epochDay >= :fromDay ORDER BY epochDay") suspend fun from(fromDay: Long): List<DailyStepsEntity>
    @Query("SELECT * FROM daily_steps WHERE epochDay = :epochDay") suspend fun forDay(epochDay: Long): DailyStepsEntity?
    @Upsert suspend fun upsert(entry: DailyStepsEntity)
}
