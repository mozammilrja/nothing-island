package dev.island

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 4, pad, pad)
            gravity = Gravity.TOP
        }
        root.addView(TextView(this).apply { text = "Island"; textSize = 28f })
        status = TextView(this).apply { textSize = 15f; setPadding(0, pad, 0, pad) }
        root.addView(status)
        fun button(label: String, onClick: () -> Unit) =
            root.addView(Button(this).apply { text = label; setOnClickListener { onClick() } })

        button("Accessibility settings (turn on Island)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        button("Notification access (turn on Island)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val prefs = getSharedPreferences(IslandService.PREFS, MODE_PRIVATE)
        root.addView(Switch(this).apply {
            text = "Hide the pill when nothing is happening"
            isChecked = prefs.getBoolean(IslandService.KEY_HIDE_IDLE, false)
            setPadding(0, pad / 2, 0, pad / 2)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean(IslandService.KEY_HIDE_IDLE, on).apply()
                IslandService.instance?.refresh()
            }
        })
        button("Test: notification") {
            IslandHub.sink?.onNotification(
                NotifInfo(
                    "test", "Island", applicationInfo.loadIcon(packageManager),
                    "Hello from the island", "Tap to open, swipe up to dismiss.", null,
                )
            )
        }
        button("Test: charging") { IslandService.instance?.testCharging() }
        button("Test: two activities (bubble)") {
            val demo = LiveInfo(
                key = "demo", pkg = packageName, kind = LiveKind.LIVE, appName = "Island",
                icon = applicationInfo.loadIcon(packageManager), title = "Order on the way",
                text = "Arriving in 12 min", chronoZero = null, countDown = false, frozenMs = null,
                progress = 0.6f, shortText = "12 min", actions = emptyList(), intent = null,
                answer = null, decline = null, hangUp = null,
            )
            IslandHub.putLive(demo)
            window.decorView.postDelayed({ IslandHub.removeLive("demo") }, 20_000)
            moveTaskToBack(true)
        }
        button("Test: silent mode") { IslandService.instance?.testRinger() }
        button("Test: low battery") { IslandService.instance?.testLowBattery() }
        setContentView(root)
        if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        val a11y = IslandService.instance != null
        val me = ComponentName(this, NotifListener::class.java).flattenToString()
        val listener = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(me) == true
        status.text = "Overlay service: ${if (a11y) "on" else "off"}\nNotification access: ${if (listener) "on" else "off"}"
    }
}
