package dev.island

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.island.data.AppRule
import dev.island.data.AppRuleDao
import dev.island.data.CountdownDao
import dev.island.data.CountdownEntity
import dev.island.data.DiagnosticsDao
import dev.island.data.SettingsRepository
import dev.island.model.IslandSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Live permission and service status shown across the setup and troubleshooting screens. */
data class SetupStatus(
    val accessibility: Boolean = false,
    val overlayRunning: Boolean = false,
    val notificationAccess: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val postNotifications: Boolean = false,
    val exactAlarms: Boolean = false,
    val bluetooth: Boolean = false,
    val phone: Boolean = false,
    val answerCalls: Boolean = false,
    val calendar: Boolean = false,
    val physicalActivity: Boolean = false,
    val notificationListenerConnected: Boolean = false,
) {
    val essentialsReady get() = accessibility && notificationAccess
}

data class InstalledApp(val packageName: String, val label: String)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val app: Application,
    private val settingsRepo: SettingsRepository,
    private val rulesDao: AppRuleDao,
    private val countdownDao: CountdownDao,
    private val diagnosticsDao: DiagnosticsDao,
    val runtime: IslandRuntime,
    val images: dev.island.integrations.ImageStore,
) : AndroidViewModel(app) {
    /** Null until the first value is read, so the UI can wait instead of flashing defaults. */
    val settings: StateFlow<IslandSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val rules = rulesDao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val countdowns = countdownDao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val diagnostics = diagnosticsDao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _status = MutableStateFlow(SetupStatus())
    val status: StateFlow<SetupStatus> = _status.asStateFlow()

    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps: StateFlow<List<InstalledApp>?> = _apps.asStateFlow()

    fun refreshStatus() {
        val c = app
        _status.value = SetupStatus(
            accessibility = SystemStatus.accessibilityEnabled(c),
            overlayRunning = SystemStatus.overlayRunning(),
            notificationAccess = SystemStatus.notificationAccess(c),
            batteryUnrestricted = SystemStatus.ignoringBatteryOptimizations(c),
            postNotifications = SystemStatus.postNotifications(c),
            exactAlarms = SystemStatus.exactAlarms(c),
            bluetooth = SystemStatus.granted(c, android.Manifest.permission.BLUETOOTH_CONNECT),
            phone = SystemStatus.granted(c, android.Manifest.permission.READ_PHONE_STATE),
            answerCalls = SystemStatus.granted(c, android.Manifest.permission.ANSWER_PHONE_CALLS),
            calendar = SystemStatus.granted(c, android.Manifest.permission.READ_CALENDAR),
            physicalActivity = SystemStatus.granted(c, android.Manifest.permission.ACTIVITY_RECOGNITION),
            notificationListenerConnected = IslandNotificationListener.instance != null,
        )
        runtime.checkHealth()
    }

    /** Re-registers providers whose permission may just have been granted. */
    fun onPermissionsChanged() {
        refreshStatus()
        if (runtime.running.value) {
            runCatching { runtime.bluetooth.register() }
            runCatching { runtime.telecom.register() }
            runCatching { runtime.calendar.reload() }
        }
    }

    fun update(f: (IslandSettings) -> IslandSettings) = viewModelScope.launch { settingsRepo.update(f) }
    fun reset() = viewModelScope.launch { settingsRepo.reset() }

    /** Writes a settings backup to [uri] (picked by the user); calls [done] with an error message or null. */
    fun exportSettings(uri: android.net.Uri, done: (String?) -> Unit) = viewModelScope.launch {
        val r = runCatching {
            val text = settingsRepo.exportBackup()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            }
        }
        done(r.exceptionOrNull()?.let { it.message ?: "Couldn't write the file" })
    }

    /** Reads a settings backup from [uri]; a file that isn't a backup leaves settings untouched. */
    fun importSettings(uri: android.net.Uri, done: (String?) -> Unit) = viewModelScope.launch {
        val r = runCatching {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                app.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            }
            require(text.length < 256 * 1024) { "File is too large to be a settings backup" }
            settingsRepo.importBackup(text).getOrThrow()
        }
        done(r.exceptionOrNull()?.let { it.message ?: "Couldn't read the file" })
    }

    fun loadApps() {
        if (_apps.value != null) return
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) {
                val pm = app.packageManager
                val launcher = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(launcher, 0)
                    .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                    .distinctBy { it.packageName }
                    .filter { it.packageName != app.packageName }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    fun setRule(pkg: String, allowed: Boolean? = null, blocked: Boolean? = null) = viewModelScope.launch {
        val cur = rules.value.firstOrNull { it.packageName == pkg } ?: AppRule(pkg)
        rulesDao.upsert(cur.copy(allowed = allowed ?: cur.allowed, blocked = blocked ?: cur.blocked))
    }

    fun clearRules() = viewModelScope.launch { rulesDao.clear() }

    /** Turns many apps off (or back on) in one go, e.g. "Turn all off" on the Apps screen. */
    fun setBlocked(pkgs: Collection<String>, blocked: Boolean) = viewModelScope.launch {
        val byPkg = rules.value.associateBy { it.packageName }
        rulesDao.upsertAll(pkgs.map { (byPkg[it] ?: AppRule(it)).copy(blocked = blocked) })
    }

    fun addCountdown(title: String, at: Long) = viewModelScope.launch { countdownDao.insert(CountdownEntity(title = title, targetWall = at)) }
    fun updateCountdown(c: CountdownEntity) = viewModelScope.launch { countdownDao.upsert(c) }
    fun deleteCountdown(c: CountdownEntity) = viewModelScope.launch { countdownDao.delete(c) }
    fun clearDiagnostics() = viewModelScope.launch { diagnosticsDao.clear() }
}
