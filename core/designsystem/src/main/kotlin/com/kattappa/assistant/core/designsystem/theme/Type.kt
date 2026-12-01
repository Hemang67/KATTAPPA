package com.kattappa.assistant.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kattappa.assistant.core.designsystem.R

private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** HUD display face for titles. Hindi/Gujarati glyphs fall back to the system Noto fonts. */
val Orbitron = FontFamily(variable(R.font.orbitron, 400), variable(R.font.orbitron, 600), variable(R.font.orbitron, 700))

/** Heading face (the wordmark font of the Glitch K logo). One weight; every heading weight maps to it so Android never fakes a bold. Latin letters only: other scripts fall back to the system fonts. */
val ZenDots = FontFamily(
    Font(R.font.zendots, FontWeight(400)),
    Font(R.font.zendots, FontWeight(600)),
    Font(R.font.zendots, FontWeight(700)),
)

/** Body face. */
val Exo2 = FontFamily(variable(R.font.exo2, 400), variable(R.font.exo2, 500), variable(R.font.exo2, 600))

/** Soft cyan glow used on HUD titles. */
val CyanGlow = Shadow(color = KattappaColors.cyan.copy(alpha = 0.75f), blurRadius = 18f)

internal val KattappaTypography = Typography(
    displayLarge = TextStyle(fontFamily = ZenDots, fontWeight = FontWeight(700), fontSize = 40.sp, letterSpacing = 3.sp),
    displayMedium = TextStyle(fontFamily = ZenDots, fontWeight = FontWeight(700), fontSize = 32.sp, letterSpacing = 2.sp),
    headlineMedium = TextStyle(fontFamily = ZenDots, fontWeight = FontWeight(700), fontSize = 24.sp, letterSpacing = 2.sp),
    titleLarge = TextStyle(fontFamily = ZenDots, fontWeight = FontWeight(600), fontSize = 20.sp, letterSpacing = 1.5.sp),
    titleMedium = TextStyle(fontFamily = Exo2, fontWeight = FontWeight(600), fontSize = 17.sp),
    bodyLarge = TextStyle(fontFamily = Exo2, fontWeight = FontWeight(400), fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Exo2, fontWeight = FontWeight(400), fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Exo2, fontWeight = FontWeight(600), fontSize = 14.sp, letterSpacing = 1.sp),
    labelMedium = TextStyle(fontFamily = Exo2, fontWeight = FontWeight(500), fontSize = 12.sp, letterSpacing = 3.sp),
)
