package dev.island.integrations

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/** Looks up app labels and icons (cached by [ImageStore] under "app:<package>"). */
class AppInfo(private val context: Context, private val images: ImageStore) {
    private val labels = HashMap<String, String>()

    fun label(pkg: String): String = labels.getOrPut(pkg) {
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    /** Returns the icon key for [pkg], loading the icon on first use. */
    fun iconKey(pkg: String): String {
        val key = "app:$pkg"
        if (images.icon(key) == null) {
            val d: Drawable? = runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()
            images.putIcon(key, d)
        }
        return key
    }

    fun isInstalled(pkg: String) = runCatching { context.packageManager.getPackageInfo(pkg, 0); true }
        .getOrElse { it !is PackageManager.NameNotFoundException && false }
}
