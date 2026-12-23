package com.fieldnote.music.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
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

@Composable
private fun rememberDirectory(): ArtistDirectory {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    return remember(app) {
        ArtistDirectory(app.okHttpClient, { app.cookieVault.getCookie(it) }) { query ->
            app.providers.getValue(SourceType.LOCAL).search(query).getOrThrow()
        }
    }
}

private val SourceType.artistLabel: String
    get() = when (this) {
        SourceType.BILI -> "B站 UP 主"
        SourceType.NCM -> "网易云"
        SourceType.QQ -> "QQ 音乐"
        SourceType.LOCAL -> "本地标签"
    }

@Composable
internal fun ArtistSearchResults(
    query: String,
    selectedFilter: SourceType?,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    val directory = rememberDirectory()
    var selected by remember(query, selectedFilter) { mutableStateOf<Artist?>(null) }
    ArtistResults(directory, query, selectedFilter) { selected = it }
    selected?.let { person ->
        ArtistSheet(
            directory, null, person, currentTrackId, favoriteTrackIds,
            onTrackClick, onToggleFavorite, onAddToPlaylistClick, { selected = null }
        )
    }
}

@Composable
private fun ArtistResults(
    directory: ArtistDirectory,
    query: String,
    filter: SourceType?,
    onSelected: (Artist) -> Unit
) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember(query, filter, attempt) { mutableStateOf<ArtistMatches?>(null) }
    LaunchedEffect(query, filter, attempt) { result = directory.search(query, filter) }
    val response = result
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 92.dp)
    ) {
        item {
            when {
                response == null -> LoadingArtists("正在查找歌手…")
                response.people.isNotEmpty() -> Caption("歌手  /  %02d".format(response.people.size))
                response.errors.isEmpty() -> Caption("未找到相关歌手，试试其他名字或音源")
            }
        }
        if (response != null) {
            if (response.errors.isNotEmpty()) item {
                RetryArtists(response.errors.entries.joinToString("\n") { (source, reason) ->
                    "${source.artistLabel} · $reason"
                }) { attempt++ }
            }
            items(response.people, key = { it.source.tag + ":" + it.artistId }) { person ->
                ArtistRow(person) { onSelected(person) }
            }
        }
    }
}

/** Opened from the persistent artist line, independently of whether lyrics are visible. */
@Composable
internal fun ArtistInfoSheet(
    track: Track,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    ArtistSheet(
        rememberDirectory(), track, null, currentTrackId, favoriteTrackIds, onTrackClick,
        onToggleFavorite, onAddToPlaylistClick, onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistSheet(
    directory: ArtistDirectory,
    track: Track?,
    initial: Artist?,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    var attempt by remember { mutableIntStateOf(0) }
    var credits by remember(track, attempt) { mutableStateOf<List<Artist>?>(null) }
    var selected by remember(track, initial, attempt) { mutableStateOf(initial) }
    var candidate by remember(track, attempt) { mutableStateOf<Artist?>(null) }
    var failed by remember(track, attempt) { mutableStateOf(false) }
    LaunchedEffect(track, attempt) {
        if (track == null) return@LaunchedEffect
        val people = try {
            directory.credits(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            track.artistCredits.filter { it.source == track.source }.ifEmpty {
                if (knownName(track.artist)) listOf(Artist(track.source, "", track.artist)) else emptyList()
            }
        }
        credits = people
        selected = people.singleOrNull()?.takeIf { it.artistId.validArtistId(it.source) }
    }

    ModalBottomSheet(
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss,
        containerColor = FieldnoteColors.SurfaceRaised,
        contentColor = FieldnoteColors.TextPrimary
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.83f)) {
            val artist = selected
            val lookup = candidate
            val people = credits
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    when {
                        artist?.source == SourceType.BILI -> "UP 主档案"
                        lookup != null && artist == null -> "选择匹配的歌手"
                        else -> "歌手档案"
                    },
                    modifier = Modifier.weight(1f),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold
                )
                if (lookup != null || artist != null && people != null && people.size > 1) {
                    TextButton(onClick = {
                        if (artist != null) selected = null else candidate = null
                    }) {
                        Text(if (lookup != null) "返回" else "全部歌手", color = FieldnoteColors.AccentInk)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭档案")
                }
            }
            when {
                artist != null -> ArtistProfile(
                    directory, artist, currentTrackId, favoriteTrackIds,
                    onTrackClick = { tracks, index -> onDismiss(); onTrackClick(tracks, index) },
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylistClick = { onDismiss(); onAddToPlaylistClick(it) }
                )
                lookup != null -> ArtistResults(directory, lookup.name, lookup.source) { selected = it }
                people == null -> LoadingArtists("正在读取署名…", Modifier.padding(horizontal = 18.dp))
                else -> LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                    item {
                        Caption(track?.title.orEmpty())
                        if (failed) RetryArtists("暂时无法核实这首歌的署名") { attempt++ }
                        if (people.isEmpty()) Caption("当前曲目没有可用的歌手标签")
                    }
                    items(people) { person ->
                        ArtistRow(person) {
                            if (person.artistId.validArtistId(person.source)) selected = person
                            else candidate = person
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistProfile(
    directory: ArtistDirectory,
    person: Artist,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember(person, attempt) { mutableStateOf<Result<ArtistPage>?>(null) }
    var expanded by remember(person) { mutableStateOf(false) }
    LaunchedEffect(person, attempt) {
        result = try {
            Result.success(directory.profile(person))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val page = result?.getOrNull()
    val artist = page?.artist ?: person
    val tracks = page?.tracks.orEmpty()
    LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp)) {
        item {
            ArtistRow(artist)
            if (artist.biography.isNotBlank()) {
                Text(
                    artist.biography, fontSize = 14.sp, lineHeight = 22.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    color = FieldnoteColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                        .clickable(role = Role.Button, onClickLabel = if (expanded) "收起简介" else "展开简介") {
                            expanded = !expanded
                        }
                )
            }
            if (artist.source == SourceType.LOCAL) Caption("按本地文件的歌手标签归类，可能包含同名歌手")
            when {
                result == null -> LoadingArtists("正在读取作品…")
                page == null -> RetryArtists("作品 · " + result?.exceptionOrNull()?.artistReason()) { attempt++ }
                tracks.isEmpty() -> Caption("此音源暂未提供可播放的作品")
                else -> {
                    val heading = when (artist.source) {
                        SourceType.BILI -> "相关投稿"
                        SourceType.LOCAL -> "本地曲目"
                        else -> "代表曲目"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Caption("$heading  /  %02d".format(tracks.size), Modifier.weight(1f))
                        TextButton(onClick = { onTrackClick(tracks, 0) }) {
                            Text("播放全部", color = FieldnoteColors.AccentInk)
                        }
                    }
                }
            }
        }
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            TrackRow(
                index = index + 1, track = track, isActive = currentTrackId == track.id,
                isFav = track.id in favoriteTrackIds,
                onClick = { onTrackClick(tracks, index) },
                onToggleFav = { onToggleFavorite(track) },
                onAddToPlaylist = { onAddToPlaylistClick(track) }
            )
        }
    }
}

private val shardPortrait = GenericShape { size, _ ->
    moveTo(size.width * .2f, size.height * .05f)
    lineTo(size.width, 0f)
    lineTo(size.width * .9f, size.height * .74f)
    lineTo(size.width * .21f, size.height * .98f)
    lineTo(0f, size.height * .44f)
    close()
}

@Composable
private fun ArtistRow(person: Artist, onClick: (() -> Unit)? = null) {
    val profile = opticalLibrary && onClick == null
    if (profile) {
        val panel = FieldnoteColors.SurfaceRaised
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.BottomStart) {
            if (person.avatarUrl.isNotBlank()) AsyncImage(
                model = person.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth(.74f).height(188.dp).align(Alignment.TopEnd)
                    .clip(shardPortrait).drawWithCache {
                        val fade = Brush.linearGradient(
                            .17f to Color.Transparent, .82f to panel,
                            start = Offset(size.width * .78f, 0f), end = Offset(size.width * .5f, size.height)
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(fade)
                        }
                    }
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ARTIST  /  " + person.source.tag, color = FieldnoteColors.AccentInk,
                    fontSize = 10.sp, fontFamily = MonoFont, letterSpacing = 1.4.sp)
                ArtistName(person, 27)
                WorkCount(person)
            }
        }
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(if (onClick == null) 74.dp else 48.dp).clip(CircleShape)
                .background(FieldnoteColors.SurfaceRecessed),
            contentAlignment = Alignment.Center
        ) {
            Text(person.name.take(1), color = FieldnoteColors.AccentInk, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (person.avatarUrl.isNotEmpty()) AsyncImage(
                model = person.avatarUrl, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ArtistName(person, if (onClick == null) 21 else 16)
        }
        WorkCount(person)
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = FieldnoteColors.TextSecondary)
    }
    HorizontalDivider(color = FieldnoteColors.BorderHairline, thickness = .6.dp)
}

@Composable
private fun ArtistName(person: Artist, size: Int) {
    Text(
        person.name, fontWeight = FontWeight.Bold, color = FieldnoteColors.TextPrimary,
        fontSize = size.sp, lineHeight = if (opticalLibrary) (size + 6).sp else TextUnit.Unspecified,
        maxLines = 2, overflow = TextOverflow.Ellipsis
    )
    if (person.alias.isNotBlank()) Text(
        person.alias, color = FieldnoteColors.TextSecondary, fontSize = 12.sp,
        maxLines = 2, overflow = TextOverflow.Ellipsis
    )
    val detail = when {
        person.artistId.isBlank() -> "按名称查找"
        person.source == SourceType.LOCAL -> ""
        else -> "ID " + person.artistId
    }
    Text(
        listOf(person.source.artistLabel, detail).filter { it.isNotEmpty() }.joinToString(" · "),
        color = FieldnoteColors.TextSecondary, fontSize = 11.sp, fontFamily = MonoFont,
        maxLines = 2, overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun WorkCount(person: Artist) {
    person.workCount?.let { Text(
        "$it " + if (person.source == SourceType.BILI) "投稿" else "曲",
        color = FieldnoteColors.TextSecondary, fontSize = 12.sp
    ) }
}

@Composable
private fun LoadingArtists(message: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), color = FieldnoteColors.AccentInk, strokeWidth = 2.dp)
        Caption(message)
    }
}

@Composable
private fun RetryArtists(message: String, retry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caption(message, Modifier.weight(1f))
        TextButton(onClick = retry) { Text("重试", color = FieldnoteColors.AccentInk) }
    }
}

@Composable
private fun Caption(message: String, modifier: Modifier = Modifier) {
    Text(
        message, modifier.padding(vertical = 10.dp),
        fontSize = 13.sp, color = FieldnoteColors.TextSecondary, fontFamily = MonoFont
    )
}
