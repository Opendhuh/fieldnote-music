package com.fieldnote.music.ui.accounts

import com.fieldnote.music.data.source.ncmSessionToken

/** One WebView login attempt. All callbacks run on the UI thread. */
internal class WebLoginSession(domain: String, private val requiredKey: String) {
    private val netease = domain.trimEnd('/') == "https://music.163.com" && requiredKey == "MUSIC_U"
    private var previousTokens = emptySet<String>()
    private var closed = false
    private var ready = false

    fun prepare(
        readCookies: () -> String?,
        expire: (String, () -> Unit) -> Unit,
        load: () -> Unit
    ) {
        if (closed || ready) return

        fun start() {
            if (closed || ready) return
            ready = true
            load()
        }

        if (!netease) return start()
        previousTokens = readCookies().orEmpty().split(';').mapNotNull(::ncmSessionToken).toSet()
        if (previousTokens.isEmpty()) return start()

        // Expire the host-only and domain variants, leaving other sites and keys intact.
        val deletion = "MUSIC_U=; Max-Age=0; Path=/; Secure; HttpOnly"
        expire(deletion) {
            if (!closed) expire("$deletion; Domain=music.163.com", ::start)
        }
    }

    fun capture(header: String): String? {
        if (closed || !ready) return null
        val result = if (netease) {
            // WebView can still return an old value, including duplicate names at different scopes.
            val fields = header.split(';').map { it.trim() }
            val fresh = fields.mapNotNull(::ncmSessionToken).firstOrNull { it !in previousTokens }
                ?: return null
            val otherFields = fields.filterNot { it.isEmpty() || it.startsWith("MUSIC_U=") }
            (otherFields + "MUSIC_U=$fresh").joinToString("; ")
        } else {
            header.takeIf { it.contains("$requiredKey=") } ?: return null
        }
        close()
        return result
    }

    fun close() {
        closed = true
        previousTokens = emptySet()
    }
}
