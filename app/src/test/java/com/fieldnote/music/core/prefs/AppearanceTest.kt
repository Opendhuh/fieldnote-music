package com.fieldnote.music.core.prefs

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.fieldnote.music.core.theme.buildPalette
import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun newInstallAndLegacyUseDifferentDefaults() {
        assertEquals(UiFramework.GRAPHITE, AppearanceCodec.read(emptyMap<String, Any>()).framework)
        val oldThemes = listOf("COOL_GRAY", "DARK_NEU", "WARM_PAPER", "INDUSTRIAL_ORANGE",
            "GLACIER_ICE", "DEEP_OBSERVATORY", "ALPINE_RIVER")
        for (theme in oldThemes) {
            val original = mapOf(
                "themePreset" to theme, "accentPreset" to "MINT_FLUOR", "coverStyle" to "CASSETTE_DECK",
                "progressStyle" to "STAR_TRAIL", "frameStyle" to "FROSTED_ICE",
                "autoFallbackToBili" to false, "customBgPath" to "imported"
            )
            val a = AppearanceCodec.read(original)
            assertEquals(theme, a.framework.theme.name)
            assertEquals(AccentPreset.MINT_FLUOR, a.accentPreset)
            assertEquals(ProgressStyle.STAR_TRAIL, a.progressStyle)
            assertEquals(FrameStyle.FROSTED_ICE, a.frameStyle)
            assertEquals(CoverStyle.CASSETTE_DECK, a.coverStyle)
            assertFalse(a.followCover || a.followFrame || a.followProgress || a.autoFallbackToBili)
            val saved = original + AppearanceCodec.style(a) + ("framework" to UiFramework.GRAPHITE.name)
            assertEquals(a, AppearanceCodec.read(saved, a.framework))
            assertEquals("imported", AppearanceCodec.read(saved).customBgPath)
            assertTrue(AppearanceCodec.read(saved).followCover)
        }
    }

    @Test fun everyFrameworkRemembersItsOwnOverrides() {
        val styles = UiFramework.entries
        assertEquals(14, styles.size)
        assertEquals(styles.size, styles.map { it.id }.distinct().size)
        styles.forEach { assertEquals(it, UiFramework.fromTheme(it.theme)) }
        val prefs = mutableMapOf<String, Any>()
        styles.forEachIndexed { i, f ->
            val custom = AppearanceConfig(f, progressStyle = ProgressStyle.entries[i % 6],
                frameStyle = FrameStyle.entries[i % FrameStyle.entries.size], followFrame = false,
                coverStyle = CoverStyle.entries[i % 5], followProgress = false, followCover = false)
            prefs.putAll(AppearanceCodec.style(custom))
        }
        styles.forEachIndexed { i, f ->
            val saved = AppearanceCodec.read(prefs, f)
            assertEquals(ProgressStyle.entries[i % 6], saved.progressStyle)
            assertEquals(CoverStyle.entries[i % 5], saved.coverStyle)
            assertEquals(FrameStyle.entries[i % FrameStyle.entries.size], saved.frameStyle)
            assertFalse(saved.followFrame)
            assertEquals(AppearanceConfig(f), saved.copy(followFrame = true, followProgress = true, followCover = true).normalized())
        }
    }

    @Test fun hexRestoresItsOwnPaletteAndLeavesPriorStylesAndDeskIntact() {
        val saved = mutableMapOf<String, Any>(
            "framework" to "VOID_SHARDS",
            "style.void_shards.accentPreset" to "VIOLET",
            "style.graphite.coverStyle" to "CASSETTE_DECK",
            "style.graphite.followCover" to false,
            "asciiImagePath" to "builtin:3",
            "voidDeskSeconds" to true
        )
        val previous = AppearanceCodec.read(saved)
        val hex = previous.withStyle(AppearanceCodec.read(saved, UiFramework.HEX))
        assertEquals(ThemePreset.HEX, hex.themePreset)
        assertEquals(AccentPreset.HEX, hex.accentPreset)
        assertEquals(CoverStyle.VINYL_RECORD, hex.coverStyle)
        assertEquals(FrameStyle.BRUSHED_SILVER, hex.frameStyle)
        assertEquals(0xFF151619L, hex.themePreset.previewBgHex)
        assertEquals(0xFFFF6C22L, hex.accentPreset.hex)
        assertEquals("builtin:3", hex.asciiImagePath)
        assertTrue(hex.voidDeskSeconds)

        val custom = hex.copy(accentPreset = AccentPreset.LIME)
        saved.putAll(AppearanceCodec.style(custom))
        saved["framework"] = "HEX"
        assertEquals("LIME", saved["style.hex.accentPreset"])
        val restored = AppearanceCodec.read(saved)
        assertEquals(custom, restored)
        assertEquals(hex, restored.withStyle(AppearanceConfig(UiFramework.HEX)))
        assertEquals(previous, restored.withStyle(previous))
        assertEquals(previous, AppearanceCodec.read(saved, UiFramework.VOID_SHARDS))
        assertEquals(CoverStyle.CASSETTE_DECK, AppearanceCodec.read(saved, UiFramework.GRAPHITE).coverStyle)
    }

    @Test fun undoKeepsGlobalImageMotionPlaybackAndDensityPreferences() {
        val user = AppearanceConfig(UiFramework.ICE, asciiImagePath = "builtin:1",
            hapticEnabled = false, autoFallbackToBili = false, reduceMotion = true, asciiColumns = 128)
        val changed = user.withStyle(AppearanceConfig(UiFramework.PAPER))
        assertEquals(user, changed.withStyle(AppearanceConfig(UiFramework.ICE)))
        val bad = AppearanceCodec.read(mapOf("framework" to "OLD", "style.graphite.accentPreset" to "invalid",
            "asciiColumns" to Int.MAX_VALUE))
        assertEquals(AccentPreset.GRAPHITE, bad.accentPreset)
        assertEquals(144, bad.asciiColumns)
    }

    @Test fun labelsStayReadableOnEveryBackgroundAndAccent() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance()
            val y = b.luminance()
            return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
        }
        for (theme in ThemePreset.entries) for (accent in AccentPreset.entries) {
            val palette = buildPalette(theme, accent)
            val name = "$theme / $accent"
            assertTrue(name, contrast(palette.onAccent, palette.accentLime) >= 4.5f)
            for (surface in listOf(palette.canvasBase, palette.surfaceRaised)) {
                assertTrue(name, contrast(palette.textPrimary, surface) >= 4.5f)
                assertTrue(name, contrast(palette.textSecondary, surface) >= 4.5f)
                assertTrue(name, contrast(palette.accentInk, surface) >= 4.5f)
            }
        }
    }

    @Test fun auroraIsGlobalAndSwitchingVoidDoesNotOverwriteBackgroundOrDesk() {
        assertTrue(AppearanceCodec.read(emptyMap<String, Any>()).miniAurora)
        val prefs = mapOf("miniAurora" to false, "customBgPath" to "keep", "voidDeskSeconds" to true,
            "voidDeskLyrics" to false, "reduceMotion" to true)
        val original = AppearanceCodec.read(prefs)
        val selected = original.withStyle(AppearanceConfig(UiFramework.VOID_SHARDS))
        assertEquals("keep", selected.customBgPath)
        assertTrue(selected.voidDeskSeconds && selected.reduceMotion)
        assertFalse(selected.miniAurora || selected.voidDeskLyrics)
        for (style in UiFramework.entries) {
            val changed = selected.withStyle(AppearanceConfig(style))
            assertFalse(changed.miniAurora)
            assertEquals(original, changed.withStyle(original))
        }
    }
}
