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
    /** Puts a picture on the lock screen; [picture] draws it at the screen size (null: the built-in HUD artwork). */
    suspend fun apply(picture: ((Int, Int) -> Bitmap)? = null): WallpaperResult
    suspend fun remove(): WallpaperResult
}

/** The one place that touches the system's wallpaper, so everything else is tested without it. */
interface WallpaperTarget {
    /** False when the system quietly said no (device policy, an unsupported phone). */
    fun setLockScreen(bitmap: Bitmap): Boolean
    fun clearLockScreen(): Boolean
}

class AndroidWallpaperTarget(context: Context) : WallpaperTarget {
    private val manager = WallpaperManager.getInstance(context)

    private fun allowed() = manager.isWallpaperSupported && manager.isSetWallpaperAllowed

    override fun setLockScreen(bitmap: Bitmap): Boolean {
        if (!allowed()) return false
        return manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK) != 0
    }

    override fun clearLockScreen(): Boolean {
        if (!allowed()) return false
        manager.clear(WallpaperManager.FLAG_LOCK)
        return true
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

    override suspend fun apply(picture: ((Int, Int) -> Bitmap)?): WallpaperResult = withContext(dispatcher) {
        var bitmap: Bitmap? = null
        try {
            val (w, h) = screenSize()
            bitmap = (picture ?: render)(w, h)
            if (target.setLockScreen(bitmap)) WallpaperResult.Done else REFUSED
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
            if (target.clearLockScreen()) WallpaperResult.Done else REFUSED
        } catch (e: SecurityException) {
            WallpaperResult.Failed("Android did not allow KATTAPPA to change the lock screen.")
        } catch (e: IOException) {
            WallpaperResult.Failed("The lock screen could not be reset. Please try again.")
        } catch (e: RuntimeException) {
            WallpaperResult.Failed("This phone has no separate lock-screen picture to remove.")
        }
    }
}

private val REFUSED = WallpaperResult.Failed("Android did not allow KATTAPPA to change the lock screen.")
