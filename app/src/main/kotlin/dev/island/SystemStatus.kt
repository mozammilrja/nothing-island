package dev.island

import android.app.AlarmManager
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat

/** Live checks of everything the island needs, using only public APIs. */
object SystemStatus {
    fun accessibilityEnabled(c: Context): Boolean {
        val am = c.getSystemService(AccessibilityManager::class.java)
        val me = ComponentName(c, IslandAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me } && am.isEnabled
    }

    fun overlayRunning() = IslandAccessibilityService.instance != null

    fun notificationAccess(c: Context) = NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

    fun ignoringBatteryOptimizations(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun granted(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun postNotifications(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun exactAlarms(c: Context) = c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun hasDeviceLock(c: Context) = c.getSystemService(KeyguardManager::class.java).isDeviceSecure
    fun securitySettings() = Intent(Settings.ACTION_SECURITY_SETTINGS)

    fun accessibilitySettings() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    fun accessibilityDetails(c: Context, service: Class<out android.accessibilityservice.AccessibilityService> = IslandAccessibilityService::class.java) =
        Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(c, service).flattenToString())
    fun notificationAccessSettings(c: Context) = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(c, IslandNotificationListener::class.java).flattenToString())
    fun batteryOptimizationRequest(c: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))
    fun appDetails(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
    fun dndSettings() = Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
}

/** Starts a settings screen, falling back to the generic one if the device lacks it. */
fun Context.openSettings(i: Intent, fallback: Intent = SystemStatus.appDetails(this)) {
    runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
