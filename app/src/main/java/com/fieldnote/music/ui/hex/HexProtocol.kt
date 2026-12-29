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
    val assets = setOf("index.html", "hex.css", "device.js", "screens.js", "desk.js", "dial.js", "finish.js", "motion.js", "flip.js", "flip.css",
        "models.js", "models.css", "station.js", "station.css")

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

    const val MAX_POSE_SIZE = 768
    private val rgb = Regex("#[a-fA-F0-9]{6}")
    private val basics = setOf("q", "scale", "shell", "finish", "color", "soft")
    private fun JsonElement.number() = jsonPrimitive.takeUnless { it.isString }?.double ?: Double.NaN
    private fun JsonElement.flag() = jsonPrimitive.takeUnless { it.isString }?.boolean
    private fun JsonElement.index() = jsonPrimitive.takeUnless { it.isString }?.int ?: -1
    private fun appearance(shell: JsonElement, finish: JsonElement, tint: JsonElement) =
        rgb.matches(shell.jsonPrimitive.content) && finish.index() in 0..5 && tint.index() in 0..2

    // Legacy HEX poses remain readable. A saved dock contains only mechanical
    // state. Never restore a transition, a URL, a track or an arbitrary page.
    fun validPose(value: String): Boolean = runCatching {
        if (value.length > MAX_POSE_SIZE) return false
        val data = Json.parseToJsonElement(value).jsonObject
        if (data.keys != basics && data.keys != basics + "rack") return false
        val q = data.getValue("q").jsonArray
        if (q.size != 4 || q.sumOf { val v = it.number(); v * v } !in 0.99..1.01 ||
            data.getValue("scale").number() !in 0.74..1.86 || data.getValue("soft").flag() == null ||
            !appearance(data.getValue("shell"), data.getValue("finish"), data.getValue("color"))) return false
        val rack = data["rack"]?.jsonObject ?: return true
        if (rack.keys != setOf("model", "visible", "parked", "yaw", "profiles", "banks")) return false
        val visible = rack.getValue("visible").flag() ?: return false
        val parked = rack.getValue("parked").flag() ?: return false
        if (parked && !visible || rack.getValue("yaw").number() !in -180.0..180.0) return false
        val body = rack.getValue("model").index()
        val profiles = rack.getValue("profiles").jsonArray
        if (body !in 0..2 || profiles.size != 3 || profiles.any {
            val parts = it.jsonArray
            parts.size != 3 || !appearance(parts[0], parts[1], parts[2])
        }) return false
        if (profiles[body].jsonArray != listOf(data["shell"], data["finish"], data["color"])) return false
        val banks = rack.getValue("banks").jsonArray
        if (banks.size != 3) return false
        val ids = banks.map { bank -> bank.jsonArray.map { it.index() } }
        ids[0] == listOf(1, 2, 3, 4, 5, 0) &&
            ids[1].size == 4 && ids[1].distinct().size == 4 && ids[1].all { it in 0..5 } &&
            ids[2].size == 2 && ids[2][0] != ids[2][1] && ids[2].all { it in 0..7 }
    }.getOrDefault(false)
}
