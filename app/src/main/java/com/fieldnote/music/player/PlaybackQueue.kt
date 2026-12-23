package com.fieldnote.music.player

import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.Track
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

enum class QueueKind { NORMAL, PULSE, NEXT, TAIL }

private val ids = AtomicLong()

/** A song can occur more than once, including twice in the same batch of requests. */
data class QueueEntry(
    val track: Track,
    val kind: QueueKind = QueueKind.NORMAL,
    val id: Long = ids.incrementAndGet(),
    val fromPulse: Boolean = kind == QueueKind.PULSE
) {
    fun ordinary() = copy(kind = if (fromPulse) QueueKind.PULSE else QueueKind.NORMAL)
}

/** Immutable queue shared by the player, notification controls and queue editor. */
data class PlaybackQueue(
    val entries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val sessionId: Long = ids.incrementAndGet()
) {
    val current get() = entries.getOrNull(currentIndex)
    val tracks = entries.map { it.track }

    fun index(id: Long) = entries.indexOfFirst { it.id == id }

    private fun edited(rows: List<QueueEntry>, selected: Long? = current?.id): PlaybackQueue {
        val index = if (selected == null) -1 else rows.indexOfFirst { it.id == selected }
        // Only the contiguous requests immediately after the playing item get priority.
        // A drag out of that group, or an explicit jump past a request, releases it.
        var end = index + 1
        while (rows.getOrNull(end)?.kind == QueueKind.NEXT) end++
        val normalized = rows.mapIndexed { i, row ->
            when {
                row.kind == QueueKind.NEXT && (i <= index || i >= end) -> row.ordinary()
                row.kind == QueueKind.TAIL && i == index -> row.ordinary()
                else -> row
            }
        }
        return copy(entries = normalized, currentIndex = index)
    }

    fun select(id: Long): PlaybackQueue =
        if (index(id) < 0) this else edited(entries, id)

    fun playNow(track: Track): PlaybackQueue {
        val row = QueueEntry(track)
        return edited(entries.toMutableList().apply { add(currentIndex + 1, row) }, row.id)
    }

    /** With an existing ID, move that specific occurrence. From the library always add a new one. */
    fun enqueue(track: Track, next: Boolean, existing: Long? = null): PlaybackQueue {
        val rows = entries.toMutableList()
        val item = if (existing == null) QueueEntry(track) else {
            val from = index(existing)
            if (from < 0 || from == currentIndex) return this
            rows.removeAt(from)
        }
        var at = rows.size
        if (next) {
            val playing = current?.id
            at = rows.indexOfFirst { it.id == playing } + 1
            while (rows.getOrNull(at)?.kind == QueueKind.NEXT) at++
        }
        rows.add(at, item.copy(kind = if (next) QueueKind.NEXT else QueueKind.TAIL))
        return edited(rows)
    }

    /** Drop at the target's original index. Moving across the playing row never changes its ID. */
    fun move(id: Long, target: Long): PlaybackQueue {
        val from = index(id)
        val to = index(target)
        if (from < 0 || to < 0 || from == to) return this
        val rows = entries.toMutableList()
        val row = rows.removeAt(from)
        val playing = current?.id
        val afterCurrent = rows.indexOfFirst { it.id == playing } + 1
        // A non-request dropped into a run of requests becomes part of that run.
        val inRequests = id != playing && to >= afterCurrent && rows.getOrNull(to)?.kind == QueueKind.NEXT
        rows.add(to, when {
            inRequests -> row.copy(kind = QueueKind.NEXT)
            row.kind == QueueKind.TAIL -> row.ordinary()
            else -> row
        })
        return edited(rows)
    }

    fun nextIndex(mode: LoopMode, random: Random = Random.Default): Int {
        if (entries.isEmpty()) return -1
        if (currentIndex < 0 || entries.size == 1) return 0
        val after = (currentIndex + 1) % entries.size
        if (mode != LoopMode.SHUFFLE || entries[after].kind == QueueKind.NEXT) return after
        val pick = random.nextInt(entries.size - 1)
        return if (pick >= currentIndex) pick + 1 else pick
    }

    companion object {
        fun start(tracks: List<Track>, index: Int, pulse: Boolean = false): PlaybackQueue {
            require(index in tracks.indices)
            val kind = if (pulse) QueueKind.PULSE else QueueKind.NORMAL
            return PlaybackQueue(tracks.map { QueueEntry(it, kind) }, index)
        }
    }
}

/** Cache one shuffle draw, so prefetch and actual playback choose the same occurrence. */
internal class NextSelection {
    private var order: PlaybackQueue? = null
    private var mode: LoopMode? = null
    private var index = -1

    fun peek(queue: PlaybackQueue, loop: LoopMode): Int {
        if (order !== queue || mode != loop) {
            order = queue
            mode = loop
            index = queue.nextIndex(loop)
        }
        return index
    }
}

data class QueueEdit(val before: PlaybackQueue, val revision: Long) {
    fun restore(state: PlaybackUiState, activeRevision: Long): PlaybackUiState? {
        if (revision != activeRevision || before.current?.id != state.order.current?.id) return null
        return state.copy(order = before)
    }
}
