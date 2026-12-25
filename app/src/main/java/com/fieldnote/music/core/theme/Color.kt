package com.fieldnote.music.core.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.UiFramework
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
    val accentInk: Color,
    val onAccent: Color,
    val isDark: Boolean,
    val isWarmAccent: Boolean
)

object FieldnoteColors {
    private var palette by mutableStateOf(buildPalette(ThemePreset.GRAPHITE, AccentPreset.GRAPHITE))

    var hasCustomBg by mutableStateOf(false)
    val OriginalCanvasBase: Color get() = palette.canvasBase
    val CanvasBase: Color get() = if (hasCustomBg || IsVoid) Color.Transparent else palette.canvasBase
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

    var Framework by mutableStateOf(UiFramework.GRAPHITE)
        private set
    val IsVoid get() = Framework == UiFramework.VOID_SHARDS
    val IsHex get() = Framework == UiFramework.HEX
    val FrameworkId get() = Framework.id
    var ReduceMotion by mutableStateOf(false)
        private set
    val AccentInk get() = palette.accentInk
    val OnAccent get() = palette.onAccent
    val MotionMs get() = if (ReduceMotion) 0 else Framework.duration

    fun apply(config: AppearanceConfig, reduceMotion: Boolean) {
        Framework = config.framework
        palette = if (IsVoid) buildPalette(Framework.theme, Framework.accent)
            else buildPalette(config.themePreset, config.accentPreset)
        HapticEnabled = config.hapticEnabled
        ReduceMotion = reduceMotion
    }
}

internal fun readableOn(color: Color, background: Color): Color {
    val surface = background.luminance()
    val ink = if (surface > .179f) Color.Black else Color.White
    for (step in 0..16) {
        val test = if (step == 0) color else lerp(color, ink, step / 16f)
        val light = test.luminance()
        if ((maxOf(light, surface) + .05f) / (minOf(light, surface) + .05f) >= 4.5f) return test
    }
    return ink
}

internal fun buildPalette(theme: ThemePreset, accent: AccentPreset): FieldnotePalette {
    val base = Color(theme.previewBgHex)
    val panel = Color(theme.panel)
    val ink = Color(theme.ink)
    val dark = base.luminance() < .179f
    val signal = Color(accent.hex)
    val warm = signal.red > signal.blue
    val softer = if (dark) panel else base
    val stroke = readableOn(signal, softer)
    return FieldnotePalette(
        canvasBase = base,
        surfaceRaised = panel,
        surfaceRecessed = lerp(base, Color.Black, if (dark) .28f else .078f),
        neuHighlight = if (dark) lerp(panel, ink, .034f) else Color.White,
        shadowLight = Color(0xFFFAFBFF),
        shadowDark = if (dark) lerp(base, Color.Black, .62f) else lerp(base, ink, .25f),
        borderHairline = Color(theme.line),
        charcoal = if (dark) Color(0xFF11141B) else ink,
        textPrimary = ink,
        textSecondary = Color(theme.muted),
        textTertiary = readableOn(lerp(Color(theme.muted), base, .18f), softer),
        accentLime = signal,
        accentInk = stroke,
        onAccent = if (signal.luminance() > .179f) Color.Black else Color.White,
        accentCoral = readableOn(if (dark) Color(0xFFFF8778) else Color(0xFFB72B17), softer),
        ledIdle = Color(theme.line),
        isDark = dark,
        isWarmAccent = warm
    )
}
