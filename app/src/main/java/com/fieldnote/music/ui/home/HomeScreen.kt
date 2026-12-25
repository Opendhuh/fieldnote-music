package com.fieldnote.music.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.ui.*
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.player.TrackMenuIcon

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<PlaylistSummary>,
    favoriteTrackIds: Set<String>,
    isSearching: Boolean,
    authMap: Map<SourceType, Boolean>,
    selectedFilter: SourceType?,
    playbackState: PlaybackUiState,
    onFilterChange: (SourceType?) -> Unit,
    onOpenSearch: () -> Unit,
    onSearchSubmit: (String, SourceType?) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenQueue: () -> Unit,
    recommendationCards: @Composable () -> Unit,
    asciiImagePath: String? = null,
    asciiColumns: Int = 96,
    startInSearch: Boolean = false
) {
    var artistMode by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(startInSearch) }
    var query by remember { mutableStateOf("") }
    var showingResults by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val libraryScroll = rememberLazyListState()

    fun closeSearch() {
        focusManager.clearFocus()
        artistMode = false
        searchExpanded = false
        query = ""
        showingResults = false
        onFilterChange(null)
        onSearchSubmit("", null)
    }

    fun beginSearch() {
        onOpenSearch()
        searchExpanded = true
    }

    fun submitSearch(source: SourceType?) {
        if (query.isBlank()) return
        focusManager.clearFocus()
        showingResults = true
        onSearchSubmit(if (artistMode) "" else query.trim(), source)
    }

    BackHandler(enabled = searchExpanded) { closeSearch() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .systemBarsPadding()
    ) {
        SearchHeader(
            authMap = authMap,
            expanded = searchExpanded,
            artistMode = artistMode,
            onArtistModeChange = { mode ->
                if (mode != artistMode) {
                    artistMode = mode
                    submitSearch(selectedFilter)
                }
            },
            query = query,
            selectedFilter = selectedFilter,
            onToggle = { if (searchExpanded) closeSearch() else beginSearch() },
            onOpenAccounts = {
                if (searchExpanded) closeSearch()
                onOpenAccounts()
            },
            onQueryChange = { value ->
                query = value
                if (showingResults) {
                    showingResults = false
                    onSearchSubmit("", selectedFilter)
                }
            },
            onSelectFilter = { source ->
                if (source != selectedFilter) {
                    onFilterChange(source)
                    submitSearch(source)
                }
            },
            onSubmit = { submitSearch(selectedFilter) },
            onImportLocal = onImportLocalClick
        )

        if (showingResults) {
            key(query, selectedFilter, artistMode) {
                if (artistMode) ArtistSearchResults(
                    query.trim(), selectedFilter, playbackState.currentTrack?.id,
                    favoriteTrackIds, onTrackClick, onToggleFavorite, onAddToPlaylistClick
                ) else SearchResults(
                    tracks = tracks,
                    isSearching = isSearching,
                    currentTrackId = playbackState.currentTrack?.id,
                    favoriteTrackIds = favoriteTrackIds,
                    onTrackClick = onTrackClick,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylistClick = onAddToPlaylistClick
                )
            }
            return@Column
        }

        val optical = opticalLibrary
        val inset = if (optical) 23.dp else 18.dp
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = libraryScroll,
            contentPadding = PaddingValues(start = inset, end = inset, top = 10.dp, bottom = 112.dp)
        ) {
            item("deck") {
                val open = { if (playbackState.currentTrack != null) onOpenPlayer() else beginSearch() }
                if (optical) {
                    OpticalDeck(playbackState, open, onTogglePlayPause, onPrevious, onNext, onSeekTo, onOpenQueue)
                } else {
                    PlayerDeck(
                        playbackState, asciiImagePath, asciiColumns, onOpen = open,
                        onToggle = onTogglePlayPause, onPrevious = onPrevious, onNext = onNext
                    )
                }
            }
            item("recommendations") {
                Spacer(Modifier.height(if (homeSoft) 18.dp else 8.dp))
                recommendationCards()
            }
            item("actions") {
                Spacer(Modifier.height(8.dp))
                CollectionHeader(onCreatePlaylistClick, onImportPlaylistClick, onImportLocalClick)
            }
            items(playlists, key = { it.id }) { pl ->
                PlaylistEntry(pl) { onOpenPlaylist(pl) }
            }
        }
    }
}

@Composable
private fun CollectionHeader(onCreate: () -> Unit, onImport: () -> Unit, onLocal: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "音乐合集", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = 20.sp, fontFamily = homeFont, fontWeight = FontWeight.ExtraBold,
            color = FieldnoteColors.TextPrimary
        )
        CollectionAction(Icons.Rounded.LibraryMusic, "导入本地音乐", onLocal)
        CollectionAction(Icons.Rounded.FileDownload, "导入歌单", onImport)
        Box(Modifier.size(1.dp, 18.dp).background(FieldnoteColors.BorderHairline))
        CollectionAction(Icons.Rounded.Add, "新建歌单", onCreate)
    }
    HorizontalDivider(
        color = if (homePoster) FieldnoteColors.TextPrimary else FieldnoteColors.BorderHairline,
        thickness = if (homePoster) 2.dp else 1.dp
    )
}

@Composable
private fun CollectionAction(icon: ImageVector, description: String, action: () -> Unit) {
    Box(Modifier.size(48.dp).clip(homeShape).homeAction(onClick = action), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(23.dp), tint = FieldnoteColors.TextPrimary)
    }
}

@Composable
private fun PlaylistEntry(pl: PlaylistSummary, onClick: () -> Unit) {
    val accent = FieldnoteColors.AccentInk
    val ink = FieldnoteColors.TextPrimary
    Row(
        Modifier.fillMaxWidth().homeAction(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val thumb = if (homeId == "maximal") CircleShape else RoundedCornerShape(minOf(10.dp, homeRadius))
        val optical = opticalLibrary
        Box(
            if (optical) Modifier.size(24.dp)
            else Modifier.size(46.dp).clip(thumb).background(FieldnoteColors.SurfaceRaised)
                .border(1.dp, FieldnoteColors.BorderHairline, thumb),
            contentAlignment = Alignment.Center
        ) {
            if (optical) {
                Icon(if (pl.isFavorites) Icons.Rounded.FavoriteBorder else Icons.Rounded.MusicNote,
                    null, Modifier.size(21.dp), tint = FieldnoteColors.TextSecondary)
            } else if (pl.isFavorites) {
                Icon(Icons.Rounded.Favorite, null, Modifier.size(24.dp), tint = accent)
            } else {
                Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                    // Stable individual LP jackets even for lists with no artwork.
                    val hub = Offset(size.width * (.28f + .09f * (pl.id % 5)), size.height * .62f)
                    repeat(11) { i ->
                        drawCircle(if (i % 3 == 0) accent else ink, size.width * (.16f + i * .056f),
                            hub, style = Stroke(.8.dp.toPx()))
                    }
                    drawCircle(accent, size.width * .115f, hub)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(pl.name, fontFamily = homeFont, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${pl.trackCount} 首" + if (pl.subtitle.isNotBlank()) "   ·   ${pl.subtitle}" else "",
                fontSize = 12.sp, color = FieldnoteColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = ink, modifier = Modifier.size(19.dp))
    }
    HorizontalDivider(color = FieldnoteColors.BorderHairline)
}

@Composable
private fun SearchResults(
    tracks: List<Track>,
    isSearching: Boolean,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 96.dp)
    ) {
        item {
            Text(
                text = when {
                    isSearching -> "正在检索…"
                    tracks.isEmpty() -> "未找到歌曲，请更换关键词或音源再试"
                    else -> "检索结果 · %02d".format(tracks.size)
                },
                color = FieldnoteColors.TextSecondary,
                fontFamily = MonoFont,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        if (!isSearching) {
            itemsIndexed(tracks) { index, track ->
                if (index > 0) {
                    HorizontalDivider(color = FieldnoteColors.BorderHairline, thickness = 0.6.dp)
                }
                TrackRow(
                    index = index + 1,
                    track = track,
                    isActive = currentTrackId == track.id,
                    isFav = track.id in favoriteTrackIds,
                    onClick = { onTrackClick(tracks, index) },
                    onToggleFav = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylistClick(track) }
                )
            }
        }
    }
}

@Composable
internal fun TrackRow(
    index: Int,
    track: Track,
    isActive: Boolean,
    isFav: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(homeShape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val optical = opticalLibrary
        if (optical && !track.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = track.coverUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 10.dp).size(36.dp)
                    .background(FieldnoteColors.SurfaceRecessed)
            )
        } else if (isActive) {
            LedIndicator(
                color = FieldnoteColors.AccentInk,
                isActive = true,
                size = 7.dp,
                modifier = Modifier.padding(end = 10.dp)
            )
        } else {
            Text(
                text = "%02d".format(index),
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = FieldnoteColors.TextTertiary,
                modifier = Modifier.width(22.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontFamily = homeFont,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp,
                color = if (optical && isActive) FieldnoteColors.AccentInk else FieldnoteColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = track.source.tag,
                    fontFamily = MonoFont,
                    fontSize = 9.sp,
                    color = FieldnoteColors.TextSecondary,
                    modifier = if (optical) Modifier else Modifier
                        .border(0.8.dp, FieldnoteColors.BorderHairline, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
                Text(
                    text = track.artist,
                    fontFamily = SansFont,
                    fontSize = 11.sp,
                    color = FieldnoteColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(8.dp))
        Text(
            text = formatMillis(track.durationMs),
            fontFamily = MonoFont,
            fontSize = 10.sp,
            color = FieldnoteColors.TextTertiary
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFav) "取消收藏" else "收藏",
            tint = if (isFav) FieldnoteColors.AccentInk else FieldnoteColors.TextTertiary,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleFav)
                .padding(13.dp)
        )
        TrackMenuIcon(track, onAddToPlaylist = onAddToPlaylist)
    }
}
