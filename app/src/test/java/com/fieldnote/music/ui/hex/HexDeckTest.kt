package com.fieldnote.music.ui.hex

import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class HexDeckTest {
    @Test fun eachFaceMaintainsItsOwnHistoryAndBackTarget() {
        val d = HexDeck()
        val pages = listOf("DAILY", "PLAYER", "QUEUE", "CALENDAR", "ACCOUNTS", "MACHINE", "DESK", "NOTES")
        pages.forEachIndexed { i, route ->
            assertTrue(d.handle("panel", "$i:$route"))
            assertFalse(d.handle("panel", "$i:PULSE"))
        }
        val daily = d.layers(0).single()
        d.select(0)
        assertTrue(d.push(0, "ARTIST", "artist"))
        d.select(1)
        assertTrue(d.pop())
        assertFalse(d.canGoBack)
        assertEquals(2, d.layers(0).size)
        d.select(0)
        assertTrue(d.canGoBack)
        assertTrue(d.pop())
        assertSame(daily, d.layers(0).single())
        (2..7).forEach { assertEquals(pages[it], d.layers(it).single().route) }
    }

    @Test fun rejectStaleBackAndCommandsOnHiddenOrChangedLayers() {
        val d = HexDeck()
        d.handle("panel", "0:DAILY")
        val layer = d.layers(0).single()
        var count = 0
        val rows = HexRows().apply { row("播放") { count++ } }
        layer.render(rows, "日推", "", "", 1)
        val old = "${layer.id}:${layer.revision}:0:"
        d.push(0, "MENU")
        assertFalse(d.handle("action", old))
        assertFalse(d.handle("prevPage", "0:${layer.id}"))
        assertTrue(d.pop())
        assertTrue(d.handle("action", old))
        layer.render(HexRows().apply { row("删除") { count-- } }, "日推", "", "", 1)
        assertFalse(d.handle("action", old))
        assertEquals(1, count)
        assertTrue(d.handle("prevPage", "0:${layer.id}"))
        assertFalse(d.handle("prevPage", "0:${layer.id}"))
    }

    @Test fun unchangedDisplayUsesNewestCallbacksWithoutRetransmission() {
        val layer = HexLayer(4L, 0, "SEARCH", null)
        var song = 0
        fun draw(i: Int) = layer.render(HexRows().apply { row("同名") { song = i } }, "搜索", "", "", 1)
        assertEquals(draw(1), draw(2))
        assertTrue(layer.rows.dispatch(0, ""))
        assertEquals(2, song)
    }

    @Test fun malformedIntentsAndInvalidFacesCannotMutateStacks() {
        val d = HexDeck()
        listOf("8:DAILY", "-1:DAILY", "0:DELETE_NOTE", "0:", "2", "0:javascript").forEach {
            assertFalse(d.handle("panel", it))
        }
        assertFalse(d.handle("prevPage", "3:NaN"))
        assertFalse(d.handle("action", ""))
        assertFalse(d.canGoBack)
        assertTrue(d.handle("panel", "4:ACCOUNTS:NCM"))
        assertEquals("NCM", d.layers(4).single().arg)
        assertTrue(d.handle("panel", "3:DIARY:2026-12-24"))
        assertEquals("2026-12-24", d.layers(3).single().arg)
    }

    @Test fun editorPreservesUnicodeDelimitersAndRejectsOversizeMessages() {
        val d = HexDeck()
        d.handle("panel", "3:DIARY")
        var value = ""
        val layer = d.layers(3).single()
        layer.render(HexRows().apply { input("正文", multiline = true) { value = it } }, "", "", "", 1)
        val note = "🎄: hello|world\nopen|DAILY <>"
        val prefix = "${layer.id}:${layer.revision}:0:"
        assertTrue(d.handle("action", prefix + note))
        assertFalse(d.handle("action", prefix + "x".repeat(32769)))
        assertEquals(note, value)
    }

    @Test fun allEntryPointsHaveAnImplementationAndNoDuplicatedOwners() {
        val routes = listOf(hexLibraryRoutes, hexSettingsRoutes, hexPlayerRoutes, setOf("RECENT", "MACHINE", "COLOR"))
        for (page in HexPage.entries) assertEquals(page.name, 1, routes.count { page.name in it })
        assertEquals(routes.flatten().size, routes.flatten().toSet().size)
        assertTrue(HexProtocol.assets.containsAll(listOf("flip.js","flip.css")))
    }

    @Test fun transportOnlyExposesDisplayData() {
        val song = Track("secret-id", SourceType.NCM, "secret-source", "<svg>", "A|B", "secret-url", 100)
        val h = HexLayer(1, 0, "DAILY", null)
        val packet = h.render(HexRows().apply { song(song) {} }, "日推", "DAILY", "0", 1)
        assertFalse(packet.contains("secret"))
        assertEquals("<svg>", Json.parseToJsonElement(packet).jsonObject["rows"]!!.jsonArray.single().jsonObject["t"]!!.jsonPrimitive.content)
    }
}
