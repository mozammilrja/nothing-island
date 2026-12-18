package dev.island.integrations

import android.app.PendingIntent
import dev.island.model.IslandActivity

/** Where providers publish activities. Implemented by the overlay host on the main thread. */
interface ActivitySink {
    /** Replaces all persistent activities from [source]. */
    fun setPersistent(source: String, activities: List<IslandActivity>)
    /** Shows a one-off activity (notification preview, charging, ringer change...). */
    fun post(activity: IslandActivity)
    fun remove(id: String)
}

/** Result of pressing an action on an activity. */
sealed interface ActionResult {
    data object Done : ActionResult
    data object NotHandled : ActionResult
    /** The action needs a screen (e.g. quick reply input). */
    data class NeedsInput(val activityId: String, val actionId: String, val label: String) : ActionResult
    /** Launch this intent with background-activity-start allowed. */
    data class Launch(val intent: PendingIntent) : ActionResult
}

/**
 * A source of island activities. Each provider owns ids prefixed with "<id>:" so the host can route
 * actions back to the right provider. Providers must only use public Android APIs.
 */
interface ActivityProvider {
    val id: String
    fun start(sink: ActivitySink)
    fun stop()
    /** Handles an action button or media control. [input] carries quick-reply text. */
    fun onAction(activityId: String, actionId: String, input: String? = null): ActionResult = ActionResult.NotHandled
    /** What a tap on the activity opens, if anything. */
    fun openIntent(activityId: String): PendingIntent? = null

    fun owns(activityId: String) = activityId.startsWith("$id:")
}
