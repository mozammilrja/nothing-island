package dev.island.data

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun settings(@ApplicationContext c: Context) = SettingsRepository(c)
    @Provides @Singleton fun widgets(@ApplicationContext c: Context) = WidgetRepository(c)
    @Provides @Singleton fun database(@ApplicationContext c: Context) = IslandDatabase.build(c)
    @Provides fun appRules(db: IslandDatabase) = db.appRules()
    @Provides fun timers(db: IslandDatabase) = db.timers()
    @Provides fun stopwatch(db: IslandDatabase) = db.stopwatch()
    @Provides fun countdowns(db: IslandDatabase) = db.countdowns()
    @Provides fun diagnostics(db: IslandDatabase) = db.diagnostics()
    @Provides fun habits(db: IslandDatabase) = db.habits()
    @Provides fun dailySteps(db: IslandDatabase) = db.dailySteps()
    @Provides fun fitnessProfile(db: IslandDatabase) = db.fitnessProfile()
    @Provides fun hourlySteps(db: IslandDatabase) = db.hourlySteps()
    @Provides fun activityDaily(db: IslandDatabase) = db.activityDaily()
    @Provides fun workouts(db: IslandDatabase) = db.workouts()
    @Provides fun strength(db: IslandDatabase) = db.strength()
    @Provides fun nutrition(db: IslandDatabase) = db.nutrition()
    @Provides fun hydration(db: IslandDatabase) = db.hydration()
    @Provides fun sleep(db: IslandDatabase) = db.sleep()
    @Provides fun bodyMetrics(db: IslandDatabase) = db.bodyMetrics()
    @Provides fun wellness(db: IslandDatabase) = db.wellness()
    @Provides fun awards(db: IslandDatabase) = db.awards()
}
