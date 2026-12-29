package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.source.BiliFavFolder
import com.fieldnote.music.domain.model.SourceType
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Composable
internal fun HexPanel.Playlist(id: Long?, next: Boolean?) {
    val list = playlists.firstOrNull { it.id == id }
    if (list == null) {
        page("歌单", "PLAYLIST") {
            text(if (id == null || playlists.isEmpty()) "正在读取歌单…" else "此歌单已删除。")
            row("查看曲库") { replace("LIBRARY", next) }
        }
        return
    }
    val playlistId = list.id
    val tracksFlow = remember(playlistId) {
        app.database.playlistDao().observeTracksInPlaylist(playlistId)
            .map { entries -> entries.map { it.toTrack() } }
            .flowOn(Dispatchers.Default)
    }
    val content by tracksFlow.collectAsState(initial = null)
    val tracks = content.orEmpty()
    val picker = rememberQueuePicker(next)
    val current = currentSongId()
    val range = rememberHexRange(tracks.size)
    var selected by remember(content) { mutableStateOf<Set<String>?>(null) }
    val selection = selected
    page(list.name, "PLAYLIST  /  ${tracks.size}", range.number.toString()) {
        pickerHeader(picker)
        if (selection != null) {
            actions {
                key("取消") { selected = null }
                val full = tracks.all { it.id in selection }
                key(if (full) "清空" else "全选") {
                    selected = if (full) emptySet() else tracks.mapTo(linkedSetOf()) { it.id }
                }
                if (selection.isNotEmpty()) key("整理 ${selection.size}", true) {
                    push("LIST_EDIT", HexPlaylistSelection(playlistId, selection))
                }
            }
        } else if (picker == null) {
            actions {
                if (tracks.isNotEmpty()) {
                    key("播放全部", true) { app.playerController.playFromQueue(tracks, 0) }
                    key("多选") { selected = emptySet() }
                }
                if (list.subtitle == "LOCAL AUDIO") key("导入") { push("LIST_LOCAL") }
                else if (!list.isFavorites) key("删除歌单") { push("LIST_DELETE", playlistId) }
            }
        }
        if (content == null) text("正在读取曲目…")
        else if (tracks.isEmpty()) row("暂无曲目", "从搜索或歌曲菜单添加", "搜索") {
            browse("SEARCH", null, next)
        }
        if (selection == null) {
            librarySongs(this, tracks, current, picker, range)
        } else {
            range.controls(this)
            for (index in range.indices) {
                val song = tracks[index]
                val checked = song.id in selection
                row(song.title, song.artist, if (checked) "✓" else "○", checked) {
                    selected = if (checked) selection - song.id else selection + song.id
                }
            }
            range.controls(this)
        }
    }
}

private enum class Change { COPY, MOVE, REMOVE }

// Confirmation captures the selected identities, never the current adapter position.
@Composable
internal fun HexPanel.EditList(selection: HexPlaylistSelection) {
    var mode by remember { mutableStateOf<Change?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lists = playlists.filter { it.id != selection.sourceId }
    val range = rememberHexRange(lists.size, mode)
    fun commit(target: Long?, operation: Change) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                HexPlaylistStore(app.database).edit(selection, target, operation != Change.COPY)
                toast("已整理 ${selection.ids.size} 首")
                back()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast("歌单已变化或写入失败，请重新选择")
                busy = false
            }
        }
    }
    page("整理曲目", "SELECTED  /  ${selection.ids.size}", "$mode-${range.number}") {
        if (busy) text("正在整理…")
        else {
            actions {
                key("复制", mode == Change.COPY) { mode = Change.COPY }
                key("移动", mode == Change.MOVE) { mode = Change.MOVE }
                key("移除", mode == Change.REMOVE) { mode = Change.REMOVE }
            }
            when (val action = mode) {
                null -> text("选择一项操作。")
                Change.REMOVE -> {
                    text("从此歌单移除 ${selection.ids.size} 首曲目，保留本地文件。")
                    row("确认移除", end = "移除") { commit(null, action) }
                }
                else -> {
                    section(if (action == Change.MOVE) "移至歌单" else "复制到歌单")
                    row("新建歌单", end = "+") { push("LIST_NEW") }
                    range.controls(this)
                    for (index in range.indices) {
                        val list = lists[index]
                        row(list.name, list.subtitle, "${list.trackCount} 首") { commit(list.id, action) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HexPanel.DeleteList(id: Long) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val list = playlists.firstOrNull { it.id == id && !it.isFavorites && it.subtitle != "LOCAL AUDIO" }
    page("删除歌单", "DELETE") {
        if (list == null) text("歌单不存在或受保护。")
        else if (busy) text("正在删除…")
        else {
            text("确定删除《${list.name}》及其中 ${list.trackCount} 首曲目的记录？本地音频文件会保留。")
            actions {
                key("取消") { back() }
                key("确认删除", true) {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                HexPlaylistStore(app.database).delete(id)
                                toast("已删除歌单")
                                back()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                toast("删除失败，请重试")
                                busy = false
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HexPanel.NewList() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    page("新建歌单", "NEW PLAYLIST") {
        if (busy) text("正在创建…")
        else input("歌单名称", submit = "新建") { value ->
            val name = value.trim()
            if (name.isEmpty() || name.length > 100) toast("歌单名称请输入 1 至 100 个字符")
            else if (!busy) {
                busy = true
                scope.launch {
                    try {
                        HexPlaylistStore(app.database).create(PlaylistEntity(name = name), emptyList())
                        toast("已新建《$name》")
                        back()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        toast("歌单创建失败")
                        busy = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun HexPanel.LocalFiles() {
    page("导入本地音乐", "LOCAL AUDIO") {
        text(localStatus ?: "支持 FLAC、WAV、MP3、M4A、OGG。重复曲目会自动跳过。")
        if (!localBusy) {
            row("扫描手机音频", "需要读取音频权限", "扫描") { scanLocal() }
            row("手动挑选文件", "使用系统文件选择器", "打开") { pickLocal() }
            row("本地音乐", "查看已导入曲目") { replace("LOCAL") }
        }
    }
}

@Composable
internal fun HexPanel.ImportList() {
    val scope = rememberCoroutineScope()
    var platform by remember { mutableStateOf(SourceType.NCM) }
    var folders by remember { mutableStateOf<List<BiliFavFolder>?>(null) }
    var progress by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val importer = app.playlistImporter
    val range = rememberHexRange(folders.orEmpty().size, platform)
    fun beginImport(value: String) {
        val raw = value.trim()
        if (raw.isBlank()) { toast("请输入链接或歌单 ID"); return }
        if (progress != null) return
        val source = platform
        progress = "正在导入…"
        error = null
        scope.launch {
            try {
                val playlist = withContext(Dispatchers.IO) {
                    when (source) {
                        SourceType.BILI -> importer.importBiliFavorites(raw)
                        SourceType.QQ -> importer.importQqPlaylist(raw)
                        else -> importer.importNcmPlaylist(raw)
                    }.getOrThrow()
                }
                if (playlist.tracks.isEmpty()) {
                    error = "没有读到曲目，请检查分享链接、公开状态和账号权限。"
                    return@launch
                }
                HexPlaylistStore(app.database).create(
                    PlaylistEntity(name = playlist.name, subtitle = playlist.subtitle), playlist.tracks
                )
                toast("已导入《${playlist.name}》 · ${playlist.tracks.size} 首")
                back()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "导入失败，请检查分享链接、公开状态和登录状态。"
            } finally {
                progress = null
            }
        }
    }
    page("导入歌单", "IMPORT  /  ${platform.tag}", "${platform.tag}-${range.number}") {
        if (progress != null) text(progress.orEmpty())
        else {
            actions {
                for (source in listOf(SourceType.NCM, SourceType.QQ, SourceType.BILI)) {
                    key(when (source) {
                        SourceType.NCM -> "网易云"
                        SourceType.BILI -> "B 站"
                        else -> "QQ"
                    }, platform == source) { platform = source; error = null }
                }
            }
            input("分享链接或 ID", submit = "导入", id = platform.tag) { beginImport(it) }
            error?.let { text(it) }
            if (platform == SourceType.BILI) {
                row("我的 B 站收藏夹", "读取当前登录账号的收藏夹", "读取") {
                    if (progress == null) {
                        progress = "正在读取收藏夹…"
                        error = null
                        scope.launch {
                            try {
                                folders = withContext(Dispatchers.IO) { importer.fetchMyBiliFavFolders().getOrThrow() }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = "读取失败，请检查 B 站登录状态。"
                            } finally {
                                progress = null
                            }
                        }
                    }
                }
                if (folders?.isEmpty() == true) text("当前账号暂无收藏夹。")
                val items = folders.orEmpty()
                range.controls(this)
                for (index in range.indices) {
                    val folder = items[index]
                    row(folder.title, "${folder.count} 首", "导入") { beginImport(folder.id) }
                }
            }
        }
    }
}
