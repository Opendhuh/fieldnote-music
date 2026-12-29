package com.fieldnote.music.ui.hex

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.SourceType

@Composable
internal fun HexPanel.sourceSettings() {
    val source = SourceType.entries.firstOrNull { it != SourceType.LOCAL && it.tag == arg }
    if (source == null) {
        page("音源与账号", "SOURCES   /   ${accounts.count { it.isLoggedIn }} 已登录") {
            if (accounts.isEmpty()) text("正在读取音源…")
            for (item in accounts) {
                row(item.source.displayName, item.source.tag,
                    if (item.isLoggedIn) "管理" else "登录", item.isLoggedIn) {
                    push("SOURCE", item.source.tag)
                }
            }
            section("诊断与存储")
            row("运行与报错日志") { push("DIAGNOSTICS") }
            row("本地缓存") { push("CACHE") }
        }
        return
    }

    val signedIn = accounts.any { it.source == source && it.isLoggedIn }
    var confirming by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    page(source.displayName, if (signedIn) "已保存登录凭证" else "未登录") {
        if (signedIn && confirming) {
            text("退出授权将移除此音源的本机登录凭证，保留歌单与音乐日记。")
            actions {
                key("取消") { confirming = false }
                key("确认退出", true) {
                    app.cookieVault.clearCookie(source)
                    FieldnoteLogger.i("AUTH", "已退出授权 · ${source.tag}")
                    refreshAccounts()
                    confirming = false
                }
            }
        } else {
            text(when (source) {
                SourceType.NCM -> "日推、心动模式与网易云歌单共用此登录状态。"
                SourceType.BILI -> "用于视频音频和自动换源。"
                SourceType.QQ -> "用于 QQ 音乐检索、歌单和播放。"
                SourceType.LOCAL -> ""
            })
            row(if (signedIn) "重新登录" else "一键登录", "打开音源登录窗口", "↗", true) { login(source) }
            row("手动粘贴 Cookie", "凭证仅在原生安全窗口输入") { manual = true }
            if (signedIn) row("退出授权") { confirming = true }
        }
    }
    // Never expose raw credentials to the WebView, a page argument, or Android saved state.
    if (manual) {
        var value by remember { mutableStateOf("") }
        AlertDialog(
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            onDismissRequest = { manual = false },
            title = { Text("粘贴 ${source.displayName} Cookie") },
            text = {
                OutlinedTextField(
                    value, { value = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("仅粘贴自己的凭证") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    minLines = 2, maxLines = 4
                )
            },
            confirmButton = {
                TextButton(
                    enabled = value.isNotBlank(),
                    onClick = {
                        app.cookieVault.saveCookie(source, value.trim())
                        FieldnoteLogger.i("AUTH", "手动保存凭证 · ${source.tag}")
                        refreshAccounts()
                        manual = false
                    }
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { manual = false }) { Text("取消") } }
        )
    }
}
