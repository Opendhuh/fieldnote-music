package com.fieldnote.music.ui.hex

import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.player.PlaybackQueue
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.serialization.json.*

/** The renderer knows queue entry tokens, never stream locations, headers, or account secrets. */
internal enum class HexPage {
    LIBRARY, SEARCH, FAVORITES, LOCAL, DAILY, PULSE, PLAYER, ARTIST, MENU, QUEUE,
    DIARY, CALENDAR, ACCOUNTS, DIAGNOSTICS, SETTINGS, DESK, NOTES, RECENT, MACHINE, COLOR
}

internal object HexProtocol {
    const val ORIGIN = "https://hex.local"
    const val INDEX = "$ORIGIN/index.html"
    val assets = setOf("index.html", "hex.css", "device.js", "screens.js", "desk.js", "dial.js", "finish.js", "motion.js", "flip.js", "flip.css")

    fun status(state: PlaybackUiState, liked: Boolean) = buildJsonObject {
        val song = state.currentTrack
        put("id", state.order.current?.id ?: 0L)
        put("title", song?.title?.take(180) ?: "选择曲目")
        put("artist", song?.artist?.take(180) ?: "打开曲库")
        put("source", song?.source?.tag ?: "")
        put("duration", state.durationMs.coerceAtLeast(0L))
        put("position", state.positionMs.coerceAtLeast(0L))
        put("playing", state.isPlaying)
        put("loading", state.isLoading)
        put("error", state.errorMessage != null)
        put("liked", liked)
        put("loop", state.loopMode.name)
        put("lyric", state.currentLyricLine()?.text?.take(160).orEmpty())
    }.toString()

    // Only transmit the six visible rows. The full native queue remains the source of truth.
    fun queue(order: PlaybackQueue) = buildJsonObject {
        val start = (order.currentIndex - 2).coerceIn(0, (order.entries.size - 6).coerceAtLeast(0))
        put("total", order.entries.size)
        put("offset", start)
        putJsonArray("rows") {
            for (i in start until minOf(order.entries.size, start + 6)) {
                val row = order.entries[i]
                addJsonObject {
                    put("id", row.id)
                    put("title", row.track.title.take(180))
                    put("artist", row.track.artist.take(180))
                    put("duration", row.track.durationMs.coerceAtLeast(0))
                }
            }
        }
    }.toString()

    fun library(accounts: List<AccountState>, favorites: Int, local: Int, daily: Boolean, pulse: Boolean) =
        buildJsonObject {
            put("favorites", favorites)
            put("local", local)
            put("daily", daily)
            put("pulse", pulse)
            putJsonArray("accounts") {
                for (source in listOf(SourceType.NCM, SourceType.QQ, SourceType.BILI)) {
                    addJsonObject {
                        put("name", source.displayName)
                        put("tag", source.tag)
                        put("saved", accounts.firstOrNull { it.source == source }?.isLoggedIn == true)
                    }
                }
            }
        }.toString()

    /** A notification, widget, or automatic advance can replace the song mid-gesture. */
    fun position(value: String, state: PlaybackUiState): Long? {
        val current = state.order.current ?: return null
        if (!state.canSeek || value.substringBefore(':').toLongOrNull() != current.id) return null
        val ms = value.substringAfter(':', "").toLongOrNull() ?: return null
        if (ms < 0L || state.durationMs <= 0L) return null
        return minOf(ms, state.durationMs)
    }

    fun move(value: String, order: PlaybackQueue): Pair<Long, Long>? {
        val id = value.substringBefore(':').toLongOrNull() ?: return null
        val target = value.substringAfter(':', "").toLongOrNull() ?: return null
        return if (id != target && order.index(id) >= 0 && order.index(target) >= 0) id to target else null
    }

    // Only numeric camera state and local finishes belong in persistent preferences.
    fun validPose(value: String): Boolean = runCatching {
        if (value.length > 480) return false
        val data = Json.parseToJsonElement(value).jsonObject
        if (data.keys != setOf("q", "scale", "shell", "finish", "color", "soft")) return false
        val rotation = data.getValue("q").jsonArray
        rotation.size == 4 && rotation.sumOf { val v = it.jsonPrimitive.double; v * v } in 0.99..1.01 &&
            data.getValue("scale").jsonPrimitive.double in 0.74..1.86 &&
            data.getValue("shell").jsonPrimitive.content.matches(Regex("#[a-fA-F0-9]{6}")) &&
            data.getValue("finish").jsonPrimitive.int in 0..5 && data.getValue("color").jsonPrimitive.int in 0..2 &&
            data.getValue("soft").jsonPrimitive.booleanOrNull != null
    }.getOrDefault(false)
}
