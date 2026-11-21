package com.fieldnote.music.ui.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.dotMatrixBackground
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.StatusLed
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CalendarScreen(
    selectedDateKey: String,
    dailyCounts: Map<String, Int>,
    diaryDates: Set<String>,
    selectedDayDiaries: List<DiaryEntryEntity>,
    selectedDayHistory: List<PlayHistoryEntity>,
    totalMonthPlays: Int,
    onSelectDate: (String) -> Unit,
    onCreateDiary: (String) -> Unit,
    onEditDiary: (DiaryEntryEntity) -> Unit,
    onDeleteDiary: (Long) -> Unit,
    onPlaySlice: (Long) -> Unit
) {
    val days = remember { buildLast30DateKeys() }
    val selectedIndex = days.indexOf(selectedDateKey).coerceAtLeast(days.lastIndex)
    val selectedCount = dailyCounts[selectedDateKey] ?: 0
    val topTrack = remember(selectedDayHistory) {
        selectedDayHistory.groupingBy { it.title }.eachCount().maxByOrNull { it.value }
    }
    var readingDiary by remember { mutableStateOf<DiaryEntryEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("听歌日历", style = MaterialTheme.typography.titleLarge)
                    Text("LISTENING RHYTHM · 30 DAYS", style = MaterialTheme.typography.labelSmall)
                }
                NeuButton(
                    onClick = { onCreateDiary(selectedDateKey) },
                    isCharcoal = true,
                    cornerRadius = 99.dp,
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = "+ 写日记",
                        style = MaterialTheme.typography.labelMedium,
                        color = FieldnoteColors.ShadowLight,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
        }

        // 点阵堆叠日历卡
        item {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("近30天听歌", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = totalMonthPlays.toString(),
                            style = MaterialTheme.typography.displayLarge,
                            color = FieldnoteColors.TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(FieldnoteColors.Charcoal)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusLed(isOnline = true, size = 6.dp)
                        Text(
                            text = "${selectedDateKey.takeLast(5)} · ${selectedCount}首",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.ShadowLight
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                DotMatrixCalendarChart(
                    days = days,
                    dailyCounts = dailyCounts,
                    diaryDates = diaryDates,
                    selectedIndex = selectedIndex,
                    onSelectIndex = { idx -> onSelectDate(days[idx]) }
                )

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neumorphicPressed(cornerRadius = 14.dp, depth = 2.dp)
                        .dotMatrixBackground()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (topTrack != null) {
                            "${selectedDateKey.takeLast(5)} · 循环《${topTrack.key}》${topTrack.value}次"
                        } else {
                            "${selectedDateKey.takeLast(5)} · 暂无听歌记录"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    NeuButton(
                        onClick = { onCreateDiary(selectedDateKey) },
                        isCharcoal = true,
                        cornerRadius = 99.dp,
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            text = "记一笔 →",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.ShadowLight,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }
            }
        }

        // 当日音乐日记条状块卡片（仿听歌记录条状样式，直接预览阅读）
        item {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedDateKey.takeLast(5)} · 音乐日记", style = MaterialTheme.typography.titleMedium)
                    Text("%02d篇".format(selectedDayDiaries.size), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))

                if (selectedDayDiaries.isEmpty()) {
                    Text(
                        text = "这一天还没有日记，点右上角「+ 写日记」记下此刻心情",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FieldnoteColors.TextTertiary,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedDayDiaries.forEach { diary ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .neumorphicPressed(cornerRadius = 12.dp, depth = 1.5.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { readingDiary = diary }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = timeFmt.format(Date(diary.updatedAtMillis)),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(44.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = diary.content.ifBlank { "（无正文内容）" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!diary.linkedTitle.isNullOrBlank()) {
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = "♪ ${diary.linkedTitle}" +
                                                (diary.lyricTimestampMs?.let { " · ${formatMillis(it)}" }.orEmpty()),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = diary.moodTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FieldnoteColors.ShadowLight,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(FieldnoteColors.Charcoal)
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 当日听歌记录卡片
        item {
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${selectedDateKey.takeLast(5)} · 听歌记录", style = MaterialTheme.typography.titleMedium)
                    Text("%02d首".format(selectedDayHistory.size), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))

                if (selectedDayHistory.isEmpty()) {
                    Text(
                        text = "这一天还没有播放记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FieldnoteColors.TextTertiary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                    selectedDayHistory.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = timeFmt.format(Date(item.playedAtMillis)),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(46.dp)
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.source,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .neumorphicPressed(cornerRadius = 4.dp, depth = 1.dp)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // 只读日记详情弹窗（点「编辑」才进入编辑器）
    readingDiary?.let { diary ->
        DiaryReadDialog(
            diary = diary,
            onDismiss = { readingDiary = null },
            onEdit = {
                readingDiary = null
                onEditDiary(diary)
            },
            onDelete = {
                readingDiary = null
                onDeleteDiary(diary.id)
            },
            onPlaySlice = { ms ->
                readingDiary = null
                onPlaySlice(ms)
            }
        )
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            NeuCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
                    .dotMatrixBackground()
                    .clickable(enabled = false) {},
                cornerRadius = 24.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DIARY · ${diary.dateKey.replace('-', '.')}", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = diary.moodTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = FieldnoteColors.ShadowLight,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(FieldnoteColors.Charcoal)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (!diary.linkedTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "♪ ${diary.linkedTitle} · ${diary.linkedArtist ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FieldnoteColors.TextSecondary
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = diary.content.ifBlank { "（无正文内容）" },
                    style = MaterialTheme.typography.bodyMedium
                )

                diary.lyricTimestampMs?.let { ms ->
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlaySlice(ms) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(FieldnoteColors.Charcoal),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "回听切片",
                                tint = FieldnoteColors.AccentLime,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(formatMillis(ms), style = MaterialTheme.typography.labelSmall)
                            Text(diary.lyricQuote ?: "点击跳回这一秒", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeuButton(onClick = onDelete, cornerRadius = 12.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                        Text("删除", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.AccentCoral)
                    }
                    NeuButton(onClick = onEdit, cornerRadius = 12.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                        Text("编辑", style = MaterialTheme.typography.labelMedium)
                    }
                    NeuButton(onClick = onDismiss, isCharcoal = true, cornerRadius = 12.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                        Text("关闭", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.ShadowLight)
                    }
                }
            }
        }
    }
}

@Composable
private fun DotMatrixCalendarChart(
    days: List<String>,
    dailyCounts: Map<String, Int>,
    diaryDates: Set<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val maxDots = 10
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .pointerInput(days) {
                detectTapGestures { offset ->
                    val col = ((offset.x / size.width) * days.size).toInt().coerceIn(0, days.lastIndex)
                    onSelectIndex(col)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val colWidth = size.width / days.size
            val bottomY = size.height - 14.dp.toPx()
            val dotRadius = (colWidth * 0.32f).coerceIn(2.6f, 5.0f)
            val verticalStep = (bottomY - 12.dp.toPx()) / maxDots

            days.forEachIndexed { idx, key ->
                val cx = idx * colWidth + colWidth / 2f
                val count = dailyCounts[key] ?: 0
                val dots = count.coerceAtMost(maxDots)
                val hasDiary = key in diaryDates

                if (idx == selectedIndex) {
                    drawLine(
                        color = FieldnoteColors.Charcoal.copy(alpha = 0.55f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, bottomY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawCircle(
                        color = FieldnoteColors.AccentLime,
                        radius = dotRadius * 1.4f,
                        center = Offset(cx, bottomY + 6.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                if (dots == 0) {
                    drawCircle(
                        color = FieldnoteColors.ShadowDark,
                        radius = dotRadius * 0.65f,
                        center = Offset(cx, bottomY - verticalStep * 0.5f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                } else {
                    for (d in 0 until dots) {
                        val cy = bottomY - (d + 0.5f) * verticalStep
                        val dotColor = if (hasDiary && d == dots - 1) {
                            FieldnoteColors.AccentCoral
                        } else {
                            FieldnoteColors.Charcoal
                        }
                        drawCircle(color = dotColor, radius = dotRadius, center = Offset(cx, cy))
                    }
                }
            }
        }
    }
}

fun buildLast30DateKeys(): List<String> {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -29)
    return List(30) {
        val key = fmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        key
    }
}
