package dev.island.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors

/** Debug builds only: `adb shell am broadcast -n dev.island/.widgets.DebugEarbuds` shows the earbuds popup preview. */
class DebugEarbuds : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        EntryPointAccessors.fromApplication(context.applicationContext, WidgetDeps::class.java).runtime().bluetooth.preview()
    }
}
