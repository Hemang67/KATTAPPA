package com.kattappa.assistant.integration.apps

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gives the picture of an installed app, or null when it cannot be found. */
fun interface AppIconLoader {
    suspend fun icon(packageName: String, activity: String): Bitmap?
}

/** Loads an app's launcher icon from the package manager, off the main thread, and remembers the recent ones. */
class AndroidAppIconLoader(private val context: Context, private val sizePx: Int = 144) : AppIconLoader {
    private val cache = object : LruCache<String, Bitmap>(CACHE_ENTRIES) {}

    override suspend fun icon(packageName: String, activity: String): Bitmap? {
        val key = "$packageName/$activity"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                context.packageManager.getActivityIcon(ComponentName(packageName, activity))
                    .toBitmap(sizePx, sizePx)
                    .also { cache.put(key, it) }
            } catch (_: Exception) {
                null // not installed any more, or an icon that cannot be drawn: the grid shows a blank tile
            }
        }
    }

    private companion object {
        const val CACHE_ENTRIES = 256
    }
}
