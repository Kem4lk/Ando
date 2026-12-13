package com.ando.launcher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ando.launcher.R

@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: Int) = Font(
    resId = R.font.manrope,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Manrope (SIL Open Font License), bundled as one variable font. */
val Manrope = FontFamily(manrope(500), manrope(600), manrope(700), manrope(800))

private fun style(size: Int, weight: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    letterSpacing = tracking.sp,
)

val AndoTypography = Typography(
    headlineLarge = style(34, 800, -0.6),
    headlineSmall = style(22, 800, -0.4),
    titleLarge = style(18, 800, -0.2),
    titleMedium = style(17, 700),
    titleSmall = style(15, 700),
    bodyLarge = style(15, 500),
    bodyMedium = style(14, 500),
    bodySmall = style(13, 500),
    labelLarge = style(13, 700),
    labelMedium = style(12, 700),
    labelSmall = style(11, 600),
)
