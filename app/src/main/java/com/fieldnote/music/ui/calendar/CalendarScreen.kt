package com.fieldnote.music.ui.calendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.fieldnote.music.core.theme.FieldnoteColors as Palette
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.theme.neumorphicRaised
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.dao.DiaryCalendarDao
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val dateTitle = DateTimeFormatter.ofPattern("M月d日", Locale.ROOT)
private val monthDay = DateTimeFormatter.ofPattern("MM.dd", Locale.ROOT)
private val shortWeek = DateTimeFormatter.ofPattern("E", Locale.SIMPLIFIED_CHINESE)

@Composable
fun CalendarScreen(
    dao: DiaryCalendarDao,
    selectedDateKey: String,
    onSelectDate: (String) -> Unit,
    onCreateDiary: (String) -> Unit,
    onEditDiary: (DiaryEntryEntity) -> Unit,
    onDeleteDiary: (Long) -> Unit,
    onPlaySlice: (String?, Long) -> Unit
) {
    val context = LocalContext.current
    var window by remember { mutableStateOf(ListeningWindow.current()) }
    val latestDate by rememberUpdatedState(selectedDateKey)
    val selectDate by rememberUpdatedState(onSelectDate)
    var hour by rememberSaveable { mutableIntStateOf(ALL_HOURS) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var first by rememberSaveable { mutableIntStateOf(0) }
    var diaryTab by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var readingId by rememberSaveable { mutableStateOf<Long?>(null) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val next = ListeningWindow.current()
                if (next != window) {
                    if (latestDate == window.today.toString()) selectDate(next.today.toString())
                    window = next
                    hour = ALL_HOURS
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    // Query once per civil date range. Dragging over cells does not issue any history queries.
    val range = window
    val days = key(dao, range) {
        remember {
            dao.observeCalendarPlays(range.startMillis, range.endExclusiveMillis)
                .map { range.group(it) }.flowOn(Dispatchers.Default)
        }.collectAsState(initial = null).value
    }
    val diaryDates by remember(dao) { dao.observeAllDiaryDates().map { it.toSet() } }
        .collectAsState(initial = emptySet())
    val dates = window.dates
    val selected = remember(window, selectedDateKey) { window.selectedIndex(selectedDateKey) }
    val date = dates[selected]
    val keyDate = date.toString()
    LaunchedEffect(keyDate) { if (selectedDateKey != keyDate) selectDate(keyDate) }
    val columns = if (weekly) WEEK_COUNT else DAY_COUNT
    val start = if (weekly) weekStart(selected, first) else 0
    val last = start + columns - 1
    val day = days?.get(selected)
    val rows = day?.at(hour).orEmpty()
    val diaries = if (diaryTab) key(dao, keyDate) {
        remember { dao.observeDiariesByDate(keyDate) }.collectAsState(initial = null).value
    } else null
    val framework = Palette.FrameworkId
    val optical = Palette.IsVoid
    val heading = when (framework) {
        "paper", "maximal", "night" -> FontFamily.Serif
        "scope", "future", "alloy" -> FontFamily.Monospace
        else -> SansFont
    }
    val corners = RoundedCornerShape(Palette.Framework.radius.dp)
    val signal = Palette.AccentInk
    val ink = Palette.TextPrimary
    val thickRule = framework == "construct" || framework == "brutal" || framework == "alloy"
    val writeKey = when (framework) {
        "void_shards" -> Modifier
        "neu", "dark" -> Modifier.neumorphicRaised(Palette.Framework.radius.dp, 3.dp, 6.dp)
        "brutal" -> Modifier.drawBehind {
            drawRect(ink, topLeft = Offset(3.dp.toPx(), 3.dp.toPx()), size = size)
        }.background(Palette.SurfaceRaised).border(2.dp, ink)
        else -> Modifier.background(Palette.SurfaceRaised, corners).border(1.dp, Palette.BorderHairline, corners)
    }

    fun select(index: Int) {
        if (index !in dates.indices) return
        if (weekly) first = weekStart(index, start)
        selectDate(dates[index].toString())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Palette.CanvasBase).systemBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 170.dp)
    ) {
        item("header") {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("FIELDNOTE  /  CAL", color = Palette.AccentInk, fontFamily = MonoFont,
                        fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                    Text(if (framework == "maximal") "听歌日历 ✦" else "听歌日历",
                        color = Palette.TextPrimary, fontFamily = heading, fontWeight = FontWeight.Black, fontSize = 25.sp)
                }
                if (framework == "construct") {
                    Spacer(Modifier.size(50.dp, 44.dp).drawBehind {
                        drawLine(signal, Offset(size.width * .58f, 0f), Offset(size.width * .22f, size.height), 13.dp.toPx())
                        drawLine(ink, Offset(size.width * .82f, 0f), Offset(size.width * .46f, size.height), 3.dp.toPx())
                    })
                }
                Row(
                    writeKey.clip(corners).clickable(role = Role.Button) { onCreateDiary(keyDate) }
                        .heightIn(min = 44.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp), tint = Palette.AccentInk)
                    Text("写日记", Modifier.padding(start = 6.dp), color = Palette.TextPrimary, fontSize = 14.sp)
                }
            }
            if (!optical) HorizontalDivider(
                thickness = if (thickRule) 2.dp else 1.dp,
                color = if (thickRule) ink else Palette.BorderHairline
            )
            if (framework == "paper" || framework == "maximal") {
                HorizontalDivider(Modifier.padding(top = 2.dp), color = Palette.BorderHairline)
            }
        }
        item("period") {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    val fullYear = dates[start].year != dates[last].year
                    val end = if (fullYear) dates[last].toString().replace('-', '.') else dates[last].format(monthDay)
                    val interval = dates[start].toString().replace('-', '.') + " – " + end
                    val count = days?.let { list -> (start..last).sumOf { list[it].plays.size } }
                    if (optical) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(count?.let { String.format(Locale.US, "%,d", it) } ?: "—",
                                color = ink, fontFamily = SansFont, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                            Text(" 次播放", color = Palette.TextSecondary, fontSize = 12.sp)
                        }
                        Text(interval, fontSize = 11.sp, fontFamily = MonoFont, color = Palette.TextSecondary)
                    } else {
                        Text(interval, fontSize = 12.sp, fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold, color = Palette.TextPrimary)
                        Text(if (count == null) "读取记录中…" else "共播放 $count 次",
                            color = Palette.TextSecondary, fontSize = 12.sp)
                    }
                }
                for (week in listOf(false,true)) {
                    val active = weekly == week
                    Box(
                        Modifier.selectable(active, role = Role.Tab) {
                            if (week != weekly) {
                                first = if (week) weekStart(selected) else 0
                                weekly = week
                            }
                        }.heightIn(min = 48.dp).padding(start = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val tab = if (optical) Modifier.drawBehind {
                            if (active) drawLine(signal, Offset(0f, size.height), Offset(size.width, size.height), 1f)
                        } else Modifier.clip(corners).background(if (active) Palette.AccentLime else Palette.SurfaceRaised)
                        Text(if (week) "7 天" else "30 天",
                            tab.padding(horizontal = 11.dp, vertical = 7.dp),
                            color = if (!active) Palette.TextSecondary else if (optical) signal else Palette.OnAccent,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        item("grid") {
            if (days != null) {
                ListeningGrid(dates, days, diaryDates, start, columns, selected, hour) { index, value ->
                    select(index)
                    hour = value
                    diaryTab = false
                }
            } else Box(Modifier.fillMaxWidth().height(248.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Palette.AccentInk)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val brutal = framework == "brutal"
                if (optical) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        OpticalHeat.entries.forEach { level ->
                            if (level != OpticalHeat.EMPTY) Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size((2 * level.radius).dp).background(level.ink, CircleShape))
                                Text(level.legend, Modifier.padding(start = 4.dp), fontSize = 10.sp,
                                    fontFamily = MonoFont, color = Palette.TextSecondary)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).rotate(45f).background(ink))
                            Text("日记", Modifier.padding(start = 5.dp), fontSize = 10.sp, color = Palette.TextSecondary)
                        }
                    }
                } else listOf("1 次", "2–3 次", "4 次以上", "日记").forEachIndexed { index, label ->
                    if (index == 3) Spacer(Modifier.weight(1f))
                    val marker = when (index) {
                        0 -> Modifier.size(5.dp).background(ink.copy(alpha = .55f), CircleShape)
                        1 -> Modifier.size(6.dp).background(ink, CircleShape)
                        2 -> if (brutal) Modifier.size(8.dp).background(Color(0xFFDFFF37), CircleShape)
                            .border(1.dp, ink, CircleShape) else Modifier.size(8.dp).background(Palette.AccentInk, CircleShape)
                        else -> Modifier.size(5.dp).rotate(45f).background(ink)
                    }
                    Box(marker)
                    Text(label, Modifier.padding(start = 4.dp, end = if (index == 3) 0.dp else 9.dp),
                        fontSize = 11.sp, color = Palette.TextSecondary)
                }
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.Rounded.Info, "如何阅读日历", Modifier.size(17.dp), tint = Palette.TextSecondary)
                }
            }
            HorizontalDivider(color = Palette.BorderHairline)
        }
        item("day") {
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(date.format(dateTitle), fontFamily = heading, fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold, color = Palette.TextPrimary)
                Text(date.format(shortWeek), Modifier.weight(1f).padding(start = 6.dp), fontSize = 12.sp,
                    color = Palette.TextSecondary)
                if (day != null) Text((if (hour < 0) "全天 " else "时段 ") + "${rows.size} 次",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.TextPrimary)
                IconButton(onClick = { select(selected - 1) }, enabled = selected > 0) {
                    Icon(Icons.Rounded.ChevronLeft, "上一天",
                        tint = Palette.TextPrimary.copy(alpha = if (selected > 0) 1f else .38f))
                }
                IconButton(onClick = { select(selected + 1) }, enabled = selected < dates.lastIndex) {
                    Icon(Icons.Rounded.ChevronRight, "下一天",
                        tint = Palette.TextPrimary.copy(alpha = if (selected < dates.lastIndex) 1f else .38f))
                }
            }
            if (hour == ALL_HOURS && !diaryTab) day?.mostPlayed?.takeIf { it.second > 1 }?.let { (song, count) ->
                Text("循环《$song》$count 次", color = Palette.TextSecondary,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                for (tab in listOf(false,true)) {
                    val active = tab == diaryTab
                    Column(Modifier.selectable(active, role = Role.Tab) {
                        diaryTab = tab
                        if (tab) hour = ALL_HOURS
                    }.width(IntrinsicSize.Max).padding(end = 14.dp)) {
                        Text(if (tab) "音乐日记" else "听歌记录", Modifier.padding(vertical = 13.dp),
                            fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            color = if (active) Palette.AccentInk else Palette.TextSecondary)
                        HorizontalDivider(color = if (active) Palette.AccentInk else Color.Transparent,
                            thickness = 3.dp)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!diaryTab) HourFilter(hour) { hour = it }
                else diaries?.let { Text("${it.size} 篇", color = Palette.TextSecondary, fontSize = 13.sp) }
            }
            HorizontalDivider(color = Palette.BorderHairline)
        }
        if (diaryTab) {
            if (diaries.isNullOrEmpty()) item("empty-diary") {
                EmptyMessage(if (diaries == null) "正在读取日记…" else "这一天还没有日记，点右上角「写日记」记录此刻。")
            }
            items(diaries.orEmpty(), key = { "diary-${it.id}" }) { diary ->
                Row(
                    Modifier.fillMaxWidth().clickable { readingId = diary.id }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(Instant.ofEpochMilli(diary.updatedAtMillis).atZone(window.zone).format(clock),
                        Modifier.width(51.dp), color = Palette.TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    Column(Modifier.weight(1f)) {
                        Text(diary.content.ifBlank { "（无正文内容）" }, color = Palette.TextPrimary, fontSize = 14.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        diary.linkedTitle?.let { title ->
                            Text("♪ $title" + diary.lyricTimestampMs?.let { " · ${formatMillis(it)}" }.orEmpty(),
                                color = Palette.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(diary.moodTag, Modifier.padding(start = 10.dp), color = Palette.AccentInk, fontSize = 12.sp)
                }
                HorizontalDivider(color = Palette.BorderHairline)
            }
        } else {
            if (rows.isEmpty()) item("no-plays") {
                EmptyMessage(when {
                    day == null -> "正在读取记录…"
                    hour < 0 -> "这一天没有播放记录"
                    else -> "这个时段没有播放记录"
                })
                if (hour >= 0) TextButton(onClick = { hour = ALL_HOURS }) {
                    Text("查看全天", color = Palette.AccentInk)
                }
            }
            items(rows, key = { "play-${it.item.id}" }) { play ->
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(play.time.format(clock), fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = Palette.TextSecondary)
                    Box(Modifier.size(6.dp).background(Palette.AccentInk, corners))
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(play.item.title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Bold,
                            fontSize = 15.sp, color = Palette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(play.item.artist, Modifier.widthIn(max = 90.dp),
                            fontSize = 12.sp, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(play.item.source, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Palette.TextSecondary)
                }
                HorizontalDivider(color = Palette.BorderHairline)
            }
        }
    }

    if (showHelp) AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text("如何读这张日历") },
        text = { Text("横轴为日期，纵轴为小时，${if (optical) "暗色小点表示没有播放，橙色表示播放至少 9 次。" else "浅色小点表示没有播放。"}每格是这一小时的播放次数，菱形标记当天有日记。\n\n点按或拖动选择时段，点下方日期查看全天。也可以用左右箭头选日期，在时段菜单中选择小时。\n\n播放记录按当前时区（${window.zone.id}）显示，日记保留原日期。") },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text("知道了", color = Palette.AccentInk) } }
    )

    readingId?.let { id ->
        diaries?.firstOrNull { it.id == id }?.let { entry ->
            DiaryReadDialog(
                diary = entry,
                onDismiss = { readingId = null },
                onEdit = { readingId = null; onEditDiary(entry) },
                onDelete = { readingId = null; onDeleteDiary(entry.id) },
                onPlaySlice = { ms ->
                    readingId = null
                    onPlaySlice(entry.linkedTrackId, ms)
                }
            )
        }
    }
}

@Composable
private fun EmptyMessage(message: String) {
    Text(message, Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        fontSize = 14.sp, color = Palette.TextSecondary)
}

@Composable
private fun HourFilter(hour: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun label(value: Int): String {
        if (value == ALL_HOURS) return "全天"
        val stamp = value.toString().padStart(2, '0')
        return "$stamp:00 – $stamp:59"
    }
    Box {
        Row(
            Modifier.clickable(role = Role.Button, onClickLabel = "选择时段") { expanded = true }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label(hour), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                color = if (hour < 0) Palette.TextSecondary else Palette.AccentInk)
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Palette.TextSecondary)
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 340.dp)) {
            for (h in ALL_HOURS..23) {
                DropdownMenuItem(
                    text = { Text(label(h), color = if (h == hour) Palette.AccentInk else Palette.TextPrimary) },
                    onClick = { onSelect(h); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun DiaryReadDialog(
    diary: DiaryEntryEntity,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPlaySlice: (Long) -> Unit
) {
    var confirming by remember(diary.id) { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("删除这篇日记？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = { TextButton(onClick = onDelete) { Text("删除", color = Palette.AccentCoral) } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消", color = Palette.TextPrimary) } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${diary.dateKey.replace('-', '.')} · ${diary.moodTag}", fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!diary.linkedTitle.isNullOrBlank()) Text("♪ ${diary.linkedTitle} · ${diary.linkedArtist.orEmpty()}",
                    fontSize = 13.sp, color = Palette.TextSecondary)
                Text(diary.content.ifBlank { "（无正文内容）" }, color = Palette.TextPrimary)
                diary.lyricTimestampMs?.let { ms ->
                    Row(Modifier.fillMaxWidth().clickable { onPlaySlice(ms) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, "回听切片", tint = Palette.AccentInk)
                        Text("${formatMillis(ms)} · ${diary.lyricQuote.orEmpty()}", color = Palette.TextPrimary)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { confirming = true }) { Text("删除", color = Palette.AccentCoral) }
            TextButton(onClick = onEdit) { Text("编辑", color = Palette.AccentInk) }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = Palette.TextPrimary) } }
    )
}
