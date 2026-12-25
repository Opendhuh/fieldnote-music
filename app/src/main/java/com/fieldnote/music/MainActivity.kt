package com.fieldnote.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.fieldnote.music.data.source.local.LocalMusicScanner
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage

import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.log.LogLevel
import com.fieldnote.music.core.theme.*
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.data.source.BiliFavFolder
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackService
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.voidglass.*
import com.fieldnote.music.ui.hex.HexPage
import com.fieldnote.music.ui.hex.HexScreen
import com.fieldnote.music.ui.hex.rememberHexMemory
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.ui.miniAurora
import com.fieldnote.music.ui.accounts.AccountsScreen
import com.fieldnote.music.ui.accounts.WebLoginDialog
import com.fieldnote.music.ui.calendar.CalendarScreen
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import com.fieldnote.music.ui.home.ArtistInfoSheet
import com.fieldnote.music.core.ui.FrameworkDock
import com.fieldnote.music.ui.diary.DiaryScreen
import com.fieldnote.music.ui.home.DailyRecommendScreen
import com.fieldnote.music.ui.home.HolographicUrCards
import com.fieldnote.music.ui.home.HomeScreen
import com.fieldnote.music.ui.home.RecommendationState
import com.fieldnote.music.ui.player.DeskModeScreen
import com.fieldnote.music.ui.player.NowPlayingScreen
import com.fieldnote.music.ui.player.QueueControls
import com.fieldnote.music.ui.player.LocalTrackMenu
import com.fieldnote.music.ui.player.TrackMenuIcon
import com.fieldnote.music.ui.playlist.*
import com.fieldnote.music.ui.settings.DiagnosticsScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import com.fieldnote.music.ui.settings.SettingsScreen
import com.fieldnote.music.ui.splash.SplashScreen
import com.fieldnote.music.widget.FieldnoteWidgetProvider
import androidx.lifecycle.Lifecycle
import androidx.room.withTransaction
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

private enum class MainTab(val label: String) {
    HOME("曲库"),
    CALENDAR("日历"),
    ACCOUNTS("账号"),
    SETTINGS("设置")
}

private data class DiaryEditorRequest(
    val dateKey: String,
    val editingEntry: DiaryEntryEntity? = null
)

class MainActivity : ComponentActivity() {
    private var openQueueSignal = mutableStateOf(false)
    private var openPlayerSignal = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(FieldnoteWidgetProvider.EXTRA_OPEN_QUEUE, false) == true) {
            openQueueSignal.value = true
        }
        if (intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerSignal.value = true
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureNotificationPermission()
        if (savedInstanceState == null) handleIncomingIntent(intent)

        val app = application as FieldnoteApp
        val player = app.playerController
        val dao = app.database.diaryCalendarDao()
        val playlistDao = app.database.playlistDao()

        setContent {
            val app = application as FieldnoteApp
            val appearance by app.appearanceStore.config.collectAsState()
            val queueControls = remember(player) { QueueControls(player) }
            PlaybackTheme(appearance, queueControls) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val playbackState by player.state.collectAsState()
                val allLogs by FieldnoteLogger.logs.collectAsState()
                val errorLogCount = remember(allLogs) { allLogs.count { it.level == LogLevel.ERROR } }

                var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
                val hex = appearance.framework == UiFramework.HEX
                // Keep a requested slice alive while a track resolves, even if its full page opens.
                val hexMemory = if (hex) rememberHexMemory(app) else null
                // The instrument has no navigation overlay. Full native pages remain reachable
                // from its faces, with Back returning to the same pose.
                var hexLibrary by rememberSaveable(hex) { mutableStateOf(false) }
                var hexSearch by rememberSaveable(hex) { mutableStateOf(false) }
                var selectedFilter by remember { mutableStateOf<SourceType?>(null) }
                var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
                var isSearching by remember { mutableStateOf(false) }
                var searchJob by remember { mutableStateOf<Job?>(null) }

                var accounts by remember { mutableStateOf<List<AccountState>>(emptyList()) }
                var startWithLyrics by rememberSaveable { mutableStateOf(false) }
                var showNowPlaying by rememberSaveable { mutableStateOf(false) }
                var openAscii by rememberSaveable { mutableStateOf(false) }
                var artistTrack by remember { mutableStateOf<Track?>(null) }
                var showSplash by rememberSaveable { mutableStateOf(appearance.showSplashScreen && !FieldnoteColors.ReduceMotion) }
                var showDeskMode by rememberSaveable { mutableStateOf(false) }
                val lightBars = !FieldnoteColors.IsDark && !showDeskMode && !hex
                LaunchedEffect(lightBars) {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }
                var showDiagnostics by rememberSaveable { mutableStateOf(false) }
                var showQueue by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(openQueueSignal.value, openPlayerSignal.value) {
                    if (openQueueSignal.value) {
                        showQueue = true
                        openQueueSignal.value = false
                    }
                    if (openPlayerSignal.value) {
                        showNowPlaying = true
                        openPlayerSignal.value = false
                    }
                }
                var activeLoginSource by remember { mutableStateOf<SourceType?>(null) }
                var diaryEditorRequest by remember { mutableStateOf<DiaryEditorRequest?>(null) }

                // 歌单状态
                var favoritesPlaylistId by remember { mutableStateOf<Long?>(null) }
                var activePlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
                var showCreatePlaylist by remember { mutableStateOf(false) }
                var showImportPlaylist by remember { mutableStateOf(false) }
                var showLocalImport by remember { mutableStateOf(false) }
                var isScanningLocal by remember { mutableStateOf(false) }
                var localImportStatus by remember { mutableStateOf<String?>(null) }
                var localPlaylistId by remember { mutableStateOf<Long?>(null) }
                var isImporting by remember { mutableStateOf(false) }
                var importError by remember { mutableStateOf<String?>(null) }
                var biliFolders by remember { mutableStateOf<List<BiliFavFolder>>(emptyList()) }
                var isLoadingFolders by remember { mutableStateOf(false) }
                var trackPendingAddToPlaylist by remember { mutableStateOf<Track?>(null) }

                val playlists by remember(playlistDao) { playlistDao.observePlaylistSummaries() }.collectAsState(initial = emptyList())
                val favIdsList by remember(favoritesPlaylistId) {
                    favoritesPlaylistId?.let { playlistDao.observeTrackIdsInPlaylist(it) }
                        ?: kotlinx.coroutines.flow.flowOf(emptyList())
                }.collectAsState(initial = emptyList())
                val favoriteTrackIds = remember(favIdsList) { favIdsList.toSet() }

                var selectedCalendarDate by rememberSaveable { mutableStateOf(java.time.LocalDate.now().toString()) }

                val recommendations = remember {
                    RecommendationState(
                        app, scope,
                        onLoginRequired = { currentTab = MainTab.ACCOUNTS },
                        onOpenQueue = { showQueue = true }
                    )
                }
                DisposableEffect(recommendations) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) recommendations.syncSessionAndDay()
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(recommendations) {
                    while (true) {
                        val tomorrow = java.time.LocalDate.now().plusDays(1)
                            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        delay((tomorrow - System.currentTimeMillis()).coerceAtLeast(1000L))
                        recommendations.syncSessionAndDay()
                    }
                }
                val inLibrary = currentTab == MainTab.HOME && activePlaylist == null &&
                    !showDeskMode && !(showNowPlaying && playbackState.currentTrack != null)
                LaunchedEffect(inLibrary) {
                    if (!inLibrary) {
                        recommendations.cancelPending()
                        searchJob?.cancel()
                        tracks = emptyList()
                        selectedFilter = null
                        isSearching = false
                    }
                }

                fun refreshAccounts() {
                    recommendations.syncSessionAndDay()
                    scope.launch {
                        accounts = withContext(Dispatchers.IO) {
                            SourceType.entries.filter { it != SourceType.LOCAL }.mapNotNull { app.providers[it]?.checkAuthStatus() }
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    refreshAccounts()
                    favoritesPlaylistId = withContext(Dispatchers.IO) {
                        playlistDao.getFavoritesPlaylist()?.id
                            ?: playlistDao.insertPlaylist(
                                PlaylistEntity(name = "我喜欢的音乐", subtitle = "FAVORITES", isFavorites = true)
                            )
                    }
                    localPlaylistId = withContext(Dispatchers.IO) {
                        playlistDao.getLocalPlaylist()?.id
                            ?: playlistDao.insertPlaylist(
                                PlaylistEntity(name = "本地音乐", subtitle = "LOCAL AUDIO", isFavorites = false)
                            )
                    }
                }

                val authMap = remember(accounts) { accounts.associate { it.source to it.isLoggedIn } }

                suspend fun insertLocalTracksDedup(imported: List<Track>): Pair<Int, Int> {
                    val targetId = localPlaylistId ?: withContext(Dispatchers.IO) {
                        playlistDao.getLocalPlaylist()?.id
                            ?: playlistDao.insertPlaylist(
                                PlaylistEntity(name = "本地音乐", subtitle = "LOCAL AUDIO", isFavorites = false)
                            )
                    }.also { localPlaylistId = it }
                    var added = 0
                    withContext(Dispatchers.IO) {
                        imported.forEach { t ->
                            if (playlistDao.countTrackInPlaylist(targetId, t.id) == 0) {
                                playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(targetId, t))
                                added++
                            }
                        }
                    }
                    return added to imported.size
                }

                fun toggleFavorite(track: Track) {
                    val favId = favoritesPlaylistId ?: return
                    scope.launch(Dispatchers.IO) {
                        if (playlistDao.countTrackInPlaylist(favId, track.id) > 0) {
                            playlistDao.removeTrackFromPlaylist(favId, track.id)
                        } else {
                            playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(favId, track))
                        }
                    }
                }

                fun search(keyword: String, source: SourceType?) {
                    searchJob?.cancel()
                    tracks = emptyList()
                    isSearching = keyword.isNotBlank()
                    if (!isSearching) return
                    recommendations.cancelPending()
                    val targets = source?.let { listOf(it) } ?: SourceType.entries
                    searchJob = scope.launch {
                        try {
                            val merged = withContext(Dispatchers.IO) {
                                targets.map { src ->
                                    async { app.providers[src]?.search(keyword)?.getOrNull().orEmpty() }
                                }.awaitAll().flatten()
                            }
                            ensureActive()
                            tracks = merged
                        } finally {
                            if (isActive) isSearching = false
                        }
                    }
                }

                fun startMediaStoreScan() {
                    scope.launch {
                        isScanningLocal = true
                        localImportStatus = "正在扫描手机本地音频..."
                        val found = withContext(Dispatchers.IO) { LocalMusicScanner.scanMediaStore(context) }
                        val (added, total) = insertLocalTracksDedup(found)
                        localImportStatus = "扫描完成：发现 $total 首，新入库 $added 首（已自动去重）"
                        Toast.makeText(context, "本地曲库已更新：新增 $added 首", Toast.LENGTH_SHORT).show()
                        isScanningLocal = false
                    }
                }

                val audioPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        startMediaStoreScan()
                    } else {
                        localImportStatus = "未授予音频读取权限，可使用下方「手动挑选文件」导入"
                    }
                }

                val pickLocalFilesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        scope.launch {
                            isScanningLocal = true
                            localImportStatus = "正在解析所选 ${uris.size} 个本地音频文件..."
                            val imported = withContext(Dispatchers.IO) { LocalMusicScanner.importPickedUris(context, uris) }
                            val (added, total) = insertLocalTracksDedup(imported)
                            localImportStatus = "导入完成：成功解析 $total 首，新入库 $added 首"
                            Toast.makeText(context, "已导入 $added 首本地音乐", Toast.LENGTH_SHORT).show()
                            isScanningLocal = false
                        }
                    }
                }

                fun previewPlayer(lyrics: Boolean) {
                    if (playbackState.currentTrack == null) {
                        Toast.makeText(context, "先播放一首歌，再预览播放页", Toast.LENGTH_SHORT).show()
                        return
                    }
                    startWithLyrics = lyrics
                    showNowPlaying = true
                }
                LaunchedEffect(showNowPlaying) {
                    if (!showNowPlaying) startWithLyrics = false
                }
                fun playDiarySlice(trackId: String?, position: Long) {
                    val now = player.state.value
                    if (trackId.isNullOrBlank() || now.currentTrack?.id != trackId) {
                        Toast.makeText(context, "请先播放日记关联的歌曲，再回听切片", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val limit = now.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
                    player.seekTo(position.coerceIn(0, limit))
                }
                var lastFramework by rememberSaveable { mutableStateOf(appearance.framework) }
                LaunchedEffect(appearance.framework) {
                    if (hex && lastFramework != UiFramework.HEX) {
                        currentTab = MainTab.HOME
                        showNowPlaying = false
                        activePlaylist = null
                        recommendations.closeDaily()
                        hexLibrary = false
                    }
                    lastFramework = appearance.framework
                }
                val settingsState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                fun openDeskSettings(ascii: Boolean) {
                    settingsState.removeState("settings")
                    showDeskMode = false
                    showNowPlaying = false
                    openAscii = ascii
                    activePlaylist = null
                    artistTrack = null
                    recommendations.closeDaily()
                    currentTab = MainTab.SETTINGS
                }

                BackHandler(enabled = !showDeskMode && (showDiagnostics || diaryEditorRequest != null ||
                    showNowPlaying || activePlaylist != null || currentTab != MainTab.HOME || (hex && hexLibrary))) {
                    when {
                        showDiagnostics -> showDiagnostics = false
                        diaryEditorRequest != null -> diaryEditorRequest = null
                        showNowPlaying -> showNowPlaying = false
                        activePlaylist != null -> activePlaylist = null
                        else -> {
                            hexLibrary = false
                            hexSearch = false
                            currentTab = MainTab.HOME
                        }
                    }
                }
                val optical = FieldnoteColors.IsVoid
                if (optical) {
                    val page = when {
                        showDeskMode -> GlassPage.PLAYER
                        showDiagnostics || diaryEditorRequest != null -> GlassPage.LIST
                        showNowPlaying && playbackState.currentTrack != null -> GlassPage.PLAYER
                        activePlaylist != null || recommendations.showDaily -> GlassPage.LIST
                        currentTab == MainTab.HOME -> GlassPage.LIBRARY
                        currentTab == MainTab.CALENDAR -> GlassPage.DATA
                        else -> GlassPage.SETTINGS
                    }
                    GlassBackdrop(playbackState.currentTrack, playbackState.isPlaying, page, dao,
                        obscured = showSplash || activeLoginSource != null)
                }
                when {
                    showDeskMode -> DeskModeScreen(
                        state = playbackState,
                        appearance = appearance,
                        onExit = { showDeskMode = false },
                        onOpenSettings = { openDeskSettings(false) },
                        onOpenAscii = { openDeskSettings(true) },
                        onTogglePlayPause = { player.togglePlayPause() },
                        onPrevious = { player.playPrevious() },
                        onNext = { player.playNext() },
                        onSeekTo = { player.seekTo(it) },
                        onCycleLoop = { player.cycleLoopMode() },
                        onOpenQueue = { showQueue = true }
                    )

                    showDiagnostics -> DiagnosticsScreen(onBack = { showDiagnostics = false })

                    diaryEditorRequest != null -> {
                        val req = diaryEditorRequest!!
                        val existing = req.editingEntry
                        // Keep the first song associated with an entry across automatic queue changes.
                        // Imported slices without an ID must never attach to an unrelated playing song.
                        val allowLink = existing?.linkedTrackId == null && existing?.lyricTimestampMs == null
                        var cur by remember(req) { mutableStateOf(playbackState.currentTrack.takeIf { allowLink }) }
                        LaunchedEffect(req, playbackState.currentTrack?.id) {
                            if (allowLink && cur == null) cur = playbackState.currentTrack
                        }
                        val linkedId = existing?.linkedTrackId ?: cur?.id
                        DiaryScreen(
                            canInsertSlice = linkedId != null && playbackState.currentTrack?.id == linkedId,
                            dateKey = req.dateKey,
                            existing = existing,
                            defaultTrackTitle = cur?.title,
                            defaultTrackArtist = cur?.artist,
                            defaultSource = cur?.source?.tag,
                            currentPositionMs = playbackState.positionMs,
                            currentLyricText = playbackState.currentLyricLine()?.text,
                            onBack = { diaryEditorRequest = null },
                            onSave = { mood, content, quote, quoteMs ->
                                scope.launch(Dispatchers.IO) {
                                    dao.upsertDiary(
                                        DiaryEntryEntity(
                                            id = existing?.id ?: 0L,
                                            dateKey = req.dateKey,
                                            linkedTrackId = existing?.linkedTrackId ?: cur?.id,
                                            linkedTitle = existing?.linkedTitle ?: cur?.title,
                                            linkedArtist = existing?.linkedArtist ?: cur?.artist,
                                            linkedSource = existing?.linkedSource ?: cur?.source?.tag,
                                            linkedCoverUrl = existing?.linkedCoverUrl ?: cur?.coverUrl,
                                            moodTag = mood,
                                            content = content,
                                            lyricQuote = quote,
                                            lyricTimestampMs = quoteMs,
                                            updatedAtMillis = System.currentTimeMillis()
                                        )
                                    )
                                }
                                FieldnoteLogger.i("DIARY", "保存日记: ${req.dateKey} [$mood]")
                                diaryEditorRequest = null
                            },
                            onPlaySlice = { ms -> playDiarySlice(linkedId, ms) }
                        )
                    }

                    showNowPlaying && playbackState.currentTrack != null -> {
                        NowPlayingScreen(
                            state = playbackState,
                            appearance = appearance,
                            onBack = { showNowPlaying = false },
                            onTogglePlayPause = { player.togglePlayPause() },
                            onPrevious = { player.playPrevious() },
                            onNext = { player.playNext() },
                            onCycleLoop = { player.cycleLoopMode() },
                            onOpenQueue = { showQueue = true },
                            onSeekTo = { player.seekTo(it) },
                            onFastForward15s = { player.fastForward15s() },
                            favoriteTrackIds = favoriteTrackIds,
                            onToggleFavorite = ::toggleFavorite,
                            onOpenArtist = { artistTrack = it },
                            initialLyrics = startWithLyrics,
                            onOpenDeskMode = { showDeskMode = true }
                        )
                    }

                    recommendations.showDaily -> {
                        val songs = recommendations.daily.orEmpty()
                        DailyRecommendScreen(
                            date = recommendations.date,
                            tracks = songs,
                            currentTrackId = playbackState.currentTrack?.id,
                            favoriteTrackIds = favoriteTrackIds,
                            refreshing = recommendations.dailyLoading,
                            onBack = recommendations::closeDaily,
                            onRefresh = { recommendations.openDaily(refresh = true) },
                            onPlay = { player.playFromQueue(songs, it) },
                            onToggleFavorite = ::toggleFavorite,
                            onAddToPlaylist = { trackPendingAddToPlaylist = it }
                        )
                    }

                    activePlaylist != null -> {
                        val pl = activePlaylist!!
                        val plEntities by remember(pl.id) { playlistDao.observeTracksInPlaylist(pl.id) }.collectAsState(initial = emptyList())
                        val plTracks = remember(plEntities) { plEntities.map { it.toTrack() } }
                        PlaylistDetailScreen(
                            playlist = pl,
                            tracks = plTracks,
                            allPlaylists = playlists,
                            currentTrackId = playbackState.currentTrack?.id,
                            onBack = { activePlaylist = null },
                            onPlayAll = { idx -> player.playFromQueue(plTracks, idx) },
                            onRemoveTrack = { t ->
                                scope.launch(Dispatchers.IO) { playlistDao.removeTrackFromPlaylist(pl.id, t.id) }
                            },
                            onBatchMoveTracks = { chosen, targetId, removeFromSource ->
                                scope.launch(Dispatchers.IO) {
                                    val toInsert = chosen.filter { t ->
                                        playlistDao.countTrackInPlaylist(targetId, t.id) == 0
                                    }.map { t ->
                                        PlaylistTrackEntity.fromTrack(targetId, t)
                                    }
                                    if (toInsert.isNotEmpty()) {
                                        playlistDao.insertTracks(toInsert)
                                    }
                                    if (removeFromSource) {
                                        chosen.forEach { t ->
                                            playlistDao.removeTrackFromPlaylist(pl.id, t.id)
                                        }
                                    }
                                    com.fieldnote.music.core.log.FieldnoteLogger.i(
                                        "PLAYLIST",
                                        "${if (removeFromSource) "移动" else "复制"} ${chosen.size} 首曲目到目标歌单 (新增 ${toInsert.size} 首)"
                                    )
                                }
                            },
                            onBatchRemoveTracks = { chosen ->
                                scope.launch(Dispatchers.IO) {
                                    chosen.forEach { t ->
                                        playlistDao.removeTrackFromPlaylist(pl.id, t.id)
                                    }
                                }
                            },
                            onDeletePlaylist = {
                                scope.launch(Dispatchers.IO) {
                                    playlistDao.deleteTracksByPlaylist(pl.id)
                                    playlistDao.deletePlaylist(pl.id)
                                }
                                activePlaylist = null
                            },
                            onImportLocalClick = {
                                localImportStatus = null
                                showLocalImport = true
                            }
                        )
                    }

                    hexMemory != null && currentTab == MainTab.HOME && !hexLibrary -> HexScreen(
                        app, lifecycle, playbackState, accounts, favoriteTrackIds, hexMemory,
                        localCount = playlists.firstOrNull { it.id == localPlaylistId }?.trackCount ?: 0,
                        dailyBusy = recommendations.dailyLoading, pulseBusy = recommendations.pulseLoading,
                        covered = showSplash || showQueue || artistTrack != null || activeLoginSource != null ||
                            queueControls.showingSheet || trackPendingAddToPlaylist != null || showCreatePlaylist,
                        onFavorite = ::toggleFavorite
                    ) { page, arg ->
                        when (page) {
                            HexPage.SEARCH, HexPage.LIBRARY -> {
                                recommendations.cancelPending()
                                hexSearch = page == HexPage.SEARCH
                                hexLibrary = true
                            }
                            HexPage.FAVORITES, HexPage.LOCAL -> {
                                val id = if (page == HexPage.LOCAL) localPlaylistId else favoritesPlaylistId
                                activePlaylist = playlists.firstOrNull { it.id == id }
                                if (activePlaylist == null) hexLibrary = true
                            }
                            HexPage.DAILY -> recommendations.openDaily()
                            HexPage.PULSE -> recommendations.startPulse()
                            HexPage.PLAYER -> if (playbackState.currentTrack == null) hexLibrary = true else previewPlayer(false)
                            HexPage.ARTIST -> playbackState.currentTrack?.let { artistTrack = it }
                            HexPage.MENU -> playbackState.currentTrack?.let(queueControls.openMenu)
                            HexPage.DESK -> showDeskMode = true
                            HexPage.QUEUE -> showQueue = true
                            HexPage.DIARY, HexPage.CALENDAR -> {
                                selectedCalendarDate = runCatching { java.time.LocalDate.parse(arg) }
                                    .getOrDefault(java.time.LocalDate.now()).toString()
                                if (page == HexPage.DIARY) diaryEditorRequest = DiaryEditorRequest(selectedCalendarDate)
                                else currentTab = MainTab.CALENDAR
                            }
                            HexPage.ACCOUNTS -> currentTab = MainTab.ACCOUNTS
                            HexPage.DIAGNOSTICS -> showDiagnostics = true
                            HexPage.SETTINGS -> {
                                openAscii = false
                                settingsState.removeState("settings")
                                currentTab = MainTab.SETTINGS
                            }
                        }
                    }

                    else -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    startInSearch = hex && hexSearch,
                                    tracks = tracks,
                                    playlists = playlists,
                                    favoriteTrackIds = favoriteTrackIds,
                                    isSearching = isSearching,
                                    authMap = authMap,
                                    selectedFilter = selectedFilter,
                                    playbackState = playbackState,
                                    onFilterChange = { selectedFilter = it },
                                    onOpenSearch = recommendations::cancelPending,
                                    onSearchSubmit = ::search,
                                    onTrackClick = player::playFromQueue,
                                    onToggleFavorite = ::toggleFavorite,
                                    recommendationCards = {
                                        HolographicUrCards(
                                            date = recommendations.date,
                                            dailyCount = recommendations.daily?.size,
                                            dailyLoading = recommendations.dailyLoading,
                                            pulseLoading = recommendations.pulseLoading,
                                            pulseCount = recommendations.pulseCount(playbackState.order.sessionId),
                                            onDaily = { recommendations.openDaily() },
                                            onPulse = recommendations::startPulse
                                        )
                                    },
                                    onAddToPlaylistClick = { trackPendingAddToPlaylist = it },
                                    onOpenPlaylist = { activePlaylist = it },
                                    onCreatePlaylistClick = {
                                        recommendations.cancelPending()
                                        showCreatePlaylist = true
                                    },
                                    onImportPlaylistClick = {
                                        recommendations.cancelPending()
                                        importError = null
                                        showImportPlaylist = true
                                    },
                                    onImportLocalClick = {
                                        recommendations.cancelPending()
                                        localImportStatus = null
                                        showLocalImport = true
                                    },
                                    onOpenAccounts = { currentTab = MainTab.ACCOUNTS },
                                    onOpenPlayer = { if (playbackState.currentTrack != null) showNowPlaying = true },
                                    onTogglePlayPause = { player.togglePlayPause() },
                                    onPrevious = { player.playPrevious() },
                                    onNext = { player.playNext() },
                                    onSeekTo = { player.seekTo(it) },
                                    onOpenQueue = { showQueue = true },
                                    asciiImagePath = appearance.asciiImagePath,
                                    asciiColumns = appearance.asciiColumns
                                )

                                MainTab.CALENDAR -> CalendarScreen(
                                    selectedDateKey = selectedCalendarDate,
                                    dao = dao,
                                    onSelectDate = { selectedCalendarDate = it },
                                    onCreateDiary = { dateKey -> diaryEditorRequest = DiaryEditorRequest(dateKey, null) },
                                    onEditDiary = { entry -> diaryEditorRequest = DiaryEditorRequest(entry.dateKey, entry) },
                                    onDeleteDiary = { id ->
                                        scope.launch(Dispatchers.IO) { dao.deleteDiaryById(id) }
                                    },
                                    onPlaySlice = ::playDiarySlice
                                )

                                MainTab.ACCOUNTS -> AccountsScreen(
                                    accounts = accounts,
                                    errorLogCount = errorLogCount,
                                    onLoginClick = { activeLoginSource = it },
                                    onManualCookieSave = { src, cookie ->
                                        app.cookieVault.saveCookie(src, cookie)
                                        FieldnoteLogger.i("AUTH", "手动保存 Cookie: ${src.tag}")
                                        refreshAccounts()
                                    },
                                    onLogoutClick = { src ->
                                        app.cookieVault.clearCookie(src)
                                        FieldnoteLogger.i("AUTH", "已退出授权: ${src.tag}")
                                        refreshAccounts()
                                    },
                                    onOpenDiagnostics = { showDiagnostics = true }
                                )

                                MainTab.SETTINGS -> settingsState.SaveableStateProvider("settings") {
                                    SettingsScreen(
                                        openAscii = openAscii,
                                        onOpenDeskMode = { showDeskMode = true },
                                        onOpenPlayer = { previewPlayer(false) },
                                        onOpenLyrics = { previewPlayer(true) },
                                        appearance = appearance,
                                        errorLogCount = errorLogCount,
                                        onUpdateAppearance = app.appearanceStore::update,
                                        onOpenDiagnostics = { showDiagnostics = true }
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            0.0f to androidx.compose.ui.graphics.Color.Transparent,
                                            0.26f to FieldnoteColors.OriginalCanvasBase.copy(alpha = if (optical) .32f else .88f),
                                            0.55f to FieldnoteColors.OriginalCanvasBase.copy(alpha = if (optical) .54f else 1f),
                                            1.0f to FieldnoteColors.OriginalCanvasBase.copy(alpha = if (optical) .80f else 1f)
                                        )
                                    )
                                    .navigationBarsPadding()
                                    .padding(top = 18.dp, start = 20.dp, end = 20.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 主页已有顶部黑屏主控台，只在其他页面显示底部迷你播放条
                                if (currentTab != MainTab.HOME) {
                                    playbackState.currentTrack?.let { current ->
                                        GlobalMiniPlayer(
                                            aurora = appearance.miniAurora,
                                            track = current,
                                            state = playbackState,
                                            onClick = { showNowPlaying = true },
                                            onTogglePlayPause = { player.togglePlayPause() }
                                        )
                                    }
                                }

                                FrameworkDock(
                                    labels = MainTab.entries.map { it.label },
                                    selected = currentTab.ordinal,
                                    onSelect = {
                                        if (MainTab.entries[it] == MainTab.SETTINGS) {
                                            openAscii = false
                                            settingsState.removeState("settings")
                                        }
                                        if (hex) {
                                            hexSearch = false
                                            hexLibrary = false
                                        }
                                        currentTab = MainTab.entries[it]
                                    }
                                )
                            }
                        }
                    }
                }

                if (optical) OpticalMarks()

                artistTrack?.let { track ->
                    ArtistInfoSheet(
                        track, playbackState.currentTrack?.id, favoriteTrackIds,
                        player::playFromQueue, ::toggleFavorite, { trackPendingAddToPlaylist = it },
                        { artistTrack = null }
                    )
                }

                queueControls.Dialogs(app, playbackState, showQueue, { showQueue = it },
                    favoriteTrackIds, ::toggleFavorite, { trackPendingAddToPlaylist = it })

                if (showCreatePlaylist) {
                    CreatePlaylistDialog(
                        onCreate = { name ->
                            val pending = trackPendingAddToPlaylist
                            trackPendingAddToPlaylist = null
                            showCreatePlaylist = false
                            scope.launch {
                                try {
                                    app.database.withTransaction {
                                        val id = playlistDao.insertPlaylist(PlaylistEntity(name = name))
                                        if (pending != null) playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(id, pending))
                                    }
                                    if (pending != null) Toast.makeText(context, "已加入《$name》", Toast.LENGTH_SHORT).show()
                                } catch (_: android.database.sqlite.SQLiteException) {
                                    Toast.makeText(context, "歌单创建失败，请重试", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDismiss = { showCreatePlaylist = false }
                    )
                }

                if (showImportPlaylist) {
                    ImportPlaylistDialog(
                        isImporting = isImporting,
                        errorMsg = importError,
                        biliFolders = biliFolders,
                        isLoadingFolders = isLoadingFolders,
                        onLoadMyBiliFolders = {
                            scope.launch {
                                isLoadingFolders = true
                                importError = null
                                val res = withContext(Dispatchers.IO) { app.playlistImporter.fetchMyBiliFavFolders() }
                                res.onSuccess { biliFolders = it }
                                    .onFailure { importError = it.message ?: "拉取失败" }
                                isLoadingFolders = false
                            }
                        },
                        onImport = { platform, input ->
                            scope.launch {
                                isImporting = true
                                importError = null
                                val res = withContext(Dispatchers.IO) {
                                    when (platform) {
                                        "BILI" -> app.playlistImporter.importBiliFavorites(input)
                                        "QQ" -> app.playlistImporter.importQqPlaylist(input)
                                        else -> app.playlistImporter.importNcmPlaylist(input)
                                    }
                                }
                                res.onSuccess { imported ->
                                    withContext(Dispatchers.IO) {
                                        val plId = playlistDao.insertPlaylist(
                                            PlaylistEntity(name = imported.name, subtitle = imported.subtitle)
                                        )
                                        playlistDao.insertTracks(
                                            imported.tracks.map { PlaylistTrackEntity.fromTrack(plId, it) }
                                        )
                                    }
                                    Toast.makeText(context, "已导入《${imported.name}》(${imported.tracks.size}首)", Toast.LENGTH_SHORT).show()
                                    showImportPlaylist = false
                                }.onFailure { err ->
                                    importError = err.message ?: "导入失败"
                                }
                                isImporting = false
                            }
                        },
                        onDismiss = { showImportPlaylist = false }
                    )
                }

                if (showLocalImport) {
                    LocalImportDialog(
                        isScanning = isScanningLocal,
                        statusMessage = localImportStatus,
                        onScanDevice = {
                            val perm = if (Build.VERSION.SDK_INT >= 33) {
                                Manifest.permission.READ_MEDIA_AUDIO
                            } else {
                                Manifest.permission.READ_EXTERNAL_STORAGE
                            }
                            if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                                startMediaStoreScan()
                            } else {
                                audioPermLauncher.launch(perm)
                            }
                        },
                        onPickFiles = {
                            pickLocalFilesLauncher.launch(arrayOf("audio/*"))
                        },
                        onDismiss = { showLocalImport = false }
                    )
                }

                trackPendingAddToPlaylist?.takeUnless { showCreatePlaylist }?.let { pendingTrack ->
                    AddToPlaylistDialog(
                        track = pendingTrack,
                        playlists = playlists,
                        onSelectPlaylist = { pl ->
                            trackPendingAddToPlaylist = null
                            scope.launch {
                                val result = try {
                                    app.database.withTransaction {
                                        if (playlistDao.countTrackInPlaylist(pl.id, pendingTrack.id) == 0) {
                                            playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(pl.id, pendingTrack))
                                            "已加入《${pl.name}》"
                                        } else "歌曲已在《${pl.name}》中"
                                    }
                                } catch (_: android.database.sqlite.SQLiteException) {
                                    "加入歌单失败，请重试"
                                }
                                Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onCreateNew = { showCreatePlaylist = true },
                        onDismiss = { trackPendingAddToPlaylist = null }
                    )
                }

                activeLoginSource?.let { src ->
                    val (loginUrl, domain, cookieKey) = when (src) {
                        SourceType.BILI -> Triple(
                            "https://passport.bilibili.com/h5-app/passport/login",
                            "https://www.bilibili.com",
                            "SESSDATA"
                        )
                        SourceType.NCM -> Triple(
                            "https://music.163.com/m/login",
                            "https://music.163.com",
                            "MUSIC_U"
                        )
                        SourceType.QQ -> Triple(
                            "https://y.qq.com/",
                            "https://y.qq.com",
                            "qm_keyst"
                        )
                        SourceType.LOCAL -> Triple("", "", "")
                    }
                    WebLoginDialog(
                        loginUrl = loginUrl,
                        targetDomain = domain,
                        requiredCookieKey = cookieKey,
                        useDesktopUserAgent = (src == SourceType.QQ),
                        onCookieCaptured = { cookie ->
                            app.cookieVault.saveCookie(src, cookie)
                            FieldnoteLogger.i("AUTH", "捕获 Cookie 成功: ${src.tag}")
                            refreshAccounts()
                            activeLoginSource = null
                        },
                        onDismiss = { activeLoginSource = null }
                    )
                }

                AnimatedVisibility(
                    visible = showSplash,
                    exit = fadeOut(animationSpec = tween(420)) + scaleOut(targetScale = 1.03f, animationSpec = tween(420))
                ) {
                    SplashScreen(onFinished = { showSplash = false })
                }
            }
        }
    }
}

@Composable
private fun PlaybackTheme(
    appearance: com.fieldnote.music.core.prefs.AppearanceConfig,
    controls: QueueControls,
    content: @Composable () -> Unit
) {
    val glassPulse = remember { GlassPulse() }
    CompositionLocalProvider(LocalTrackMenu provides controls.openMenu, LocalGlassPulse provides glassPulse) {
        FieldnoteTheme(appearance = appearance, content = content)
    }
}

@Composable
private fun GlobalMiniPlayer(
    aurora: Boolean,
    track: Track,
    state: PlaybackUiState,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val miniShape = RoundedCornerShape(FieldnoteColors.Framework.radius.dp)

    val auroraLayer = if (aurora) Modifier.miniAurora(state.isPlaying) else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .neumorphicRaised(
                cornerRadius = FieldnoteColors.Framework.radius.dp,
                elevation = 8.dp,
                backgroundColor = FieldnoteColors.Charcoal
            )
            .clip(miniShape)
            .background(FieldnoteColors.Charcoal)
            .then(auroraLayer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = track.coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = FieldnoteColors.ShadowLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = state.errorMessage ?: "${formatMillis(state.positionMs)} / ${formatMillis(state.durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.errorMessage != null) androidx.compose.ui.graphics.Color(0xFFFFA694) else FieldnoteColors.ShadowLight.copy(alpha = .82f)
            )
        }
        TrackMenuIcon(track, FieldnoteColors.ShadowLight)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(FieldnoteColors.AccentLime)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "播放/暂停",
                tint = FieldnoteColors.OnAccent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
