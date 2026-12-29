package com.fieldnote.music.ui.hex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.fieldnote.music.core.prefs.*
import com.fieldnote.music.ui.settings.imageTitle
import com.fieldnote.music.ui.settings.savePhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Setting(val title: String, val words: String = "") {
    SETTINGS("设置"),
    KITS("切换框架", "预设 风格 恢复默认 撤销"),
    LOOK("配色与套装", "主题 重置"),
    BASE("底板主题", "背景色 深色 浅色"),
    ACCENT("信号强调色", "配色"),
    WALL("全局背景图", "相册 模糊 遮罩"),
    ASCII("字符画视效", "草浪 图片 密度"),
    VIEWPORT("视窗与封面", "黑胶 形态 边框 歌词 底纹"),
    PROGRESS("进度条模块", "波形 星轨 卡尺 示波器"),
    DESK("桌搭与顶屏", "全屏 时钟 照片 视频"),
    ACCOUNTS("音源与账号", "登录 授权 网易云 QQ B站"),
    DATA("数据与日志", "迁移 导入 导出 JSON 备份 还原"),
    DIAGNOSTICS("运行与报错日志", "复制 保存 分享 诊断"),
    SYSTEM("系统与硬件", "声音 播放 动效 触感 启动 极光 自动换源 电池 后台"),
    VERSION("应用版本与在线更新", "检查更新 镜像 下载加速"),
    CACHE("本地缓存", "清理 临时文件")
}

internal val hexSettingsRoutes = Setting.entries.mapTo(mutableSetOf()) { it.name } + "SOURCE"

@Composable
internal fun HexPanel.SettingsPage() {
    val store = app.appearanceStore
    val a by store.config.collectAsState()
    val canUndo by store.canUndo.collectAsState()
    when (route) {
        "SETTINGS" -> {
            var query by remember { mutableStateOf("") }
            page("设置", "HEX   /   CONTROL") {
                input("搜索设置", submit = "查找") { query = it.trim() }
                if (query.isEmpty()) {
                    row("切换框架", a.framework.label, "↗", true) { push("KITS") }
                    section("外观定制")
                    row("配色与套装", "底板、强调色、背景图与字符画") { push("LOOK") }
                    row("视窗与封面", "封面形态、边框与歌词底纹") { push("VIEWPORT") }
                    row("进度条模块", a.progressStyle.label) { push("PROGRESS") }
                    row("桌搭与顶屏", "时钟、照片、静音视频和全屏桌搭") { push("DESK") }
                    section("应用管理")
                    row("音源与账号") { push("ACCOUNTS") }
                    row("数据与日志", "备份、恢复与诊断") { push("DATA") }
                    row("系统与硬件", "播放、动效、更新与缓存") { push("SYSTEM") }
                } else {
                    val matches = Setting.entries.drop(1).filter {
                        "${it.title} ${it.name} ${it.words}".contains(query, ignoreCase = true)
                    }
                    section("找到 ${matches.size} 项")
                    matches.forEach { row(it.title, it.words) { push(it.name) } }
                    row("返回设置目录") { query = "" }
                }
            }
        }
        "KITS" -> page("切换框架", "PRESET   /   ${UiFramework.entries.size}") {
            if (canUndo) row("撤销上次修改") { store.undo() }
            UiFramework.entries.forEach { f ->
                row(f.label, f.description, if (f == a.framework) "当前" else "↗", f == a.framework) {
                    if (f != a.framework) store.selectFramework(f)
                }
            }
        }
        "LOOK" -> page("配色与套装", "PALETTE") {
            row("底板主题", a.themePreset.label) { push("BASE") }
            row("信号强调色", a.accentPreset.label) { push("ACCENT") }
            row("全局背景图", imageTitle(a.customBgPath, "默认底板")) { push("WALL") }
            row("字符画视效", "${a.asciiColumns} 列") { push("ASCII") }
            section("偏好管理")
            row("恢复框架默认", "重置配色、视窗和进度条，保留图片与机身工艺") { store.resetFramework() }
            if (canUndo) row("撤销上次修改") { store.undo() }
            text("在机身面更换颜色和工艺。发射后底座自动收起，长按空白处约半秒即可降落。也可以在「机身 → 更多 → 机身升降」停靠。")
        }
        "BASE" -> page("底板主题", "BASE") {
            choice("框架默认", a.themePreset == a.framework.theme) {
                store.update { it.copy(themePreset = it.framework.theme) }
            }
            ThemePreset.entries.filterNot { it == ThemePreset.VOID_SHARDS || it == ThemePreset.HEX }.forEach { base ->
                choice(base.label, a.themePreset == base) { store.update { it.copy(themePreset = base) } }
            }
        }
        "ACCENT" -> page("信号强调色", "ACCENT") {
            choice("框架默认", a.accentPreset == a.framework.accent) {
                store.update { it.copy(accentPreset = it.framework.accent) }
            }
            AccentPreset.entries.filterNot { it == AccentPreset.VOID_SHARDS || it == AccentPreset.HEX }.forEach { accent ->
                choice(accent.label, a.accentPreset == accent) { store.update { it.copy(accentPreset = accent) } }
            }
        }
        "VIEWPORT" -> page("视窗与封面", "VIEWPORT") {
            text("常规播放页的样式偏好。机身的唱片和标尺有独立布局。")
            section("封面形态")
            choice("跟随框架", a.followCover) { store.update { it.copy(followCover = true) } }
            CoverStyle.entries.forEach { cover ->
                choice(cover.label, !a.followCover && a.coverStyle == cover) {
                    store.update { it.copy(followCover = false, coverStyle = cover) }
                }
            }
            section("视窗边框")
            choice("跟随框架", a.followFrame) { store.update { it.copy(followFrame = true) } }
            FrameStyle.entries.forEach { frame ->
                choice(frame.label, !a.followFrame && a.frameStyle == frame) {
                    store.update { it.copy(followFrame = false, frameStyle = frame) }
                }
            }
            section("歌词底纹")
            LyricBgStyle.entries.forEach { lyric ->
                choice(lyric.label, a.lyricBgStyle == lyric) { store.update { it.copy(lyricBgStyle = lyric) } }
            }
            row("打开播放详情") { push("PLAYER") }
        }
        "PROGRESS" -> page("进度条模块", "PROGRESS") {
            text("全屏桌搭和常规播放栏共用。")
            choice("跟随框架", a.followProgress) { store.update { it.copy(followProgress = true) } }
            ProgressStyle.entries.forEach { style ->
                choice(style.label, !a.followProgress && style == a.progressStyle) {
                    store.update { it.copy(followProgress = false, progressStyle = style) }
                }
            }
        }
        "WALL", "ASCII" -> imageSettings(a, route == "ASCII")
        "DESK" -> deskSettings(a)
        "ACCOUNTS", "SOURCE" -> sourceSettings()
        "DATA", "DIAGNOSTICS" -> diagnosticSettings()
        "SYSTEM", "CACHE", "VERSION" -> systemSettings(a)
    }
}

private fun HexRows.choice(label: String, selected: Boolean, select: () -> Unit) {
    row(label, end = if (selected) "✓" else "", active = selected, onClick = select)
}

internal fun HexRows.switch(label: String, selected: Boolean, detail: String = "", change: () -> Unit) {
    row(label, detail, if (selected) "开" else "关", selected, change)
}

@Composable
private fun HexPanel.deskSettings(a: AppearanceConfig) {
    val store = app.appearanceStore
    val display = media.displayState
    val mode = display.optString("mode", "desk")
    fun show(target: String) {
        if ((target == "photo" || target == "video") && !media.state().has(target)) {
            media.pick(target)
            return
        }
        media.setMode(target)
        if (face == 6) back() else toast("已切换顶屏内容")
    }
    page("桌搭与顶屏", "DISPLAY") {
        section("顶屏内容")
        actions {
            key("时钟", mode == "desk") { show("desk") }
            key("封面", mode == "cover") { show("cover") }
            key("字符画", mode == "ascii") { show("ascii") }
        }
        actions {
            key("照片", mode == "photo") { show("photo") }
            key("静音视频", mode == "video") { show("video") }
        }
        if (display.has("photo")) row("更换照片", "选择本机图片") { media.pick("photo") }
        if (display.has("video")) row("更换视频", "本地视频静音循环") { media.pick("video") }
        section("全屏桌搭")
        row("进入全屏桌搭", "在桌搭内可调整屏幕方向与常亮", "↗", true) { fullDesk() }
        row("字符画底图与密度", "${a.asciiColumns} 列") { push("ASCII") }
        row("进度条", a.progressStyle.label) { push("PROGRESS") }
        switch("草浪跟随配色", a.deskTint) { store.update { it.copy(deskTint = !it.deskTint) } }
        switch("减弱动效", a.reduceMotion) { store.update { it.copy(reduceMotion = !it.reduceMotion) } }
    }
}

@Composable
private fun HexPanel.imageSettings(a: AppearanceConfig, ascii: Boolean) {
    val store = app.appearanceStore
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val path = if (ascii) a.asciiImagePath else a.customBgPath
    fun change(next: String?) {
        store.update {
            if (ascii) it.copy(asciiImagePath = next, asciiColumns = if (next == null) 96 else it.asciiColumns)
            else if (next == null) it.copy(customBgPath = null, customBgBlur = 16f, customBgDim = .45f)
            else it.copy(customBgPath = next)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val file = withContext(Dispatchers.IO) { savePhoto(context, uri, ascii) }
                change(file.absolutePath)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast("图片读取失败，已保留原设置")
            } finally {
                busy = false
            }
        }
    }
    page(if (ascii) "字符画视效" else "全局背景图", imageTitle(path, if (ascii) "默认草浪" else "默认底板")) {
        if (busy) text("正在读取图片…")
        else {
            actions {
                key("从相册选择") { runCatching { picker.launch("image/*") }.onFailure { toast("无法打开系统相册") } }
                key("恢复默认") { change(null) }
            }
            listOf("灯塔", "赤岸", "雾岭", "拱廊").forEachIndexed { i, title ->
                choice(title, path == "builtin:$i") { change("builtin:$i") }
            }
        }
        if (ascii) {
            section("字符密度")
            actions {
                listOf(64, 96, 128).forEach { n ->
                    key("$n 列", a.asciiColumns == n) { store.update { it.copy(asciiColumns = n) } }
                }
            }
            row("全屏桌搭预览") { fullDesk() }
        } else {
            section("模糊度   ${a.customBgBlur.roundToInt()} dp")
            actions {
                key("− 1") { store.update { it.copy(customBgBlur = it.customBgBlur - 1f) } }
                key("默认") { store.update { it.copy(customBgBlur = 16f) } }
                key("+ 1") { store.update { it.copy(customBgBlur = it.customBgBlur + 1f) } }
            }
            section("雾面遮罩   ${(a.customBgDim * 100).roundToInt()}%")
            actions {
                key("− 5%") { store.update { it.copy(customBgDim = it.customBgDim - .05f) } }
                key("默认") { store.update { it.copy(customBgDim = .45f) } }
                key("+ 5%") { store.update { it.copy(customBgDim = it.customBgDim + .05f) } }
            }
        }
    }
}
