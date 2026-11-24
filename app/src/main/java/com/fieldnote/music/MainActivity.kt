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
import com.fieldnote.music.core.ui.NeuButton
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
import com.fieldnote.music.ui.accounts.AccountsScreen
import com.fieldnote.music.ui.accounts.WebLoginDialog
import com.fieldnote.music.ui.calendar.CalendarScreen
import com.fieldnote.music.ui.calendar.buildLast30DateKeys
import com.fieldnote.music.ui.diary.DiaryScreen
import com.fieldnote.music.ui.home.HomeScreen
import com.fieldnote.music.ui.player.DeskModeScreen
import com.fieldnote.music.ui.player.NowPlayingScreen
import com.fieldnote.music.ui.player.QueueDialog
import com.fieldnote.music.ui.playlist.*
import com.fieldnote.music.ui.settings.DiagnosticsScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import com.fieldnote.music.ui.settings.SettingsScreen
import com.fieldnote.music.ui.splash.SplashScreen
import com.fieldnote.music.widget.FieldnoteWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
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
        handleIncomingIntent(intent)

        val app = application as FieldnoteApp
        val player = app.playerController
        val dao = app.database.diaryCalendarDao()
        val playlistDao = app.database.playlistDao()

        setContent {
            val app = application as FieldnoteApp
            val appearance by app.appearanceStore.config.collectAsState()
            FieldnoteTheme(appearance = appearance) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val playbackState by player.state.collectAsState()
                val allLogs by FieldnoteLogger.logs.collectAsState()
                val errorLogCount = remember(allLogs) { allLogs.count { it.level == LogLevel.ERROR } }

                var currentTab by remember { mutableStateOf(MainTab.HOME) }
                var selectedFilter by remember { mutableStateOf<SourceType?>(null) }
                var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
                var isSearching by remember { mutableStateOf(false) }

                var accounts by remember { mutableStateOf<List<AccountState>>(emptyList()) }
                var showNowPlaying by remember { openPlayerSignal }
                var showSplash by remember { mutableStateOf(app.appearanceStore.config.value.showSplashScreen) }
                var showDeskMode by remember { mutableStateOf(false) }
                var showDiagnostics by remember { mutableStateOf(false) }
                var showQueue by remember { openQueueSignal }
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

                val playlists by playlistDao.observePlaylistSummaries().collectAsState(initial = emptyList())
                val favIdsList by remember(favoritesPlaylistId) {
                    favoritesPlaylistId?.let { playlistDao.observeTrackIdsInPlaylist(it) }
                        ?: kotlinx.coroutines.flow.flowOf(emptyList())
                }.collectAsState(initial = emptyList())
                val favoriteTrackIds = remember(favIdsList) { favIdsList.toSet() }

                val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
                val start30Key = remember { buildLast30DateKeys().first() }
                var selectedCalendarDate by remember { mutableStateOf(todayKey) }

                val dailyCountRows by dao.observeDailyCounts(start30Key).collectAsState(initial = emptyList())
                val dailyCountsMap = remember(dailyCountRows) { dailyCountRows.associate { it.dateKey to it.count } }
                val diaryDatesList by dao.observeAllDiaryDates().collectAsState(initial = emptyList())
                val diaryDatesSet = remember(diaryDatesList) { diaryDatesList.toSet() }
                val totalMonthPlays by dao.observeTotalPlaysSince(start30Key).collectAsState(initial = 0)
                val selectedDayHistory by dao.observeHistoryByDate(selectedCalendarDate).collectAsState(initial = emptyList())
                val selectedDayDiaries by dao.observeDiariesByDate(selectedCalendarDate).collectAsState(initial = emptyList())

                fun refreshAccounts() {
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

                when {
                    showDeskMode -> DeskModeScreen(
                        state = playbackState,
                        appearance = appearance,
                        onExit = { showDeskMode = false },
                        onTogglePlayPause = { player.togglePlayPause() },
                        onPrevious = { player.playPrevious() },
                        onNext = { player.playNext() },
                        onSeekTo = { player.seekTo(it) }
                    )

                    showDiagnostics -> DiagnosticsScreen(onBack = { showDiagnostics = false })

                    diaryEditorRequest != null -> {
                        val req = diaryEditorRequest!!
                        val existing = req.editingEntry
                        val cur = playbackState.currentTrack
                        DiaryScreen(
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
                            onPlaySlice = { ms -> player.seekTo(ms) }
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
                            onOpenDeskMode = { showDeskMode = true }
                        )
                    }

                    activePlaylist != null -> {
                        val pl = activePlaylist!!
                        val plEntities by playlistDao.observeTracksInPlaylist(pl.id).collectAsState(initial = emptyList())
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

                    else -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    tracks = tracks,
                                    playlists = playlists,
                                    favoriteTrackIds = favoriteTrackIds,
                                    isSearching = isSearching,
                                    authMap = authMap,
                                    selectedFilter = selectedFilter,
                                    playbackState = playbackState,
                                    onFilterChange = { selectedFilter = it },
                                    onSearchSubmit = { keyword ->
                                        if (keyword.isBlank()) return@HomeScreen
                                        scope.launch {
                                            isSearching = true
                                            val targets = selectedFilter?.let { listOf(it) } ?: SourceType.entries
                                            val merged = withContext(Dispatchers.IO) {
                                                targets.map { src ->
                                                    async {
                                                        app.providers[src]?.search(keyword)?.getOrDefault(emptyList())
                                                            ?: emptyList()
                                                    }
                                                }.awaitAll().flatten()
                                            }
                                            tracks = merged
                                            isSearching = false
                                        }
                                    },
                                    onTrackClick = { list, idx -> player.playFromQueue(list, idx) },
                                    onToggleFavorite = { track ->
                                        val favId = favoritesPlaylistId ?: return@HomeScreen
                                        scope.launch(Dispatchers.IO) {
                                            if (playlistDao.countTrackInPlaylist(favId, track.id) > 0) {
                                                playlistDao.removeTrackFromPlaylist(favId, track.id)
                                            } else {
                                                playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(favId, track))
                                            }
                                        }
                                    },
                                    onAddToPlaylistClick = { trackPendingAddToPlaylist = it },
                                    onOpenPlaylist = { activePlaylist = it },
                                    onCreatePlaylistClick = { showCreatePlaylist = true },
                                    onImportPlaylistClick = {
                                        importError = null
                                        showImportPlaylist = true
                                    },
                                    onImportLocalClick = {
                                        localImportStatus = null
                                        showLocalImport = true
                                    },
                                    onOpenAccounts = { currentTab = MainTab.ACCOUNTS },
                                    onOpenPlayer = { showNowPlaying = true },
                                    onTogglePlayPause = { player.togglePlayPause() },
                                    onPrevious = { player.playPrevious() },
                                    onNext = { player.playNext() },
                                    asciiImagePath = appearance.asciiImagePath
                                )

                                MainTab.CALENDAR -> CalendarScreen(
                                    selectedDateKey = selectedCalendarDate,
                                    dailyCounts = dailyCountsMap,
                                    diaryDates = diaryDatesSet,
                                    selectedDayDiaries = selectedDayDiaries,
                                    selectedDayHistory = selectedDayHistory,
                                    totalMonthPlays = totalMonthPlays,
                                    onSelectDate = { selectedCalendarDate = it },
                                    onCreateDiary = { dateKey -> diaryEditorRequest = DiaryEditorRequest(dateKey, null) },
                                    onEditDiary = { entry -> diaryEditorRequest = DiaryEditorRequest(entry.dateKey, entry) },
                                    onDeleteDiary = { id ->
                                        scope.launch(Dispatchers.IO) { dao.deleteDiaryById(id) }
                                    },
                                    onPlaySlice = { ms -> player.seekTo(ms) }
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

                                MainTab.SETTINGS -> SettingsScreen(
                                    appearance = appearance,
                                    errorLogCount = errorLogCount,
                                    onUpdateAppearance = { transform -> app.appearanceStore.update(transform) },
                                    onOpenDiagnostics = { showDiagnostics = true }
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            0.0f to androidx.compose.ui.graphics.Color.Transparent,
                                            0.26f to FieldnoteColors.CanvasBase.copy(alpha = 0.88f),
                                            0.55f to FieldnoteColors.CanvasBase,
                                            1.0f to FieldnoteColors.CanvasBase
                                        )
                                    )
                                    .navigationBarsPadding()
                                    .padding(top = 18.dp, start = 20.dp, end = 20.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                playbackState.currentTrack?.let { current ->
                                    GlobalMiniPlayer(
                                        track = current,
                                        state = playbackState,
                                        onClick = { showNowPlaying = true },
                                        onTogglePlayPause = { player.togglePlayPause() }
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .neumorphicPressed(cornerRadius = 18.dp, depth = 2.dp)
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        val active = currentTab == tab
                                        NeuButton(
                                            onClick = { currentTab = tab },
                                            isCharcoal = active,
                                            cornerRadius = 14.dp,
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (active) FieldnoteColors.ShadowLight else FieldnoteColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showCreatePlaylist) {
                    CreatePlaylistDialog(
                        onCreate = { name ->
                            scope.launch(Dispatchers.IO) {
                                playlistDao.insertPlaylist(PlaylistEntity(name = name))
                            }
                            showCreatePlaylist = false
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

                trackPendingAddToPlaylist?.let { pendingTrack ->
                    AddToPlaylistDialog(
                        track = pendingTrack,
                        playlists = playlists,
                        onSelectPlaylist = { pl ->
                            scope.launch(Dispatchers.IO) {
                                if (playlistDao.countTrackInPlaylist(pl.id, pendingTrack.id) == 0) {
                                    playlistDao.insertTrack(PlaylistTrackEntity.fromTrack(pl.id, pendingTrack))
                                }
                            }
                            Toast.makeText(context, "已加入《${pl.name}》", Toast.LENGTH_SHORT).show()
                            trackPendingAddToPlaylist = null
                        },
                        onCreateNew = {
                            trackPendingAddToPlaylist = null
                            showCreatePlaylist = true
                        },
                        onDismiss = { trackPendingAddToPlaylist = null }
                    )
                }

                if (showQueue) {
                    QueueDialog(
                        queue = playbackState.queue,
                        currentTrackId = playbackState.currentTrack?.id,
                        onSelectIndex = { idx ->
                            player.playFromQueue(playbackState.queue, idx)
                            showQueue = false
                        },
                        onDismiss = { showQueue = false }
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
private fun GlobalMiniPlayer(
    track: Track,
    state: PlaybackUiState,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val (auroraPhase, auroraAlpha) = rememberAuroraState(state.isPlaying)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .neumorphicRaised(
                cornerRadius = 22.dp,
                elevation = 8.dp,
                backgroundColor = FieldnoteColors.Charcoal
            )
            .auroraCapsuleGlow(phase = auroraPhase, alpha = auroraAlpha, cornerRadius = 22.dp)
            .clip(RoundedCornerShape(22.dp))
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
                color = if (state.errorMessage != null) FieldnoteColors.AccentCoral else FieldnoteColors.TextTertiary
            )
        }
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
                tint = FieldnoteColors.Charcoal,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}