package com.fieldnote.music.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.prefs.*
import com.fieldnote.music.core.theme.FieldnoteColors as C

internal typealias ChangeAppearance = ((AppearanceConfig) -> AppearanceConfig) -> Unit

private enum class Page(val title: String, val tag: String, val aliases: String = "") {
    ROOT("设置", "SETTINGS"),
    THEME("配色与套装", "THEME", "外观 主题 背景 重置 撤销"),
    KITS("风格框架", "PRESETS", "预设 出厂 新拟物 构成主义 极繁主义 粗野主义 未来主义 工业风"),
    BASE("底板主题", "BASE", "背景色 浅色 深色"),
    ACCENT("信号强调色", "ACCENT", "强调色 颜色"),
    WALL("全局背景图", "WALLPAPER", "模糊度 雾面 遮罩 壁纸"),
    ASCII("屏幕视效", "ASCII", "桌搭 字符画 密度 字符密度 草浪 底图"),
    VIEW("视窗与封面", "VIEWPORT", "黑胶 磁带 歌词 底纹 边框 CD"),
    PROGRESS("进度条模块", "PROGRESS", "波形 卡尺 示波器 星轨"),
    DATA("数据与日志", "DATA", "备份 导出 导入 恢复 JSON 日记 迁移 还原"),
    LOGS("运行与报错日志", "LOGS", "日志终端 诊断 错误 复制 调试"),
    SYSTEM("系统与硬件", "SYSTEM", "启动 触感 震动 减弱动效 动画 自动换源 电池 后台 加速 镜像 更新 版本 缓存"),
    DESK("桌搭模式", "DESK", "时钟 横屏")
}

@Composable
fun SettingsScreen(
    appearance: AppearanceConfig,
    errorLogCount: Int,
    onUpdateAppearance: ChangeAppearance,
    onOpenDiagnostics: () -> Unit,
    onOpenDeskMode: () -> Unit,
    onOpenPlayer: () -> Unit,
    openAscii: Boolean = false,
    onOpenLyrics: () -> Unit = onOpenPlayer
) {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val store = app.appearanceStore
    val undoAvailable by store.canUndo.collectAsState()
    val holder = rememberSaveableStateHolder()
    var path by rememberSaveable(openAscii) { mutableStateOf(if (openAscii) "ROOT/ASCII" else "ROOT") }
    val page = Page.valueOf(path.substringAfterLast('/'))
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    fun back() { path = path.substringBeforeLast('/', "ROOT") }
    fun go(to: Page) {
        searchOpen = false
        when (to) {
            Page.DESK -> onOpenDeskMode()
            Page.LOGS -> onOpenDiagnostics()
            else -> if (page != to) {
                val parts = path.split('/')
                path = if (to.name in parts) parts.take(parts.indexOf(to.name) + 1).joinToString("/")
                    else path + "/" + to.name
            }
        }
    }
    BackHandler(enabled = page != Page.ROOT && !searchOpen) { back() }
    Column(Modifier.fillMaxSize().background(C.CanvasBase).statusBarsPadding().padding(horizontal = 18.dp)) {
        SectionTitle(page.title, page.tag, if (page == Page.ROOT) null else ::back) {
            IconButton(onClick = { searchOpen = true }) {
                Icon(Icons.Rounded.Search, "搜索设置", tint = C.TextPrimary)
            }
        }
        holder.SaveableStateProvider(page.name) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 178.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (page) {
                    Page.ROOT -> {
                        FrameworkBanner(appearance) { go(Page.KITS) }
                        SettingsPanel("外观定制") {
                            SettingLine(Icons.Rounded.Palette, Page.THEME.title, "底板、强调色、背景图与 ASCII 视效") { go(Page.THEME) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.Album, Page.VIEW.title, "边框材质、封面形态与歌词底纹") { go(Page.VIEW) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.GraphicEq, Page.PROGRESS.title,
                                if (appearance.followProgress) "跟随框架 · 可选 ${ProgressStyle.entries.size} 种形态" else appearance.progressStyle.label
                            ) { go(Page.PROGRESS) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.DesktopWindows, Page.DESK.title, "全屏时钟、实时歌词与播放控制") { go(Page.DESK) }
                        }
                        SettingsPanel("应用管理") {
                            SettingLine(Icons.Rounded.Storage, Page.DATA.title, "跨端备份、运行日志与报错") { go(Page.DATA) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.Tune, Page.SYSTEM.title, "动效、换源、更新与缓存") { go(Page.SYSTEM) }
                        }
                    }
                    Page.THEME -> {
                        FrameworkBanner(appearance) { go(Page.KITS) }
                        SettingsPanel("配色") {
                            SettingLine(Icons.Rounded.Dashboard, Page.BASE.title, appearance.themePreset.label) { go(Page.BASE) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.Palette, Page.ACCENT.title, appearance.accentPreset.label) { go(Page.ACCENT) }
                        }
                        SettingsPanel("图像") {
                            SettingLine(Icons.Rounded.Image, Page.WALL.title, imageTitle(appearance.customBgPath, "默认底板")) { go(Page.WALL) }
                            SettingsRule()
                            SettingLine(Icons.Rounded.Terminal, "屏幕视效 · ASCII",
                                imageTitle(appearance.asciiImagePath, "默认草浪") + " · ${appearance.asciiColumns} 列"
                            ) { go(Page.ASCII) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingButton("恢复框架默认", Modifier.weight(1f)) { store.resetFramework() }
                            SettingButton("撤销上次修改", Modifier.weight(1f), enabled = undoAvailable) { store.undo() }
                        }
                        SettingHint("各套框架分别保留微调。背景图与 ASCII 图片由所有框架共用。")
                    }
                    Page.KITS -> {
                        SettingHint("轻点切换整套界面风格。可以在「配色与套装」继续微调。")
                        SettingsGrid(UiFramework.entries) { item ->
                            FrameworkTile(item, appearance.framework == item) { store.selectFramework(item) }
                        }
                        SettingButton("撤销上次修改", Modifier.fillMaxWidth(), enabled = undoAvailable) { store.undo() }
                    }
                    Page.BASE -> {
                        val follow = appearance.themePreset == appearance.framework.theme
                        RestoreChoice(appearance.framework.theme.label, follow) { onUpdateAppearance { it.copy(themePreset = it.framework.theme) } }
                        SettingsGrid(ThemePreset.entries) { base ->
                            Choice(base.label, appearance.themePreset == base, {
                                onUpdateAppearance { it.copy(themePreset = base) }
                            }) {
                                val shade = Color(base.previewBgHex)
                                Box(Modifier.size(32.dp).background(shade, RoundedCornerShape(4.dp)), Alignment.Center) {
                                    Text("Aa", color = foreground(shade), fontSize = 12.sp)
                                }
                            }
                        }
                        SettingHint("底板调整正文和分隔线配色，保留所选框架的控件形状。")
                    }
                    Page.ACCENT -> {
                        val follow = appearance.accentPreset == appearance.framework.accent
                        RestoreChoice(appearance.framework.accent.label, follow) { onUpdateAppearance { it.copy(accentPreset = it.framework.accent) } }
                        SettingsGrid(AccentPreset.entries) { shade ->
                            Choice(shade.label, appearance.accentPreset == shade, {
                                onUpdateAppearance { it.copy(accentPreset = shade) }
                            }) { Box(Modifier.size(25.dp).background(Color(shade.hex), RoundedCornerShape(50))) }
                        }
                    }
                    Page.VIEW -> ViewportPanel(appearance, onUpdateAppearance, onOpenPlayer, onOpenLyrics)
                    Page.PROGRESS -> ProgressPanel(appearance, onUpdateAppearance)
                    Page.DATA -> DataPanel(errorLogCount, onOpenDiagnostics)
                    Page.SYSTEM -> SystemPanel(appearance, onUpdateAppearance)
                    Page.WALL, Page.ASCII -> ImagePanel(page == Page.ASCII, appearance, onUpdateAppearance, onOpenDeskMode)
                    Page.DESK, Page.LOGS -> Unit
                }
            }
        }
    }
    if (searchOpen) SettingsSearch({ searchOpen = false }, ::go)
}

@Composable
private fun SettingsSearch(dismiss: () -> Unit, go: (Page) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val topics = remember {
        mapOf(
            Page.KITS to UiFramework.entries.joinToString { it.label + it.id + it.description },
            Page.BASE to ThemePreset.entries.joinToString { it.label },
            Page.ACCENT to AccentPreset.entries.joinToString { it.label },
            Page.PROGRESS to ProgressStyle.entries.joinToString { it.label },
            Page.VIEW to (CoverStyle.entries.map { it.label } + FrameStyle.entries.map { it.label } +
                LyricBgStyle.entries.map { it.label }).joinToString()
        )
    }
    AlertDialog(
        onDismissRequest = dismiss, containerColor = C.SurfaceRaised, title = { Text("搜索设置") },
        text = {
            Column {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索功能、风格或模块") }
                )
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val results = Page.entries.drop(1).filter {
                        "${it.title} ${it.tag} ${it.aliases} ${topics[it].orEmpty()}".contains(query.trim(), true)
                    }
                    if (results.isEmpty()) SettingHint("没有匹配项，试试「壁纸」或「进度条」。", Modifier.padding(top = 18.dp))
                    results.forEach { item ->
                        Row(
                            Modifier.fillMaxWidth().clickable { go(item) }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.title, color = C.TextPrimary, modifier = Modifier.weight(1f))
                            SettingHint(item.tag)
                        }
                        HorizontalDivider(color = C.BorderHairline)
                    }
                }
            }
        },
        confirmButton = { SettingButton("关闭") { dismiss() } }
    )
}

@Composable
internal fun <T> SettingsGrid(items: List<T>, content: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { value -> Box(Modifier.weight(1f)) { content(value) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun FollowChoice(a: AppearanceConfig, checked: Boolean, onClick: () -> Unit) {
    SettingButton((if (checked) "✓  " else "") + "跟随框架 · " + a.framework.label,
        Modifier.fillMaxWidth().semantics { selected = checked }, active = checked, onClick = onClick)
}

@Composable
internal fun RestoreChoice(label: String, isDefault: Boolean, onClick: () -> Unit) {
    SettingButton((if (isDefault) "框架默认 · " else "恢复框架默认 · ") + label,
        Modifier.fillMaxWidth(), enabled = !isDefault, onClick = onClick)
}

@Composable
internal fun Choice(
    title: String, active: Boolean, onClick: () -> Unit,
    sample: @Composable () -> Unit = {}
) {
    val shape = RoundedCornerShape(settingsRadius)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(C.SurfaceRaised)
            .border(if (active) 2.dp else 1.dp, if (active) C.AccentInk else C.BorderHairline, shape)
            .semantics { selected = active }.clickable(role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 61.dp).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        sample()
        Text(title, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = C.TextPrimary, modifier = Modifier.weight(1f))
        if (active) Icon(Icons.Rounded.Check, "已选", tint = C.AccentInk, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun FrameworkBanner(a: AppearanceConfig, onClick: () -> Unit) {
    val f = a.framework
    val changes = listOf(
        a.themePreset != f.theme, a.accentPreset != f.accent, !a.followFrame,
        a.lyricBgStyle != f.lyric, !a.followCover, !a.followProgress
    ).count { it }
    SettingsPanel {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("PRESET  ${(f.ordinal + 1).toString().padStart(2, '0')} / ${UiFramework.entries.size}",
                    color = C.AccentInk, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text(f.label, style = MaterialTheme.typography.titleLarge, color = C.TextPrimary)
                SettingHint(if (changes > 0) "已微调 $changes 项" else f.description)
                Text("切换框架  ↗", color = C.AccentInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Canvas(Modifier.size(108.dp)) {
                val r = size.minDimension / 2
                drawCircle(C.SurfaceRecessed)
                repeat(11) { i ->
                    drawCircle(C.TextPrimary.copy(alpha = .55f), r * (.94f - i * .054f), style = Stroke(1.dp.toPx()))
                }
                drawCircle(settingsAccent, r * .34f)
                drawCircle(C.SurfaceRaised, r * .065f)
                drawLine(C.TextPrimary, Offset(size.width, 0f), Offset(size.width * .8f, size.height * .65f), 3.dp.toPx())
            }
        }
    }
}

@Composable
private fun FrameworkTile(f: UiFramework, active: Boolean, select: () -> Unit) {
    val shape = RoundedCornerShape(settingsRadius)
    val shade = Color(f.theme.previewBgHex)
    val ink = Color(f.theme.ink)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(C.SurfaceRaised)
            .border(if (active) 2.dp else 1.dp, if (active) C.AccentInk else C.BorderHairline, shape)
            .semantics { selected = active }.clickable(role = Role.RadioButton, onClick = select).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().background(shade, RoundedCornerShape((f.radius / 2).dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FrameworkMark(f)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End) {
                Text((f.ordinal + 1).toString().padStart(2, '0'), color = ink,
                    fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(f.theme.line, f.theme.ink, f.accent.hex).forEach {
                        Box(Modifier.size(9.dp).background(Color(it), RoundedCornerShape(50)))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.label, color = C.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            if (active) Icon(Icons.Rounded.Check, "已选", tint = C.AccentInk, modifier = Modifier.size(18.dp))
        }
        SettingHint(f.description)
    }
}

/** Miniatures use the factory palette even when a different framework is active. */
@Composable
private fun FrameworkMark(f: UiFramework) {
    val accent = Color(f.accent.hex)
    val ink = Color(f.theme.ink)
    val panel = Color(f.theme.panel)
    val base = Color(f.theme.previewBgHex)
    val edge = Color(f.theme.line)
    Canvas(Modifier.size(54.dp)) {
        val u = size.minDimension / 54f
        fun xy(x: Int, y: Int) = Offset(x * u, y * u)
        fun box(color: Color, x: Int, y: Int, w: Int, h: Int, radius: Int = 0) =
            drawRoundRect(color, xy(x, y), Size(w * u, h * u), CornerRadius(radius * u))
        fun disc(x: Int, y: Int, color: Color) {
            drawCircle(color, 20 * u, xy(x, y))
            listOf(18, 15, 12).forEach { drawCircle(base.copy(alpha = .45f), it * u, xy(x, y), style = Stroke(u)) }
            drawCircle(accent, 7 * u, xy(x, y))
            drawCircle(base, 2 * u, xy(x, y))
        }
        when (f) {
            UiFramework.GRAPHITE -> {
                box(panel, 5, 5, 44, 44)
                for (x in listOf(4, 43)) for (y in listOf(4, 48)) box(ink, x, y, 7, 2)
                for (x in listOf(4, 48)) for (y in listOf(4, 43)) box(ink, x, y, 2, 7)
                listOf(9, 16, 24, 13, 20, 8).forEachIndexed { i, h ->
                    box(if (i < 3) accent else ink, 13 + i * 5, 27 - h / 2, 3, h)
                }
            }
            UiFramework.NEU -> {
                box(edge, 9, 10, 40, 40, 10)
                box(Color.White, 5, 5, 40, 40, 10)
                box(base, 7, 7, 40, 40, 10)
                drawCircle(edge, 12 * u)
                drawCircle(Color.White, 10 * u, xy(28, 28))
                drawCircle(accent, 4 * u)
            }
            UiFramework.DARK -> {
                disc(23, 28, ink)
                drawLine(accent, xy(49, 7), xy(42, 35), 3 * u)
                drawCircle(accent, 4 * u, xy(48, 8))
            }
            UiFramework.PAPER, UiFramework.NIGHT -> rotate(-6f) {
                box(edge, 7, 7, 40, 44)
                box(panel, 6, 6, 40, 44)
                box(ink, 9, 9, 34, 31)
                if (f == UiFramework.PAPER) {
                    box(accent, 17, 3, 18, 7)
                    drawCircle(base, 9 * u, xy(26, 26))
                } else {
                    box(base, 10, 10, 32, 29)
                    listOf(13 to 16, 25 to 23, 19 to 35, 35 to 19, 33 to 30).forEach { (x, y) ->
                        box(accent, x - 2, y, 5, 1)
                        box(accent, x, y - 2, 1, 5)
                    }
                }
                box(accent, 10, 44, 18, 2)
            }
            UiFramework.ALLOY -> {
                box(edge, 3, 5, 48, 44, 3)
                box(panel, 5, 7, 44, 40, 2)
                for (x in listOf(9, 45)) for (y in listOf(11, 43)) drawCircle(ink, 1.5f * u, xy(x, y))
                box(ink, 11, 16, 32, 15, 2)
                repeat(8) { box(panel, 12 + 4 * it, 17, 1, if (it % 2 == 0) 7 else 4) }
                box(accent, 17, 34, 20, 3)
            }
            UiFramework.ICE, UiFramework.FUTURE -> {
                drawCircle(panel, 18 * u)
                listOf(9, 16, 20).forEach { drawCircle(accent, it * u, style = Stroke(u)) }
                drawCircle(ink, 5 * u)
                drawCircle(base, 2 * u)
                if (f == UiFramework.FUTURE) rotate(-38f) {
                    drawOval(Color(0xFF9E78FA), xy(0, 18), Size(54 * u, 18 * u), style = Stroke(1.8f * u))
                    drawCircle(ink, 2 * u, xy(5, 22))
                } else {
                    drawArc(edge, -62f, 40f, true, xy(9, 9), Size(36 * u, 36 * u))
                    drawArc(edge, 118f, 40f, true, xy(9, 9), Size(36 * u, 36 * u))
                }
            }
            UiFramework.SCOPE -> {
                box(edge, 2, 10, 50, 34, 4)
                box(panel, 4, 12, 46, 30, 3)
                box(accent, 8, 15, 38, 6, 1)
                box(base, 9, 23, 36, 13, 6)
                listOf(16, 38).forEach {
                    drawCircle(ink, 4 * u, xy(it, 29))
                    drawCircle(base, 2 * u, xy(it, 29))
                }
            }
            UiFramework.CONSTRUCT -> {
                drawCircle(ink, 17 * u, xy(34, 21))
                drawPath(Path().apply {
                    moveTo(2*u, 22*u); lineTo(37*u, 20*u); lineTo(9*u, 50*u); close()
                }, accent)
                drawLine(ink, xy(28, 48), xy(48, 35), 3 * u)
            }
            UiFramework.MAXIMAL -> {
                box(accent, 7, 4, 40, 46, 20)
                box(panel, 9, 6, 36, 42, 18)
                box(accent, 11, 8, 32, 38, 16)
                box(panel, 12, 9, 30, 36, 15)
                repeat(8) { i -> rotate(45f * i) {
                    drawOval(if (i % 2 == 0) ink else accent, xy(24, 13), Size(6*u, 12*u))
                } }
                drawCircle(base, 5 * u)
                drawCircle(accent, 3 * u)
            }
            UiFramework.BRUTAL -> {
                box(ink, 7, 7, 44, 44)
                box(ink, 3, 3, 44, 44)
                box(panel, 6, 6, 38, 38)
                listOf(29, 20, 28, 14).forEachIndexed { i, w -> box(ink, 10, 11 + i*8, w, 5) }
            }
        }
    }
}
