package com.fieldnote.music.core.log

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR")
}

data class LogEntry(
    val timestamp: String,
    val level: LogLevel,
    val module: String,
    val message: String,
    val stackTrace: String? = null
) {
    fun formatLine(): String = buildString {
        append("[$timestamp] [${level.tag}] [$module] $message")
        if (!stackTrace.isNullOrBlank()) {
            append("\n")
            append(stackTrace.lines().take(6).joinToString("\n"))
        }
    }
}

object FieldnoteLogger {
    private const val MAX_ENTRIES = 300
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
    private val lock = Any()
    private var logFile: File? = null

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    fun init(context: Context) {
        logFile = File(context.filesDir, "fieldnote_runtime.log")
        // 读取上次可能遗留的崩溃记录
        runCatching {
            val crashFile = File(context.filesDir, "last_crash.log")
            if (crashFile.exists()) {
                val text = crashFile.readText().take(2000)
                if (text.isNotBlank()) {
                    append(LogLevel.ERROR, "CRASH", "检测到上次运行发生异常退出", text)
                }
                crashFile.delete()
            }
        }
        installCrashHandler(context)
        i("SYS", "Fieldnote Music 启动 · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MODEL}")
    }

    private fun installCrashHandler(context: Context) {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val crashFile = File(context.filesDir, "last_crash.log")
                crashFile.writeText("Thread: ${thread.name}\n${throwable.stackTraceToString()}")
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    fun i(module: String, msg: String) = append(LogLevel.INFO, module, msg, null)
    fun w(module: String, msg: String) = append(LogLevel.WARN, module, msg, null)
    fun e(module: String, msg: String, err: Throwable? = null) =
        append(LogLevel.ERROR, module, "$msg${err?.message?.let { ": $it" }.orEmpty()}", err?.stackTraceToString())

    private fun append(level: LogLevel, module: String, msg: String, stack: String?) {
        val entry = LogEntry(
            timestamp = synchronized(lock) { timeFmt.format(Date()) },
            level = level,
            module = module,
            message = msg,
            stackTrace = stack
        )
        synchronized(lock) {
            val updated = (listOf(entry) + _logs.value).take(MAX_ENTRIES)
            _logs.value = updated
            runCatching {
                logFile?.appendText(entry.formatLine() + "\n")
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            _logs.value = emptyList()
            runCatching { logFile?.writeText("") }
        }
        i("SYS", "日志已清空")
    }

    fun exportAllText(): String {
        val header = "=== Fieldnote Music Diagnostics ===\nDevice: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}\nCount: ${_logs.value.size}\n\n"
        return header + _logs.value.reversed().joinToString("\n") { it.formatLine() }
    }

    fun exportReportText(appVersion: String, sourceStatus: String, onlyErrors: Boolean = false): String {
        val list = if (onlyErrors) _logs.value.filter { it.level == LogLevel.ERROR } else _logs.value
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val header = buildString {
            appendLine("========================================")
            appendLine("  Fieldnote Music Diagnostics Report")
            appendLine("========================================")
            appendLine("Exported : $nowStr")
            appendLine("App      : Fieldnote Music v$appVersion (Android)")
            appendLine("Device   : ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Sources  : $sourceStatus")
            appendLine("Entries  : ${list.size}${if (onlyErrors) " (ERRORS ONLY)" else ""}")
            appendLine("========================================")
            appendLine()
        }
        return header + list.reversed().joinToString("\n") { it.formatLine() }
    }

    fun defaultLogFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        return "Fieldnote_Log_${stamp}.txt"
    }
}
