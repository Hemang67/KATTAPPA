package com.kattappa.assistant.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.motion.rememberReducedMotion
import com.kattappa.assistant.core.designsystem.theme.ThemeClock
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painterFor

/**
 * Draws a Home theme behind [content]. The animation runs only while the screen is resumed; with animations switched
 * off in Android it draws one still frame and asks for no more.
 */
@Composable
fun ThemedBackground(
    theme: HomeTheme,
    state: CoreState,
    level: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val painter = remember(theme) { painterFor(theme) }
    ThemedBackground(painter, state, level, modifier, content)
}

/** The same, for any painter (this is what the tests drive). */
@Composable
fun ThemedBackground(
    painter: ThemePainter,
    state: CoreState,
    level: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val reduced = rememberReducedMotion()
    val clock = remember { ThemeClock() }
    var tick by remember { mutableLongStateOf(0L) }
    val frame by rememberUpdatedState(ThemeFrame(state, level))
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    if (!reduced) {
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                clock.running = true
                var last = 0L
                try {
                    while (true) {
                        androidx.compose.runtime.withFrameNanos { now ->
                            if (last != 0L) clock.advance((now - last) / NANOS_PER_SECOND)
                            last = now
                            tick = now
                        }
                    }
                } finally {
                    clock.running = false
                }
            }
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                tick // read so every frame redraws
                drawIntoCanvas { c -> painter.draw(c.nativeCanvas, size.width, size.height, if (reduced) 0f else clock.seconds, frame) }
            },
        content = content,
    )
}

private const val NANOS_PER_SECOND = 1_000_000_000f
