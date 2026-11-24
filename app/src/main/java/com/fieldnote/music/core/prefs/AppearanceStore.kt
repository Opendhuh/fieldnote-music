package com.fieldnote.music.core.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemePreset(
    val label: String,
    val tag: String,
    val previewBgHex: Long,
    val previewAccentHex: Long
) {
    COOL_GRAY(label = "冷灰仪表", tag = "COOL GRAY", previewBgHex = 0xFFE6EAEF, previewAccentHex = 0xFF1E2229),
    DARK_NEU(label = "暗夜控制台", tag = "DARK NEU", previewBgHex = 0xFF1C1F26, previewAccentHex = 0xFF3A4150),
    WARM_PAPER(label = "暖纸手账", tag = "WARM PAPER", previewBgHex = 0xFFF4EFE6, previewAccentHex = 0xFF8C7A6B),
    INDUSTRIAL_ORANGE(label = "工业灰橙", tag = "HERMES GRAY", previewBgHex = 0xFFD5D7DB, previewAccentHex = 0xFFFC8416),
    GLACIER_ICE(label = "冰川白", tag = "GLACIER ICE", previewBgHex = 0xFFF2F7FA, previewAccentHex = 0xFF00C8E0),
    DEEP_OBSERVATORY(label = "深海星空", tag = "OBSERVATORY", previewBgHex = 0xFF101B2D, previewAccentHex = 0xFF2D6CDF),
    ALPINE_RIVER(label = "翡翠溪流", tag = "ALPINE RIVER", previewBgHex = 0xFFE4F0EC, previewAccentHex = 0xFF4DF0B2)
}

enum class AccentPreset(val label: String, val hex: Long) {
    LIME("酸橙绿", 0xFFD4F542),
    CYAN("极光青", 0xFF38E8D5),
    CORAL("珊瑚红", 0xFFE85D4A),
    VIOLET("星云紫", 0xFF9D7BFF),
    HERMES_ORANGE("爱马仕橙", 0xFFFC8416),
    GLACIER_CYAN("冰川青", 0xFF00C8E0),
    MINT_FLUOR("荧光薄荷", 0xFF4DF0B2),
    DEEP_BLUE("深空电蓝", 0xFF4D8DFF)
}

enum class FrameStyle(val label: String) {
    NEU_WHITE("纯白新拟物"),
    BRUSHED_SILVER("拉丝银金属"),
    ANODIZED_BLACK("阳极氧化黑"),
    NEON_GLOW("霓虹微光框"),
    FROSTED_ICE("磨砂冰晶玻璃"),
    TITANIUM_GRAY("钛合金枪灰")
}

enum class ProgressStyle(val label: String) {
    WAVEFORM("经典声波柱"),
    PULSE_ENERGY("脉冲能量条"),
    AURORA_LIQUID("极光粒子液态"),
    CALIPER("精密游标卡尺"),
    OSCILLOSCOPE("示波器脉冲"),
    STAR_TRAIL("星轨点阵条")
}

enum class LyricBgStyle(val label: String) {
    DOT_MATRIX("点阵手账纸"),
    GRID_PAPER("工程方格纸"),
    SCANLINES("硬件扫描线"),
    CLEAN("纯净无纹"),
    TOPO_CONTOUR("地形等高线"),
    STAR_CROSSHAIR("星图十字标")
}

enum class CoverStyle(val label: String) {
    SQUARE_CASE("方正专辑盒"),
    VINYL_RECORD("旋转黑胶碟"),
    CASSETTE_DECK("复古磁带舱"),
    TRANSPARENT_CD("透明 CD 机"),
    FIELD_POLAROID("考察相纸")
}

data class AppearanceConfig(
    val themePreset: ThemePreset = ThemePreset.COOL_GRAY,
    val accentPreset: AccentPreset = AccentPreset.LIME,
    val frameStyle: FrameStyle = FrameStyle.NEU_WHITE,
    val progressStyle: ProgressStyle = ProgressStyle.WAVEFORM,
    val lyricBgStyle: LyricBgStyle = LyricBgStyle.DOT_MATRIX,
    val coverStyle: CoverStyle = CoverStyle.SQUARE_CASE,
    val autoFallbackToBili: Boolean = true,
    val hapticEnabled: Boolean = true,
    val showSplashScreen: Boolean = true,
    val customBgPath: String? = null,
    val customBgBlur: Float = 16f,
    val customBgDim: Float = 0.45f,
    val asciiImagePath: String? = null
)

class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("fieldnote_appearance", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<AppearanceConfig> = _config.asStateFlow()

    private fun <T : Enum<T>> readEnum(key: String, default: T, values: List<T>): T {
        val raw = prefs.getString(key, null) ?: return default
        return values.firstOrNull { it.name == raw } ?: default
    }

    private fun load(): AppearanceConfig = AppearanceConfig(
        themePreset = readEnum("themePreset", ThemePreset.COOL_GRAY, ThemePreset.entries),
        accentPreset = readEnum("accentPreset", AccentPreset.LIME, AccentPreset.entries),
        frameStyle = readEnum("frameStyle", FrameStyle.NEU_WHITE, FrameStyle.entries),
        progressStyle = readEnum("progressStyle", ProgressStyle.WAVEFORM, ProgressStyle.entries),
        lyricBgStyle = readEnum("lyricBgStyle", LyricBgStyle.DOT_MATRIX, LyricBgStyle.entries),
        coverStyle = readEnum("coverStyle", CoverStyle.SQUARE_CASE, CoverStyle.entries),
        autoFallbackToBili = prefs.getBoolean("autoFallbackToBili", true),
        hapticEnabled = prefs.getBoolean("hapticEnabled", true),
        showSplashScreen = prefs.getBoolean("showSplashScreen", true),
        customBgPath = prefs.getString("customBgPath", null),
        customBgBlur = prefs.getFloat("customBgBlur", 16f),
        customBgDim = prefs.getFloat("customBgDim", 0.45f),
        asciiImagePath = prefs.getString("asciiImagePath", null)
    )

    fun update(transform: (AppearanceConfig) -> AppearanceConfig) {
        val next = transform(_config.value)
        _config.value = next
        prefs.edit()
            .putString("themePreset", next.themePreset.name)
            .putString("accentPreset", next.accentPreset.name)
            .putString("frameStyle", next.frameStyle.name)
            .putString("progressStyle", next.progressStyle.name)
            .putString("lyricBgStyle", next.lyricBgStyle.name)
            .putString("coverStyle", next.coverStyle.name)
            .putBoolean("autoFallbackToBili", next.autoFallbackToBili)
            .putBoolean("hapticEnabled", next.hapticEnabled)
            .putBoolean("showSplashScreen", next.showSplashScreen)
            .putString("customBgPath", next.customBgPath)
            .putFloat("customBgBlur", next.customBgBlur)
            .putFloat("customBgDim", next.customBgDim)
            .putString("asciiImagePath", next.asciiImagePath)
            .apply()
    }
}