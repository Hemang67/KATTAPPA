package com.kattappa.assistant.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val HudColorScheme = darkColorScheme(
    primary = KattappaColors.cyan,
    onPrimary = KattappaColors.bgTop,
    secondary = KattappaColors.teal,
    onSecondary = KattappaColors.text,
    background = KattappaColors.bgTop,
    onBackground = KattappaColors.text,
    surface = KattappaColors.bgBottom,
    onSurface = KattappaColors.text,
    onSurfaceVariant = KattappaColors.muted,
    outline = KattappaColors.panelStroke,
    error = KattappaColors.warning,
    onError = KattappaColors.bgTop,
)

/** KATTAPPA is dark-only: the HUD look is the product. */
@Composable
fun KattappaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HudColorScheme, typography = KattappaTypography, content = content)
}
