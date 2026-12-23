package com.fieldnote.music.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val opticalMono = FontFamily(androidx.compose.ui.text.font.Font(com.fieldnote.music.R.font.jetbrains_mono))
private val opticalSans = FontFamily(androidx.compose.ui.text.font.Font(com.fieldnote.music.R.font.space_grotesk))
val MonoFont get() = if (FieldnoteColors.IsVoid) opticalMono else FontFamily.Monospace
val SansFont get() = if (FieldnoteColors.IsVoid) opticalSans else FontFamily.SansSerif

private val heading: FontFamily get() = when (FieldnoteColors.FrameworkId) {
    "night", "paper", "maximal" -> FontFamily.Serif
    "scope", "alloy" -> MonoFont
    else -> SansFont
}
private val weight get() = when (FieldnoteColors.FrameworkId) {
    "brutal", "construct" -> FontWeight.Black
    "ice" -> FontWeight.Medium
    else -> FontWeight.SemiBold
}

fun fieldnoteTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Light,
        fontSize = 44.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum",
        color = FieldnoteColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = heading,
        fontWeight = weight,
        fontSize = 22.sp,
        color = FieldnoteColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = heading,
        fontWeight = weight,
        fontSize = 15.sp,
        color = FieldnoteColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = SansFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = FieldnoteColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        fontFeatureSettings = "tnum",
        color = FieldnoteColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
        color = FieldnoteColors.TextTertiary
    )
)

val FieldnoteTypography get() = fieldnoteTypography()
