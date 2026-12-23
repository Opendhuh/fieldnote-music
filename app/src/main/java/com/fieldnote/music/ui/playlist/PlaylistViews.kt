package com.fieldnote.music.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.*
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.data.source.BiliFavFolder
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.ui.player.TrackMenuIcon

// HUD cards have no surface. Dialogs need their own opaque plane above the library.
private fun Modifier.modalPlane() =
    if (FieldnoteColors.IsVoid) background(FieldnoteColors.SurfaceRaised) else this

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistSummary,
    tracks: List<Track>,
    allPlaylists: List<PlaylistSummary>,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayAll: (Int) -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onBatchMoveTracks: (selected: List<Track>, targetPlaylistId: Long, removeFromSource: Boolean) -> Unit,
    onBatchRemoveTracks: (selected: List<Track>) -> Unit,
    onDeletePlaylist: () -> Unit,
    onImportLocalClick: (() -> Unit)? = null
) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var pickerMode by remember { mutableStateOf<String?>(null) } // "MOVE" | "COPY" | null

    androidx.activity.compose.BackHandler(enabled = selectionMode && pickerMode == null) {
        selectionMode = false
        selectedIds = emptySet()
    }
    val targetPlaylists = remember(allPlaylists, playlist.id) {
        allPlaylists.filter { it.id != playlist.id }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.CanvasBase)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeuButton(
                    onClick = {
                        if (selectionMode) {
                            selectionMode = false
                            selectedIds = emptySet()
                        } else {
                            onBack()
                        }
                    },
                    cornerRadius = 99.dp,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = FieldnoteColors.TextPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(
                        if (selectionMode) "已选择 ${selectedIds.size} 首" else playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("${playlist.subtitle} · ${tracks.size} 首", style = MaterialTheme.typography.labelSmall)
                }
                if (selectionMode) {
                    NeuButton(
                        onClick = {
                            selectedIds = if (selectedIds.size == tracks.size) emptySet() else tracks.map { it.id }.toSet()
                        },
                        cornerRadius = 99.dp,
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(
                            if (selectedIds.size == tracks.size) "全不选" else "全选",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                } else if (!playlist.isFavorites && playlist.subtitle != "LOCAL AUDIO") {
                    NeuButton(onClick = onDeletePlaylist, cornerRadius = 99.dp, modifier = Modifier.size(42.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除歌单", tint = FieldnoteColors.AccentCoral)
                    }
                } else if (playlist.subtitle == "LOCAL AUDIO" && onImportLocalClick != null) {
                    NeuButton(onClick = onImportLocalClick, isCharcoal = true, cornerRadius = 99.dp, modifier = Modifier.height(34.dp)) {
                        Text("+ 导入", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.AccentLime, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                } else {
                    Spacer(Modifier.size(42.dp))
                }
            }

            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeuButton(
                        onClick = { onPlayAll(0) },
                        isCharcoal = true,
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = FieldnoteColors.AccentLime, modifier = Modifier.size(20.dp))
                            Text("播放全部 (${tracks.size})", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.ShadowLight)
                        }
                    }
                    NeuButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                        isCharcoal = selectionMode,
                        cornerRadius = 16.dp,
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            if (selectionMode) "完成" else "多选整理",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectionMode) FieldnoteColors.AccentInk else FieldnoteColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            NeuCard(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(if (FieldnoteColors.IsVoid) 0.dp else 18.dp)
            ) {
                if (tracks.isEmpty()) {
                    Text(
                        "歌单还是空的，去曲库搜索歌曲，点右侧「⋮」选择「加入歌单」",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FieldnoteColors.TextTertiary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(tracks) { idx, track ->
                            val active = track.id == currentTrackId
                            val isSelected = selectedIds.contains(track.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selectionMode && isSelected) FieldnoteColors.Charcoal.copy(alpha = 0.08f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - track.id else selectedIds + track.id
                                        } else {
                                            onPlayAll(idx)
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Box(
                                        modifier = Modifier
                                            .padding(end = 10.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .then(if (FieldnoteColors.IsVoid) Modifier.border(1.dp,
                                                if (isSelected) FieldnoteColors.AccentInk else FieldnoteColors.TextSecondary,
                                                CircleShape) else Modifier)
                                            .background(if (isSelected) FieldnoteColors.Charcoal else FieldnoteColors.CanvasBase)
                                            .neumorphicPressed(cornerRadius = 99.dp, depth = if (isSelected) 0.dp else 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(FieldnoteColors.AccentLime)
                                            )
                                        }
                                    }
                                } else {
                                    StatusLed(
                                        state = if (active) LedState.ONLINE else LedState.IDLE,
                                        size = 7.dp,
                                        modifier = Modifier.padding(end = 10.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.bodyMedium,
                                        color = if (FieldnoteColors.IsVoid && active) FieldnoteColors.AccentInk else Color.Unspecified,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = track.source.tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FieldnoteColors.TextSecondary,
                                            modifier = Modifier
                                                .neumorphicPressed(cornerRadius = 4.dp, depth = 1.dp)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                        Text(track.artist, modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatMillis(track.durationMs), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                if (!selectionMode) {
                                    Box(
                                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(role = Role.Button, onClickLabel = "从歌单移除${track.title}") {
                                                onRemoveTrack(track)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("移除", style = MaterialTheme.typography.labelSmall,
                                            color = FieldnoteColors.AccentCoral)
                                    }
                                    TrackMenuIcon(track)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 多选模式底部悬浮操作栏
        if (selectionMode && selectedIds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(FieldnoteColors.Charcoal)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeuButton(
                    onClick = { pickerMode = "MOVE" },
                    cornerRadius = 12.dp,
                    modifier = Modifier.weight(1.2f).height(38.dp)
                ) {
                    Text("移动到 (${selectedIds.size})", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.TextPrimary)
                }
                NeuButton(
                    onClick = { pickerMode = "COPY" },
                    cornerRadius = 12.dp,
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Text("复制到...", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.TextPrimary)
                }
                Text(
                    text = "批量移除",
                    style = MaterialTheme.typography.labelMedium,
                    color = FieldnoteColors.AccentCoral,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val chosen = tracks.filter { selectedIds.contains(it.id) }
                            onBatchRemoveTracks(chosen)
                            selectedIds = emptySet()
                            selectionMode = false
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        // 目标歌单选择弹窗
        if (pickerMode != null) {
            val isMove = pickerMode == "MOVE"
            Dialog(onDismissRequest = { pickerMode = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                        .clickable { pickerMode = null },
                    contentAlignment = Alignment.Center
                ) {
                    NeuCard(
                        modifier = Modifier.fillMaxWidth().padding(22.dp).modalPlane().clickable(enabled = false) {},
                        cornerRadius = 22.dp
                    ) {
                        Text(
                            if (isMove) "移动 ${selectedIds.size} 首歌到目标歌单" else "复制 ${selectedIds.size} 首歌到目标歌单",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (isMove) "移动后将从当前歌单移除（目标歌单已有曲目自动去重）" else "保留在当前歌单，同时加入目标歌单",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(14.dp))
                        if (targetPlaylists.isEmpty()) {
                            Text(
                                "暂无其他目标歌单，请先在曲库总览点击「+ 新建」创建一个歌单",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextTertiary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                targetPlaylists.forEach { target ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .neumorphicPressed(cornerRadius = 12.dp, depth = 1.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                val chosen = tracks.filter { selectedIds.contains(it.id) }
                                                onBatchMoveTracks(chosen, target.id, isMove)
                                                pickerMode = null
                                                selectedIds = emptySet()
                                                selectionMode = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(target.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${target.subtitle} · ${target.trackCount} 首", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(
                                            if (isMove) "移入 →" else "复制 →",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FieldnoteColors.TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        NeuButton(onClick = { pickerMode = null }, cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth().height(38.dp)) {
                            Text("取消", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            NeuCard(
                modifier = Modifier.fillMaxWidth().padding(22.dp).modalPlane().clickable(enabled = false) {},
                cornerRadius = 22.dp
            ) {
                Text("新建混合歌单", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("可自由混排 B站 / 网易云 / QQ音乐曲目", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(FieldnoteColors.AccentInk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        if (name.isEmpty()) Text("例如：深夜 MyGO Live 合集", style = MaterialTheme.typography.bodyMedium, color = FieldnoteColors.TextTertiary)
                        inner()
                    }
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuButton(onClick = onDismiss, cornerRadius = 12.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                        Text("取消", style = MaterialTheme.typography.labelMedium)
                    }
                    NeuButton(
                        onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                        isCharcoal = true,
                        cornerRadius = 12.dp,
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Text("创建", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.ShadowLight)
                    }
                }
            }
        }
    }
}

@Composable
fun ImportPlaylistDialog(
    isImporting: Boolean,
    errorMsg: String?,
    biliFolders: List<BiliFavFolder>,
    isLoadingFolders: Boolean,
    onLoadMyBiliFolders: () -> Unit,
    onImport: (platform: String, input: String) -> Unit,
    onDismiss: () -> Unit
) {
    var platform by remember { mutableStateOf("BILI") }
    var input by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            NeuCard(
                modifier = Modifier.fillMaxWidth().padding(22.dp).modalPlane().clickable(enabled = false) {},
                cornerRadius = 22.dp
            ) {
                Text("跨平台一键导入歌单", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neumorphicPressed(cornerRadius = 14.dp, depth = 2.dp)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("BILI" to "B站收藏夹", "NCM" to "网易云", "QQ" to "QQ音乐").forEach { (key, label) ->
                        val active = platform == key
                        NeuButton(
                            onClick = { platform = key },
                            isCharcoal = active,
                            cornerRadius = 10.dp,
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!active) FieldnoteColors.TextSecondary
                                    else if (FieldnoteColors.IsVoid) FieldnoteColors.AccentInk else FieldnoteColors.ShadowLight
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (platform == "BILI") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("已登录 B 站可直接拉取收藏夹：", style = MaterialTheme.typography.labelSmall)
                        NeuButton(
                            onClick = onLoadMyBiliFolders,
                            cornerRadius = 99.dp,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(
                                if (isLoadingFolders) "拉取中..." else "拉取我的收藏夹",
                                style = MaterialTheme.typography.labelSmall,
                                color = FieldnoteColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                        }
                    }
                    if (biliFolders.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            biliFolders.take(5).forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .neumorphicPressed(cornerRadius = 10.dp, depth = 1.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { if (!isImporting) onImport("BILI", folder.id) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(folder.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("${folder.count}个 · 点此导入 →", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(FieldnoteColors.AccentInk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (input.isEmpty()) {
                            Text(
                                when (platform) { "BILI" -> "粘贴 B 站收藏夹链接或 fid 数字..."; "NCM" -> "粘贴网易云歌单分享链接或歌单 ID..."; else -> "粘贴 QQ 音乐歌单分享链接（支持 c6.y.qq.com 短链）或纯数字 ID..." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextTertiary
                            )
                        }
                        inner()
                    }
                )
                if (!errorMsg.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMsg, style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.AccentCoral)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuButton(onClick = onDismiss, cornerRadius = 12.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                        Text("取消", style = MaterialTheme.typography.labelMedium)
                    }
                    NeuButton(
                        onClick = { if (!isImporting && input.isNotBlank()) onImport(platform, input.trim()) },
                        isCharcoal = true,
                        cornerRadius = 12.dp,
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) {
                        Text(
                            if (isImporting) "导入中..." else "开始导入",
                            style = MaterialTheme.typography.labelMedium,
                            color = FieldnoteColors.ShadowLight
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<PlaylistSummary>,
    onSelectPlaylist: (PlaylistSummary) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.Charcoal.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            NeuCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .modalPlane().clickable(enabled = false) {},
                cornerRadius = 24.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("收藏到歌单", style = MaterialTheme.typography.titleMedium)
                        Text(track.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    NeuButton(onClick = onCreateNew, isCharcoal = true, cornerRadius = 99.dp, modifier = Modifier.height(32.dp)) {
                        Text("+ 新建", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.ShadowLight, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicPressed(cornerRadius = 12.dp, depth = 1.5.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPlaylist(pl) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pl.name, style = MaterialTheme.typography.bodyMedium)
                            Text("${pl.trackCount} 首", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun LocalImportDialog(
    isScanning: Boolean,
    statusMessage: String?,
    onScanDevice: () -> Unit,
    onPickFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!isScanning) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            NeuCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(20.dp)
            ) {
                Text("本地音乐导入与管理", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "支持 FLAC / WAV / MP3 / M4A / OGG 离线秒播，自动提取封面、音质标签并智能匹配歌词",
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.TextSecondary
                )
                Spacer(Modifier.height(16.dp))

                NeuButton(
                    onClick = { if (!isScanning) onScanDevice() },
                    isCharcoal = true,
                    cornerRadius = 14.dp,
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text(
                        text = if (isScanning) "正在扫描手机音频..." else "一键扫描手机曲库（自动过滤 <30s）",
                        style = MaterialTheme.typography.labelMedium,
                        color = FieldnoteColors.AccentLime
                    )
                }

                Spacer(Modifier.height(10.dp))

                NeuButton(
                    onClick = { if (!isScanning) onPickFiles() },
                    cornerRadius = 14.dp,
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text(
                        text = "手动挑选本地音频文件（支持多选）",
                        style = MaterialTheme.typography.labelMedium,
                        color = FieldnoteColors.TextPrimary
                    )
                }

                if (!statusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neumorphicPressed(cornerRadius = 12.dp, depth = 2.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.TextPrimary
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "安全提示：从歌单移除曲目仅清理 App 索引，绝不删除手机本地原文件。",
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.TextTertiary
                )

                Spacer(Modifier.height(14.dp))
                NeuButton(
                    onClick = onDismiss,
                    cornerRadius = 12.dp,
                    modifier = Modifier.fillMaxWidth().height(38.dp)
                ) {
                    Text("关闭", style = MaterialTheme.typography.labelMedium, color = FieldnoteColors.TextSecondary)
                }
            }
        }
    }
}
