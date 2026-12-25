package com.fieldnote.music.ui.hex

import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackQueue
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class HexProtocolTest {
    private val track = Track("private-id", SourceType.LOCAL, "content://private", "A|B & <C>",
        "歌手", "https://private", 90_000)
    private val queue = PlaybackQueue.start(List(20) { track }, 18)
    private val current = queue.current!!.id
    private val state = PlaybackUiState(currentTrack = track, order = queue, durationMs = track.durationMs)

    @Test fun lateSeekDoesNotAffectAnotherOccurrence() {
        val input = "$current:22123"
        assertEquals(22123L, HexProtocol.position(input, state))
        assertNull(HexProtocol.position(input, state.copy(order = queue.select(queue.entries.first().id))))
        assertNull(HexProtocol.position(input, state.copy(isLoading = true)))
        assertNull(HexProtocol.position(input, state.copy(errorMessage = "offline")))
        assertNull(HexProtocol.position("$current:-1", state))
        assertNull(HexProtocol.position("$current:NaN", state))
        assertEquals(90000L, HexProtocol.position("$current:90001", state))
    }

    @Test fun visibleRowsKeepQueueIdentityAtBothEnds() {
        fun rows(order: PlaybackQueue) = Json.parseToJsonElement(HexProtocol.queue(order)).jsonObject["rows"]!!.jsonArray
        assertEquals(0, rows(PlaybackQueue()).size)
        assertEquals(6, rows(queue).size)
        val tokens = rows(queue).map { it.jsonObject["id"]!!.jsonPrimitive.long }
        assertEquals(queue.entries.takeLast(6).map { it.id }, tokens)
        val first = queue.entries.first().id
        assertEquals(first, rows(queue.select(first)).first().jsonObject["id"]!!.jsonPrimitive.long)
        assertEquals(current to first, HexProtocol.move("$current:$first", queue))
        assertNull(HexProtocol.move("$current:$current", queue))
        assertNull(HexProtocol.move("$current:$first", PlaybackQueue()))
    }

    @Test fun eventPayloadsExcludeLocalPathsAndLogins() {
        val status = HexProtocol.status(state, true)
        assertEquals(track.title, Json.parseToJsonElement(status).jsonObject["title"]!!.jsonPrimitive.content)
        val accounts = listOf(AccountState(SourceType.NCM, true, "private user", "private cookie"))
        val payloads = status + HexProtocol.queue(queue) + HexProtocol.library(accounts, 2, 1, false, false)
        assertFalse(payloads.contains("private"))
    }

    @Test fun persistOnlyBoundedCameraAndFinishes() {
        val good = """{"q":[0,0,0,1],"scale":1,"shell":"#FF491d","finish":1,"color":0,"soft":false}"""
        assertTrue(HexProtocol.validPose(good))
        assertFalse(HexProtocol.validPose(good.replace("0,0,0,1","0,0,0,0")))
        assertFalse(HexProtocol.validPose(good.replace("#FF491d","url(content://file)")))
        assertFalse(HexProtocol.validPose(good.replace("false","false,\"track\":123")))
        assertFalse(HexProtocol.validPose("not json"))
    }
}
