package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import com.fieldnote.music.data.source.ArtistDirectory
import com.fieldnote.music.data.source.ArtistMatches
import com.fieldnote.music.data.source.ArtistPage
import com.fieldnote.music.data.source.artistReason
import com.fieldnote.music.data.source.knownName
import com.fieldnote.music.data.source.validArtistId
import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.CancellationException

private data class ArtistLookup(val name: String, val source: SourceType)

@Composable
private fun HexPanel.artistDirectory(): ArtistDirectory {
    val application = app
    return remember(application) {
        ArtistDirectory(application.okHttpClient, application.cookieVault::getCookie) { query ->
            application.providers.getValue(SourceType.LOCAL).search(query).getOrThrow()
        }
    }
}

/** Preserve the submitted query and source separately from the input draft. A new
 * request cancels the previous effect without disturbing an unrelated face. */
@Composable
internal fun HexPanel.SearchMusic(target: Any?, next: Boolean?) {
    val preset = target as? ArtistLookup
    var query by remember { mutableStateOf(preset?.name ?: (target as? String).orEmpty()) }
    var artistMode by remember { mutableStateOf(preset != null) }
    var filter by remember { mutableStateOf(preset?.source) }
    var attempt by remember { mutableIntStateOf(0) }
    val directory = artistDirectory()
    val request = remember(query, filter, artistMode, attempt) { Any() }
    var people by remember(request) { mutableStateOf<ArtistMatches?>(null) }
    var results by remember(request) { mutableStateOf<HexSongResults?>(null) }
    val providers = app.providers
    LaunchedEffect(request) {
        val keyword = query
        val source = filter
        if (keyword.isBlank()) return@LaunchedEffect
        if (artistMode) people = directory.search(keyword, source)
        else results = hexSongSearch(source) { providers.getValue(it).search(keyword).getOrThrow() }
    }
    val artists = people?.people.orEmpty()
    val songs = results?.songs.orEmpty()
    val errors = people?.errors ?: results?.errors.orEmpty()
    val count = if (artistMode) artists.size else songs.size
    val range = rememberHexRange(count, request)
    val activeId = currentSongId()
    val picker = rememberQueuePicker(next)
    page("搜索", "SEARCH  /  ${filter?.tag ?: "ALL"}", "${range.number}-${filter?.tag}-$artistMode-$attempt") {
        pickerHeader(picker)
        input("输入歌名或歌手名", query, "搜索") {
            query = it.trim().take(160)
            attempt++
        }
        actions {
            key("歌曲", !artistMode) { artistMode = false }
            key("歌手", artistMode) { artistMode = true }
            key("全部音源", filter == null) { filter = null }
        }
        for (sources in SourceType.entries.chunked(2)) {
            actions {
                for (src in sources) {
                    key(if (src == SourceType.BILI) "B 站" else src.displayName, filter == src) { filter = src }
                }
            }
        }
        when {
            query.isBlank() -> text("输入关键词后，点搜索。")
            people == null && results == null -> text("正在查找…")
            else -> {
                if (errors.isNotEmpty()) {
                    row("部分音源暂不可用", errors.entries.joinToString(" · ") { "${it.key.tag} ${it.value}" }, "重试") {
                        attempt++
                    }
                }
                if (count == 0) text("没有匹配结果，试试其他关键词或音源。")
                else section("${if (artistMode) "歌手" else "歌曲"}  /  $count")
                if (artistMode) {
                    range.controls(this)
                    for (index in range.indices) {
                        val person = artists[index]
                        row(person.name, person.description(), person.source.tag) { browse("ARTIST", person, next) }
                    }
                    range.controls(this)
                } else librarySongs(this, songs, activeId, picker, range)
            }
        }
    }
}

private fun Artist.description(): String = listOfNotNull(
    alias.takeIf { it.isNotBlank() }, workCount?.let { "$it 首" },
    when (source) {
        SourceType.BILI -> "UP 主"
        SourceType.LOCAL -> "本地标签"
        else -> source.displayName
    }
).joinToString(" · ")

internal fun hexFallbackCredits(track: Track): List<Artist> = track.artistCredits
    .filter { it.source == track.source && it.name.isNotBlank() }
    .ifEmpty { if (knownName(track.artist)) listOf(Artist(track.source, "", track.artist)) else emptyList() }

@Composable
internal fun HexPanel.ArtistInfo(person: Artist?, track: Track?, next: Boolean?) {
    val directory = artistDirectory()
    if (person != null) {
        Profile(directory, person, next)
        return
    }
    var attempt by remember { mutableIntStateOf(0) }
    var failure by remember(attempt) { mutableStateOf(false) }
    var names by remember(attempt) { mutableStateOf<List<Artist>?>(null) }
    LaunchedEffect(track, attempt) {
        names = if (track == null) emptyList() else try {
            directory.credits(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failure = true
            hexFallbackCredits(track)
        }
    }
    val single = names?.singleOrNull()?.takeIf { it.artistId.validArtistId(it.source) }
    if (single != null) {
        Profile(directory, single, next)
        return
    }
    page("歌手档案", "ARTISTS  /  ${track?.source?.tag.orEmpty()}") {
        track?.let { text(it.title) }
        if (failure) row("暂时无法核实署名", end = "重试") { attempt++ }
        if (names == null) text("正在读取署名…")
        else if (names.isNullOrEmpty()) row("暂无可用的歌手标签", end = "搜索") { browse("SEARCH", null, next) }
        for (artist in names.orEmpty()) {
            val verified = artist.artistId.validArtistId(artist.source)
            row(artist.name, artist.description(), if (verified) "作品" else "查找") {
                if (verified) browse("ARTIST", artist, next)
                else browse("SEARCH", ArtistLookup(artist.name, artist.source), next)
            }
        }
    }
}

@Composable
private fun HexPanel.Profile(directory: ArtistDirectory, person: Artist, next: Boolean?) {
    var attempt by remember { mutableIntStateOf(0) }
    var profile by remember(person, attempt) { mutableStateOf<ArtistPage?>(null) }
    var error by remember(person, attempt) { mutableStateOf<String?>(null) }
    var expanded by remember(person) { mutableStateOf(false) }
    LaunchedEffect(person, attempt) {
        try {
            profile = directory.profile(person)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.artistReason()
        }
    }
    val artist = profile?.artist ?: person
    val tracks = profile?.tracks.orEmpty()
    val current = currentSongId()
    val picker = rememberQueuePicker(next)
    val range = rememberHexRange(tracks.size, person)
    page(artist.name, "ARTIST  /  ${artist.source.tag}", range.number.toString()) {
        pickerHeader(picker)
        text(artist.description())
        if (artist.source == SourceType.LOCAL) text("按标签归类，可能包含同名歌手。")
        if (artist.biography.isNotBlank()) {
            val bio = artist.biography
            if (bio.length <= 96 || expanded) bio.chunked(220).forEach { text(it) }
            else text(bio.take(96) + "…")
            if (bio.length > 96) {
                actions { key(if (expanded) "收起简介" else "展开简介") { expanded = !expanded } }
            }
        }
        when {
            error != null -> row("作品读取失败", error.orEmpty(), "重试") { attempt++ }
            profile == null -> text("正在读取作品…")
            tracks.isEmpty() -> text("此音源暂未提供作品。")
            else -> {
                section(if (artist.source == SourceType.BILI) "相关投稿" else "代表曲目")
                if (picker == null) {
                    actions { key("播放全部", true) { app.playerController.playFromQueue(tracks, 0) } }
                }
                librarySongs(this, tracks, current, picker, range)
            }
        }
    }
}
