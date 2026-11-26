package com.kattappa.assistant.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/** The approved HUD palette (design spec §10). */
object KattappaColors {
    val bgTop = Color(0xFF03070D)
    val bgBottom = Color(0xFF071426)
    val cyan = Color(0xFF22E4FF)
    val teal = Color(0xFF0A8FA8)
    val text = Color(0xFFDFF8FF)
    val muted = Color(0xFF6FA9B8)
    val warning = Color(0xFFFFB020)
    val panelFill = cyan.copy(alpha = 0.06f)
    val panelStroke = cyan.copy(alpha = 0.45f)
}
