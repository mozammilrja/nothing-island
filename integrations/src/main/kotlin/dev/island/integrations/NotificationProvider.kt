package dev.island.integrations

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.os.BundleCompat
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.AppRule
import dev.island.data.AppRuleDao
import dev.island.data.SettingsRepository
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.AppFilterMode
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.LiveSource
import dev.island.model.PriorityClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns notifications into island activities: message previews (transient) and, from ongoing
 * notifications, calls, navigation, clock timers and Live Updates (persistent).
 * Notification text is only held in memory while shown; it is never stored or sent anywhere.
 */
@Singleton
class NotificationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val images: ImageStore,
    private val settingsRepo: SettingsRepository,
    private val rulesDao: AppRuleDao,
) : ActivityProvider {
    override val id = "notif"

    private val apps = AppInfo(context, images)
    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var rules: Map<String, AppRule> = emptyMap()
    /**
     * Set by the notification listener: re-reads every active notification. Called when a setting that decides
     * which notifications become island activities changes, so items already posted follow the new setting.
     */
    var requestSnapshot: (() -> Unit)? = null

    /** Current interruption filter, kept up to date by the listener. */
    var interruptionFilter: Int = NotificationManager.INTERRUPTION_FILTER_ALL

    /** Persistent activities per notification key, grouped into sources by type. */
    private val live = LinkedHashMap<String, IslandActivity>()
    private val records = HashMap<String, Record>()
    /** Recently shown message keys and their text, to avoid re-showing silent updates. */
    private val recent = object : LinkedHashMap<String, Int>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > 64
    }

    /** What we need to act on a notification later. */
    private class Record(
        val content: PendingIntent?,
        val actions: Map<String, Notification.Action>,
        val answer: PendingIntent? = null,
        val decline: PendingIntent? = null,
        val hangUp: PendingIntent? = null,
    )

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch {
                settingsRepo.settings.collectLatest { new ->
                    val old = settings
                    settings = new
                    if (old.liveSources != new.liveSources || old.appFilterMode != new.appFilterMode ||
                        old.notificationsEnabled != new.notificationsEnabled) requestSnapshot?.invoke() else publishLive()
                }
            }
            s.launch {
                rulesDao.observe().collectLatest { list ->
                    val changed = rules.isNotEmpty() || list.isNotEmpty()
                    rules = list.associateBy { it.packageName }
                    if (changed) requestSnapshot?.invoke()
                }
            }
        }
    }

    override fun stop() {
        scope?.cancel()
        live.clear(); records.clear()
        publishLive()
        sink = null
    }

    /** Called by the listener with every active notification when it connects. */
    fun onSnapshot(all: List<StatusBarNotification>, ranking: (String) -> Ranking?) {
        live.clear()
        all.forEach { handle(it, ranking(it.key), initial = true) }
        publishLive()
    }

    fun onPosted(sbn: StatusBarNotification, ranking: Ranking?) {
        handle(sbn, ranking, initial = false)
        publishLive()
    }

    fun onRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        records.remove(key)
        val removed = live.remove(key)
        sink?.remove("$id:$key")
        if (removed != null) publishLive()
    }

    // ---------------- classification ----------------

    private fun handle(sbn: StatusBarNotification, ranking: Ranking?, initial: Boolean) {
        // Own notifications (timer alarms) are shown natively; only the user-triggered test alert goes through.
        if (sbn.packageName == context.packageName && sbn.notification.channelId != TEST_CHANNEL) return
        val n = sbn.notification
        val ex = n.extras
        if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return // handled by MediaProvider
        val key = sbn.key

        classifyLive(sbn)?.let { a ->
            // The app filter covers live items too; calls are never filtered out.
            if (a.type == ActivityType.INCOMING_CALL || a.type == ActivityType.ONGOING_CALL || appAllowed(sbn.packageName)) live[key] = a
            else live.remove(key)
            return
        }
        live.remove(key)
        if (initial) return
        if (!settings.notificationsEnabled) return skip(sbn, "notifications off")
        if (sbn.isOngoing) return skip(sbn, "ongoing")
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return skip(sbn, "group summary")
        if (!passesFilters(sbn, ranking)) return

        // Chat apps (WhatsApp, Telegram...) keep one notification per chat and append messages to it: the newest
        // message is what's new, while the plain text fields can stay the same from one message to the next.
        val msgs = BundleCompat.getParcelableArray(ex, Notification.EXTRA_MESSAGES, Bundle::class.java)
        val last = msgs?.let { runCatching { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) }.getOrNull() }?.lastOrNull()
        val group = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)
        val title = ((if (group) ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) else null)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
        val text = when {
            last?.text != null && group && last.senderPerson?.name != null -> "${last.senderPerson?.name}: ${last.text}"
            last?.text != null -> last.text.toString()
            else -> (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        }
        if (title.isBlank() && text.isBlank()) return skip(sbn, "no title or text")
        // Duplicate prevention: the same content re-posted (silent updates) is ignored. A new chat message has a new
        // timestamp, so even "ok" twice in a row shows both times.
        val sig = listOf(title, text, last?.timestamp ?: 0L, msgs?.size ?: 0).hashCode()
        if (recent[key] == sig) return skip(sbn, "same content as before")
        recent[key] = sig
        android.util.Log.i("IslandNotif", "show ${sbn.packageName}")

        val count = if (settings.groupNotifications) (msgs?.size ?: 1).coerceAtLeast(1) else 1
        val actions = buildActions(n)
        records[key] = Record(n.contentIntent, actions.second)
        val privateOnLock = n.visibility != Notification.VISIBILITY_PUBLIC
        sink?.post(
            IslandActivity(
                id = "$id:$key",
                type = ActivityType.NOTIFICATION,
                priority = if (n.category == Notification.CATEGORY_ALARM || ranking?.importance == NotificationManager.IMPORTANCE_HIGH && n.category == Notification.CATEGORY_REMINDER) PriorityClass.CRITICAL_ALERT else PriorityClass.NOTIFICATION,
                persistent = false,
                title = if (settings.showNotificationContent) title.ifBlank { apps.label(sbn.packageName) } else apps.label(sbn.packageName),
                subtitle = if (settings.showNotificationContent) text else "New notification",
                appName = apps.label(sbn.packageName),
                packageName = sbn.packageName,
                iconKey = apps.iconKey(sbn.packageName),
                imageKey = avatarKey(n, key),
                glyph = Glyph.MESSAGE,
                actions = if (settings.notificationActions) actions.first else emptyList(),
                timeoutMs = settings.notificationSeconds * 1000L,
                sensitive = privateOnLock,
                count = count,
                origin = IslandActivity.Origin.NOTIFICATION,
            )
        )
    }

    /** Content-free log line (package + reason only) so a missing notification can be explained. */
    private fun skip(sbn: StatusBarNotification, reason: String) { android.util.Log.i("IslandNotif", "skip ${sbn.packageName}: $reason") }

    private fun appAllowed(pkg: String): Boolean {
        val rule = rules[pkg]
        return when (settings.appFilterMode) {
            // An empty allow list never silences everything: until an app is picked, every app is allowed.
            AppFilterMode.ALLOWLIST -> rule?.allowed == true || rules.values.none { it.allowed }
            AppFilterMode.BLOCKLIST -> rule?.blocked != true
            // The Apps screen is a single on/off list: a switched-off app is out, in any stored mode.
            AppFilterMode.ALL -> rule?.blocked != true
        }
    }

    private fun passesFilters(sbn: StatusBarNotification, ranking: Ranking?): Boolean {
        if (!appAllowed(sbn.packageName)) return false.also { skip(sbn, "app turned off") }
        if (ranking != null) {
            if (ranking.isSuspended) return false.also { skip(sbn, "app suspended") }
            if (settings.skipSilentNotifications && ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return false.also { skip(sbn, "silent (importance ${ranking.importance})") }
            if (settings.respectDnd && interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL && !ranking.matchesInterruptionFilter()) return false.also { skip(sbn, "Do Not Disturb") }
        }
        return true
    }

    /** Quick reply (RemoteInput) first, then the other notification actions, at most three. */
    private fun buildActions(n: Notification): Pair<List<ActivityAction>, Map<String, Notification.Action>> {
        val out = ArrayList<ActivityAction>()
        val map = HashMap<String, Notification.Action>()
        n.actions.orEmpty().forEachIndexed { i, a ->
            val hasInput = a.remoteInputs?.any { it.allowFreeFormInput } == true
            if (hasInput && !settings.quickReply) return@forEachIndexed
            val aid = "n$i"
            map[aid] = a
            out += ActivityAction(aid, a.title?.toString().orEmpty().ifBlank { if (hasInput) "Reply" else "Action" },
                style = if (hasInput) ActionStyle.PRIMARY else ActionStyle.DEFAULT, needsInput = hasInput)
        }
        out.sortByDescending { it.needsInput }
        return out.take(3) to map
    }

    /** The sender's photo (large icon, or the last message's person icon) as a bitmap, for the round avatar. */
    private fun avatarKey(n: Notification, key: String): String? {
        val icon = n.getLargeIcon()
            ?: BundleCompat.getParcelableArray(n.extras, Notification.EXTRA_MESSAGES, Bundle::class.java)
                ?.let { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) }
                ?.lastOrNull()?.senderPerson?.icon
            ?: return null
        val d = runCatching { icon.loadDrawable(context) }.getOrNull() ?: return null
        val size = 128
        val b = (d as? BitmapDrawable)?.bitmap ?: runCatching {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
                val cv = android.graphics.Canvas(bmp); d.setBounds(0, 0, size, size); d.draw(cv)
            }
        }.getOrNull() ?: return null
        val k = "notif-avatar:$key"
        images.putImage(k, b)
        return k
    }

    private fun classifyLive(sbn: StatusBarNotification): IslandActivity? {
        val n = sbn.notification
        val ex = n.extras
        val key = sbn.key
        val pkg = sbn.packageName
        val template = ex.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val callType = ex.getInt(Notification.EXTRA_CALL_TYPE, 0)
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        // ---- Calls (CallStyle or call category) ----
        val isCall = callType != 0 || template.endsWith("CallStyle") || n.category == Notification.CATEGORY_CALL
        if (isCall && settings.callsEnabled) {
            val incoming = callType == Notification.CallStyle.CALL_TYPE_INCOMING || callType == Notification.CallStyle.CALL_TYPE_SCREENING ||
                (callType == 0 && n.fullScreenIntent != null && !sbn.isOngoing)
            if (!incoming && !sbn.isOngoing && callType == 0) return null
            fun byWord(vararg w: String) = n.actions.orEmpty().firstOrNull { a -> w.any { a.title?.toString()?.lowercase()?.contains(it) == true } }?.actionIntent
            val answer = BundleCompat.getParcelable(ex, Notification.EXTRA_ANSWER_INTENT, PendingIntent::class.java) ?: byWord("answer", "accept")
            val decline = BundleCompat.getParcelable(ex, Notification.EXTRA_DECLINE_INTENT, PendingIntent::class.java) ?: byWord("decline", "reject")
            val hangUp = BundleCompat.getParcelable(ex, Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java) ?: byWord("hang up", "end call", "end")
            records[key] = Record(n.contentIntent ?: n.fullScreenIntent, emptyMap(), answer, decline, hangUp)
            val person = BundleCompat.getParcelable(ex, Notification.EXTRA_CALL_PERSON, Person::class.java)
            val avatarKey = person?.icon?.let { ic ->
                runCatching { ic.loadDrawable(context) }.getOrNull()?.let { d ->
                    (d as? BitmapDrawable)?.bitmap?.let { b -> "call-avatar:$key".also { k -> images.putImage(k, b) } }
                }
            }
            val callActions = buildList {
                if (incoming) {
                    if (settings.callControls && decline != null) add(ActivityAction("decline", "Decline", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END))
                    if (settings.callControls && answer != null) add(ActivityAction("answer", "Answer", ActionStyle.ACCEPT, Glyph.PHONE))
                } else if (settings.callControls && hangUp != null) add(ActivityAction("hangup", "End", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END))
            }
            val zero = if (!incoming && n.`when` > 0) SystemClock.elapsedRealtime() - (System.currentTimeMillis() - n.`when`) else null
            return IslandActivity(
                id = "$id:$key",
                type = if (incoming) ActivityType.INCOMING_CALL else ActivityType.ONGOING_CALL,
                priority = if (incoming) PriorityClass.INCOMING_CALL else PriorityClass.ONGOING_CALL,
                persistent = true,
                title = person?.name?.toString() ?: title,
                subtitle = if (settings.showCallerNumber) text else apps.label(pkg),
                appName = apps.label(pkg), packageName = pkg,
                iconKey = apps.iconKey(pkg), imageKey = avatarKey,
                glyph = Glyph.PHONE, accent = IslandActivity.GREEN,
                chrono = zero?.let { Chrono(zeroAtElapsed = it) },
                actions = callActions,
                sensitive = true,
                origin = IslandActivity.Origin.NOTIFICATION,
            )
        }

        if (!sbn.isOngoing) return null
        records[key] = Record(n.contentIntent, n.actions.orEmpty().mapIndexed { i, a -> "n$i" to a }.toMap())
        val actions = n.actions.orEmpty().mapIndexedNotNull { i, a ->
            val label = a.title?.toString().orEmpty()
            if (label.isBlank() || a.remoteInputs != null) null else ActivityAction("n$i", label)
        }.take(3)

        // ---- Navigation ----
        if (n.category == Notification.CATEGORY_NAVIGATION || (pkg in NAV_PACKAGES && n.category !in NOT_NAV_CATEGORIES)) {
            if (!settings.navigationEnabled) return null
            // Some navigation apps (e.g. Google Maps) put the turn text only in a custom layout: read its text views.
            var navTitle = title.ifBlank { ex.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString().orEmpty() }
            var navText = text
            if (navTitle.isBlank()) {
                val lines = remoteViewTexts(n)
                navTitle = lines.getOrNull(0).orEmpty()
                if (navText.isBlank()) navText = lines.drop(1).joinToString(" · ").take(120)
            }
            Log.i(TAG, "nav: pkg=$pkg cat=${n.category} title=${navTitle.isNotBlank()} text=${navText.isNotBlank()} icon=${n.getLargeIcon() != null}")
            if (navTitle.isBlank() && navText.isBlank()) navTitle = "Navigating"
            val arrowKey = n.getLargeIcon()?.let { ic ->
                runCatching { ic.loadDrawable(context) }.getOrNull()?.let { d ->
                    val b = (d as? BitmapDrawable)?.bitmap ?: android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).also { bm ->
                        val c = android.graphics.Canvas(bm); d.setBounds(0, 0, 96, 96); d.draw(c)
                    }
                    "nav-arrow:$key".also { k -> images.putImage(k, b) }
                }
            }
            val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            // Google Maps: title "Head west", sub text "Arrive 9:10 pm". The compact island has room for "9:10 pm";
            // the full line becomes the subtitle when the app gives no other text.
            val eta = sub?.let { shortEta(it) }
            if (navText.isBlank() && sub != null) navText = sub
            return IslandActivity(
                id = "$id:$key", type = ActivityType.NAVIGATION, priority = PriorityClass.NAVIGATION, persistent = true,
                title = navTitle, subtitle = navText, appName = apps.label(pkg), packageName = pkg,
                iconKey = apps.iconKey(pkg), imageKey = arrowKey, glyph = Glyph.NAV_ARROW,
                trailing = eta ?: shortText(ex),
                actions = actions.map { if (STOP_WORDS.containsMatchIn(it.label)) it.copy(style = ActionStyle.DESTRUCTIVE) else it },
                origin = IslandActivity.Origin.NOTIFICATION,
            )
        }

        // ---- Timers from clock apps (Android Live Update MetricStyle, or chronometer notifications) ----
        val metrics = BundleCompat.getParcelableArrayList(ex, EXTRA_METRICS, Bundle::class.java)
        val chronoShown = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val promoted = n.flags and FLAG_PROMOTED_ONGOING != 0 || ex.getBoolean(EXTRA_REQUEST_PROMOTED, false)
        val timerish = !metrics.isNullOrEmpty() || (chronoShown && n.category in TIMER_CATEGORIES)
        if (timerish && LiveSource.CLOCK_APPS in settings.liveSources) {
            var label = title
            var chrono: Chrono? = null
            metrics?.firstOrNull()?.let { m ->
                label = m.getString("label")?.takeIf { it.isNotBlank() } ?: label
                val v = m.getBundle("value")
                if (v != null && v.getInt("_type", -1) == 1) {
                    val cd = v.getBoolean("countDown", false)
                    chrono = if (v.containsKey("zeroElapsedRealtime")) Chrono(zeroAtElapsed = v.getLong("zeroElapsedRealtime"), countDown = cd)
                    else PAUSED_KEYS.firstNotNullOfOrNull { k -> (v.get(k) as? Number)?.toLong() }?.let { Chrono(frozenMs = it, countDown = cd) }
                }
            }
            if (chrono == null && chronoShown) {
                chrono = Chrono(zeroAtElapsed = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - n.`when`),
                    countDown = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false))
            }
            return IslandActivity(
                id = "$id:$key", type = ActivityType.TIMER, priority = PriorityClass.TIMER_COMPLETION, persistent = true,
                title = label.ifBlank { "Timer" }, subtitle = text, appName = apps.label(pkg), packageName = pkg,
                iconKey = apps.iconKey(pkg), glyph = if (chrono?.countDown == false) Glyph.STOPWATCH else Glyph.TIMER,
                accent = IslandActivity.ORANGE, chrono = chrono, trailing = shortText(ex),
                actions = actions.mapIndexed { i, a -> if (i == 0) a.copy(style = ActionStyle.PRIMARY) else a },
                origin = IslandActivity.Origin.NOTIFICATION,
            )
        }

        // ---- Live Updates and progress (deliveries, rides, flights, downloads...) ----
        val progressMax = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val isDownload = progressMax > 0 && !indeterminate
        val wanted = (promoted && LiveSource.LIVE_UPDATES in settings.liveSources) ||
            (isDownload && LiveSource.DOWNLOADS in settings.liveSources)
        if (!wanted) return null
        val progress = if (progressMax > 0) ex.getInt(Notification.EXTRA_PROGRESS, 0).toFloat() / progressMax else null
        return IslandActivity(
            id = "$id:$key", type = ActivityType.LIVE, priority = PriorityClass.BACKGROUND, persistent = true,
            title = title.ifBlank { apps.label(pkg) }, subtitle = text, appName = apps.label(pkg), packageName = pkg,
            iconKey = apps.iconKey(pkg), glyph = if (isDownload && !promoted) Glyph.DOWNLOAD else null,
            trailing = shortText(ex) ?: progress?.let { "${(it * 100).toInt()}%" },
            progress = progress, actions = actions,
            sensitive = n.visibility != Notification.VISIBILITY_PUBLIC,
            origin = IslandActivity.Origin.NOTIFICATION,
        )
    }

    /** Visible text of a notification's custom layout, in layout order (inflated with the public RemoteViews API). */
    private fun remoteViewTexts(n: Notification): List<String> = runCatching {
        @Suppress("DEPRECATION")
        val rv = n.bigContentView ?: n.contentView ?: return emptyList()
        val root = rv.apply(context, FrameLayout(context))
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView) v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        out.distinct()
    }.getOrDefault(emptyList())

    /** "Arrive 9:10 pm" → "9:10 pm"; other wording is kept as it is. */
    private fun shortEta(s: String): String =
        Regex("""^\s*(arrive|arrival|eta)\s*:?\s*""", RegexOption.IGNORE_CASE).replace(s, "").ifBlank { s }

    private fun shortText(ex: Bundle) = ex.getCharSequence(EXTRA_SHORT_CRITICAL_TEXT)?.toString()?.takeIf { it.isNotBlank() }

    private fun publishLive() {
        val s = sink ?: return
        val enabled = live.values.filter {
            when (it.type) {
                ActivityType.INCOMING_CALL, ActivityType.ONGOING_CALL -> settings.callsEnabled
                ActivityType.NAVIGATION -> settings.navigationEnabled
                else -> true
            }
        }
        s.setPersistent("$id-calls", enabled.filter { it.type == ActivityType.INCOMING_CALL || it.type == ActivityType.ONGOING_CALL })
        s.setPersistent("$id-nav", enabled.filter { it.type == ActivityType.NAVIGATION })
        s.setPersistent("$id-live", enabled.filter { it.type == ActivityType.TIMER || it.type == ActivityType.LIVE })
    }

    /** True while an incoming or ongoing call notification is showing. */
    fun hasCallNotification() = live.values.any { it.type == ActivityType.INCOMING_CALL || it.type == ActivityType.ONGOING_CALL }

    // ---------------- actions ----------------

    override fun owns(activityId: String) = activityId.startsWith("$id:")

    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        val key = activityId.removePrefix("$id:")
        val r = records[key] ?: return ActionResult.NotHandled
        val pi: PendingIntent? = when (actionId) {
            "answer" -> r.answer
            "decline" -> r.decline
            "hangup" -> r.hangUp
            else -> null
        }
        if (pi != null) return ActionResult.Launch(pi)
        val a = r.actions[actionId] ?: return ActionResult.NotHandled
        val inputs = a.remoteInputs?.filter { it.allowFreeFormInput }.orEmpty()
        if (inputs.isNotEmpty()) {
            if (input.isNullOrBlank()) return ActionResult.NeedsInput(activityId, actionId, a.title?.toString() ?: "Reply")
            val fill = Intent()
            val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, input) } }
            RemoteInput.addResultsToIntent(a.remoteInputs, fill, results)
            return runCatching { a.actionIntent.send(context, 0, fill); ActionResult.Done }.getOrDefault(ActionResult.NotHandled)
        }
        return a.actionIntent?.let { ActionResult.Launch(it) } ?: ActionResult.NotHandled
    }

    override fun openIntent(activityId: String): PendingIntent? = records[activityId.removePrefix("$id:")]?.content

    companion object {
        const val TEST_CHANNEL = "test"
        private const val TAG = "Island"
        private val NOT_NAV_CATEGORIES = setOf(
            Notification.CATEGORY_SERVICE, Notification.CATEGORY_STATUS, Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_MESSAGE, Notification.CATEGORY_SOCIAL, Notification.CATEGORY_RECOMMENDATION,
        )
        private val STOP_WORDS = Regex("""\b(exit|stop|end|cancel)\b""", RegexOption.IGNORE_CASE)
        val NAV_PACKAGES = setOf(
            "com.google.android.apps.maps", "com.waze", "com.here.app.maps", "net.osmand", "net.osmand.plus",
            "app.organicmaps", "com.mapswithme.maps.pro", "com.sygic.aura", "com.tomtom.gplay.navapp", "ru.yandex.yandexnavi",
        )
        private const val FLAG_PROMOTED_ONGOING = 0x00040000
        private const val EXTRA_METRICS = "android.metrics"
        private const val EXTRA_REQUEST_PROMOTED = "android.requestPromotedOngoing"
        private const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
        private val TIMER_CATEGORIES = setOf(Notification.CATEGORY_ALARM, Notification.CATEGORY_STOPWATCH)
        private val PAUSED_KEYS = listOf("pausedElapsed", "pausedDuration", "elapsed", "duration", "remaining", "value")
    }
}
