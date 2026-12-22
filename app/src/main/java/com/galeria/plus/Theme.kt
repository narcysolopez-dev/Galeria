package com.galeria.plus

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val defaults = Typography()

private fun TextStyle.gallery(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = copy(
    fontFamily = FontFamily.Default,
    fontSize = size.sp,
    lineHeight = height.sp,
    fontWeight = weight
)

internal val GalleryTypography = defaults.copy(
    headlineLarge = defaults.headlineLarge.gallery(29, 36),
    headlineMedium = defaults.headlineMedium.gallery(25, 32),
    headlineSmall = defaults.headlineSmall.gallery(21, 28),
    titleLarge = defaults.titleLarge.gallery(20, 26),
    titleMedium = defaults.titleMedium.gallery(15, 22, FontWeight.Medium),
    titleSmall = defaults.titleSmall.gallery(13, 19, FontWeight.Medium),
    bodyLarge = defaults.bodyLarge.gallery(15, 22),
    bodyMedium = defaults.bodyMedium.gallery(14, 20),
    bodySmall = defaults.bodySmall.gallery(12, 17),
    labelLarge = defaults.labelLarge.gallery(14, 20),
    labelMedium = defaults.labelMedium.gallery(12, 17),
    labelSmall = defaults.labelSmall.gallery(11, 16)
)
