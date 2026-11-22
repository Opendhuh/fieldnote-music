package com.fieldnote.music.core.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.prefs.AppearanceConfig

@Composable
fun FieldnoteTheme(
    appearance: AppearanceConfig = AppearanceConfig(),
    content: @Composable () -> Unit
) {
    FieldnoteColors.apply(appearance.themePreset, appearance.accentPreset, appearance.hapticEnabled)

    // 先记住当前主题原本的底色，用来做半透明遮罩，保证浅色/深色主题字都清晰
    val hasCustomBg = !appearance.customBgPath.isNullOrBlank()
    FieldnoteColors.hasCustomBg = hasCustomBg
    val originalCanvas = FieldnoteColors.OriginalCanvasBase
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
        typography = fieldnoteTypography()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(originalCanvas)
        ) {
            // 全局自定义背景图层
            if (hasCustomBg) {
                val bgBitmap = remember(appearance.customBgPath) {
                    runCatching {
                        android.graphics.BitmapFactory.decodeFile(appearance.customBgPath)?.asImageBitmap()
                    }.getOrNull()
                }
                if (bgBitmap != null) {
                    Image(
                        bitmap = bgBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(appearance.customBgBlur.dp)
                    )
                    // 主题色雾面融合遮罩
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(originalCanvas.copy(alpha = appearance.customBgDim))
                    )
                }
            }

            // 原来的 App 全部界面
            content()
        }
    }
}
