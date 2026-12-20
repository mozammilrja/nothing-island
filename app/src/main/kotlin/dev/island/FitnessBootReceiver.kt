package dev.island

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/** Resumes hardware step counter baseline & WorkManager sync after reboot or app upgrade. */
class FitnessBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "fitness-boot-sync",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<FitnessStepSyncWorker>().build(),
            )
        }
    }
}
