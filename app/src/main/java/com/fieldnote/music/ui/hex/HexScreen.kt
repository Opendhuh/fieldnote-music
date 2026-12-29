package com.fieldnote.music.ui.hex

import android.content.Context
import androidx.activity.compose.BackHandler
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.coroutines.delay

/** All playback and mutations go to the same controller/DAOs used by the native pages. */
@Composable
internal fun HexScreen(
    app: FieldnoteApp,
    lifecycle: Lifecycle,
    playback: PlaybackUiState,
    accounts: List<AccountState>,
    favorites: Set<String>,
    memory: HexMemory,
    localCount: Int,
    dailyBusy: Boolean,
    pulseBusy: Boolean,
    covered: Boolean,
    deck: HexDeck,
    sources: HexSources,
    onOpen: (HexPage, String) -> Unit
) {
    val player = app.playerController
    val prefs = remember { app.getSharedPreferences("hex_01", Context.MODE_PRIVATE) }
    var attempt by remember { mutableIntStateOf(0) }
    val host = remember(attempt) { HexRenderer() }
    var failed by remember(host) { mutableStateOf(false) }
    var ready by remember(host) { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val media = rememberHexMedia(playback.currentTrack?.coverUrl) { host.publish("media", it) }
    val liked = playback.currentTrack?.id in favorites
    val library = remember(accounts, favorites.size, localCount, dailyBusy, pulseBusy) {
        HexProtocol.library(accounts, favorites.size, localCount, dailyBusy, pulseBusy)
    }
    val reduced = FieldnoteColors.ReduceMotion
    val favorite by rememberUpdatedState(sources.onFavorite)
    val handle by rememberUpdatedState<(String) -> Unit> { text ->
        val arg = text.substringAfter('|', "")
        val state = player.state.value
        val current = state.order.current
        when (text.substringBefore('|')) {
            "panel", "face", "action", "prevPage" -> deck.handle(text.substringBefore('|'), arg)
            "seat" -> if (FieldnoteColors.HapticEnabled && !FieldnoteColors.ReduceMotion &&
                arg.toIntOrNull() == deck.focus) host.seat()
            "pick" -> media.pick(arg)
            "mediaMode" -> media.setMode(arg)
            "like" -> if (current != null && current.id == arg.toLongOrNull()) favorite(current.track)
            "play" -> if (state.entries.isEmpty()) deck.push(deck.focus, "LIBRARY") else player.togglePlayPause()
            "prev" -> player.playPrevious()
            "next" -> player.playNext()
            "loop" -> player.cycleLoopMode()
            "entry" -> arg.toLongOrNull()?.let { id ->
                if (id != current?.id) player.playEntry(id)
                else if (!state.isLoading && !state.isPlaying) player.togglePlayPause()
            }
            "move" -> HexProtocol.move(arg, state.order)?.let { (from, to) -> memory.lastMove = player.moveEntry(from, to) }
            "seek" -> HexProtocol.position(arg, state)?.let { player.seekTo(it) }
            "mark" -> {
                val stamp = HexProtocol.position(arg, state)
                if (current != null && stamp != null) memory.bookmark(current.track.id, stamp)
                else Toast.makeText(app, "请先播放可定位的歌曲", Toast.LENGTH_SHORT).show()
            }
            "recall" -> memory.recall(arg)
            "graphics" -> host.graphics(arg)
            "pose" -> if (HexProtocol.validPose(arg)) prefs.edit().putString("pose", arg).apply()
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val showing = resumed && !covered
    BackHandler(enabled = showing && !failed && deck.canGoBack) { deck.pop() }
    if (!failed) HexPanels(app, memory, media, host, deck, sources)
    LaunchedEffect(host, showing, failed) {
        if (!failed) host.active(showing)
    }
    LaunchedEffect(host, resumed, ready) {
        if (!ready && resumed) {
            delay(12_000)
            if (!ready) {
                failed = true
                FieldnoteLogger.w("HEX", "未收到渲染器就绪信号")
            }
        }
    }
    LaunchedEffect(host) {
        prefs.getString("pose", null)?.takeIf(HexProtocol::validPose)?.let { host.publish("pose", it) }
        host.publish("media", media.state().toString())
    }
    LaunchedEffect(host, playback.order) { host.publish("queue", HexProtocol.queue(playback.order)) }
    LaunchedEffect(host, memory.json) { host.publish("calendar", memory.json) }
    LaunchedEffect(host, library) { host.publish("library", library) }
    LaunchedEffect(host, reduced) { host.publish("reduce", reduced.toString()) }
    // The 3D pose and gestures remain in the renderer. No per-frame Compose/JS round trips.
    val stamp = playback.positionMs / 500
    LaunchedEffect(host, stamp, playback.order.current?.id, playback.durationMs, playback.isPlaying,
        playback.isLoading, playback.errorMessage, playback.loopMode, liked, playback.lyrics) {
        host.publish("status", HexProtocol.status(playback, liked))
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF151619)).safeDrawingPadding()) {
        if (failed) {
            Column(Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("HEX 暂时无法显示", color = Color.White)
                Text("请检查 Android System WebView", color = Color.LightGray)
                Button(onClick = { attempt++ }) { Text("重新加载") }
                TextButton(onClick = { onOpen(HexPage.LIBRARY, "") }) { Text("打开完整曲库") }
                TextButton(onClick = { onOpen(HexPage.SETTINGS, "") }) { Text("切换框架") }
            }
        } else key(host) {
            AndroidView(
                factory = { context ->
                    FrameLayout(context).apply {
                        try {
                            addView(host.create(context, media, { ready = true }, { failed = true }) { handle(it) })
                        } catch (_: Exception) {
                            FieldnoteLogger.w("HEX", "系统 WebView 无法启动")
                            post { failed = true }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = {
                    it.removeAllViews()
                    host.release()
                }
            )
        }
    }
}
