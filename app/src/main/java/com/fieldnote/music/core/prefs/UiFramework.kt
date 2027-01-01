package com.fieldnote.music.core.prefs

enum class ThemePreset(
    val label: String,
    val tag: String,
    val previewBgHex: Long,
    val previewAccentHex: Long,
    val panel: Long,
    val ink: Long,
    val muted: Long,
    val line: Long
) {
    GRAPHITE("石墨工业", "GRAPHITE", 0xFF141516, 0xFFFF6728,
        0xFF222426, 0xFFF6F3EB, 0xFFBFC0BB, 0xFF494A49),
    COOL_GRAY("冷灰仪表", "PORCELAIN", 0xFFE8EDF3, 0xFF1558B0,
        0xFFE8EDF3, 0xFF212D43, 0xFF4B5A70, 0xFFB7C2D2),
    DARK_NEU("暗夜控制台", "NIGHT DECK", 0xFF20242D, 0xFFE2F878,
        0xFF262B36, 0xFFF0F3FA, 0xFFB4BDCC, 0xFF434B58),
    WARM_PAPER("暖纸手账", "MARGIN", 0xFFF6F0E3, 0xFF984127,
        0xFFFFFAF0, 0xFF302820, 0xFF665947, 0xFFCBBDA6),
    INDUSTRIAL_ORANGE("工业灰橙", "ALLOY", 0xFFDBDEE0, 0xFFA63802,
        0xFFEBEDEF, 0xFF191C21, 0xFF414B52, 0xFF899097),
    GLACIER_ICE("冰川实验室", "GLACIER", 0xFFEFF7FB, 0xFF006888,
        0xFFFAFEFF, 0xFF10354C, 0xFF395B72, 0xFFAAC9D9),
    DEEP_OBSERVATORY("深空天文台", "OBSERVATORY", 0xFF101B30, 0xFF8DDBFF,
        0xFF172746, 0xFFEAF4FF, 0xFFB3C5E1, 0xFF395271),
    ALPINE_RIVER("复古示波器", "SCOPE", 0xFF111E1B, 0xFF82F3AF,
        0xFF1A3029, 0xFFD7FFDF, 0xFFA5C8B6, 0xFF355245),
    CONSTRUCT("红楔", "VECTOR", 0xFFF3ECD8, 0xFFB72B17,
        0xFFFFF8E5, 0xFF191917, 0xFF524B3F, 0xFF302B23),
    MAXIMAL("繁花剧场", "ENCORE", 0xFFF8F4EC, 0xFFC69332,
        0xFFFFFDF8, 0xFF2B1A22, 0xFF6E5A63, 0xFFD4BA8A),
    FUTURE("光轨", "ORBIT", 0xFF090D1B, 0xFF6CF7ED,
        0xFF151D36, 0xFFEDF9FF, 0xFFB9CDE4, 0xFF394867),
    BRUTAL("粗印", "RAW", 0xFFF6F5EC, 0xFF171811,
        0xFFFFFFF9, 0xFF11120E, 0xFF404039, 0xFF151610),
    VOID_SHARDS("虚空碎忆", "VOID SHARDS", 0xFF030508, 0xFF67CEFF,
        0xFF0A111C, 0xFFF2F6FA, 0xFFB9CCE0, 0xFF405265),
    HEX("悬浮终端", "HEX", 0xFF151619, 0xFFFF6C22,
        0xFF232529, 0xFFF5F5F2, 0xFFC1C4C9, 0xFF52565F)
}

enum class AccentPreset(val label: String, val hex: Long) {
    LIME("酸橙绿", 0xFFD4F542),
    CYAN("极光青", 0xFF38E8D5),
    CORAL("珊瑚红", 0xFFE85D4A),
    VIOLET("星云紫", 0xFF9D7BFF),
    HERMES_ORANGE("爱马仕橙", 0xFFFC8416),
    GLACIER_CYAN("冰川青", 0xFF00C8E0),
    MINT_FLUOR("荧光薄荷", 0xFF4DF0B2),
    DEEP_BLUE("深空电蓝", 0xFF4D8DFF),
    GRAPHITE("石墨工业", 0xFFFF6728),
    NEU("冷灰仪表", 0xFF1558B0),
    DARK("暗夜控制台", 0xFFE2F878),
    PAPER("暖纸手账", 0xFF984127),
    ALLOY("工业灰橙", 0xFFA63802),
    ICE("冰川实验室", 0xFF006888),
    NIGHT("深空天文台", 0xFF8DDBFF),
    SCOPE("复古示波器", 0xFF82F3AF),
    CONSTRUCT("红楔", 0xFFB72B17),
    MAXIMAL("繁花剧场", 0xFFC69332),
    FUTURE("光轨", 0xFF6CF7ED),
    BRUTAL("粗印", 0xFF171811),
    VOID_SHARDS("冰青", 0xFF67CEFF),
    HEX("琥珀橙", 0xFFFF6C22)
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

/** A framework supplies layout and motion even when its palette is overridden. */
enum class UiFramework(
    val id: String,
    val label: String,
    val description: String,
    val theme: ThemePreset,
    val accent: AccentPreset,
    val cover: CoverStyle,
    val frame: FrameStyle,
    val lyric: LyricBgStyle,
    val progress: ProgressStyle,
    val radius: Int,
    val duration: Int
) {
    GRAPHITE("graphite", "石墨工业", "工业主义 · 方形唱片套与四角套准标",
        ThemePreset.GRAPHITE, AccentPreset.GRAPHITE, CoverStyle.SQUARE_CASE,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.GRID_PAPER, ProgressStyle.WAVEFORM, 4, 100),
    NEU("neu", "冷灰仪表", "明色新拟物 · 软边压槽与悬浮方形唱片",
        ThemePreset.COOL_GRAY, AccentPreset.NEU, CoverStyle.SQUARE_CASE,
        FrameStyle.NEU_WHITE, LyricBgStyle.DOT_MATRIX, ProgressStyle.WAVEFORM, 24, 160),
    DARK("dark", "暗夜控制台", "暗色新拟物 · 黑胶唱盘与偏置唱臂",
        ThemePreset.DARK_NEU, AccentPreset.DARK, CoverStyle.VINYL_RECORD,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.SCANLINES, ProgressStyle.PULSE_ENERGY, 19, 180),
    PAPER("paper", "暖纸手账", "纸本编辑 · 相纸留白与纸胶带",
        ThemePreset.WARM_PAPER, AccentPreset.PAPER, CoverStyle.FIELD_POLAROID,
        FrameStyle.TITANIUM_GRAY, LyricBgStyle.DOT_MATRIX, ProgressStyle.CALIPER, 2, 180),
    ALLOY("alloy", "工业灰橙", "工业器材 · 金属嵌框与器材编号",
        ThemePreset.INDUSTRIAL_ORANGE, AccentPreset.ALLOY, CoverStyle.SQUARE_CASE,
        FrameStyle.BRUSHED_SILVER, LyricBgStyle.GRID_PAPER, ProgressStyle.CALIPER, 5, 100),
    ICE("ice", "冰川实验室", "清透理性 · 透明光盘与同心反射环",
        ThemePreset.GLACIER_ICE, AccentPreset.ICE, CoverStyle.TRANSPARENT_CD,
        FrameStyle.FROSTED_ICE, LyricBgStyle.TOPO_CONTOUR, ProgressStyle.CALIPER, 16, 150),
    NIGHT("night", "深空天文台", "星图记录 · 考察相纸与星图套准线",
        ThemePreset.DEEP_OBSERVATORY, AccentPreset.NIGHT, CoverStyle.FIELD_POLAROID,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.STAR_CROSSHAIR, ProgressStyle.STAR_TRAIL, 8, 220),
    SCOPE("scope", "复古示波器", "模拟电子 · 双卷轴磁带与手写标签",
        ThemePreset.ALPINE_RIVER, AccentPreset.SCOPE, CoverStyle.CASSETTE_DECK,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.SCANLINES, ProgressStyle.OSCILLOSCOPE, 5, 100),
    CONSTRUCT("construct", "红楔", "构成主义 · 斜切拼贴、圆形取景与红楔",
        ThemePreset.CONSTRUCT, AccentPreset.CONSTRUCT, CoverStyle.VINYL_RECORD,
        FrameStyle.TITANIUM_GRAY, LyricBgStyle.CLEAN, ProgressStyle.PULSE_ENERGY, 0, 150),
    MAXIMAL("maximal", "繁花剧场", "极繁主义 · 珍珠白瓷、巴洛克丝绒与洛可可鎏金卷草",
        ThemePreset.MAXIMAL, AccentPreset.MAXIMAL, CoverStyle.SQUARE_CASE,
        FrameStyle.NEON_GLOW, LyricBgStyle.STAR_CROSSHAIR, ProgressStyle.STAR_TRAIL, 15, 220),
    FUTURE("future", "光轨", "未来主义 · 圆形悬浮唱片与青紫轨道",
        ThemePreset.FUTURE, AccentPreset.FUTURE, CoverStyle.TRANSPARENT_CD,
        FrameStyle.NEON_GLOW, LyricBgStyle.GRID_PAPER, ProgressStyle.AURORA_LIQUID, 14, 180),
    BRUTAL("brutal", "粗印", "粗野主义 · 满幅方图、粗框与编号签",
        ThemePreset.BRUTAL, AccentPreset.BRUTAL, CoverStyle.SQUARE_CASE,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.CLEAN, ProgressStyle.PULSE_ENERGY, 0, 70),
    VOID_SHARDS("void_shards", "虚空碎忆", "VOID SHARDS · 冷暖棱镜与无框光学 HUD",
        ThemePreset.VOID_SHARDS, AccentPreset.VOID_SHARDS, CoverStyle.SQUARE_CASE,
        FrameStyle.ANODIZED_BLACK, LyricBgStyle.CLEAN, ProgressStyle.CALIPER, 0, 180),
    HEX("hex", "HEX", "磁悬浮底座 · HEX、CUBE 与 TAPE 换装",
        ThemePreset.HEX, AccentPreset.HEX, CoverStyle.VINYL_RECORD,
        FrameStyle.BRUSHED_SILVER, LyricBgStyle.CLEAN, ProgressStyle.CALIPER, 8, 170);

    companion object {
        fun fromTheme(theme: ThemePreset) = entries.first { it.theme == theme }
    }
}
