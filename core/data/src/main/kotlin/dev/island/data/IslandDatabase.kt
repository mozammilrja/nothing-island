package dev.island.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun fromState(s: TimerState): String = s.name
    @TypeConverter fun toState(s: String): TimerState = runCatching { TimerState.valueOf(s) }.getOrDefault(TimerState.IDLE)
}

@Database(
    entities = [AppRule::class, TimerEntity::class, StopwatchEntity::class, LapEntity::class, CountdownEntity::class, DiagnosticEvent::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class IslandDatabase : RoomDatabase() {
    abstract fun appRules(): AppRuleDao
    abstract fun timers(): TimerDao
    abstract fun stopwatch(): StopwatchDao
    abstract fun countdowns(): CountdownDao
    abstract fun diagnostics(): DiagnosticsDao

    companion object {
        fun build(context: Context): IslandDatabase =
            Room.databaseBuilder(context.applicationContext, IslandDatabase::class.java, "island.db").build()
    }
}
