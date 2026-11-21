package com.fieldnote.music.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MonoFont = FontFamily.Monospace
val SansFont = FontFamily.SansSerif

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
        fontFamily = SansFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        color = FieldnoteColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = SansFont,
        fontWeight = FontWeight.SemiBold,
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
