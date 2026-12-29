package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import kotlinx.serialization.json.*

/** Each side owns its own stack, including both end caps. No page rotates the chassis. */
internal class HexDeck {
    private var sequence = 0L
    private val stacks = List(8) { mutableStateListOf<HexLayer>() }
    var focus by mutableIntStateOf(1)
        private set
    val canGoBack: Boolean get() = stacks[focus].isNotEmpty()
    fun layers(face: Int): List<HexLayer> = stacks[face]
    fun select(face: Int) { if (face in stacks.indices) focus = face }

    fun push(face: Int, route: String, arg: Any? = null, replace: Boolean = false): Boolean {
        val stack = stacks.getOrNull(face) ?: return false
        if (!replace && stack.size >= 20) return false
        if (replace && stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack.add(HexLayer(++sequence, face, route, arg))
        return true
    }

    fun pop(face: Int = focus, expected: Long? = null): Boolean {
        val stack = stacks.getOrNull(face) ?: return false
        val last = stack.lastOrNull() ?: return false
        if (expected != null && last.id != expected) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun handle(command: String, value: String): Boolean {
        when (command) {
            "face" -> select(value.toIntOrNull() ?: return false)
            "panel" -> {
                val args = value.split(':', limit = 3)
                val face = args[0].toIntOrNull() ?: return false
                if (face !in stacks.indices || stacks[face].isNotEmpty()) return false
                val name = args.getOrNull(1) ?: return false
                if (HexPage.entries.none { it.name == name }) return false
                val detail = args.getOrNull(2)?.takeIf { it.isNotEmpty() }
                select(face)
                return push(face, name, detail)
            }
            "prevPage" -> return pop(value.substringBefore(':').toIntOrNull() ?: return false,
                value.substringAfter(':', "").toLongOrNull() ?: return false)
            "action" -> {
                // Colons, pipes and line breaks in a submitted note are data, not commands.
                val args = value.split(':', limit = 4)
                if (args.size < 3) return false
                val id = args[0].toLongOrNull() ?: return false
                val layer = stacks.firstNotNullOfOrNull { it.lastOrNull()?.takeIf { top -> top.id == id } }
                    ?: return false
                if (layer.revision != args[1].toLongOrNull()) return false
                select(layer.face)
                return layer.rows.dispatch(args[2].toIntOrNull() ?: return false, args.getOrNull(3).orEmpty())
            }
            else -> return false
        }
        return true
    }
}

internal class HexLayer(val id: Long, val face: Int, val route: String, val arg: Any?) {
    var rows = HexRows()
        private set
    var revision = 0L
        private set
    private var previous: JsonObject? = null
    private var payload = ""

    /** Renew callbacks even if no UI pixels changed. Cache only the current layer's packet. */
    fun render(content: HexRows, title: String, subtitle: String, scroll: String, depth: Int): String {
        rows = content
        val data = buildJsonObject {
            put("id", id); put("depth", depth); put("face", face)
            put("title", title); put("sub", subtitle)
            put("scroll", scroll); put("rows", JsonArray(content.rows))
        }
        if (data != previous) {
            previous = data
            revision++
            payload = JsonObject(data + ("rev" to JsonPrimitive(revision))).toString()
        }
        return payload
    }
}
