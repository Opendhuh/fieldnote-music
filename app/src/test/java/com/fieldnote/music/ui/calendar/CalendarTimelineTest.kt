package com.fieldnote.music.ui.calendar

import com.fieldnote.music.data.local.dao.CalendarPlay
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalendarTimelineTest {
    private fun play(time: Long, id: Long = time, track: String = "NCM:10") =
        CalendarPlay(id, track, "同名歌", "Artist", "NCM", time)

    @Test fun selectedDateDoesNotJumpToLastColumnAndWindowSpansNewYear() {
        val window = ListeningWindow(LocalDate.parse("2026-01-15"), ZoneId.of("Asia/Shanghai"))
        assertEquals(30, window.dates.size)
        assertEquals(0, window.selectedIndex("2025-12-17"))
        assertEquals(14, window.selectedIndex("2025-12-31"))
        assertEquals(15, window.selectedIndex("2026-01-01"))
        assertEquals(29, window.selectedIndex("not-in-range"))
    }

    @Test fun localMidnightBoundariesAreExclusiveAtTheEnd() {
        val window = ListeningWindow(LocalDate.parse("2026-01-15"), ZoneId.of("Asia/Shanghai"))
        val start = Instant.parse("2025-12-16T16:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-01-15T16:00:00Z").toEpochMilli()
        val days = window.group(listOf(play(end), play(end - 1), play(start), play(start - 1)))
        assertEquals(2, days.sumOf { it.plays.size })
        assertEquals(0, days.first().at(0).single().time.minute)
        assertEquals(59, days.last().at(23).single().time.minute)
        assertTrue(days[7].at(ALL_HOURS).isEmpty())
    }

    @Test fun repeatedDstHourRetainsEveryMinuteAndMissingHourIsEmpty() {
        val zone = ZoneId.of("America/New_York")
        val fall = ListeningWindow(LocalDate.parse("2026-11-01"), zone)
        val fallDay = fall.group(listOf(
            play(Instant.parse("2026-11-01T06:43:00Z").toEpochMilli()),
            play(Instant.parse("2026-11-01T05:08:00Z").toEpochMilli())
        )).last()
        assertEquals(listOf(43, 8), fallDay.at(1).map { it.time.minute })
        val spring = ListeningWindow(LocalDate.parse("2026-03-08"), zone)
        val springDay = spring.group(listOf(
            play(Instant.parse("2026-03-08T07:00:00Z").toEpochMilli()),
            play(Instant.parse("2026-03-08T06:59:00Z").toEpochMilli())
        )).last()
        assertEquals(1, springDay.at(1).size)
        assertTrue(springDay.at(2).isEmpty())
        assertEquals(1, springDay.at(3).size)
    }

    @Test fun reGroupingAfterTimeZoneChangeKeepsChartAndMinuteDetailsAligned() {
        val date = LocalDate.parse("2026-01-16")
        val row = play(Instant.parse("2026-01-15T19:08:00Z").toEpochMilli())
        val utc = ListeningWindow(date, ZoneId.of("UTC")).group(listOf(row))
        val india = ListeningWindow(date, ZoneId.of("Asia/Kolkata")).group(listOf(row))
        assertEquals(8, utc[28].at(19).single().time.minute)
        assertEquals(38, india[29].at(0).single().time.minute)
        assertTrue(india[28].plays.isEmpty())
    }

    @Test fun highCountsAreNeverCappedAndIdenticalTitlesRemainSeparate() {
        val window = ListeningWindow(LocalDate.parse("2026-01-15"), ZoneId.of("Asia/Shanghai"))
        val rows = List(520) { play(window.endExclusiveMillis-1-it, it.toLong(), if(it<300) "NCM:5" else "NCM:7") }
        val day = window.group(rows).last()
        assertEquals(520, day.at(23).size)
        assertEquals(day.at(ALL_HOURS), day.at(23))
        assertEquals(300, day.mostPlayed?.second)
    }

    @Test fun zoomRetainsSelectedDateAndMovesOneDayAcrossBounds() {
        assertEquals(0, weekStart(0))
        assertEquals(9, weekStart(12))
        assertEquals(9, weekStart(15, previous = 9))
        assertEquals(10, weekStart(16, previous = 9))
        assertEquals(23, weekStart(29))
        assertEquals(22, weekStart(22, previous = 23))
    }

    @Test fun everyMarkerMapsToItsOwnTimeAndAxisLabelResetsToAllDay() {
        for (n in listOf(7,30)) {
            val grid = CalendarGrid(345f, 242f, n, 33f, 11f)
            for (index in 0 until n) {
                for (hour in 0..23) {
                    assertEquals(CalendarPick(index, hour), grid.pick(grid.x(index), grid.y(hour), 0))
                }
                val ticks = grid.dateTicks(index)
                assertTrue(index in ticks)
                assertTrue(ticks.zipWithNext().all { (a,b) -> grid.x(b)-grid.x(a) >= grid.textWidth })
                if (n==7) assertEquals(7, ticks.size)
                assertEquals(CalendarPick(index, ALL_HOURS), grid.pick(grid.x(index), grid.bottom + 16, 0))
            }
            assertEquals(CalendarPick(3, 0), grid.pick(0f, -2f, 3))
            assertEquals(CalendarPick(n-1, 23), grid.pick(360f, grid.y(23), 0))
        }
    }
}
