package com.fieldnote.music.ui.hex

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.*
import com.fieldnote.music.BuildConfig
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.update.ReleaseInfo
import com.fieldnote.music.update.UpdateCheckResult
import com.fieldnote.music.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File

// Two different physical faces can remain open. A cache clear must not remove a
// package while the other face is writing it, nor can both download concurrently.
private val cacheWriter = Mutex()

@Composable
internal fun HexPanel.systemSettings(a: AppearanceConfig) {
    if (route == "CACHE") {
        cachePage()
        return
    }
    if (route == "VERSION") {
        updatesPage()
        return
    }
    val store = app.appearanceStore
    page("系统与硬件", "SYSTEM   /   v${BuildConfig.VERSION_NAME}") {
        section("体验")
        switch("启动画面", a.showSplashScreen) { store.update { it.copy(showSplashScreen = !it.showSplashScreen) } }
        switch("物理触感反馈", a.hapticEnabled) { store.update { it.copy(hapticEnabled = !it.hapticEnabled) } }
        switch("迷你播放栏极光", a.miniAurora) { store.update { it.copy(miniAurora = !it.miniAurora) } }
        switch("减弱动效", a.reduceMotion, "停用持续漂浮与翻转动画") {
            store.update { it.copy(reduceMotion = !it.reduceMotion) }
        }
        section("播放与后台")
        switch("自动切换至 B 站", a.autoFallbackToBili, "网易云或 QQ 暂不可播时查找同名音频") {
            store.update { it.copy(autoFallbackToBili = !it.autoFallbackToBili) }
        }
        row("熄屏后台播放", "系统电池优化选项", "↗") {
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .recoverCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }.onFailure { toast("请在系统设置中查看应用的电池优化选项") }
        }
        section("版本与维护")
        row("应用版本与在线更新", "检查更新与下载加速") { push("VERSION") }
        row("本地缓存", "临时封面、日志导出及安装包") { push("CACHE") }
    }
}

@Composable
private fun HexPanel.cachePage() {
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf("计算中…") }
    var clearing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(top, clearing) {
        if (top && !clearing) usage = withContext(Dispatchers.IO) { app.backupManager.calculateCacheSizeLabel() }
    }
    page("本地缓存", "CACHE   /   $usage") {
        section("临时封面、日志导出及安装包")
        text("保留歌单、账号、音乐日记及已设置的图片。")
        when {
            clearing -> text("正在清理…")
            confirm -> actions {
                key("取消") { confirm = false }
                key("确认清理", true) {
                    confirm = false
                    scope.launch {
                        if (!cacheWriter.tryLock()) {
                            toast("另一个屏幕正在下载或清理缓存")
                            return@launch
                        }
                        clearing = true
                        try {
                            usage = withContext(Dispatchers.IO) { app.backupManager.clearTempCache() }
                            toast("清理后占用 $usage")
                        } finally {
                            clearing = false
                            cacheWriter.unlock()
                        }
                    }
                }
            }
            else -> row("清理临时缓存", end = usage) { confirm = true }
        }
    }
}

@Composable
private fun HexPanel.updatesPage() {
    val scope = rememberCoroutineScope()
    var mirror by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<ReleaseInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var percent by remember { mutableIntStateOf(0) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    val current = remember { UpdateManager.getCurrentVersionName(context) }
    val release = pending
    fun checkUpdate() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                when (val result = UpdateManager.checkForUpdate(context)) {
                    is UpdateCheckResult.HasUpdate -> pending = result.release
                    is UpdateCheckResult.UpToDate -> toast("当前已是最新版本（v$current）")
                    is UpdateCheckResult.Error -> toast(result.message)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast("检查更新失败，请稍后重试")
            } finally {
                busy = false
            }
        }
    }
    fun install(info: ReleaseInfo) {
        if (busy) return
        busy = true
        percent = 0
        scope.launch {
            if (!cacheWriter.tryLock()) {
                toast("另一个屏幕正在下载或清理缓存")
                busy = false
                return@launch
            }
            try {
                val apk = downloaded?.takeIf { it.length() == info.apkSizeBytes }
                    ?: UpdateManager.downloadApk(context, info.apkDownloadUrl, mirror) { progress ->
                        percent = (progress.coerceIn(0f, 1f) * 100).toInt()
                    }.getOrThrow()
                check(apk.length() == info.apkSizeBytes)
                downloaded = apk
                if (UpdateManager.installApk(context, apk)) {
                    pending = null
                    downloaded = null
                } else toast("请在系统设置中允许安装应用，再返回继续安装")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast("安装包下载或打开失败，请检查网络或切换下载加速")
            } finally {
                busy = false
                cacheWriter.unlock()
            }
        }
    }
    page("应用版本与更新", "ANDROID   /   v$current") {
        if (context.packageName.endsWith(".voidpreview")) {
            text("独立体验版。请在正式版中检查更新。")
        } else {
            if (!busy) switch("下载加速", mirror, "使用第三方镜像获取安装包") { mirror = !mirror }
            when {
                release == null && busy -> text("检查中…")
                release == null -> row("检查更新", "Android 正式版", "↗", true) { checkUpdate() }
                else -> {
                    section("发现新版本 ${release.tagName}")
                    text(release.releaseNotes)
                    if (busy) text("正在下载   $percent%")
                    else actions {
                        key("稍后") { pending = null; downloaded = null }
                        key(if (downloaded == null) "下载安装" else "继续安装", true) { install(release) }
                    }
                }
            }
        }
    }
}
