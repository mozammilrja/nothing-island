package dev.island.fitness.workout

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

internal fun Context.workoutServiceType(wantsGps: Boolean, sdk: Int = Build.VERSION.SDK_INT): Int? {
    val canTrackRoute = wantsGps &&
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
        getSystemService(LocationManager::class.java)?.isLocationEnabled == true
    val locationType = if (canTrackRoute) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
    // Before Android 14 an indoor workout can use an untyped service.
    if (sdk < 34) return locationType
    val canTrackActivity = checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    val healthType = if (canTrackActivity) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
    return (locationType or healthType).takeIf { it != 0 }
}

class WorkoutTrackingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Active Workout"
        val wantsGps = intent?.getBooleanExtra(EXTRA_GPS, false) == true
        // Grants can change between requesting the service and Android delivering the intent.
        val type = workoutServiceType(wantsGps) ?: run {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Workout Tracking", NotificationManager.IMPORTANCE_LOW),
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText("Recording live workout telemetry")
            .setOngoing(true)
            .setSilent(true)
            .build()

        runCatching { ServiceCompat.startForeground(this, NOTIF_ID, notif, type) }
            .onFailure { stopSelf(startId) }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_GPS = "gps"
        private const val CHANNEL_ID = "fitness_workout"
        private const val NOTIF_ID = 4102
    }
}
