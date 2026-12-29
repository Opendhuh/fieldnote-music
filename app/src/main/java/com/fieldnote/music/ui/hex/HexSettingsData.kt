package com.fieldnote.music.ui.hex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.fieldnote.music.BuildConfig
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.log.LogLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
internal fun HexPanel.diagnosticSettings() {
    val entries by FieldnoteLogger.logs.collectAsState()
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun execute(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast(failure)
            } finally {
                busy = false
            }
        }
    }
    fun saveText(uri: Uri, content: String) {
        checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(content) }
    }
    val resolver = context.contentResolver
    if (route == "DATA") {
        var pending by remember { mutableStateOf<Uri?>(null) }
        val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) execute("导出失败，请检查文件权限和存储空间") {
                withContext(Dispatchers.IO) { saveText(uri, app.backupManager.exportBackupJsonString()) }
                toast("已导出 JSON 备份")
            }
        }
        val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
        page("数据与日志", "ARCHIVE") {
            val uri = pending
            when {
                busy -> text("正在处理文件…")
                uri != null -> {
                    section("导入备份？")
                    text("将与本机曲库合并。重复导入可能产生重复的歌单、听歌记录或日记。")
                    actions {
                        key("取消") { pending = null }
                        key("确认合并", true) {
                            pending = null
                            execute("导入失败，原数据已保留。请检查备份文件。") {
                                val result = withContext(Dispatchers.IO) {
                                    val raw = checkNotNull(resolver.openInputStream(uri)).bufferedReader().use { it.readText() }
                                    val root = Json.parseToJsonElement(raw).jsonObject
                                    require(listOf("favorites", "playlists", "history", "diaries").any { root[it] is JsonArray })
                                    app.database.withTransaction {
                                        app.backupManager.importBackupJsonString(raw).getOrThrow()
                                    }
                                }
                                toast(result)
                            }
                        }
                    }
                }
                else -> {
                    section("诊断")
                    row("运行与报错日志", "共 ${entries.size} 条 · ${entries.count { it.level == LogLevel.ERROR }} 条报错", "查看") {
                        push("DIAGNOSTICS")
                    }
                    section("跨端备份")
                    row("导出 JSON 备份", "歌单、最近 500 条记录与音乐日记") {
                        runCatching { export.launch("fieldnote-backup-${LocalDate.now()}.json") }
                            .onFailure { toast("无法打开文件选择器") }
                    }
                    row("导入 JSON 还原", "来自安卓版或桌面版的备份") {
                        runCatching { restore.launch(arrayOf("application/json", "text/plain", "*/*")) }
                            .onFailure { toast("无法打开文件选择器") }
                    }
                }
            }
        }
        return
    }

    var level by remember { mutableStateOf<LogLevel?>(null) }
    var confirm by remember { mutableStateOf(false) }
    // Capture at tap time so new log lines arriving during the picker don't change a saved report.
    var pendingReport by remember { mutableStateOf<String?>(null) }
    val visible = remember(entries, level) { hexLogSelection(entries, level) }
    val range = rememberHexRange(visible.size, level)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val report = pendingReport
        pendingReport = null
        if (uri != null && report != null) execute("日志保存失败") {
            withContext(Dispatchers.IO) { saveText(uri, report) }
            toast("已保存所选日志")
        }
    }
    fun report(action: suspend (String) -> Unit) {
        val tag = level?.tag ?: "ALL"
        execute("日志导出失败，请检查存储空间及目标应用") {
            val result = withContext(Dispatchers.IO) {
                buildString {
                    appendLine("Fieldnote Music v${BuildConfig.VERSION_NAME}  /  Android ${Build.VERSION.RELEASE}")
                    appendLine("${Build.MANUFACTURER} ${Build.MODEL}  ·  ${LocalDateTime.now()}")
                    appendLine(app.backupManager.buildSourceStatusSummary())
                    appendLine("$tag  /  ${visible.size}")
                    appendLine()
                    visible.asReversed().forEach { appendLine(it.formatLine()) }
                }
            }
            action(result)
        }
    }
    page("运行与报错日志", "LOG   /   ${visible.size} · ${entries.size}", "$level.${range.number}") {
        when {
            confirm -> {
                text("清空所有级别的日志？此操作也会清除筛选隐藏的记录。")
                actions {
                    key("取消") { confirm = false }
                    key("确认清空", true) {
                        confirm = false
                        execute("无法清空日志") { withContext(Dispatchers.IO) { FieldnoteLogger.clear() } }
                    }
                }
            }
            busy -> text("正在处理…")
            else -> {
                actions {
                    key("全部", level == null) { level = null }
                    key("清空") { confirm = true }
                }
                actions {
                    key("报错", level == LogLevel.ERROR) { level = LogLevel.ERROR }
                    key("警告", level == LogLevel.WARN) { level = LogLevel.WARN }
                    key("运行", level == LogLevel.INFO) { level = LogLevel.INFO }
                }
                if (visible.isNotEmpty()) {
                    actions {
                        key("保存") {
                            report { body ->
                                pendingReport = body
                                save.launch(FieldnoteLogger.defaultLogFileName())
                            }
                        }
                        key("复制") {
                            report { body ->
                                requireNotNull(context.getSystemService(ClipboardManager::class.java))
                                    .setPrimaryClip(ClipData.newPlainText("Fieldnote Logs", body))
                                toast("已复制所选日志")
                            }
                        }
                        key("分享") {
                            report { body ->
                                shareDiagnostics(body)
                            }
                        }
                    }
                    text("仅导出当前筛选结果。分享前请检查个人信息。")
                    // Keep the pane bounded. Exports still use every row in the filtered snapshot.
                    range.controls(this)
                    for (index in range.indices) {
                        val entry = visible[index]
                        section("${entry.timestamp} · ${entry.level.tag} / ${entry.module}")
                        text(entry.message.take(500))
                        entry.stackTrace?.takeIf(String::isNotBlank)?.let {
                            text(it.lineSequence().take(4).joinToString("\n").take(500))
                        }
                    }
                    range.controls(this)
                } else text("暂无该级别的记录")
            }
        }
    }
}

private suspend fun HexPanel.shareDiagnostics(body: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "logs").apply { mkdirs() }
        File(dir, FieldnoteLogger.defaultLogFileName()).apply { writeText(body) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享 Fieldnote 日志"))
}
