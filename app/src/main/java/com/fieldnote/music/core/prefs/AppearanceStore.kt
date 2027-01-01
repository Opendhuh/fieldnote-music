package com.fieldnote.music.core.prefs

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppearanceConfig(
    val framework: UiFramework = UiFramework.GRAPHITE,
    val themePreset: ThemePreset = framework.theme,
    val accentPreset: AccentPreset = framework.accent,
    val frameStyle: FrameStyle = framework.frame,
    val progressStyle: ProgressStyle = framework.progress,
    val lyricBgStyle: LyricBgStyle = framework.lyric,
    val coverStyle: CoverStyle = framework.cover,
    val followProgress: Boolean = true,
    val followCover: Boolean = true,
    val followFrame: Boolean = true,
    val autoFallbackToBili: Boolean = true,
    val hapticEnabled: Boolean = true,
    val showSplashScreen: Boolean = true,
    val customBgPath: String? = null,
    val customBgBlur: Float = 16f,
    val customBgDim: Float = 0.45f,
    val asciiImagePath: String? = null,
    val asciiColumns: Int = 96,
    val reduceMotion: Boolean = false,
    val deskTint: Boolean = false,
    val miniAurora: Boolean = true,
    val voidDeskClock: Boolean = true,
    val voidDeskSeconds: Boolean = false,
    val voidDeskLyrics: Boolean = true,
    val voidShardImages: List<String> = emptyList(),
    val voidShardKeepCurrentCover: Boolean = false
) {
    internal fun normalized() = copy(
        progressStyle = if (followProgress) framework.progress else progressStyle,
        frameStyle = if (followFrame) framework.frame else frameStyle,
        coverStyle = if (followCover) framework.cover else coverStyle,
        asciiColumns = asciiColumns.coerceIn(64, 144),
        customBgBlur = customBgBlur.coerceIn(0f, 48f),
        customBgDim = customBgDim.coerceIn(0f, 1f),
        voidShardImages = voidShardImages.asSequence().map(String::trim).filter { it.isNotEmpty() }.distinct().take(12).toList()
    )

    // Never roll back a global setting or a replaced image when undoing a preset change.
    internal fun withStyle(style: AppearanceConfig) = copy(
        framework = style.framework, themePreset = style.themePreset, accentPreset = style.accentPreset,
        followFrame = style.followFrame, frameStyle = style.frameStyle, progressStyle = style.progressStyle, followProgress = style.followProgress,
        lyricBgStyle = style.lyricBgStyle, coverStyle = style.coverStyle, followCover = style.followCover
    )
}

private inline fun <reified T : Enum<T>> Map<String, *>.choice(key: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == get(key) } ?: fallback

/** Keys before v0.8.0 describe a single custom setup. Seed only that framework from them. */
internal object AppearanceCodec {
    fun read(map: Map<String, *>, target: UiFramework? = null): AppearanceConfig {
        val oldTheme = map.choice("themePreset", ThemePreset.COOL_GRAY)
        val legacy = "framework" !in map && "themePreset" in map
        val f = target ?: map.choice("framework", if (legacy) UiFramework.fromTheme(oldTheme) else UiFramework.GRAPHITE)
        val old = legacy && f.theme == oldTheme
        val p = if (old) "" else "style.${f.id}."
        return AppearanceConfig(
            framework = f,
            themePreset = map.choice(p + "themePreset", f.theme),
            accentPreset = map.choice(p + "accentPreset", if (old) AccentPreset.LIME else f.accent),
            frameStyle = map.choice(p + "frameStyle", if (old) FrameStyle.NEU_WHITE else f.frame),
            progressStyle = map.choice(p + "progressStyle", if (old) ProgressStyle.WAVEFORM else f.progress),
            lyricBgStyle = map.choice(p + "lyricBgStyle", if (old) LyricBgStyle.DOT_MATRIX else f.lyric),
            coverStyle = map.choice(p + "coverStyle", if (old) CoverStyle.SQUARE_CASE else f.cover),
            followFrame = map[p + "followFrame"] as? Boolean ?: !old,
            followCover = map[p + "followCover"] as? Boolean ?: !old,
            followProgress = map[p + "followProgress"] as? Boolean ?: !old,
            customBgPath = map["customBgPath"] as? String,
            asciiImagePath = map["asciiImagePath"] as? String,
            customBgBlur = map["customBgBlur"] as? Float ?: 16f,
            customBgDim = map["customBgDim"] as? Float ?: .45f,
            asciiColumns = map["asciiColumns"] as? Int ?: 96,
            reduceMotion = map["reduceMotion"] == true,
            deskTint = map["deskTint"] == true,
            miniAurora = map["miniAurora"] != false,
            voidDeskClock = map["voidDeskClock"] != false,
            voidDeskSeconds = map["voidDeskSeconds"] == true,
            voidDeskLyrics = map["voidDeskLyrics"] != false,
            voidShardImages = (map["voidShardImages"] as? String)
                ?.split('\n')?.map(String::trim)?.filter { it.isNotEmpty() } ?: emptyList(),
            voidShardKeepCurrentCover = map["voidShardKeepCurrentCover"] == true,
            autoFallbackToBili = map["autoFallbackToBili"] != false,
            hapticEnabled = map["hapticEnabled"] != false,
            showSplashScreen = map["showSplashScreen"] != false
        ).normalized()
    }

    fun style(config: AppearanceConfig): Map<String, Any> = with(config) {
        mapOf(
            "themePreset" to themePreset.name, "accentPreset" to accentPreset.name,
            "frameStyle" to frameStyle.name, "progressStyle" to progressStyle.name,
            "lyricBgStyle" to lyricBgStyle.name, "coverStyle" to coverStyle.name,
            "followFrame" to followFrame, "followCover" to followCover, "followProgress" to followProgress
        ).mapKeys { "style.${framework.id}.${it.key}" }
    }
}

class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("fieldnote_appearance", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(AppearanceCodec.read(prefs.all))
    val config: StateFlow<AppearanceConfig> = _config.asStateFlow()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private var previous: AppearanceConfig? = null

    init {
        // Old images can still be on screen during a transition. Clean only files from a prior run.
        val before = System.currentTimeMillis()
        val dir = context.filesDir
        CoroutineScope(Dispatchers.IO).launch {
            val owned = Regex("(?:ascii_art|custom_bg|void_shard)_-?[0-9]+[.]jpg")
            dir.listFiles()?.forEach { image ->
                val saved = config.value
                if (image.name.matches(owned) && image.lastModified() < before &&
                    image.absolutePath != saved.customBgPath && image.absolutePath != saved.asciiImagePath &&
                    image.absolutePath !in saved.voidShardImages) {
                    image.delete()
                }
            }
        }
    }

    fun selectFramework(framework: UiFramework) = update { it.withStyle(AppearanceCodec.read(prefs.all, framework)) }

    fun resetFramework() = update { it.withStyle(AppearanceConfig(it.framework)) }

    @Synchronized
    fun undo() {
        val style = previous ?: return
        save(_config.value.withStyle(style))
        previous = null
        _canUndo.value = false
    }

    @Synchronized
    fun update(transform: (AppearanceConfig) -> AppearanceConfig) {
        val current = _config.value
        val next = transform(current).normalized()
        if (current == next) return
        if (current.withStyle(next) != current) {
            previous = current
            _canUndo.value = true
        }
        save(next)
    }

    private fun save(next: AppearanceConfig) {
        val edit = prefs.edit()
        // Save the outgoing style in the same edit, including the first switch after an upgrade.
        for ((key, value) in AppearanceCodec.style(_config.value) + AppearanceCodec.style(next)) {
            when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
            }
        }
        edit.putString("framework", next.framework.name)
            .putBoolean("autoFallbackToBili", next.autoFallbackToBili)
            .putBoolean("hapticEnabled", next.hapticEnabled)
            .putBoolean("showSplashScreen", next.showSplashScreen)
            .putBoolean("reduceMotion", next.reduceMotion)
            .putBoolean("deskTint", next.deskTint)
            .putBoolean("miniAurora", next.miniAurora)
            .putBoolean("voidDeskClock", next.voidDeskClock)
            .putBoolean("voidDeskSeconds", next.voidDeskSeconds)
            .putBoolean("voidDeskLyrics", next.voidDeskLyrics)
            .putString("voidShardImages", next.voidShardImages.joinToString("\n"))
            .putBoolean("voidShardKeepCurrentCover", next.voidShardKeepCurrentCover)
            .putString("customBgPath", next.customBgPath)
            .putFloat("customBgBlur", next.customBgBlur)
            .putFloat("customBgDim", next.customBgDim)
            .putInt("asciiColumns", next.asciiColumns)
            .putString("asciiImagePath", next.asciiImagePath)
            .apply()
        _config.value = next
    }
}
