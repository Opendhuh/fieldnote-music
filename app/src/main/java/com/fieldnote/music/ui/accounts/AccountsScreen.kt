package com.fieldnote.music.ui.accounts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.ui.settings.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AccountsScreen(
    accounts: List<AccountState>,
    errorLogCount: Int,
    onLoginClick: (SourceType) -> Unit,
    onManualCookieSave: (SourceType, String) -> Unit,
    onLogoutClick: (SourceType) -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    var selected by remember { mutableStateOf<AccountState?>(null) }
    var manual by remember { mutableStateOf<SourceType?>(null) }
    Column(
        Modifier.fillMaxSize().background(C.CanvasBase).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionTitle("音源与账号", "SOURCES / " + accounts.size.toString().padStart(2, '0'))
        SettingsPanel {
            Row(
                Modifier.fillMaxWidth().padding(if (C.IsVoid) 6.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("已保存凭证", color = C.TextSecondary, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            accounts.count { it.isLoggedIn }.toString().padStart(2, '0'),
                            color = C.TextPrimary, fontWeight = FontWeight.Bold,
                            fontFamily = if (C.IsVoid) SansFont else null,
                            fontSize = if (C.IsVoid) 46.sp else 38.sp
                        )
                        Text(" / " + accounts.size.toString().padStart(2, '0'),
                            color = C.TextSecondary, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
                if (C.IsVoid) OpticalConnections(accounts, Modifier.weight(1.55f).height(127.dp))
                else Connections(accounts, Modifier.weight(1.2f).height(85.dp))
            }
        }
        SettingsPanel("音源管理") {
            accounts.forEachIndexed { index, source ->
                if (index > 0) SettingsRule()
                val icon = when (source.source) {
                    SourceType.NCM -> Icons.Rounded.Album
                    SourceType.BILI -> Icons.Rounded.LiveTv
                    else -> Icons.Rounded.MusicNote
                }
                val state = if (source.isLoggedIn) "已保存登录凭证" else "未登录"
                SettingLine(icon, source.source.displayName, "${source.source.tag}  ·  $state",
                    suffix = (if (source.isLoggedIn) "管理" else "登录") + if (C.IsVoid) " ↗" else ""
                ) { selected = source }
            }
            if (accounts.isEmpty()) SettingHint("正在读取音源…", Modifier.padding(16.dp))
        }
        SettingsPanel("诊断与存储") {
            SettingLine(Icons.Rounded.Terminal, "运行日志",
                if (errorLogCount > 0) "$errorLogCount 条报错" else "查看与导出诊断记录",
                suffix = if (C.IsVoid) "查看 ↗" else "打开日志", onClick = onOpenDiagnostics)
            SettingsRule()
            CacheLine()
        }
    }
    selected?.let { account ->
        val source = account.source
        val details = when (source) {
            SourceType.NCM -> "日推、心动模式与网易云歌单共用此登录状态。"
            SourceType.QQ -> "用于 QQ 音乐检索、歌单和播放。"
            SourceType.BILI -> "用于视频音频和自动换源。"
            SourceType.LOCAL -> "本地音乐无需登录。"
        }
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = C.SurfaceRaised,
            title = { Text(source.displayName) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(details, color = C.TextPrimary)
                    SettingHint(account.cookieKeyHint)
                    if (account.isLoggedIn) SettingHint("退出仅移除本机凭证，保留歌单和音乐日记。")
                    SettingButton("手动粘贴 Cookie", Modifier.fillMaxWidth()) { selected = null; manual = source }
                }
            },
            confirmButton = {
                SettingButton(if (account.isLoggedIn) "退出授权" else "一键登录", active = true) {
                    selected = null
                    if (account.isLoggedIn) onLogoutClick(source) else onLoginClick(source)
                }
            },
            dismissButton = { SettingButton("取消") { selected = null } }
        )
    }
    manual?.let { source ->
        var value by remember(source) { mutableStateOf("") }
        AlertDialog(
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            onDismissRequest = { manual = null },
            containerColor = C.SurfaceRaised,
            title = { Text("粘贴 ${source.displayName} Cookie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingHint("仅粘贴自己的登录凭证。请勿分享给他人。")
                    OutlinedTextField(
                        value, { value = it }, label = { Text("Cookie") },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        minLines = 2, maxLines = 4
                    )
                }
            },
            dismissButton = { SettingButton("取消") { manual = null } },
            confirmButton = {
                SettingButton("保存", active = true, enabled = value.isNotBlank()) {
                    onManualCookieSave(source, value.trim())
                    manual = null
                }
            }
        )
    }
}

@Composable
private fun Connections(accounts: List<AccountState>, modifier: Modifier) {
    val wire = C.AccentInk
    val muted = C.BorderHairline
    Canvas(modifier) {
        val center = size.height / 2
        val width = size.width
        val connected = accounts.any { it.isLoggedIn }
        accounts.sortedBy { it.isLoggedIn }.forEach { acc ->
            val y = size.height * ((accounts.indexOf(acc) + 0.5f) / accounts.size)
            val color = if (acc.isLoggedIn) wire else muted
            val circuit = Path().apply {
                moveTo(14.dp.toPx(), y)
                cubicTo(width * .38f, y, width * .36f, center, width * .6f, center)
            }
            drawPath(circuit, color, style = Stroke(width = 1.6.dp.toPx()))
            drawCircle(color, 4.dp.toPx(), Offset(7.dp.toPx(), y),
                style = Stroke(width = 1.5.dp.toPx()))
            if (acc.isLoggedIn) drawCircle(color, 1.8.dp.toPx(), Offset(7.dp.toPx(), y))
        }
        val signal = if (connected) wire else muted
        drawCircle(signal, 4.dp.toPx(), Offset(width * .6f, center))
        listOf(.07f, .16f, .1f, .27f, .12f, .19f, .07f).forEachIndexed { i, level ->
            val x = width * (.7f + i * .046f)
            val bar = if (connected) size.height * level else 1.dp.toPx()
            drawLine(signal, Offset(x, center - bar), Offset(x, center + bar), 2.4.dp.toPx())
        }
    }
}

/** Match each trace to its account row, even when a credential is removed. */
@Composable
private fun OpticalConnections(accounts: List<AccountState>, modifier: Modifier) {
    Canvas(modifier) {
        val factor = minOf(size.width / 220f, size.height / 154f)
        val origin = Offset(120f, 77f)
        translate((size.width - 220f * factor) / 2, (size.height - 154f * factor) / 2) {
            scale(factor, Offset.Zero) {
                accounts.forEachIndexed { index, account ->
                    val y = 77f + (index - accounts.lastIndex * .5f) * minOf(42f, 128f / accounts.size)
                    val opacity = if (account.isLoggedIn) 1f else .21f
                    drawCircle(Color(0xFF54C7FF), 5.5f, Offset(20f, y), alpha = opacity, style = Stroke(.65f))
                    drawCircle(Color(0xFFCCF5FF), 1.6f, Offset(20f, y), alpha = opacity)
                    repeat(6) { k ->
                        val trace = Path().apply {
                            moveTo(27f, y)
                            cubicTo(64f + 6 * k, y, 62f + 5 * k, 77f, 113f, 77f)
                        }
                        drawPath(trace, Color(0xFF5AC6FF), style = Stroke(.72f),
                            alpha = opacity * if (k == 0) .84f else .38f)
                    }
                }
                drawCircle(Color(0xFFEAFAFF), 2.5f, origin)
                drawCircle(Color(0xFFACF1FF), 7f, origin, style = Stroke(.8f))
                repeat(10) { i ->
                    val rx = 11f + i * 2f
                    val ry = 11f + i * 3.2f
                    rotate(i * 12f, origin) {
                        drawOval(Color(0x2E74CAFF), origin - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(.5f))
                    }
                }
                val active = accounts.any { it.isLoggedIn }
                repeat(20) { i ->
                    val x = 134f + i * 3.85f
                    val r = if (active) 3f + abs(sin(i * .63f) * cos(i * .37f) * 35f) else 1f
                    val tint = when {
                        i < 6 -> Color(0xFFC6EBFF)
                        i < 12 -> Color(0xFFFFB37C)
                        else -> Color(0xFFFF6F37)
                    }
                    drawLine(tint, Offset(x, 77f - r), Offset(x, 77f + r), 1.8f)
                }
                for (point in listOf(Offset(20f, 12f), Offset(190f, 142f))) {
                    drawLine(Color(0x87AAC3DD), point - Offset(5f, 0f), point + Offset(5f, 0f), .7f)
                    drawLine(Color(0x87AAC3DD), point - Offset(0f, 5f), point + Offset(0f, 5f), .7f)
                }
            }
        }
    }
}
