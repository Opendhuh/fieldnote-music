package com.fieldnote.music.ui.hex

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.ui.home.RecommendationState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class HexSources(
    val recommendations: RecommendationState,
    val accounts: List<AccountState>,
    val favorites: Set<String>,
    val playlists: List<PlaylistSummary>,
    val localId: Long?,
    val favoritesId: Long?,
    val localBusy: Boolean,
    val localStatus: String?,
    val onFavorite: (Track) -> Unit,
    val onLogin: (SourceType) -> Unit,
    val onRefresh: () -> Unit,
    val onScan: () -> Unit,
    val onPick: () -> Unit,
    val onDesk: () -> Unit
)

/** Native page composition is keyed to the layer rather than the currently visible side.
 * Turning the chassis never restarts a search, regenerates a queue or resets an editor. */
internal class HexPanel(
    val context: Context,
    val app: FieldnoteApp,
    val memory: HexMemory,
    val media: HexMedia,
    private val deck: HexDeck,
    private val layer: HexLayer,
    private val host: HexRenderer,
    private val sources: State<HexSources>
) {
    val route get() = layer.route
    val face get() = layer.face
    val arg get() = layer.arg
    val top get() = deck.layers(layer.face).lastOrNull() === layer
    val recommendations get() = sources.value.recommendations
    val accounts get() = sources.value.accounts
    val favorites get() = sources.value.favorites
    val playlists get() = sources.value.playlists
    val localId get() = sources.value.localId
    val favoritesId get() = sources.value.favoritesId
    val localBusy get() = sources.value.localBusy
    val localStatus get() = sources.value.localStatus

    fun push(route: String, arg: Any? = null) {
        if (top && !deck.push(layer.face, route, arg)) toast("请先返回上一层")
    }
    fun replace(route: String, arg: Any? = null) {
        if (top) deck.push(layer.face, route, arg, replace = true)
    }
    fun back() { deck.pop(layer.face, layer.id) }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun favorite(track: Track) = sources.value.onFavorite(track)
    fun login(source: SourceType) = sources.value.onLogin(source)
    fun refreshAccounts() = sources.value.onRefresh()
    fun scanLocal() = sources.value.onScan()
    fun pickLocal() = sources.value.onPick()
    fun fullDesk() = sources.value.onDesk()

    @Composable
    fun page(title: String, subtitle: String = "", scrollKey: String = "", build: HexRows.() -> Unit) {
        if (!top) return
        val rows = HexRows().apply(build)
        val depth = deck.layers(layer.face).size
        SideEffect {
            if (top) host.publish("flip${layer.face}", layer.render(rows, title, subtitle, scrollKey, depth))
        }
    }
}

@Composable
internal fun HexPanels(
    app: FieldnoteApp, memory: HexMemory, media: HexMedia, host: HexRenderer,
    deck: HexDeck, sources: HexSources
) {
    val current = rememberUpdatedState(sources)
    val context = LocalContext.current
    repeat(8) { face ->
        val layers = deck.layers(face)
        if (layers.isEmpty()) {
            SideEffect { host.publish("flip$face", """{"id":0,"depth":0,"face":$face}""") }
        }
        for (layer in layers) key(layer.id) {
            val panel = remember(context, host, layer) { HexPanel(context, app, memory, media, deck, layer, host, current) }
            when (layer.route) {
                "RECENT" -> panel.RecentPage()
                "MACHINE" -> panel.page("更多设置", "HEX  /  SYSTEM") {
                    row("完整设置", "配色、播放、数据与硬件", "↗", true) { panel.push("SETTINGS") }
                    row("切换框架", "全部预设") { panel.push("KITS") }
                    section("底座与机身  /  DOCK")
                    hardware(false)
                    text("发射后底座自动收起。长按机身外的空白处约半秒，或点「机身升降 → 停靠」即可降落。")
                }
                "COLOR" -> panel.page("自定外壳颜色", "HEX  /  RGB") { hardware(true) }
                in hexLibraryRoutes -> panel.LibraryPage()
                in hexPlayerRoutes -> panel.PlayerPage()
                in hexSettingsRoutes -> panel.SettingsPage()
                else -> panel.page("页面不可用", "HEX") { text("请返回后重试") }
            }
        }
    }
}

@Composable
private fun HexPanel.RecentPage() {
    val rows by remember(app) { app.database.diaryCalendarDao().observeHexRecent() }.collectAsState(initial = emptyList())
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    page("最近播放", "RECENT  /  ${rows.size}") {
        if (rows.isEmpty()) row("从曲库选歌", "还没有播放记录") { push("LIBRARY") }
        rows.forEach { item ->
            row(item.title, item.artist, clock.format(Instant.ofEpochMilli(item.playedAtMillis))) {
                memory.recall(HexCue(item.trackId, 0L))
            }
        }
        actions { key("全部记录") { push("CALENDAR") } }
    }
}
