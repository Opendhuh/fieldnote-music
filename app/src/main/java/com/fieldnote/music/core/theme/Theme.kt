package com.fieldnote.music.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.fieldnote.music.core.prefs.AppearanceConfig

@Composable
fun FieldnoteTheme(
    appearance: AppearanceConfig = AppearanceConfig(),
    content: @Composable () -> Unit
) {
    FieldnoteColors.apply(appearance.themePreset, appearance.accentPreset, appearance.hapticEnabled)
    val scheme = if (FieldnoteColors.IsDark) {
        darkColorScheme(
            primary = FieldnoteColors.Charcoal,
            onPrimary = FieldnoteColors.ShadowLight,
            background = FieldnoteColors.CanvasBase,
            onBackground = FieldnoteColors.TextPrimary,
            surface = FieldnoteColors.SurfaceRaised,
            onSurface = FieldnoteColors.TextPrimary,
            error = FieldnoteColors.AccentCoral
        )
    } else {
        lightColorScheme(
            primary = FieldnoteColors.Charcoal,
            onPrimary = FieldnoteColors.ShadowLight,
            background = FieldnoteColors.CanvasBase,
            onBackground = FieldnoteColors.TextPrimary,
            surface = FieldnoteColors.SurfaceRaised,
            onSurface = FieldnoteColors.TextPrimary,
            error = FieldnoteColors.AccentCoral
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = fieldnoteTypography(),
        content = content
    )
}
