package com.kattappa.assistant.core.designsystem.theme

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.designsystem.theme.painters.DoubleHelixPainter
import com.kattappa.assistant.core.designsystem.theme.painters.HexRadarPainter
import com.kattappa.assistant.core.designsystem.theme.painters.HologramGlobePainter
import com.kattappa.assistant.core.designsystem.theme.painters.NeuralNetPainter
import com.kattappa.assistant.core.designsystem.theme.painters.ReactorCorePainter
import com.kattappa.assistant.core.designsystem.theme.painters.TelemetryPainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.CircuitPulsePainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.DataRainPainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.HexRipplePainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.PlanetHorizonPainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.RadarSweepPainter
import com.kattappa.assistant.core.designsystem.theme.painters.lock.TargetLockPainter
import com.kattappa.assistant.core.designsystem.theme.painters.VoiceRingPainter
import kotlin.math.sin

/** The painter of each Home theme. */
fun painterFor(theme: HomeTheme): ThemePainter = when (theme) {
    HomeTheme.ReactorCore -> ReactorCorePainter
    HomeTheme.HexRadar -> HexRadarPainter
    HomeTheme.NeuralNet -> NeuralNetPainter
    HomeTheme.HologramGlobe -> HologramGlobePainter
    HomeTheme.VoiceRing -> VoiceRingPainter
    HomeTheme.Telemetry -> TelemetryPainter
    HomeTheme.DoubleHelix -> DoubleHelixPainter
}

/** A dark gradient with one breathing circle: enough to see that the host works, replaced theme by theme. */
internal object PlaceholderPainter : ThemePainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val cx = width / 2f
        val cy = height * 0.47f
        val radius = (width.coerceAtLeast(1f) * 0.3f) * (1f + 0.1f * sin(timeSeconds * 3f))
        paint.shader = RadialGradient(cx, cy, radius.coerceAtLeast(1f), 0xFF22E4FF.toInt(), 0xFF03070D.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null
    }
}

/** The painter of each lock-screen theme. */
fun painterFor(theme: LockTheme): ThemePainter = when (theme) {
    LockTheme.RadarSweep -> RadarSweepPainter
    LockTheme.CircuitPulse -> CircuitPulsePainter
    LockTheme.DataRain -> DataRainPainter
    LockTheme.PlanetHorizon -> PlanetHorizonPainter
    LockTheme.HexRipple -> HexRipplePainter
    LockTheme.TargetLock -> TargetLockPainter
}
