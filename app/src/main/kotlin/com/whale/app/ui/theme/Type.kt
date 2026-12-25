package com.whale.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import com.whale.app.ui.components.copy

private val BaseTypography = Typography()

internal val WhaleTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(textDirection = TextDirection.Content),
    displayMedium = BaseTypography.displayMedium.copy(textDirection = TextDirection.Content),
    displaySmall = BaseTypography.displaySmall.copy(textDirection = TextDirection.Content),
    headlineLarge = BaseTypography.headlineLarge.copy(textDirection = TextDirection.Content),
    headlineMedium = BaseTypography.headlineMedium.copy(textDirection = TextDirection.Content),
    headlineSmall = BaseTypography.headlineSmall.copy(textDirection = TextDirection.Content),
    titleLarge = BaseTypography.titleLarge.copy(textDirection = TextDirection.Content),
    titleMedium = BaseTypography.titleMedium.copy(textDirection = TextDirection.Content),
    titleSmall = BaseTypography.titleSmall.copy(textDirection = TextDirection.Content),
    bodyLarge = BaseTypography.bodyLarge.copy(
        lineBreak = LineBreak.Paragraph,
        textDirection = TextDirection.Content,
    ),
    bodyMedium = BaseTypography.bodyMedium.copy(
        lineBreak = LineBreak.Paragraph,
        textDirection = TextDirection.Content,
    ),
    bodySmall = BaseTypography.bodySmall.copy(
        lineBreak = LineBreak.Paragraph,
        textDirection = TextDirection.Content,
    ),
    labelLarge = BaseTypography.labelLarge.copy(textDirection = TextDirection.Content),
    labelMedium = BaseTypography.labelMedium.copy(textDirection = TextDirection.Content),
    labelSmall = BaseTypography.labelSmall.copy(textDirection = TextDirection.Content),
)
