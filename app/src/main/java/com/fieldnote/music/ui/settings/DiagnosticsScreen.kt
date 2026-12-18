package com.fieldnote.music.ui.settings

import com.fieldnote.music.BuildConfig
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.log.LogLevel
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.dotMatrixBackground
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard

@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldnoteApp
    val allLogs by FieldnoteLogger.logs.collectAsState()
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }

    val visibleLogs = remember(allLogs, filterLevel) {
        if (filterLevel == null) allLogs else allLogs.filter { it.level == filterLevel }
    }

    val saveTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val report = FieldnoteLogger.exportReportText(
                    appVersion = BuildConfig.VERSION_NAME,
                    sourceStatus = app.backupManager.buildSourceStatusSummary(),
                    onlyErrors = filterLevel == LogLevel.ERROR
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "已保存 .txt 日志文件", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "保存失败: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeuButton(onClick = onBack, cornerRadius = 99.dp, modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = FieldnoteColors.TextPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("运行与报错日志", style = MaterialTheme.typography.titleMedium)
                Text("DIAGNOSTICS · ${allLogs.size} ENTRIES", style = MaterialTheme.typography.labelSmall)
            }
            NeuButton(
                onClick = {
                    app.backupManager.shareLogAsTxt(onlyErrors = filterLevel == LogLevel.ERROR)
                        .onFailure { Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                },
                isCharcoal = true,
                cornerRadius = 99.dp,
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    "分享 .txt",
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.ShadowLight,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }

        // 级别筛选凹槽
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .neumorphicPressed(cornerRadius = 14.dp, depth = 2.dp)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val opts = listOf(null to "全部", LogLevel.ERROR to "仅报错", LogLevel.WARN to "警告", LogLevel.INFO to "运行")
            opts.forEach { (lvl, label) ->
                val active = filterLevel == lvl
                NeuButton(
                    onClick = { filterLevel = lvl },
                    isCharcoal = active,
                    cornerRadius = 10.dp,
                    modifier = Modifier.weight(1f).height(32.dp)
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) FieldnoteColors.ShadowLight else FieldnoteColors.TextSecondary
                    )
                }
            }
        }

        // 日志终端卡片
        NeuCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .dotMatrixBackground(),
            contentPadding = PaddingValues(14.dp)
        ) {
            if (visibleLogs.isEmpty()) {
                Text(
                    "暂无该级别的运行日志",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FieldnoteColors.TextTertiary
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleLogs) { entry ->
                        val color = when (entry.level) {
                            LogLevel.ERROR -> FieldnoteColors.AccentCoral
                            LogLevel.WARN -> FieldnoteColors.TextPrimary
                            LogLevel.INFO -> FieldnoteColors.TextSecondary
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicPressed(cornerRadius = 10.dp, depth = 1.dp)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${entry.timestamp} · [${entry.level.tag}] · ${entry.module}",
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextPrimary
                            )
                            if (!entry.stackTrace.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = entry.stackTrace.lines().take(4).joinToString("\n"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.AccentCoral
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部工具栏：保存 .txt / 复制文本 / 清空
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeuButton(
                onClick = { saveTxtLauncher.launch(FieldnoteLogger.defaultLogFileName()) },
                isCharcoal = true,
                cornerRadius = 14.dp,
                modifier = Modifier.weight(1.2f).height(40.dp)
            ) {
                Text("保存为 .txt", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.ShadowLight)
            }
            NeuButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val report = FieldnoteLogger.exportReportText(BuildConfig.VERSION_NAME, app.backupManager.buildSourceStatusSummary(), filterLevel == LogLevel.ERROR)
                    cm.setPrimaryClip(ClipData.newPlainText("FieldnoteLogs", report))
                    Toast.makeText(context, "已复制日志文本", Toast.LENGTH_SHORT).show()
                },
                cornerRadius = 14.dp,
                modifier = Modifier.weight(1f).height(40.dp)
            ) {
                Text("复制文本", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary)
            }
            NeuButton(
                onClick = { FieldnoteLogger.clear() },
                cornerRadius = 14.dp,
                modifier = Modifier.weight(0.8f).height(40.dp)
            ) {
                Text("清空", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.AccentCoral)
            }
        }
    }
}
