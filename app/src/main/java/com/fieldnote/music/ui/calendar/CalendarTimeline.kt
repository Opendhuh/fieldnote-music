package com.fieldnote.music.ui.calendar

import com.fieldnote.music.data.local.dao.CalendarPlay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

internal const val DAY_COUNT = 30
internal const val WEEK_COUNT = 7
internal const val ALL_HOURS = -1

/** Midnight boundaries in local civil time, including 23/25 hour DST days. */
internal data class ListeningWindow(val today: LocalDate, val zone: ZoneId) {
    val dates: List<LocalDate> = List(DAY_COUNT) { today.minusDays((DAY_COUNT - 1 - it).toLong()) }
    val startMillis: Long = dates.first().atStartOfDay(zone).toInstant().toEpochMilli()
    val endExclusiveMillis: Long = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun selectedIndex(key: String): Int =
        dates.indexOfFirst { it.toString() == key }.takeIf { it >= 0 } ?: dates.lastIndex

    /** The chart, summary and minute list all share the same conversion. Input is newest first. */
    fun group(plays: List<CalendarPlay>): List<ListeningDay> {
        val rows = List(DAY_COUNT) { mutableListOf<TimedPlay>() }
        for (play in plays) {
            if (play.playedAtMillis !in startMillis until endExclusiveMillis) continue
            val local = Instant.ofEpochMilli(play.playedAtMillis).atZone(zone)
            val index = (local.toLocalDate().toEpochDay() - dates.first().toEpochDay()).toInt()
            rows[index] += TimedPlay(play, local.toLocalTime())
        }
        return rows.map(::ListeningDay)
    }

    companion object {
        fun current(): ListeningWindow {
            val zone = ZoneId.systemDefault()
            return ListeningWindow(LocalDate.now(zone), zone)
        }
    }
}

internal data class TimedPlay(val item: CalendarPlay, val time: LocalTime)

internal class ListeningDay(val plays: List<TimedPlay>) {
    private val byHour = plays.groupBy { it.time.hour }
    fun at(hour: Int): List<TimedPlay> = if (hour == ALL_HOURS) plays else byHour[hour].orEmpty()
    val mostPlayed = plays.groupingBy { it.item.trackId }.eachCount().maxByOrNull { it.value }
        ?.let { count -> plays.first { it.item.trackId == count.key }.item.title to count.value }
}

internal fun weekStart(selected: Int, previous: Int? = null): Int {
    val last = DAY_COUNT - WEEK_COUNT
    return when {
        previous == null && selected >= last -> last
        previous == null -> selected - WEEK_COUNT / 2
        selected < previous -> selected
        selected >= previous + WEEK_COUNT -> selected - WEEK_COUNT + 1
        else -> previous
    }.coerceIn(0, last)
}

internal data class CalendarPick(val index: Int, val hour: Int)

/** All dimensions in pixels, shared by the renderer and the touch hit test. */
internal class CalendarGrid(
    width: Float,
    height: Float,
    val columns: Int,
    val textWidth: Float,
    val textHeight: Float
) {
    val left = textWidth * 1.22f
    val top = textHeight * .5f
    val bottom = (height - textHeight * 2.45f).coerceAtLeast(top + 1f)
    val stepX = ((width - left - textWidth * .52f) / columns).coerceAtLeast(1f)
    val stepY = (bottom - top) / 24f
    fun x(index: Int) = left + (index + .5f) * stepX
    fun y(hour: Int) = top + (hour + .5f) * stepY

    fun pick(px: Float, py: Float, selected: Int): CalendarPick {
        val column = if (px < left) selected else ((px - left) / stepX).toInt()
        val hour = if (py >= bottom) ALL_HOURS else ((py - top) / stepY).toInt().coerceIn(0, 23)
        return CalendarPick(column.coerceIn(0, columns - 1), hour)
    }

    /** Keep the selected date visible even if its label would collide with a regular tick. */
    fun dateTicks(selected: Int): List<Int> {
        val ticks = mutableListOf(selected)
        val stride = if (columns == WEEK_COUNT) 1 else 5
        for (i in listOf(0, columns - 1) + (0 until columns step stride)) {
            if (ticks.all { abs(x(i) - x(it)) >= textWidth * 1.04f }) ticks += i
        }
        return ticks.sorted()
    }
}
