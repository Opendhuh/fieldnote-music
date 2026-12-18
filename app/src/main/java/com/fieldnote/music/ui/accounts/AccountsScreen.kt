package com.fieldnote.music.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.StatusLed
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType

@Composable
fun AccountsScreen(
    accounts: List<AccountState>,
    errorLogCount: Int,
    onLoginClick: (SourceType) -> Unit,
    onManualCookieSave: (SourceType, String) -> Unit,
    onLogoutClick: (SourceType) -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    var manualSource by remember { mutableStateOf<SourceType?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("音源与账号", style = MaterialTheme.typography.titleLarge)
                    Text("MULTI-SOURCE · LOCAL VAULT", style = MaterialTheme.typography.labelSmall)
                }
                NeuButton(
                    onClick = onOpenDiagnostics,
                    cornerRadius = 99.dp,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "设置与日志",
                        tint = FieldnoteColors.Charcoal,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        accounts.forEach { acc ->
            item(key = acc.source.name) {
                NeuCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(acc.source.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(text = "[${acc.source.tag}]", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .neumorphicPressed(cornerRadius = 99.dp, depth = 2.dp)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusLed(isOnline = acc.isLoggedIn, size = 7.dp)
                                Text(
                                    text = when {
                                        !acc.isLoggedIn -> "未授权 / 需登录"
                                        acc.source == SourceType.NCM -> "已保存登录凭证"
                                        else -> "已连接"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.TextPrimary
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(acc.cookieKeyHint, style = MaterialTheme.typography.labelSmall)
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeuButton(
                                onClick = {
                                    if (acc.isLoggedIn) onLogoutClick(acc.source) else onLoginClick(acc.source)
                                },
                                isCharcoal = !acc.isLoggedIn,
                                cornerRadius = 12.dp,
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = if (acc.isLoggedIn) "退出授权" else "一键登录",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (!acc.isLoggedIn) FieldnoteColors.ShadowLight else FieldnoteColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                            Text(
                                text = "手动粘贴 Cookie →",
                                style = MaterialTheme.typography.labelSmall,
                                color = FieldnoteColors.TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { manualSource = acc.source }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("设置与运行日志", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (errorLogCount > 0) "捕获到 $errorLogCount 条报错，点击查看并一键复制" else "系统运行正常 · 支持一键导出诊断日志",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (errorLogCount > 0) FieldnoteColors.AccentCoral else FieldnoteColors.TextTertiary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    NeuButton(
                        onClick = onOpenDiagnostics,
                        isCharcoal = errorLogCount > 0,
                        cornerRadius = 12.dp,
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            text = "打开日志 →",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (errorLogCount > 0) FieldnoteColors.ShadowLight else FieldnoteColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }

        item {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("本地缓存", style = MaterialTheme.typography.titleMedium)
                    Text("LOCAL · READY", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .neumorphicPressed(cornerRadius = 99.dp, depth = 2.dp)
                        .padding(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.18f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(FieldnoteColors.AccentLime)
                    )
                }
            }
        }
    }

    manualSource?.let { src ->
        var rawCookie by remember(src) { mutableStateOf("") }
        Dialog(
            onDismissRequest = { manualSource = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                    .clickable { manualSource = null },
                contentAlignment = Alignment.Center
            ) {
                NeuCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                        .clickable(enabled = false) {},
                    cornerRadius = 22.dp
                ) {
                    Text("粘贴 ${src.displayName} Cookie", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "从浏览器复制包含凭证的 Cookie 字符串粘贴到下方即可：",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(Modifier.height(12.dp))
                    BasicTextField(
                        value = rawCookie,
                        onValueChange = { rawCookie = it },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        cursorBrush = SolidColor(FieldnoteColors.Charcoal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                            .padding(12.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeuButton(
                            onClick = { manualSource = null },
                            cornerRadius = 12.dp,
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Text("取消", style = MaterialTheme.typography.labelMedium)
                        }
                        NeuButton(
                            onClick = {
                                if (rawCookie.isNotBlank()) {
                                    onManualCookieSave(src, rawCookie.trim())
                                }
                                manualSource = null
                            },
                            isCharcoal = true,
                            cornerRadius = 12.dp,
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Text("保存", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.ShadowLight)
                        }
                    }
                }
            }
        }
    }
}
