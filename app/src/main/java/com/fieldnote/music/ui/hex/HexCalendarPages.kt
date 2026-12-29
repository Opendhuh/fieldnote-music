package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import androidx.room.withTransaction
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.AppDatabase
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.ui.calendar.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val dayLabel = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT)

private data class NoteId(val date: String, val id: Long)
private fun isoDate(input: Any?) =
    (input as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

@Composable
internal fun HexPanel.CalendarPage() {
    when (route) {
        "DIARY" -> JournalEditor(arg as? DiaryEntryEntity)
        "NOTES" -> Archive()
        "NOTE" -> ReadNote(arg as NoteId)
        "DELETE_NOTE" -> DeleteNote(arg as DiaryEntryEntity)
        else -> Timeline()
    }
}

@Composable
private fun HexPanel.Timeline() {
    val dao = app.database.diaryCalendarDao()
    var window by remember { mutableStateOf(ListeningWindow.current()) }
    var date by remember { mutableStateOf(isoDate(arg)) }
    var weekly by remember { mutableStateOf(false) }
    var showingNotes by remember { mutableStateOf(false) }
    var filter by remember { mutableIntStateOf(ALL_HOURS) }
    var first by remember { mutableIntStateOf(weekStart(window.selectedIndex(date.toString()))) }
    // A face can remain mounted across midnight. Re-evaluate local time zone
    // boundaries without refreshing the database every time playback ticks.
    LaunchedEffect(top) {
        while (top) {
            val updated = ListeningWindow.current()
            if (window != updated) {
                if (date == window.today || date !in updated.dates) date = updated.today
                window = updated
                filter = ALL_HOURS
            }
            delay(60_000)
        }
    }
    val today = window
    val selected = today.selectedIndex(date.toString())
    val dates = today.dates
    val dayKey = dates[selected].toString()
    val days by remember(dao, today) {
        dao.observeCalendarPlays(today.startMillis, today.endExclusiveMillis)
            .map { today.group(it) }.flowOn(Dispatchers.Default)
    }.collectAsState(initial = emptyList())
    val diaryDates by remember(dao) { dao.observeAllDiaryDates().map { it.toSet() } }
        .collectAsState(initial = emptySet())
    val notes = if (showingNotes) key(dayKey) {
        remember { dao.observeDiariesByDate(dayKey) }.collectAsState(initial = emptyList()).value
    } else emptyList()
    val day = days.getOrNull(selected)
    val plays = day?.at(filter).orEmpty()
    val week = if (weekly) weekStart(selected, first) else 0
    val visible = week until week + if (weekly) WEEK_COUNT else DAY_COUNT
    val counts = remember(days, visible) {
        visible.map { i -> List(24) { hour -> days.getOrNull(i)?.at(hour)?.size ?: 0 } }
    }
    val range = rememberHexRange(if (showingNotes) notes.size else plays.size, Triple(dayKey, showingNotes, filter))
    fun choose(index: Int) {
        if (index !in dates.indices) return
        date = dates[index]
        first = weekStart(index, week)
        filter = ALL_HOURS
    }
    page("听歌日历", "CAL  /  ${visible.sumOf { days.getOrNull(it)?.plays?.size ?: 0 }} 次", "${range.number}") {
        actions {
            key("30 天", !weekly) { weekly = false }
            key("7 天", weekly) { weekly = true; first = weekStart(selected) }
            key("写日记") { push("DIARY", dayKey) }
        }
        val labels = visible.map { dates[it].format(dayLabel) + if (dates[it].toString() in diaryDates) "◆" else "" }
        grid(counts, selected - week, labels) { choose(week + it) }
        section("点选日期 · 亮度表示次数 · ◆ 日记")
        actions {
            if (selected > 0) key("←") { choose(selected - 1) }
            key(dates[selected].format(dayLabel), true) { choose(dates.lastIndex) }
            if (selected < dates.lastIndex) key("→") { choose(selected + 1) }
        }
        if (!showingNotes && filter == ALL_HOURS) {
            day?.mostPlayed?.takeIf { it.second > 1 }?.let { (name, total) ->
                row("循环《$name》", end = "$total 次")
            }
        }
        actions {
            key("听歌记录", !showingNotes) { showingNotes = false }
            key("音乐日记", showingNotes) { showingNotes = true; filter = ALL_HOURS }
            key("切片") { push("NOTES") }
        }
        if (showingNotes) {
            if (notes.isEmpty()) text("这一天还没有日记。")
            range.controls(this)
            for (i in range.indices) noteLink(notes[i], this)
        } else {
            val hours = (0..23).filter { day?.at(it)?.isNotEmpty() == true }
            if (hours.isNotEmpty()) {
                val periods = listOf(ALL_HOURS) + hours
                val active = periods.indexOf(filter).coerceAtLeast(0)
                actions {
                    key("前时段") { filter = periods[(active + periods.size - 1) % periods.size] }
                    key(if (filter < 0) "全天" else "$filter 时", true) { filter = ALL_HOURS }
                    key("后时段") { filter = periods[(active + 1) % periods.size] }
                }
            }
            section("$dayKey  /  ${plays.size} 次")
            if (day == null) text("读取记录中…") else if (plays.isEmpty()) text("这个时段没有记录。")
            range.controls(this)
            for (i in range.indices) {
                val timed = plays[i]
                val item = timed.item
                row(item.title, "${item.artist} · ${item.source}", timed.time.format(clock)) {
                    memory.recall(HexCue(item.trackId, 0L))
                }
            }
        }
        range.controls(this)
    }
}

private fun HexPanel.noteLink(note: DiaryEntryEntity, rows: HexRows) {
    val detail = listOfNotNull(note.linkedTitle, note.lyricTimestampMs?.let(::formatMillis)).joinToString(" · ")
    rows.row(note.content.take(90).ifBlank { note.linkedTitle ?: "音乐日记" }, detail, note.moodTag) {
        push("NOTE", NoteId(note.dateKey, note.id))
    }
}

@Composable
private fun HexPanel.Archive() {
    val dao = app.database.diaryCalendarDao()
    val marks by remember { dao.observeRecentSlices() }.collectAsState(initial = emptyList())
    var all by remember { mutableStateOf(false) }
    val dates by remember { dao.observeAllDiaryDates().map { it.sortedDescending() } }
        .collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf<String?>(null) }
    val date = selected?.takeIf { it in dates }
    val notes = if (all && date != null) key(date) {
        remember { dao.observeDiariesByDate(date) }.collectAsState(initial = emptyList()).value
    } else emptyList()
    val range = rememberHexRange(if (date == null) dates.size else notes.size, date)
    page("记忆切片", "MEMORY  /  ${marks.size}", "$all:$date:${range.number}") {
        actions {
            key("最近切片", !all) { all = false }
            key("日记归档", all) { all = true; selected = null }
        }
        if (!all) {
            if (marks.isEmpty()) text("长按记忆刻盘中心，或在日记中插入音乐切片。")
            for (mark in marks) {
                row(mark.linkedTitle ?: "音乐切片", mark.linkedArtist.orEmpty(), formatMillis(mark.lyricTimestampMs)) {
                    memory.recall(HexCue(mark.linkedTrackId, mark.lyricTimestampMs))
                }
            }
        } else {
            if (dates.isEmpty()) text("还没有音乐日记。")
            range.controls(this)
            if (date == null) {
                for (i in range.indices) row(dates[i], end = "→") { selected = dates[i] }
            } else {
                row(date, end = "全部日期") { selected = null }
                for (i in range.indices) noteLink(notes[i], this)
            }
            range.controls(this)
        }
    }
}

@Composable
private fun HexPanel.ReadNote(ref: NoteId) {
    val dao = app.database.diaryCalendarDao()
    val notes by remember { dao.observeDiariesByDate(ref.date) }.collectAsState(initial = null)
    val entry = notes?.firstOrNull { it.id == ref.id }
    page("音乐日记", ref.date) {
        if (entry == null) text(if (notes == null) "正在读取…" else "这条日记已被删除。")
        else {
            section(entry.moodTag)
            entry.linkedTitle?.let { row(it, entry.linkedArtist.orEmpty(), entry.linkedSource.orEmpty()) }
            text(entry.content)
            entry.lyricTimestampMs?.let { ms ->
                row(entry.lyricQuote ?: "旋律切片", "回听切片", formatMillis(ms)) {
                    val link = entry.linkedTrackId
                    if (!link.isNullOrBlank()) memory.recall(HexCue(link, ms)) else toast("原切片缺少曲目标识")
                }
            }
            actions {
                key("编辑") { push("DIARY", entry) }
                key("删除") { push("DELETE_NOTE", entry) }
            }
        }
    }
}

/** Guard edits and deletes against another face changing or removing the same note. */
private suspend fun AppDatabase.updateNote(original: DiaryEntryEntity?, result: DiaryEntryEntity?): Boolean =
    withTransaction {
        val dao = diaryCalendarDao()
        if (original != null && dao.getDiaryById(original.id) != original) return@withTransaction false
        if (result != null) dao.upsertDiary(result)
        else dao.deleteDiaryById(requireNotNull(original).id)
        true
    }

@Composable
private fun HexPanel.DeleteNote(entry: DiaryEntryEntity) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    page("删除这篇日记？", entry.dateKey) {
        text(entry.content.take(120))
        actions {
            key("保留") { back() }
            key(if (busy) "删除中…" else "确认删除", true) {
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            if (app.database.updateNote(entry, null)) toast("已删除")
                            else toast("日记已变化，请重新打开")
                            back()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            toast("删除失败，请重试")
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HexPanel.JournalEditor(existing: DiaryEntryEntity?) {
    val dateKey = remember { existing?.dateKey ?: isoDate(arg).toString() }
    val player = app.playerController
    val draft = remember { HexCalendarDraft(dateKey, existing, player.state.value.currentTrack) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val song by remember { player.state.map { it.currentTrack }.distinctUntilChanged() }
        .collectAsState(initial = player.state.value.currentTrack)
    LaunchedEffect(song) {
        if (draft.trackId == null && song != null) {
            draft.link(song)
        }
    }
    fun save(value: String) {
        if (busy) return
        draft.content = value
        val note = draft.entry(System.currentTimeMillis())
        busy = true
        scope.launch {
            try {
                if (app.database.updateNote(existing, note)) {
                    toast("日记已保存")
                    back()
                } else toast("日记已变化，本次未覆盖，请重新打开")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast("保存失败，草稿已保留")
            } finally {
                busy = false
            }
        }
    }
    page(if (existing == null) "写日记" else "编辑日记", dateKey) {
        row(draft.title ?: "未绑定歌曲", end = draft.mood)
        val moods = listOf("深夜", "雨夜", "燃", "放空")
        moods.chunked(2).forEach { group ->
            actions {
                group.forEach { value ->
                    key(value, value == draft.mood) { draft.mood = value }
                }
            }
        }
        draft.stamp?.let { ms ->
            row(draft.quote ?: "旋律切片", "回听切片", formatMillis(ms)) {
                draft.trackId?.let { memory.recall(HexCue(it, ms)) } ?: toast("原切片缺少曲目标识")
            }
        }
        row("插入当前音乐切片", "保留这一秒的播放位置") {
            if (!draft.capture(player.state.value)) toast("请先播放日记关联的歌曲")
        }
        if (draft.content.length <= 32_768) {
            input("写下今天听歌时的心情…", initial = draft.content, multiline = true,
                submit = if (busy) "保存中…" else "保存", onSubmit = ::save)
        } else text("内容过长，无法在翻屏编辑器中修改。原文已完整保留。")
    }
}
