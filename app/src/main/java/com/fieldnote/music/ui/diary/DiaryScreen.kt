package com.fieldnote.music.ui.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.dotMatrixBackground
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.entity.DiaryEntryEntity

@Composable
fun DiaryScreen(
    dateKey: String,
    existing: DiaryEntryEntity?,
    defaultTrackTitle: String?,
    defaultTrackArtist: String?,
    defaultSource: String?,
    canInsertSlice: Boolean,
    currentPositionMs: Long,
    currentLyricText: String?,
    onBack: () -> Unit,
    onSave: (mood: String, content: String, quote: String?, quoteMs: Long?) -> Unit,
    onPlaySlice: (Long) -> Unit
) {
    val optical = FieldnoteColors.IsVoid
    val signal = FieldnoteColors.AccentInk
    val moods = listOf("深夜", "雨夜", "燃", "放空")
    var selectedMood by remember(existing) { mutableStateOf(existing?.moodTag ?: "深夜") }
    var content by remember(existing) { mutableStateOf(existing?.content.orEmpty()) }
    var lyricQuote by remember(existing) { mutableStateOf(existing?.lyricQuote) }
    var lyricMs by remember(existing) { mutableStateOf(existing?.lyricTimestampMs) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .then(if (optical) Modifier.imePadding() else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeuButton(onClick = onBack, cornerRadius = 99.dp, modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = FieldnoteColors.TextPrimary)
            }
            Text("DIARY · ${dateKey.replace('-', '.')}", style = MaterialTheme.typography.labelMedium)
            NeuButton(
                onClick = { onSave(selectedMood, content, lyricQuote, lyricMs) },
                isCharcoal = true,
                cornerRadius = 99.dp,
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    "保存",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (optical) signal else FieldnoteColors.ShadowLight,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(if (optical) 0.dp else 14.dp)) {
            Text(
                text = existing?.linkedTitle ?: defaultTrackTitle ?: "未绑定歌曲（播放任意歌曲自动关联）",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${existing?.linkedArtist ?: defaultTrackArtist ?: "-"} · ${existing?.linkedSource ?: defaultSource ?: "LOCAL"}",
                style = MaterialTheme.typography.labelSmall
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .neumorphicPressed(cornerRadius = 16.dp, depth = 2.dp)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            moods.forEach { mood ->
                val active = selectedMood == mood
                NeuButton(
                    onClick = { selectedMood = mood },
                    isCharcoal = active,
                    cornerRadius = 12.dp,
                    modifier = Modifier.weight(1f).height(if (optical) 44.dp else 34.dp).drawBehind {
                        if (optical && active) drawLine(signal,
                            Offset(0f, size.height), Offset(size.width, size.height), 1f)
                    }
                ) {
                    Text(
                        mood,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (!active) FieldnoteColors.TextSecondary else if (optical) signal else FieldnoteColors.ShadowLight
                    )
                }
            }
        }

        NeuCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .then(if (optical) Modifier else Modifier.dotMatrixBackground()),
            contentPadding = PaddingValues(if (optical) 0.dp else 18.dp)
        ) {
            Text("ENTRY // ${dateKey.takeLast(2)}", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(10.dp))
            BasicTextField(
                value = content,
                onValueChange = { content = it },
                textStyle = MaterialTheme.typography.bodyMedium,
                cursorBrush = SolidColor(FieldnoteColors.AccentInk),
                modifier = Modifier.fillMaxWidth().weight(1f),
                decorationBox = { inner ->
                    if (content.isEmpty()) {
                        Text(
                            "写下今天听这首歌时的心情...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FieldnoteColors.TextTertiary
                        )
                    }
                    inner()
                }
            )

            if (lyricMs != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlaySlice(lyricMs!!) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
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
                        Text(formatMillis(lyricMs!!), style = MaterialTheme.typography.labelSmall)
                        Text(
                            lyricQuote ?: "点击跳回这一秒",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        if (!canInsertSlice) {
            val hint = when {
                existing?.lyricTimestampMs != null && existing.linkedTrackId == null -> "原切片缺少曲目标识，无法定位"
                existing?.linkedTrackId == null && defaultTrackTitle == null -> "开始播放后即可插入切片"
                else -> "播放日记关联的歌曲后可插入切片"
            }
            Text(hint, style = MaterialTheme.typography.labelMedium)
        } else NeuButton(
            onClick = {
                lyricMs = currentPositionMs
                lyricQuote = currentLyricText?.takeIf { it.isNotBlank() }
                    ?: "标记了 ${formatMillis(currentPositionMs)} 的旋律切片"
            },
            cornerRadius = 99.dp,
            modifier = Modifier.fillMaxWidth().height(42.dp)
        ) {
            Text(if (!currentLyricText.isNullOrBlank()) "切片当前歌词: ${currentLyricText.take(14)}…" else "插入当前播放时间切片 (${formatMillis(currentPositionMs)}) →", style = MaterialTheme.typography.labelMedium)
        }
    }
}
