package dev.island

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Self-update from the project's GitHub releases.
 *
 * Every push to main is built by GitHub Actions and published as a release tagged `build-<N>`, where N is the
 * commit count (the same number this APK was built with as its versionCode). The app asks the public GitHub API
 * for the latest release; when N is higher it downloads the APK and hands it to Android's PackageInstaller.
 * Android decides whether the user has to confirm: the first update always asks, later ones usually install
 * silently because this app is then the installer of record. No account, token or tracking: one anonymous GET.
 */
object Updater {
    private const val TAG = "IslandUpdate"
    private const val CHANNEL = "updates"
    private const val NOTIF_ID = 7301
    const val ACTION_INSTALL_RESULT = "dev.island.UPDATE_INSTALL_RESULT"

    data class Release(val build: Int, val name: String, val notes: String, val apkUrl: String)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val percent: Int) : State
        data class Installing(val release: Release) : State
        data class Failed(val reason: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    fun currentBuild(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /** Asks GitHub for the newest release. Returns it only when it is newer than the installed build. */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        _state.value = State.Checking
        runCatching {
            val conn = (URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "island-updater")
            }
            try {
                if (conn.responseCode == 404) return@runCatching null // no release yet
                check(conn.responseCode == 200) { "GitHub answered ${conn.responseCode}" }
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val build = json.getString("tag_name").removePrefix("build-").toIntOrNull() ?: return@runCatching null
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@runCatching null
                Release(build, json.optString("name", "Build $build"), json.optString("body", ""), apk.getString("browser_download_url"))
            } finally { conn.disconnect() }
        }.fold(
            onSuccess = { r ->
                val newer = r?.takeIf { it.build > currentBuild(context) }
                _state.value = if (newer != null) State.Available(newer) else State.UpToDate
                newer
            },
            onFailure = { Log.i(TAG, "check failed: ${it.javaClass.simpleName}"); _state.value = State.Failed("Couldn't reach GitHub"); null },
        )
    }

    /** Android requires the "Install unknown apps" permission for this app before it can install anything. */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Downloads the release APK and starts the install. Progress is published through [state]. */
    suspend fun downloadAndInstall(context: Context, release: Release): Boolean = withContext(Dispatchers.IO) {
        if (!canInstall(context)) {
            _state.value = State.Failed("Allow \"Install unknown apps\" for this app first")
            notify(context, "Update ready: build ${release.build}", "Tap to allow updates from this app",
                PendingIntent.getActivity(context, 1, installPermissionIntent(context), PendingIntent.FLAG_IMMUTABLE))
            return@withContext false
        }
        runCatching {
            val file = File(context.cacheDir, "update.apk")
            _state.value = State.Downloading(release, 0)
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
                setRequestProperty("User-Agent", "island-updater")
            }
            try {
                check(conn.responseCode == 200) { "download ${conn.responseCode}" }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024); var done = 0L; var last = -1
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else 0
                            if (pct != last) { last = pct; _state.value = State.Downloading(release, pct) }
                        }
                    }
                }
            } finally { conn.disconnect() }

            _state.value = State.Installing(release)
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                file.inputStream().use { input -> session.openWrite("base.apk", 0, file.length()).use { input.copyTo(it); session.fsync(it) } }
                val result = PendingIntent.getBroadcast(context, id,
                    Intent(context, UpdateResultReceiver::class.java).setAction(ACTION_INSTALL_RESULT).putExtra("build", release.build),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                session.commit(result.intentSender)
            }
            Log.i(TAG, "install session committed for build ${release.build}")
            true
        }.getOrElse {
            Log.i(TAG, "update failed: ${it.javaClass.simpleName}")
            _state.value = State.Failed("Download failed, try again")
            false
        }
    }

    internal fun notify(context: Context, title: String, text: String, tap: PendingIntent?) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(NOTIF_ID, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(tap).setAutoCancel(true).build())
    }

    internal fun setFailed(reason: String) { _state.value = State.Failed(reason) }
}

/** Receives the PackageInstaller result: asks the user to confirm when Android requires it, reports failures. */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val build = intent.getIntExtra("build", 0)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // Starting an activity from the background is blocked, so the confirmation goes through a notification.
                runCatching { context.startActivity(confirm) }.onFailure {
                    Updater.notify(context, "Update ready: build $build", "Tap to install",
                        PendingIntent.getActivity(context, 2, confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Log.i("IslandUpdate", "updated to build $build")
            else -> {
                Log.i("IslandUpdate", "install failed status=${intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)}")
                Updater.setFailed("Install failed")
            }
        }
    }
}

/** Shows "Updated" once after a new build starts for the first time. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Updater.notify(context, "Nothing Island updated", "Now on build ${Updater.currentBuild(context)}",
            PendingIntent.getActivity(context, 3, context.packageManager.getLaunchIntentForPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE))
    }
}
