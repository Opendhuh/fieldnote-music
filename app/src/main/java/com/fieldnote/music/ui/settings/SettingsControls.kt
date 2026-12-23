package com.fieldnote.music.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.core.theme.neumorphicRaised
import com.fieldnote.music.core.theme.MonoFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val settingsRadius get() = C.Framework.radius.dp
internal val settingsAccent: Color get() = C.AccentLime
internal fun foreground(bg: Color) = if (bg.luminance() > .179f) Color.Black else Color.White

@Composable
internal fun SectionTitle(
    title: String,
    code: String,
    back: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (back != null) IconButton(onClick = back) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = C.TextPrimary)
        }
        Text(
            title, color = C.TextPrimary, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        Text(code, fontFamily = MonoFont, fontSize = 11.sp, color = C.TextSecondary)
        action?.invoke()
    }
}

@Composable
internal fun SettingsPanel(
    caption: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(settingsRadius)
    Column(modifier.fillMaxWidth()) {
        if (caption != null) {
            Text(
                caption, style = MaterialTheme.typography.titleMedium, color = C.TextPrimary,
                modifier = Modifier.padding(bottom = 8.dp).semantics { heading() }
            )
        }
        Column(
            Modifier.fillMaxWidth().neumorphicRaised(settingsRadius, 4.dp, 9.dp).clip(shape),
            content = content
        )
    }
}

@Composable
internal fun SettingsRule() {
    HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = C.BorderHairline)
}

@Composable
internal fun SettingHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = 12.sp, lineHeight = 18.sp, color = C.TextSecondary,
        modifier = modifier
    )
}

@Composable
private fun tactileAction(onClick: () -> Unit): () -> Unit {
    val view = LocalView.current
    return {
        if (C.HapticEnabled) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        onClick()
    }
}

@Composable
internal fun SettingLine(
    icon: ImageVector,
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    suffix: String? = null,
    onClick: () -> Unit
) {
    val tap = tactileAction(onClick)
    val touch = if (checked == null) Modifier.clickable(role = Role.Button, onClick = tap)
        else Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { tap() })
    Row(
        modifier.fillMaxWidth().then(touch).heightIn(min = 66.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = C.TextPrimary, modifier = Modifier.size(21.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = C.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (desc.isNotBlank()) SettingHint(desc)
        }
        when {
            checked != null && C.IsVoid -> Text(
                if (checked) "ON" else "OFF", fontFamily = MonoFont, fontSize = 12.sp,
                letterSpacing = 1.4.sp, color = if (checked) C.AccentInk else C.TextSecondary
            )
            checked != null -> Switch(
                checked, onCheckedChange = null, colors = SwitchDefaults.colors(
                    checkedTrackColor = settingsAccent,
                    checkedThumbColor = C.OnAccent,
                    uncheckedThumbColor = C.TextSecondary,
                    uncheckedTrackColor = C.SurfaceRecessed,
                    uncheckedBorderColor = C.BorderHairline
                )
            )
            suffix != null -> Text(suffix, color = C.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            else -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = C.TextSecondary)
        }
    }
}

@Composable
internal fun SettingButton(
    title: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(settingsRadius.coerceAtMost(14.dp))
    val fill = if (active) settingsAccent else C.SurfaceRaised
    Box(
        modifier.then(if (C.IsVoid) Modifier else Modifier.clip(shape)
            .background(fill).border(1.dp, if (active) fill else C.BorderHairline, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = tactileAction(onClick))
            .heightIn(min = 48.dp).padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> C.TextTertiary
                active && C.IsVoid -> C.AccentInk
                active -> C.OnAccent
                else -> C.TextPrimary
            }
        )
    }
}

@Composable
internal fun CacheLine() {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf("正在计算…") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(app) { usage = withContext(Dispatchers.IO) { app.backupManager.calculateCacheSizeLabel() } }
    SettingLine(Icons.Rounded.DeleteOutline, "本地缓存", "临时封面、日志导出及安装包", suffix = usage) {
        if (!busy) confirm = true
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("清理临时缓存？") },
            text = { Text("当前占用 $usage。保留歌单、账号、音乐日记及已设置的图片。") },
            containerColor = C.SurfaceRaised,
            confirmButton = {
                SettingButton("清理", active = true) {
                    confirm = false
                    busy = true
                    scope.launch {
                        usage = withContext(Dispatchers.IO) { app.backupManager.clearTempCache() }
                        busy = false
                        android.widget.Toast.makeText(app, "清理后占用 $usage", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            dismissButton = { SettingButton("取消") { confirm = false } }
        )
    }
}
