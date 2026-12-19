package dev.island.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun fromState(s: TimerState): String = s.name
    @TypeConverter fun toState(s: String): TimerState = runCatching { TimerState.valueOf(s) }.getOrDefault(TimerState.IDLE)
}

@Database(
    entities = [
        AppRule::class, TimerEntity::class, StopwatchEntity::class, LapEntity::class,
        CountdownEntity::class, DiagnosticEvent::class,
        HabitEntity::class, HabitLogEntity::class, DailyStepsEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class IslandDatabase : RoomDatabase() {
    abstract fun appRules(): AppRuleDao
    abstract fun timers(): TimerDao
    abstract fun stopwatch(): StopwatchDao
    abstract fun countdowns(): CountdownDao
    abstract fun diagnostics(): DiagnosticsDao
    abstract fun habits(): HabitDao
    abstract fun dailySteps(): DailyStepsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `habit_logs` (`habitId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `completed` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `epochDay`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `daily_steps` (`epochDay` INTEGER PRIMARY KEY NOT NULL, `steps` INTEGER NOT NULL, `baselineRaw` REAL NOT NULL, `lastRaw` REAL NOT NULL)")
            }
        }

        fun build(context: Context): IslandDatabase =
            Room.databaseBuilder(context.applicationContext, IslandDatabase::class.java, "island.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
