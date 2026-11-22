package com.fieldnote.music.core.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.fieldnote.music.core.prefs.AccentPreset
import com.fieldnote.music.core.prefs.ThemePreset

data class FieldnotePalette(
    val canvasBase: Color,
    val surfaceRaised: Color,
    val surfaceRecessed: Color,
    val neuHighlight: Color,
    val shadowLight: Color,
    val shadowDark: Color,
    val borderHairline: Color,
    val charcoal: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentLime: Color,
    val accentCoral: Color,
    val ledIdle: Color,
    val isDark: Boolean,
    val isWarmAccent: Boolean
)

object FieldnoteColors {
    private var palette by mutableStateOf(buildPalette(ThemePreset.COOL_GRAY, AccentPreset.LIME))

    var hasCustomBg by mutableStateOf(false)
    val OriginalCanvasBase: Color get() = palette.canvasBase
    val CanvasBase: Color get() = if (hasCustomBg) Color.Transparent else palette.canvasBase
    val SurfaceRaised: Color get() = palette.surfaceRaised
    val SurfaceRecessed: Color get() = palette.surfaceRecessed

    val NeuHighlight: Color get() = palette.neuHighlight
    val ShadowLight: Color get() = palette.shadowLight
    val ShadowDark: Color get() = palette.shadowDark
    val BorderHairline: Color get() = palette.borderHairline

    val Charcoal: Color get() = palette.charcoal
    val TextPrimary: Color get() = palette.textPrimary
    val TextSecondary: Color get() = palette.textSecondary
    val TextTertiary: Color get() = palette.textTertiary

    val AccentLime: Color get() = palette.accentLime
    val AccentCoral: Color get() = palette.accentCoral
    val LedIdle: Color get() = palette.ledIdle
    val IsDark: Boolean get() = palette.isDark
    val IsWarmAccent: Boolean get() = palette.isWarmAccent
    var HapticEnabled by mutableStateOf(true)

    // 极光光效色板（冷色 / 暖色自适应）
    val AuroraCyan = Color(0xFF38E8D5)
    val AuroraViolet = Color(0xFF9D7BFF)
    val WarmAmber = Color(0xFFFFB347)
    val WarmLava = Color(0xFFFF5E2B)

    val GlowSecondary: Color get() = if (IsWarmAccent) WarmAmber else AuroraCyan
    val GlowTertiary: Color get() = if (IsWarmAccent) WarmLava else AuroraViolet

    fun apply(theme: ThemePreset, accent: AccentPreset, hapticEnabled: Boolean = true) {
        palette = buildPalette(theme, accent)
        HapticEnabled = hapticEnabled
    }

    private fun buildPalette(theme: ThemePreset, accent: AccentPreset): FieldnotePalette {
        val accentColor = Color(accent.hex)
        val warm = accent == AccentPreset.HERMES_ORANGE || accent == AccentPreset.CORAL
        return when (theme) {
            ThemePreset.COOL_GRAY -> FieldnotePalette(
                canvasBase = Color(0xFFE4E8EC),
                surfaceRaised = Color(0xFFEEF1F5),
                surfaceRecessed = Color(0xFFDCE1E6),
                neuHighlight = Color(0xFFFFFFFF),
                shadowLight = Color(0xFFFFFFFF),
                shadowDark = Color(0xFFC3CBD4),
                borderHairline = Color(0x1F1C1D1F),
                charcoal = Color(0xFF1C1D1F),
                textPrimary = Color(0xFF18191B),
                textSecondary = Color(0xFF525860),
                textTertiary = Color(0xFF878E99),
                accentLime = accentColor,
                accentCoral = Color(0xFFE85D4A),
                ledIdle = Color(0xFFBCC4CE),
                isDark = false,
                isWarmAccent = warm
            )
            ThemePreset.DARK_NEU -> FieldnotePalette(
                canvasBase = Color(0xFF17191C),
                surfaceRaised = Color(0xFF212429),
                surfaceRecessed = Color(0xFF121417),
                neuHighlight = Color(0xFF2C3037),
                shadowLight = Color(0xFFF3F5F8),
                shadowDark = Color(0xFF0A0B0D),
                borderHairline = Color(0x22FFFFFF),
                charcoal = Color(0xFF2E333B),
                textPrimary = Color(0xFFEEF1F6),
                textSecondary = Color(0xFFA0A8B5),
                textTertiary = Color(0xFF6B7380),
                accentLime = accentColor,
                accentCoral = Color(0xFFFF6B5B),
                ledIdle = Color(0xFF474E5A),
                isDark = true,
                isWarmAccent = warm
            )
            ThemePreset.WARM_PAPER -> FieldnotePalette(
                canvasBase = Color(0xFFEAE5DC),
                surfaceRaised = Color(0xFFF5F1E8),
                surfaceRecessed = Color(0xFFE0D9CC),
                neuHighlight = Color(0xFFFFFCF6),
                shadowLight = Color(0xFFFFFCF6),
                shadowDark = Color(0xFFCFC6B7),
                borderHairline = Color(0x1F2A251F),
                charcoal = Color(0xFF262320),
                textPrimary = Color(0xFF231F1B),
                textSecondary = Color(0xFF5F584F),
                textTertiary = Color(0xFF91887C),
                accentLime = accentColor,
                accentCoral = Color(0xFFD95B48),
                ledIdle = Color(0xFFC5BCB0),
                isDark = false,
                isWarmAccent = warm
            )
            ThemePreset.INDUSTRIAL_ORANGE -> FieldnotePalette(
                canvasBase = Color(0xFF363636),
                surfaceRaised = Color(0xFF404040),
                surfaceRecessed = Color(0xFF2B2B2B),
                neuHighlight = Color(0xFF4F4F4F),
                shadowLight = Color(0xFFFFF8F2),
                shadowDark = Color(0xFF202020),
                borderHairline = Color(0x28FC8416),
                charcoal = Color(0xFF242424),
                textPrimary = Color(0xFFF5F3F0),
                textSecondary = Color(0xFFC4BDB5),
                textTertiary = Color(0xFF8E8880),
                accentLime = accentColor,
                accentCoral = Color(0xFFFC8416),
                ledIdle = Color(0xFF5A5A5A),
                isDark = true,
                isWarmAccent = warm
            )
            ThemePreset.GLACIER_ICE -> FieldnotePalette(
                canvasBase = Color(0xFFDDE7EC),
                surfaceRaised = Color(0xFFECF3F6),
                surfaceRecessed = Color(0xFFD0DEE5),
                neuHighlight = Color(0xFFF8FCFE),
                shadowLight = Color(0xFFF8FCFE),
                shadowDark = Color(0xFFB6C8D2),
                borderHairline = Color(0x2200B8D4),
                charcoal = Color(0xFF1A2D36),
                textPrimary = Color(0xFF14242B),
                textSecondary = Color(0xFF4B626E),
                textTertiary = Color(0xFF7B93A0),
                accentLime = accentColor,
                accentCoral = Color(0xFFE06055),
                ledIdle = Color(0xFFB3C5CE),
                isDark = false,
                isWarmAccent = warm
            )
            ThemePreset.DEEP_OBSERVATORY -> FieldnotePalette(
                canvasBase = Color(0xFF0F1722),
                surfaceRaised = Color(0xFF172231),
                surfaceRecessed = Color(0xFF0B111A),
                neuHighlight = Color(0xFF243449),
                shadowLight = Color(0xFFEFF6FC),
                shadowDark = Color(0xFF060A10),
                borderHairline = Color(0x2638E8D5),
                charcoal = Color(0xFF223146),
                textPrimary = Color(0xFFE8F1F8),
                textSecondary = Color(0xFF93A8BE),
                textTertiary = Color(0xFF5D728A),
                accentLime = accentColor,
                accentCoral = Color(0xFFFF6E63),
                ledIdle = Color(0xFF33475E),
                isDark = true,
                isWarmAccent = warm
            )
            ThemePreset.ALPINE_RIVER -> FieldnotePalette(
                canvasBase = Color(0xFF1A2626),
                surfaceRaised = Color(0xFF233333),
                surfaceRecessed = Color(0xFF131D1D),
                neuHighlight = Color(0xFF2F4343),
                shadowLight = Color(0xFFEDF7F5),
                shadowDark = Color(0xFF0C1313),
                borderHairline = Color(0x264DF0B2),
                charcoal = Color(0xFF182A29),
                textPrimary = Color(0xFFEAF2F0),
                textSecondary = Color(0xFF9BB4B0),
                textTertiary = Color(0xFF66807C),
                accentLime = accentColor,
                accentCoral = Color(0xFFEB6B5B),
                ledIdle = Color(0xFF3E5554),
                isDark = true,
                isWarmAccent = warm
            )
        }
    }
}
