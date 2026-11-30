package com.kattappa.assistant.integration.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.view.WindowManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface WallpaperResult {
    data object Done : WallpaperResult
    data class Failed(val reason: String) : WallpaperResult
}

/** Sets or clears KATTAPPA's lock-screen picture. Only ever called when the owner presses a button. */
interface WallpaperService {
    suspend fun apply(): WallpaperResult
    suspend fun remove(): WallpaperResult
}

/** The one place that touches the system's wallpaper, so everything else is tested without it. */
interface WallpaperTarget {
    fun setLockScreen(bitmap: Bitmap)
    fun clearLockScreen()
}

class AndroidWallpaperTarget(context: Context) : WallpaperTarget {
    private val manager = WallpaperManager.getInstance(context)

    override fun setLockScreen(bitmap: Bitmap) {
        manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
    }

    override fun clearLockScreen() {
        manager.clear(WallpaperManager.FLAG_LOCK)
    }
}

/** The phone's current screen size in pixels. */
fun screenSizeOf(context: Context): Pair<Int, Int> {
    val bounds = context.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
    return bounds.width() to bounds.height()
}

/**
 * Draws the artwork at the screen size off the main thread and applies it to the lock screen only. Anything the system
 * refuses (no permission, a locked-down device, out of memory) becomes a sentence the owner can read.
 */
class AndroidWallpaperService(
    private val target: WallpaperTarget,
    private val screenSize: () -> Pair<Int, Int>,
    private val render: (Int, Int) -> Bitmap = HudWallpaperRenderer::render,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : WallpaperService {

    override suspend fun apply(): WallpaperResult = withContext(dispatcher) {
        var bitmap: Bitmap? = null
        try {
            val (w, h) = screenSize()
            bitmap = render(w, h)
            target.setLockScreen(bitmap)
            WallpaperResult.Done
        } catch (e: SecurityException) {
            WallpaperResult.Failed("Android did not allow KATTAPPA to change the lock screen.")
        } catch (e: IOException) {
            WallpaperResult.Failed("The wallpaper could not be saved. Please try again.")
        } catch (e: OutOfMemoryError) {
            WallpaperResult.Failed("There was not enough memory to draw the wallpaper.")
        } catch (e: RuntimeException) {
            WallpaperResult.Failed("This phone would not take the wallpaper.")
        } finally {
            bitmap?.recycle()
        }
    }

    override suspend fun remove(): WallpaperResult = withContext(dispatcher) {
        try {
            target.clearLockScreen()
            WallpaperResult.Done
        } catch (e: SecurityException) {
            WallpaperResult.Failed("Android did not allow KATTAPPA to change the lock screen.")
        } catch (e: IOException) {
            WallpaperResult.Failed("The lock screen could not be reset. Please try again.")
        } catch (e: RuntimeException) {
            WallpaperResult.Failed("This phone has no separate lock-screen picture to remove.")
        }
    }
}
