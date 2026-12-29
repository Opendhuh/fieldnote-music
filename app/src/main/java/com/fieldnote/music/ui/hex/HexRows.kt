package com.fieldnote.music.ui.hex

import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.json.*

/**
 * The local renderer receives only display values and opaque action indices.
 * Track objects, source credentials, URIs and native callbacks stay on Android.
 * An updated packet invalidates events from the previous rendering.
 */
internal class HexRows {
    internal val rows = mutableListOf<JsonObject>()
    private val handlers = mutableListOf<(String) -> Unit>()

    fun dispatch(index: Int, text: String): Boolean {
        val handler = handlers.getOrNull(index) ?: return false
        if (text.length > 32_768) return false
        handler(text)
        return true
    }

    private fun register(body: (String) -> Unit): Int = handlers.size.also { handlers.add(body) }
    private fun JsonObjectBuilder.action(body: (() -> Unit)?) {
        if (body != null) put("a", register { body() })
    }
    private fun add(kind: String, block: JsonObjectBuilder.() -> Unit) {
        rows.add(buildJsonObject { put("k", kind); block() })
    }

    fun hardware(picker: Boolean) = add(if (picker) "rgb" else "controls") {}
    fun section(title: String) = add("section") { put("t", title) }
    fun text(text: String) = add("text") { put("t", text) }
    fun row(title: String, detail: String = "", end: String = "", active: Boolean = false, onClick: (() -> Unit)? = null) =
        add("row") {
            put("t", title)
            if (detail.isNotBlank()) put("d", detail)
            if (end.isNotBlank()) put("e", end)
            if (active) put("on", true)
            action(onClick)
        }

    inner class Keys {
        val items = mutableListOf<JsonObject>()
        fun key(label: String, active: Boolean = false, onClick: () -> Unit) {
            items.add(buildJsonObject { put("t", label); put("on", active); action(onClick) })
        }
    }

    fun actions(block: Keys.() -> Unit) {
        val group = Keys().apply(block)
        if (group.items.isNotEmpty()) add("keys") { put("keys", JsonArray(group.items)) }
    }

    fun input(
        placeholder: String, initial: String = "", submit: String = "确定", multiline: Boolean = false,
        id: String = placeholder, onSubmit: (String) -> Unit
    ) = add("input") {
        put("t", placeholder); put("value", initial); put("submit", submit); put("multi", multiline)
        put("id", id); put("a", register(onSubmit))
    }

    fun song(track: Track, active: Boolean = false, onMenu: (() -> Unit)? = null, onClick: () -> Unit) =
        trackRow(track, active, null, onMenu, onClick)

    fun queueSong(track: Track, id: Long, active: Boolean = false, onMenu: () -> Unit, badge: String = "", onClick: () -> Unit) =
        trackRow(track, active, id, onMenu, onClick, badge)

    private fun trackRow(track: Track, active: Boolean, id: Long?, menu: (() -> Unit)?, tap: () -> Unit, badge: String = "") =
        add("song") {
            put("t", track.title.take(180)); put("d", track.artist.take(160))
            put("src", badge.ifEmpty { track.source.tag })
            if (active) put("on", true)
            if (id != null) put("entry", id.toString())
            if (menu != null) put("menu", register { menu() })
            action(tap)
        }

    fun lyric(text: String, active: Boolean = false, timeMs: Long = 0L, onClick: () -> Unit) =
        add("lyric") { put("t", text); put("ms", timeMs); put("on", active); action(onClick) }

    fun seek(id: Long) = add("seek") { put("entry", id.toString()) }

    fun grid(counts: List<List<Int>>, selected: Int, dates: List<String>, onClick: (Int) -> Unit) =
        add("grid") {
            put("selected", selected)
            putJsonArray("days") {
                counts.forEachIndexed { i, hours ->
                    addJsonObject {
                        put("t", dates.getOrNull(i).orEmpty())
                        put("a", register { onClick(i) })
                        putJsonArray("counts") { hours.take(24).forEach { add(it) } }
                    }
                }
            }
        }
}
