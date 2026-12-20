package dev.island

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.HiltAndroidApp
import dev.island.data.DiagnosticsDao
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.model.WidgetCategory
import dev.island.widgets.WidgetUpdater
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@HiltAndroidApp
class IslandApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var trackerEngine: FitnessTrackerEngine

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        WidgetUpdater.start(this)
        trackerEngine.onStepsSynced = { WidgetUpdater.updateFitnessDisplay(this) }
        trackerEngine.startMonitoring()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "fitness-step-sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FitnessStepSyncWorker>(15, TimeUnit.MINUTES).build(),
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "diagnostics-prune", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DiagnosticsPruneWorker>(1, TimeUnit.DAYS).build(),
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "update-check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(3, TimeUnit.HOURS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build(),
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "widget-refresh", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<dev.island.widgets.WidgetRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build(),
        )
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetUpdater.onConfigurationChanged(newConfig)
    }
}

/** Every few hours: if auto-update is on and GitHub has a newer build, download and install it. */
@HiltWorker
class UpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: dev.island.data.SettingsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!settings.settings.first().autoUpdate) return Result.success()
        val release = Updater.check(applicationContext) ?: return Result.success()
        Updater.downloadAndInstall(applicationContext, release)
        return Result.success()
    }
}

/** Deletes diagnostic events older than a week. */
@HiltWorker
class DiagnosticsPruneWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: DiagnosticsDao,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        dao.pruneBefore(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7))
        return Result.success()
    }
}

/**
 * Periodically samples hardware TYPE_STEP_COUNTER and updates Fitness Summary + Home widgets
 * even when the user never opens the Fitness app UI (mirroring iPhone background step tracking).
 */
@HiltWorker
class FitnessStepSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val trackerEngine: FitnessTrackerEngine,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        trackerEngine.startMonitoring()
        trackerEngine.syncTodayFromSensors()
        WidgetUpdater.updateCategory(applicationContext, WidgetCategory.FITNESS)
        return Result.success()
    }
}
