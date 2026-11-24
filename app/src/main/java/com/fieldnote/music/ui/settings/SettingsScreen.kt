package com.fieldnote.music.ui.settings

import android.content.Intent
import android.graphics.BlurMaskFilter
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.prefs.*
import com.fieldnote.music.core.theme.*
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.WaveformBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import com.fieldnote.music.update.ReleaseInfo
import com.fieldnote.music.update.UpdateCheckResult
import com.fieldnote.music.update.UpdateManager

private enum class SettingsSection(
    val title: String,
    val tag: String,
    val icon: ImageVector
) {
    THEME("配色与套装", "THEME & PRESETS", Icons.Rounded.Palette),
    VIEWPORT("视窗与封面", "BEZEL & COVER", Icons.Rounded.DashboardCustomize),
    PROGRESS("进度条模块", "WAVE & PULSE", Icons.Rounded.GraphicEq),
    DATA("数据与日志", "VAULT & LOGS", Icons.Rounded.Terminal),
    SYSTEM("系统与硬件", "HARDWARE & SYS", Icons.Rounded.Power)
}

@Composable
fun SettingsScreen(
    appearance: AppearanceConfig,
    errorLogCount: Int,
    onUpdateAppearance: ((AppearanceConfig) -> AppearanceConfig) -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val context = LocalContext.current
    val bgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dest = java.io.File(context.filesDir, "custom_bg_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                // 顺手清理旧背景图省空间
                appearance.customBgPath?.let { old -> java.io.File(old).delete() }
                onUpdateAppearance { it.copy(customBgPath = dest.absolutePath) }
            }
        }
    }
    val asciiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val dest = java.io.File(context.filesDir, "ascii_art_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                appearance.asciiImagePath?.let { old -> java.io.File(old).delete() }
                onUpdateAppearance { it.copy(asciiImagePath = dest.absolutePath) }
                Toast.makeText(context, "ASCII 视效图已更新", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val app = context.applicationContext as FieldnoteApp
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val (auroraPhase, _) = rememberAuroraState(true)

    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }
    var expandedThemeMenu by remember { mutableStateOf<String?>(null) }
    var previewLyrics by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0.68f) }
    var cacheSizeLabel by remember { mutableStateOf(app.backupManager.calculateCacheSizeLabel()) }
    val currentVersion = remember { UpdateManager.getCurrentVersionName(context) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var useUpdateMirror by remember { mutableStateOf(true) }
    var pendingRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var isDownloadingApk by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val jsonText =
                        withContext(Dispatchers.IO) { app.backupManager.exportBackupJsonString() }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)
                            ?.use { it.write(jsonText.toByteArray(Charsets.UTF_8)) }
                    }
                    Toast.makeText(
                        context,
                        "JSON 备份导出成功，可直接导入桌面端",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure {
                    Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()
                        ?.use { it.readText() }.orEmpty()
                    app.backupManager.importBackupJsonString(raw)
                }
                res.onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            "导入失败: ${err.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .padding(bottom = 165.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 顶栏标题
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("硬件改装台与设置", style = MaterialTheme.typography.titleLarge)
                Text(
                    "CUSTOMIZER · FIELDNOTE v$currentVersion",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Box(
                modifier = Modifier
                    .neumorphicPressed(cornerRadius = 99.dp, depth = 2.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    appearance.themePreset.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.TextPrimary
                )
            }
        }

        // 1. 顶部实时微缩预览窗（所见即所得）
        NeuCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("实时改装预览 · LIVE PREVIEW", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = if (previewLyrics) "切换封面预览" else "切换歌词预览",
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { previewLyrics = !previewLyrics }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 微缩封面 / 歌词视窗
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .playerViewportFrame(
                            style = appearance.frameStyle,
                            cornerRadius = 16.dp,
                            glowPhase = auroraPhase
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { previewLyrics = !previewLyrics }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (!previewLyrics) {
                        when (appearance.coverStyle) {
                            CoverStyle.VINYL_RECORD -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(FieldnoteColors.SurfaceRecessed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(62.dp)) {
                                        val r = size.minDimension / 2f
                                        drawCircle(Color(0xFF141518), radius = r)
                                        drawCircle(
                                            Color.White.copy(alpha = 0.08f),
                                            radius = r * 0.78f,
                                            style = Stroke(1.dp.toPx())
                                        )
                                        drawCircle(
                                            FieldnoteColors.AccentLime.copy(alpha = 0.75f),
                                            radius = r * 0.42f
                                        )
                                        drawCircle(
                                            FieldnoteColors.SurfaceRaised,
                                            radius = r * 0.14f
                                        )
                                    }
                                }
                            }

                            CoverStyle.CASSETTE_DECK -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1A1C20))
                                        .padding(7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val cy = size.height * 0.56f
                                        drawRoundRect(
                                            color = FieldnoteColors.AccentLime.copy(alpha = 0.85f),
                                            topLeft = Offset(2f, 2f),
                                            size = Size(size.width - 4f, size.height * 0.24f),
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                        drawCircle(
                                            Color.White.copy(alpha = 0.75f),
                                            radius = 9.dp.toPx(),
                                            center = Offset(size.width * 0.30f, cy),
                                            style = Stroke(1.5.dp.toPx())
                                        )
                                        drawCircle(
                                            Color.White.copy(alpha = 0.75f),
                                            radius = 9.dp.toPx(),
                                            center = Offset(size.width * 0.70f, cy),
                                            style = Stroke(1.5.dp.toPx())
                                        )
                                    }
                                }
                            }

                            CoverStyle.TRANSPARENT_CD -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(FieldnoteColors.SurfaceRecessed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(62.dp)) {
                                        val r = size.minDimension / 2f
                                        drawCircle(
                                            brush = Brush.sweepGradient(
                                                listOf(
                                                    Color(0xFF2B3A4A),
                                                    Color(0xFF38E8D5),
                                                    Color(0xFFEAF6FA),
                                                    Color(0xFF9D7BFF),
                                                    Color(0xFF2B3A4A)
                                                )
                                            ),
                                            radius = r
                                        )
                                        drawCircle(Color(0x99FFFFFF), radius = r * 0.28f)
                                        drawCircle(
                                            FieldnoteColors.SurfaceRaised,
                                            radius = r * 0.14f
                                        )
                                    }
                                }
                            }

                            CoverStyle.FIELD_POLAROID -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (FieldnoteColors.IsDark) Color(0xFF282D34) else Color(
                                                0xFFFBFBF8
                                            )
                                        )
                                        .padding(6.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            Color(
                                                                0xFF1D2C3A
                                                            ),
                                                            FieldnoteColors.AccentLime.copy(alpha = 0.55f)
                                                        )
                                                    )
                                                )
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            "FN · 065",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FieldnoteColors.TextSecondary
                                        )
                                    }
                                }
                            }

                            CoverStyle.SQUARE_CASE -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(0xFF1D2430),
                                                    Color(0xFF3A4960),
                                                    FieldnoteColors.AccentLime.copy(alpha = 0.45f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "FN",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(FieldnoteColors.SurfaceRaised)
                                .lyricPatternBackground(appearance.lyricBgStyle)
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    "Destiny",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.TextTertiary
                                )
                                Text(
                                    "Disappear",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = FieldnoteColors.TextPrimary
                                )
                                Text(
                                    "into night",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.TextTertiary
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Bury the Light", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${appearance.frameStyle.label} · ${appearance.coverStyle.label}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "底纹: ${appearance.lyricBgStyle.label}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(FieldnoteColors.AccentLime)
                        )
                        Text(
                            "信号色: ${appearance.accentPreset.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.TextPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            WaveformBar(
                progress = previewProgress,
                seedKey = "preview-customizer",
                isPlaying = true,
                progressStyle = appearance.progressStyle,
                onSeekFraction = { previewProgress = it }
            )
        }

        // 2. 深炭黑「硬件胶囊控制坞」分栏切换器（带弹性滑块 + 底部发光灯条 + 异常呼吸点）
        HardwareCapsuleDock(
            sections = SettingsSection.entries,
            activeSection = activeSection,
            hasErrorBadge = errorLogCount > 0,
            onSelect = {
                activeSection = if (activeSection == it) null else it
                if (activeSection == null) expandedThemeMenu = null
            }
        )

        // 当前子面板名称小标
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            activeSection?.let { current ->
                Text(current.title, style = MaterialTheme.typography.titleMedium)
                Text(current.tag, style = MaterialTheme.typography.labelSmall)
            }
        }

        // 3. 丝滑过渡的单页子面板（彻底告别超长滚屏）
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                val dir = if ((targetState?.ordinal ?: -1) > (initialState?.ordinal ?: -1)) 1 else -1
                (slideInHorizontally(
                    animationSpec = tween(
                        260,
                        easing = FastOutSlowInEasing
                    )
                ) { it / 6 * dir } +
                        fadeIn(animationSpec = tween(220))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(
                                220,
                                easing = FastOutSlowInEasing
                            )
                        ) { -it / 6 * dir } +
                                fadeOut(animationSpec = tween(160)))
            },
            label = "settingsSectionTransition"
        ) { section ->
            when (section) {
                null -> Unit
                SettingsSection.THEME -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 1. 出厂套装
                        ThemeAccordionItem(
                            title = "出厂套装",
                            subtitle = "PRESET KITS",
                            currentValue = when (appearance.themePreset) {
                                ThemePreset.GLACIER_ICE -> "冰川实验室"
                                ThemePreset.DEEP_OBSERVATORY -> "深空天文台"
                                ThemePreset.ALPINE_RIVER -> "复古示波器"
                                else -> "自定义"
                            },
                            expanded = expandedThemeMenu == "KITS",
                            onToggle = {
                                expandedThemeMenu = if (expandedThemeMenu == "KITS") null else "KITS"
                            }
                        ) {

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PresetKitMiniCard(
                                    bgColor = Color(0xFFEAF2F5),
                                    accentColor = Color(0xFF00BCD4),
                                    isDark = false,
                                    selected = appearance.themePreset == ThemePreset.GLACIER_ICE,
                                    onClick = {
                                        onUpdateAppearance {
                                            it.copy(
                                                themePreset = ThemePreset.GLACIER_ICE,
                                                accentPreset = AccentPreset.GLACIER_CYAN,
                                                frameStyle = FrameStyle.FROSTED_ICE,
                                                progressStyle = ProgressStyle.CALIPER,
                                                lyricBgStyle = LyricBgStyle.TOPO_CONTOUR,
                                                coverStyle = CoverStyle.TRANSPARENT_CD
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                PresetKitMiniCard(
                                    bgColor = Color(0xFF161C2C),
                                    accentColor = Color(0xFF4F8BFF),
                                    isDark = true,
                                    selected = appearance.themePreset == ThemePreset.DEEP_OBSERVATORY,
                                    onClick = {
                                        onUpdateAppearance {
                                            it.copy(
                                                themePreset = ThemePreset.DEEP_OBSERVATORY,
                                                accentPreset = AccentPreset.CYAN,
                                                frameStyle = FrameStyle.TITANIUM_GRAY,
                                                progressStyle = ProgressStyle.STAR_TRAIL,
                                                lyricBgStyle = LyricBgStyle.STAR_CROSSHAIR,
                                                coverStyle = CoverStyle.FIELD_POLAROID
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                PresetKitMiniCard(
                                    bgColor = Color(0xFF1E2420),
                                    accentColor = Color(0xFFC8F135),
                                    isDark = true,
                                    selected = appearance.themePreset == ThemePreset.ALPINE_RIVER,
                                    onClick = {
                                        onUpdateAppearance {
                                            it.copy(
                                                themePreset = ThemePreset.ALPINE_RIVER,
                                                accentPreset = AccentPreset.MINT_FLUOR,
                                                frameStyle = FrameStyle.ANODIZED_BLACK,
                                                progressStyle = ProgressStyle.OSCILLOSCOPE,
                                                lyricBgStyle = LyricBgStyle.SCANLINES,
                                                coverStyle = CoverStyle.CASSETTE_DECK
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 2. 底板主题
                        ThemeAccordionItem(
                            title = "底板主题",
                            subtitle = "CHASSIS THEME",
                            currentValue = appearance.themePreset.label,
                            expanded = expandedThemeMenu == "CHASSIS",
                            onToggle = {
                                expandedThemeMenu = if (expandedThemeMenu == "CHASSIS") null else "CHASSIS"
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                ThemePreset.entries.forEach { preset ->
                                    val isSelected = preset == appearance.themePreset
                                    val outerShape = RoundedCornerShape(10.dp)
                                    val innerShape = RoundedCornerShape(7.dp)

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(outerShape)
                                            .border(
                                                width = if (isSelected) 2.2.dp else 1.dp,
                                                color = if (isSelected) FieldnoteColors.TextPrimary else Color.Black.copy(
                                                    alpha = 0.14f
                                                ),
                                                shape = outerShape
                                            )
                                            .padding(3.dp)
                                            .clip(innerShape)
                                            .clickable {
                                                onUpdateAppearance { cur ->
                                                    when (preset) {
                                                        ThemePreset.INDUSTRIAL_ORANGE -> cur.copy(
                                                            themePreset = preset,
                                                            accentPreset = AccentPreset.HERMES_ORANGE
                                                        )

                                                        ThemePreset.GLACIER_ICE -> cur.copy(
                                                            themePreset = preset,
                                                            accentPreset = AccentPreset.GLACIER_CYAN
                                                        )

                                                        ThemePreset.DEEP_OBSERVATORY -> cur.copy(
                                                            themePreset = preset,
                                                            accentPreset = AccentPreset.DEEP_BLUE
                                                        )

                                                        ThemePreset.ALPINE_RIVER -> cur.copy(
                                                            themePreset = preset,
                                                            accentPreset = AccentPreset.MINT_FLUOR
                                                        )

                                                        else -> cur.copy(themePreset = preset)
                                                    }
                                                }
                                            }
                                    ) {
                                        // 1. 左右各占一半的双色底板
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .background(Color(preset.previewBgHex))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .background(Color(preset.previewAccentHex))
                                            )
                                        }

                                        // 2. 金属斜向光泽（模拟阳极氧化/金属反光带）
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            Color.White.copy(alpha = 0.34f),
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.12f),
                                                            Color.White.copy(alpha = 0.22f),
                                                            Color.Transparent
                                                        )
                                                    )
                                                )
                                        )

                                        // 3. 细密横向金属拉丝纹理
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val step = 1.0.dp.toPx()
                                            var y = 0f
                                            var index = 0
                                            while (y < size.height) {
                                                val lineColor = if (index % 2 == 0) {
                                                    Color.White.copy(alpha = 0.05f)
                                                } else {
                                                    Color.Black.copy(alpha = 0.03f)
                                                }
                                                drawLine(
                                                    color = lineColor,
                                                    start = Offset(0f, y),
                                                    end = Offset(size.width, y),
                                                    strokeWidth = 0.4.dp.toPx()
                                                )
                                                y += step
                                                index++
                                            }
                                        }

                                        // 4. 极细内高光倒角边（增强金属块立体感）
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(
                                                    0.6.dp,
                                                    Color.White.copy(alpha = 0.28f),
                                                    innerShape
                                                )
                                        )
                                    }
                                }
                            }


                        }
                        ThemeAccordionItem(
                            title = "信号强调色",
                            subtitle = "ACCENT LED",
                            currentValue = appearance.accentPreset.label,
                            expanded = expandedThemeMenu == "ACCENT",
                            onToggle = {
                                expandedThemeMenu = if (expandedThemeMenu == "ACCENT") null else "ACCENT"
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AccentPreset.entries.forEach { preset ->
                                    val active = appearance.accentPreset == preset
                                    val ledColor = Color(preset.hex)
                                    NeuButton(
                                        onClick = { onUpdateAppearance { it.copy(accentPreset = preset) } },
                                        isCharcoal = active,
                                        cornerRadius = 8.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (active) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .background(
                                                            Brush.radialGradient(
                                                                colors = listOf(
                                                                    ledColor.copy(alpha = 0.5f),
                                                                    Color.Transparent
                                                                )
                                                            )
                                                        )
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .width(18.dp)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) ledColor else ledColor.copy(alpha = 0.78f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // 4. 全局背景图
                        ThemeAccordionItem(
                                title = "全局背景图",
                        subtitle = "CUSTOM WALLPAPER",
                        currentValue = if (appearance.customBgPath != null) "已启用" else "默认底板",
                        expanded = expandedThemeMenu == "WALLPAPER",
                        onToggle = {
                            expandedThemeMenu = if (expandedThemeMenu == "WALLPAPER") null else "WALLPAPER"
                        }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    NeuButton(
                                        onClick = {
                                            bgPickerLauncher.launch("image/*")
                                        },
                                        isCharcoal = true,
                                        cornerRadius = 12.dp,
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Text(
                                            text = if (appearance.customBgPath != null) "更换图片" else "从相册选择",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = FieldnoteColors.ShadowLight
                                        )
                                    }
                                    if (appearance.customBgPath != null) {
                                        NeuButton(
                                            onClick = {
                                                appearance.customBgPath.let {
                                                    java.io.File(it).delete()
                                                }
                                                onUpdateAppearance { it.copy(customBgPath = null) }
                                            },
                                            isCharcoal = false,
                                            cornerRadius = 12.dp,
                                            modifier = Modifier.width(88.dp).height(38.dp)
                                        ) {
                                            Text(
                                                text = "恢复默认",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = FieldnoteColors.TextSecondary
                                            )
                                        }
                                    }
                                }

                                if (appearance.customBgPath != null) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "模糊度 · BLUR",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FieldnoteColors.TextSecondary
                                            )
                                            Text(
                                                "${appearance.customBgBlur.toInt()} dp",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FieldnoteColors.TextPrimary
                                            )
                                        }
                                        Slider(
                                            value = appearance.customBgBlur,
                                            onValueChange = { v ->
                                                onUpdateAppearance {
                                                    it.copy(
                                                        customBgBlur = v
                                                    )
                                                }
                                            },
                                            valueRange = 0f..30f
                                        )
                                    }

                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "雾面遮罩 · DIM",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FieldnoteColors.TextSecondary
                                            )
                                            Text(
                                                "${(appearance.customBgDim * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FieldnoteColors.TextPrimary
                                            )
                                        }
                                        Slider(
                                            value = appearance.customBgDim,
                                            onValueChange = { v ->
                                                onUpdateAppearance {
                                                    it.copy(
                                                        customBgDim = v
                                                    )
                                                }
                                            },
                                            valueRange = 0.15f..0.85f
                                        )
                                    }
                                }
                            }
                        }// 5. 屏幕视效 · ASCII（主页黑屏与桌搭模式共用）
                        ThemeAccordionItem(
                            title = "屏幕视效 · ASCII",
                            subtitle = "ASCII FLOW CANVAS",
                            currentValue = if (appearance.asciiImagePath != null) "自定义图片" else "默认草浪",
                            expanded = expandedThemeMenu == "ASCII",
                            onToggle = {
                                expandedThemeMenu = if (expandedThemeMenu == "ASCII") null else "ASCII"
                            }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "从相册任选一张风景/草地照片，主页黑屏与桌搭模式将同步转化为流动的彩色 ASCII 字符画。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    NeuButton(
                                        onClick = { asciiPickerLauncher.launch("image/*") },
                                        isCharcoal = true,
                                        cornerRadius = 12.dp,
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Text(
                                            text = if (appearance.asciiImagePath != null) "更换 ASCII 图片" else "从相册选图转 ASCII",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = FieldnoteColors.ShadowLight
                                        )
                                    }
                                    if (appearance.asciiImagePath != null) {
                                        NeuButton(
                                            onClick = {
                                                appearance.asciiImagePath.let { java.io.File(it).delete() }
                                                onUpdateAppearance { it.copy(asciiImagePath = null) }
                                            },
                                            isCharcoal = false,
                                            cornerRadius = 12.dp,
                                            modifier = Modifier.width(88.dp).height(38.dp)
                                        ) {
                                            Text(
                                                text = "恢复默认",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = FieldnoteColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }


                SettingsSection.VIEWPORT -> {
                    // 视窗与封面
                    ThemeAccordionItem(
                        title = "视窗与封面",
                        subtitle = "BEZEL & COVER",
                        currentValue = appearance.frameStyle.label,
                        expanded = expandedThemeMenu == "VIEWPORT",
                        onToggle = {
                            expandedThemeMenu = if (expandedThemeMenu == "VIEWPORT") null else "VIEWPORT"
                        }
                    ) {
                        Text(
                            "视窗边框材质 · VIEWPORT BEZEL",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        OptionGrid2x2(
                            items = FrameStyle.entries,
                            selected = appearance.frameStyle,
                            labelOf = { it.label },
                            onSelect = { v -> onUpdateAppearance { it.copy(frameStyle = v) } }
                        )

                        Spacer(Modifier.height(14.dp))
                        Text(
                            "封面呈现形态 · COVER MODULE",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        OptionGrid2x2(
                            items = CoverStyle.entries,
                            selected = appearance.coverStyle,
                            labelOf = { it.label },
                            onSelect = { v -> onUpdateAppearance { it.copy(coverStyle = v) } }
                        )

                        Spacer(Modifier.height(14.dp))
                        Text(
                            "歌词视窗底纹 · PAPER TEXTURE",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        OptionGrid2x2(
                            items = LyricBgStyle.entries,
                            selected = appearance.lyricBgStyle,
                            labelOf = { it.label },
                            onSelect = { v -> onUpdateAppearance { it.copy(lyricBgStyle = v) } }
                        )
                    }

                }

                SettingsSection.PROGRESS -> {
                    NeuCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                        Text(
                            "选择进度条形态（上方预览窗实时演示）",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(10.dp))
                        OptionGrid2x2(
                            items = ProgressStyle.entries,
                            selected = appearance.progressStyle,
                            labelOf = { it.label },
                            onSelect = { v -> onUpdateAppearance { it.copy(progressStyle = v) } }
                        )
                        Spacer(Modifier.height(12.dp))
                        val desc = when (appearance.progressStyle) {
                            ProgressStyle.WAVEFORM -> "机械竖条声波柱，游标经过时附近音柱微幅律动。"
                            ProgressStyle.PULSE_ENERGY -> "28 格分段式 VU 能量槽，播放时脉冲波周期性扫过。"
                            ProgressStyle.AURORA_LIQUID -> "左端起始光幕随机析出星尘级微粒，受引力收束至焦点。"
                            ProgressStyle.CALIPER -> "精密毫米刻度导轨 + 锐利三角游标，拖动自带刻度轻震。"
                            ProgressStyle.OSCILLOSCOPE -> "平直示波基线 + 随机 1~3 峰瞬态脉冲包，撞击焦点触发吸收光纹。"
                            ProgressStyle.STAR_TRAIL -> "极简微光星点轨道 + 短彗尾星核，克制耐看。"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                desc,
                                style = MaterialTheme.typography.labelSmall,
                                color = FieldnoteColors.TextSecondary
                            )
                        }
                    }
                }

                SettingsSection.DATA -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        NeuCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                            Text(
                                "报错与日志导出 (.txt)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (errorLogCount > 0) "当前捕获到 $errorLogCount 条异常，可一键生成标准 .txt 文本文件" else "系统运行平稳，可随时导出完整诊断报告",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (errorLogCount > 0) FieldnoteColors.AccentCoral else FieldnoteColors.TextTertiary
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeuButton(
                                    onClick = {
                                        app.backupManager.shareLogAsTxt(onlyErrors = false)
                                            .onFailure {
                                                Toast.makeText(
                                                    context,
                                                    "导出失败: ${it.message}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    },
                                    isCharcoal = true,
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .height(40.dp)
                                ) {
                                    Text(
                                        "导出分享 .txt",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FieldnoteColors.ShadowLight
                                    )
                                }
                                NeuButton(
                                    onClick = onOpenDiagnostics,
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(
                                        "打开日志终端",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FieldnoteColors.TextPrimary
                                    )
                                }
                            }
                        }

                        NeuCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                            Text(
                                "跨端数据互通 · JSON VAULT",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "与 Windows 桌面端完全兼容，迁移歌单、听歌日历与音乐日记",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeuButton(
                                    onClick = {
                                        val stamp = SimpleDateFormat(
                                            "yyyy-MM-dd",
                                            Locale.getDefault()
                                        ).format(Date())
                                        exportJsonLauncher.launch("fieldnote-backup-$stamp.json")
                                    },
                                    isCharcoal = true,
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(
                                        "导出 JSON 备份",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FieldnoteColors.ShadowLight
                                    )
                                }
                                NeuButton(
                                    onClick = {
                                        importJsonLauncher.launch(
                                            arrayOf(
                                                "application/json",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(
                                        "导入 JSON 还原",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FieldnoteColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSection.SYSTEM -> {
                    NeuCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "启动画面 (Launch Screen)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "冷启动时展示全面屏定制启动图与 Gemini 信号胶囊",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = { onUpdateAppearance { it.copy(showSplashScreen = !it.showSplashScreen) } },
                                isCharcoal = appearance.showSplashScreen,
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    if (appearance.showSplashScreen) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (appearance.showSplashScreen) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "物理触感反馈 (Haptic Click)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "按键点击与游标卡尺拖动时的细腻线性马达轻震",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = { onUpdateAppearance { it.copy(hapticEnabled = !it.hapticEnabled) } },
                                isCharcoal = appearance.hapticEnabled,
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    if (appearance.hapticEnabled) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (appearance.hapticEnabled) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "VIP / 版权受限自动 B 站换源",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "网易云 / QQ 无法直播时无缝切 B 站同名音频",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = { onUpdateAppearance { it.copy(autoFallbackToBili = !it.autoFallbackToBili) } },
                                isCharcoal = appearance.autoFallbackToBili,
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    if (appearance.autoFallbackToBili) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (appearance.autoFallbackToBili) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "熄屏后台保活权限（防断网）",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "一键跳转系统电池优化，设为「无限制/允许高耗电」",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = {
                                    runCatching {
                                        val intent =
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        context.startActivity(intent)
                                    }.onFailure {
                                        val fallback =
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                        context.startActivity(fallback)
                                    }
                                },
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    "去设置 →",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "国内下载加速代理 (Mirror)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "直连 GitHub 缓慢时开启，加速拉取安装包",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = { useUpdateMirror = !useUpdateMirror },
                                isCharcoal = useUpdateMirror,
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    if (useUpdateMirror) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (useUpdateMirror) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "应用版本与在线更新",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "当前版本 v$currentVersion · 检测 GitHub 最新发行版",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = {
                                    if (!isCheckingUpdate) {
                                        isCheckingUpdate = true
                                        scope.launch {
                                            when (val res = UpdateManager.checkForUpdate(context)) {
                                                is UpdateCheckResult.HasUpdate -> pendingRelease =
                                                    res.release

                                                is UpdateCheckResult.UpToDate -> Toast.makeText(
                                                    context,
                                                    "当前已是最新版本 (v${res.currentVersion})",
                                                    Toast.LENGTH_SHORT
                                                ).show()

                                                is UpdateCheckResult.Error -> Toast.makeText(
                                                    context,
                                                    res.message,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            isCheckingUpdate = false
                                        }
                                    }
                                },
                                isCharcoal = true,
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    if (isCheckingUpdate) "检查中..." else "检查更新",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.AccentLime,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "临时封面与日志缓存",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "当前占用 $cacheSizeLabel（清理绝不动歌单与日记）",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            NeuButton(
                                onClick = {
                                    cacheSizeLabel = app.backupManager.clearTempCache()
                                    Toast.makeText(context, "缓存已清理", Toast.LENGTH_SHORT).show()
                                },
                                cornerRadius = 99.dp,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    "一键清理",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.AccentCoral,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    pendingRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { if (!isDownloadingApk) pendingRelease = null },
            containerColor = FieldnoteColors.SurfaceRaised,
            title = {
                Text(
                    "发现新版本 ${release.tagName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = FieldnoteColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = FieldnoteColors.TextSecondary
                    )
                    if (isDownloadingApk) {
                        val percent = (downloadProgress * 100).toInt()
                        Text(
                            "正在下载安装包... $percent%",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.AccentLime
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(FieldnoteColors.SurfaceRecessed)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(downloadProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(FieldnoteColors.AccentLime)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                NeuButton(
                    onClick = {
                        if (!isDownloadingApk) {
                            isDownloadingApk = true
                            downloadProgress = 0f
                            scope.launch {
                                val res = UpdateManager.downloadApk(
                                    context = context,
                                    downloadUrl = release.apkDownloadUrl,
                                    useMirror = useUpdateMirror,
                                    onProgress = { downloadProgress = it }
                                )
                                isDownloadingApk = false
                                res.onSuccess { file ->
                                    val launched = UpdateManager.installApk(context, file)
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            "请先在系统设置中允许安装未知应用，返回后再次点击安装",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        pendingRelease = null
                                    }
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "下载失败：${err.message}，可尝试切换加速代理开关",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                    isCharcoal = true,
                    cornerRadius = 12.dp,
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        if (isDownloadingApk) "下载中..." else "立即下载安装",
                        style = MaterialTheme.typography.labelSmall,
                        color = FieldnoteColors.AccentLime,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            },
            dismissButton = {
                if (!isDownloadingApk) {
                    NeuButton(
                        onClick = { pendingRelease = null },
                        cornerRadius = 12.dp,
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            "稍后再说",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        )
    }
}

/**
 * 深炭黑硬件胶囊控制坞：
 * 还原精密音频硬件控制台质感 —— 弹性滑动微凸选中块 + 底部发光强调色指示灯条 + 异常呼吸微光点
 */
@Composable
private fun HardwareCapsuleDock(
    sections: List<SettingsSection>,
    activeSection: SettingsSection?,
    hasErrorBadge: Boolean,
    onSelect: (SettingsSection) -> Unit
) {
    val view = LocalView.current
    val accent = FieldnoteColors.AccentLime
    val selectedIndex = sections.indexOf(activeSection).coerceAtLeast(0)

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.70f,
            stiffness = 430f
        ),
        label = "capsuleSlide"
    )

    val infinite = rememberInfiniteTransition(label = "badgeBreath")
    val badgePulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "badgePulse"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .drawBehind {
                val rad = 22.dp.toPx()
                // 柔和深色底影
                drawIntoCanvas { canvas ->
                    val shadowPaint = Paint().apply {
                        asFrameworkPaint().apply {
                            isAntiAlias = true
                            color =
                                Color.Black.copy(alpha = if (FieldnoteColors.IsDark) 0.45f else 0.18f)
                                    .toArgb()
                            maskFilter = BlurMaskFilter(12.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                    }
                    canvas.drawRoundRect(
                        left = 2.dp.toPx(),
                        top = 4.dp.toPx(),
                        right = size.width - 2.dp.toPx(),
                        bottom = size.height + 2.dp.toPx(),
                        radiusX = rad,
                        radiusY = rad,
                        paint = shadowPaint
                    )
                }
                // 深炭黑磨砂胶囊主体
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF23262C), Color(0xFF16181C))
                    ),
                    cornerRadius = CornerRadius(rad, rad)
                )
                // 极细顶部反光边线
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.Black.copy(alpha = 0.35f)
                        )
                    ),
                    cornerRadius = CornerRadius(rad, rad),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        // 底层：弹性滑动的微凸选中方块 + 底部发光强调色指示灯条
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = sections.size.coerceAtLeast(1)
            val slotW = size.width / count
            val pillW = (slotW - 8.dp.toPx()).coerceAtLeast(36.dp.toPx())
            val pillH = size.height - 4.dp.toPx()
            val pillLeft = animatedIndex * slotW + (slotW - pillW) / 2f
            val pillTop = 1.dp.toPx()
            val pillRad = 14.dp.toPx()

            // 微凸深灰圆角按键块
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF474C55), Color(0xFF343840)),
                    startY = pillTop,
                    endY = pillTop + pillH
                ),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillRad, pillRad)
            )
            // 按键块顶部微高光
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    startY = pillTop,
                    endY = pillTop + pillH
                ),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillRad, pillRad),
                style = Stroke(width = 1.dp.toPx())
            )

            // 正下方发光强调色指示灯条（带真实光晕）
            val ledW = 16.dp.toPx()
            val ledH = 2.8.dp.toPx()
            val ledLeft = pillLeft + (pillW - ledW) / 2f
            val ledTop = size.height - 0.5.dp.toPx()

            drawIntoCanvas { canvas ->
                val glowPaint = Paint().apply {
                    asFrameworkPaint().apply {
                        isAntiAlias = true
                        color = accent.copy(alpha = 0.85f).toArgb()
                        maskFilter = BlurMaskFilter(6.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    }
                }
                canvas.drawRoundRect(
                    left = ledLeft - 2.dp.toPx(),
                    top = ledTop - 1.dp.toPx(),
                    right = ledLeft + ledW + 2.dp.toPx(),
                    bottom = ledTop + ledH + 1.dp.toPx(),
                    radiusX = 4.dp.toPx(),
                    radiusY = 4.dp.toPx(),
                    paint = glowPaint
                )
            }
            drawRoundRect(
                color = accent,
                topLeft = Offset(ledLeft, ledTop),
                size = Size(ledW, ledH),
                cornerRadius = CornerRadius(99f, 99f)
            )
        }

        // 上层：5 枚极简图标槽位
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sections.forEach { section ->
                val active = section == activeSection
                val iconTint by animateColorAsState(
                    targetValue = if (active) Color(0xFFF6F8FA) else Color(0xFF8B929E),
                    animationSpec = tween(220),
                    label = "dockIconTint"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (FieldnoteColors.HapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            onSelect(section)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = section.title,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )

                    // 数据与日志槽位在捕获报错时，右上角亮起带光晕的呼吸指示点
                    if (section == SettingsSection.DATA && hasErrorBadge) {
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 14.dp)
                                .size(8.dp)
                        ) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.7f * badgePulse),
                                        Color.Transparent
                                    ),
                                    center = c,
                                    radius = 7.dp.toPx()
                                ),
                                radius = 7.dp.toPx(),
                                center = c
                            )
                            drawCircle(color = accent, radius = 2.6.dp.toPx(), center = c)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> OptionGrid2x2(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    val rows = items.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { item ->
                    val active = item == selected
                    NeuButton(
                        onClick = { onSelect(item) },
                        isCharcoal = active,
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Text(
                            text = labelOf(item),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) FieldnoteColors.AccentLime else FieldnoteColors.TextPrimary
                        )
                    }
                }
                repeat(2 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
@Composable
private fun PresetKitMiniCard(
    bgColor: Color,
    accentColor: Color,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(12.dp)
    val inkColor = if (isDark) Color.White else Color(0xFF1E293B)

    Box(
        modifier = modifier
            .height(54.dp)
            .clip(cardShape)
            .background(bgColor)
            .border(
                width = if (selected) 1.8.dp else 0.8.dp,
                color = if (selected) accentColor else inkColor.copy(alpha = 0.14f),
                shape = cardShape
            )
            .clickable(onClick = onClick)
    ) {
        // 细腻金属斜向反光（呼应下面拉丝方格）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.10f else 0.45f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (isDark) 0.18f else 0.06f)
                        )
                    )
                )
        )

        // 迷你播放器缩略结构
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 迷你光盘
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    inkColor.copy(alpha = 0.22f),
                                    accentColor.copy(alpha = 0.45f)
                                )
                            )
                        )
                        .border(0.6.dp, inkColor.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                    )
                }

                // 迷你歌名占位横线
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(inkColor.copy(alpha = 0.42f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(inkColor.copy(alpha = 0.20f))
                    )
                }
            }

            // 迷你发光进度条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(inkColor.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
        }
    }
}
@Composable
private fun ThemeAccordionItem(
    title: String,
    subtitle: String,
    currentValue: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    NeuCard(
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 第 2 级：点击展开 / 收起的条目行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 4.dp, height = 14.dp)
                            .clip(CircleShape)
                            .background(
                                if (expanded) FieldnoteColors.AccentLime
                                else FieldnoteColors.TextSecondary.copy(alpha = 0.25f)
                            )
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = FieldnoteColors.TextPrimary
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.TextSecondary.copy(alpha = 0.7f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = currentValue,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (expanded) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary
                    )
                    Text(
                        text = if (expanded) "−" else "+",
                        style = MaterialTheme.typography.titleMedium,
                        color = FieldnoteColors.TextSecondary
                    )
                }
            }

            // 第 3 级：竖向弹出的调整区
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(14.dp))
                    content()
                }
            }
        }
    }
}