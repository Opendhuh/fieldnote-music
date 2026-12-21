package com.fieldnote.music.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.fieldnote.music.BuildConfig
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.log.LogEntry
import com.fieldnote.music.core.log.LogLevel
import com.fieldnote.music.core.theme.FieldnoteColors as C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val app = context.applicationContext as FieldnoteApp
    val scope = rememberCoroutineScope()
    val allLogs by FieldnoteLogger.logs.collectAsState()
    var filter by rememberSaveable { mutableStateOf<LogLevel?>(null) }
    var clear by rememberSaveable { mutableStateOf(false) }
    val visible = remember(allLogs, filter) {
        val level = filter
        if (level == null) allLogs else allLogs.filter { it.level == level }
    }
    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    // Save, share and copy all use the same rows. A warning-only export must not include INFO lines.
    fun report(): String = buildString {
        appendLine("Fieldnote Music v${BuildConfig.VERSION_NAME}  /  Android ${Build.VERSION.RELEASE}")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}  ·  ${LocalDateTime.now()}")
        appendLine(app.backupManager.buildSourceStatusSummary())
        appendLine("${filter?.tag ?: "ALL"}  /  ${visible.size}")
        appendLine()
        visible.asReversed().forEach { appendLine(it.formatLine()) }
    }

    fun export(action: suspend (String) -> Unit) {
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { report() }
                action(text)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                notify("日志导出失败，请检查存储空间及目标应用")
            }
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) export { text ->
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(text) }
            }
            notify("已保存所选日志")
        }
    }
    fun share() = export { text ->
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "logs").apply { mkdirs() }
            File(dir, FieldnoteLogger.defaultLogFileName()).apply { writeText(text) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享 Fieldnote 日志"))
    }

    Column(
        Modifier.fillMaxSize().background(C.CanvasBase).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp).padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        SectionTitle("运行与报错日志", "${visible.size} / ${allLogs.size}", onBack)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(null to "全部", LogLevel.ERROR to "仅报错", LogLevel.WARN to "警告", LogLevel.INFO to "运行")
                .forEach { (level, title) ->
                    val current = filter == level
                    SettingButton(title, Modifier.weight(1f).semantics { selected = current }, active = current) {
                        filter = level
                    }
                }
        }
        SettingsPanel(modifier = Modifier.weight(1f)) {
            if (visible.isEmpty()) SettingHint("暂无该级别的运行日志", Modifier.padding(18.dp))
            else key(filter) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visible) { entry ->
                        ReportRow(entry)
                        SettingsRule()
                    }
                }
            }
        }
        SettingHint("仅导出当前筛选结果。分享前请检查日志中的个人信息。")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            SettingButton("保存 TXT", Modifier.weight(1.3f), active = true, enabled = visible.isNotEmpty()) {
                save.launch(FieldnoteLogger.defaultLogFileName())
            }
            SettingButton("分享", Modifier.weight(1f), enabled = visible.isNotEmpty(), onClick = ::share)
            SettingButton("复制", Modifier.weight(1f), enabled = visible.isNotEmpty()) {
                export { text ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Fieldnote Logs", text))
                    notify("已复制所选日志")
                }
            }
            SettingButton("清空", Modifier.weight(1f)) { clear = true }
        }
    }
    if (clear) AlertDialog(
        onDismissRequest = { clear = false }, containerColor = C.SurfaceRaised,
        title = { Text("清空全部日志？") },
        text = { Text("将清除所有级别的运行记录，包括当前筛选隐藏的条目。") },
        confirmButton = {
            SettingButton("清空", active = true) {
                clear = false
                scope.launch(Dispatchers.IO) { FieldnoteLogger.clear() }
            }
        },
        dismissButton = { SettingButton("取消") { clear = false } }
    )
}

@Composable
private fun ReportRow(entry: LogEntry) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            "${entry.timestamp}  ·  ${entry.level.tag}  /  ${entry.module}",
            color = when (entry.level) {
                LogLevel.ERROR -> C.AccentInk
                LogLevel.WARN -> C.TextPrimary
                LogLevel.INFO -> C.TextSecondary
            },
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp
        )
        Text(entry.message, color = C.TextPrimary, style = MaterialTheme.typography.bodyMedium)
        entry.stackTrace?.takeIf { it.isNotBlank() }?.let { trace ->
            SettingHint(trace.lineSequence().take(4).joinToString("\n"))
        }
    }
}
