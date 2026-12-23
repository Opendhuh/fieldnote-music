package com.fieldnote.music.core.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import com.fieldnote.music.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.prefs.AppearanceConfig

fun builtInImage(path: String?): Int? = when (path) {
    "builtin:0" -> R.drawable.desk_0
    "builtin:1" -> R.drawable.desk_1
    "builtin:2" -> R.drawable.desk_2
    "builtin:3" -> R.drawable.desk_3
    else -> null
}

@Composable
fun FieldnoteTheme(
    appearance: AppearanceConfig = AppearanceConfig(),
    content: @Composable () -> Unit
) {
    val animators = remember { mutableStateOf(android.animation.ValueAnimator.areAnimatorsEnabled()) }
    LifecycleResumeEffect(Unit) {
        animators.value = android.animation.ValueAnimator.areAnimatorsEnabled()
        onPauseOrDispose { }
    }
    val reduce = appearance.reduceMotion || !animators.value
    remember(appearance.framework, appearance.themePreset, appearance.accentPreset, appearance.hapticEnabled, reduce) {
        FieldnoteColors.apply(appearance, reduce)
    }

    // 先记住当前主题原本的底色，用来做半透明遮罩，保证浅色/深色主题字都清晰
    val hasCustomBg = !FieldnoteColors.IsVoid && !appearance.customBgPath.isNullOrBlank()
    FieldnoteColors.hasCustomBg = hasCustomBg
    val originalCanvas = FieldnoteColors.OriginalCanvasBase
    val scheme = if (FieldnoteColors.IsDark) {
        darkColorScheme(
            primary = FieldnoteColors.AccentInk,
            onPrimary = readableOn(originalCanvas, FieldnoteColors.AccentInk),
            background = originalCanvas,
            onBackground = FieldnoteColors.TextPrimary,
            surface = FieldnoteColors.SurfaceRaised,
            onSurface = FieldnoteColors.TextPrimary,
            error = FieldnoteColors.AccentCoral
        )
    } else {
        lightColorScheme(
            primary = FieldnoteColors.AccentInk,
            onPrimary = readableOn(originalCanvas, FieldnoteColors.AccentInk),
            background = originalCanvas,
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
                val model = builtInImage(appearance.customBgPath) ?: java.io.File(appearance.customBgPath!!)
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(appearance.customBgBlur.dp)
                )
                Box(Modifier.fillMaxSize().background(originalCanvas.copy(alpha = appearance.customBgDim)))
            }
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
