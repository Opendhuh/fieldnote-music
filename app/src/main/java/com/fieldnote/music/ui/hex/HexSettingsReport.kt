package com.fieldnote.music.ui.hex

import com.fieldnote.music.core.log.LogEntry
import com.fieldnote.music.core.log.LogLevel

// An upstream error can include a signed URL, headers or a raw cookie in its message.
// Keep both the WebView and the exported report limited to the same filtered snapshot.
private val secret = Regex(
    """(?i)\b(cookie|set-cookie|authorization|proxy-authorization|bearer|(?:access_|refresh_)?token|music_u|music_a|__csrf|sessdata|bili_jct|qm_keyst|qqmusic_key|p_skey|skey|uin)\b["']?(?:\s*[:=]|\s+\S)"""
)
private val address = Regex("""(?i)\b(?:https?|content|file)://[^\s]+""")
internal fun hexDiagnosticMessage(value: String): String =
    value.lineSequence().map { line ->
        if (secret.containsMatchIn(line)) "〔已隐藏凭证字段〕"
        else line.replace(address, "〔地址已隐藏〕")
    }.joinToString("\n")

internal fun hexLogSelection(entries: List<LogEntry>, level: LogLevel?): List<LogEntry> =
    entries.filter { level == null || it.level == level }.map {
        it.copy(
            module = hexDiagnosticMessage(it.module),
            message = hexDiagnosticMessage(it.message),
            stackTrace = it.stackTrace?.let(::hexDiagnosticMessage)
        )
    }
