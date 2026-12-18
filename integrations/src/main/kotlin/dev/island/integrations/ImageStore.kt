package dev.island.integrations

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import dev.island.overlay.ImageSource
import javax.inject.Inject
import javax.inject.Singleton

/** Small in-memory cache of icons and artwork referenced by activities. Nothing is written to disk. */
@Singleton
class ImageStore @Inject constructor() : ImageSource {
    private val icons = LruCache<String, Drawable>(64)
    private val images = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun putIcon(key: String, d: Drawable?) { if (d != null) icons.put(key, d) }
    fun putImage(key: String, b: Bitmap?) { if (b != null) images.put(key, b) }

    override fun icon(key: String): Drawable? = icons.get(key)
    override fun image(key: String): Bitmap? = images.get(key)
}
