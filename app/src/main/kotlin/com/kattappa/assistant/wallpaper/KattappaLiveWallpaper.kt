package com.kattappa.assistant.wallpaper

import android.os.PowerManager
import android.provider.Settings
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.ThemeClock
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.painterFor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LiveWallpaperAccess {
    fun settings(): SettingsRepository
}

/** When the wallpaper animates and how fast; kept apart from the engine so it can be tested. */
object LiveWallpaperPolicy {
    /** About 30 frames a second: smooth enough for a background and gentle on the battery. */
    const val FRAME_INTERVAL_NANOS = 33_000_000L

    /** Only while it can be seen, and not in battery saver or when the owner turned animations off. */
    fun shouldAnimate(visible: Boolean, powerSave: Boolean, animationsOff: Boolean): Boolean =
        visible && !powerSave && !animationsOff

    fun frameDue(lastFrameNanos: Long, nowNanos: Long): Boolean =
        lastFrameNanos == 0L || nowNanos - lastFrameNanos >= FRAME_INTERVAL_NANOS
}

/**
 * KATTAPPA's animated lock-screen wallpaper: the lock theme the owner picked in Settings, drawn by the same painters
 * as Home. It follows the choice live, stops drawing while hidden, and draws a still frame in battery saver.
 */
class KattappaLiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = ThemeEngine()

    private inner class ThemeEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val clock = ThemeClock().apply { running = true }
        private val choreographer = Choreographer.getInstance()
        private val frame = ThemeFrame(CoreState.Idle, 0f)
        private var theme: LockTheme = LockTheme.RadarSweep
        private var width = 0
        private var height = 0
        private var visible = false
        private var lastFrameNanos = 0L
        private var scheduled = false

        private val callback = Choreographer.FrameCallback { now ->
            scheduled = false
            if (LiveWallpaperPolicy.frameDue(lastFrameNanos, now)) {
                if (lastFrameNanos != 0L) clock.advance((now - lastFrameNanos) / NANOS_PER_SECOND)
                lastFrameNanos = now
                draw()
            }
            scheduleNext()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            val settings = EntryPointAccessors.fromApplication(applicationContext, LiveWallpaperAccess::class.java).settings()
            scope.launch {
                settings.settings.map { it.lockTheme }.distinctUntilChanged().collect {
                    theme = it
                    draw()
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            draw()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                lastFrameNanos = 0L
                draw()
                scheduleNext()
            } else {
                choreographer.removeFrameCallback(callback)
                scheduled = false
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            choreographer.removeFrameCallback(callback)
            scheduled = false
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            choreographer.removeFrameCallback(callback)
            scope.cancel()
            super.onDestroy()
        }

        private fun scheduleNext() {
            if (scheduled || !LiveWallpaperPolicy.shouldAnimate(visible, powerSave(), animationsOff())) return
            scheduled = true
            choreographer.postFrameCallback(callback)
        }

        private fun powerSave() = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

        private fun animationsOff() =
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

        private fun draw() {
            if (width <= 0 || height <= 0) return
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                painterFor(theme).draw(canvas, width.toFloat(), height.toFloat(), clock.seconds, frame)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000f
    }
}
