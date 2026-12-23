package com.fieldnote.music.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.withTransaction
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.update.ReleaseInfo
import com.fieldnote.music.update.UpdateCheckResult
import com.fieldnote.music.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sin

@Composable
private fun ServiceHeader(label: String, title: String, details: String) {
    SettingsPanel {
        Row(
            Modifier.fillMaxWidth().padding(17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(label, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = C.AccentInk)
                Text(title, color = C.TextPrimary, style = MaterialTheme.typography.titleLarge)
                SettingHint(details)
            }
            Canvas(Modifier.width(90.dp).height(60.dp)) {
                repeat(22) { i ->
                    val x = size.width * (i + .5f) / 22
                    val bar = size.height * (.09f + abs(.39f * sin(i * .84f) * sin(i * .17f)))
                    drawLine(
                        if (i < 15) C.AccentInk else C.TextSecondary,
                        Offset(x, center.y - bar), Offset(x, center.y + bar), 2.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
internal fun DataPanel(errorCount: Int, openLogs: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FieldnoteApp
    val scope = rememberCoroutineScope()
    var pendingImport by rememberSaveable { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val entries by FieldnoteLogger.logs.collectAsState()
    fun work(failure: String, block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            val message = try {
                withContext(Dispatchers.IO) { block() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failure
            } finally {
                busy = false
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) work("导出失败，请检查存储空间与文件权限") {
            val json = app.backupManager.exportBackupJsonString()
            checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(json) }
            "已导出 JSON 备份"
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }
    ServiceHeader("DIAGNOSTICS", "运行日志", "${entries.size} 条记录  ·  $errorCount 条报错")
    SettingsPanel("诊断") {
        SettingLine(Icons.Rounded.Terminal, "日志终端", "筛选、保存与复制运行记录。", suffix = "打开日志", onClick = openLogs)
        SettingsRule()
        SettingLine(Icons.Rounded.Share, "导出分享 .txt", "分享前请检查日志中的个人信息。") {
            app.backupManager.shareLogAsTxt().onFailure {
                Toast.makeText(context, "无法分享日志文件", Toast.LENGTH_SHORT).show()
            }
        }
    }
    SettingsPanel("跨端备份") {
        SettingLine(Icons.Rounded.FileDownload, "导出 JSON 备份", "歌单、最近 500 条听歌记录与音乐日记。") {
            if (!busy) export.launch("fieldnote-backup-${LocalDate.now()}.json")
        }
        SettingsRule()
        SettingLine(Icons.Rounded.FileUpload, "导入 JSON 还原", "选择安卓或桌面版导出的备份。") {
            if (!busy) restore.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    }
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = C.AccentInk)
    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null }, containerColor = C.SurfaceRaised,
            title = { Text("导入备份？") },
            text = { Text("文件将合并到本机曲库。重复导入可能产生重复的歌单、听歌记录或日记。") },
            confirmButton = {
                SettingButton("确认导入", active = true) {
                    pendingImport = null
                    work("导入失败，原数据已保留。请检查备份文件。") {
                        val raw = checkNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() }
                        val root = Json.parseToJsonElement(raw).jsonObject
                        require(listOf("favorites", "playlists", "history", "diaries").any { root[it] is JsonArray })
                        app.database.withTransaction { app.backupManager.importBackupJsonString(raw).getOrThrow() }
                    }
                }
            },
            dismissButton = { SettingButton("取消") { pendingImport = null } }
        )
    }
}

@Composable
internal fun SystemPanel(a: AppearanceConfig, change: ChangeAppearance) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { UpdateManager.getCurrentVersionName(context) }
    var mirror by rememberSaveable { mutableStateOf(true) }
    var checking by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ReleaseInfo?>(null) }
    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    ServiceHeader("ANDROID", "Fieldnote Music", "v$current")
    SettingsPanel("体验") {
        SettingLine(Icons.Rounded.PowerSettingsNew, "启动画面", "冷启动时展示品牌画面。", checked = a.showSplashScreen) {
            change { it.copy(showSplashScreen = !it.showSplashScreen) }
        }
        SettingsRule()
        SettingLine(Icons.Rounded.Vibration, "物理触感反馈", "按键和进度拖动时轻震。", checked = a.hapticEnabled) {
            change { it.copy(hapticEnabled = !it.hapticEnabled) }
        }
        SettingsRule()
        SettingLine(Icons.Rounded.GraphicEq, "迷你播放栏极光", "适用于所有框架，暂停或省电时停止流动。", checked = a.miniAurora) {
            change { it.copy(miniAurora = !it.miniAurora) }
        }
        SettingsRule()
        SettingLine(Icons.Rounded.MotionPhotosOff, "减弱动效",
            if (!a.reduceMotion && C.ReduceMotion) "系统已关闭动画。" else "减少转场与持续动画。", checked = a.reduceMotion) {
            change { it.copy(reduceMotion = !it.reduceMotion) }
        }
    }
    SettingsPanel("播放与后台") {
        SettingLine(Icons.Rounded.SyncAlt, "自动切换至 B 站", "网易云或 QQ 暂不可播时查找同名音频。", checked = a.autoFallbackToBili) {
            change { it.copy(autoFallbackToBili = !it.autoFallbackToBili) }
        }
        SettingsRule()
        SettingLine(Icons.Rounded.BatteryChargingFull, "熄屏后台播放", "查看系统电池优化选项。", suffix = "去设置") {
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .recoverCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
                .onFailure { notify("请在系统设置中查看应用的电池优化选项") }
        }
    }
    SettingsPanel("版本与维护") {
        if (context.packageName.endsWith(".voidpreview")) {
            SettingHint("独立体验版 · 与正式版数据分开。请在正式版中检查正式更新。", Modifier.padding(14.dp))
        } else {
            SettingLine(Icons.Rounded.Speed, "下载加速", "通过第三方镜像获取安装包。", checked = mirror) { mirror = !mirror }
            SettingsRule()
            SettingLine(Icons.Rounded.SystemUpdate, "应用版本与在线更新", "v$current  ·  Android 正式版",
                suffix = if (checking) "检查中…" else "检查更新") {
                if (!checking) {
                    checking = true
                    scope.launch {
                        try {
                            when (val result = UpdateManager.checkForUpdate(context)) {
                                is UpdateCheckResult.HasUpdate -> pending = result.release
                                is UpdateCheckResult.UpToDate -> notify("当前已是最新版本（v$current）")
                                is UpdateCheckResult.Error -> notify(result.message)
                            }
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            notify("检查更新失败，请稍后重试")
                        } finally {
                            checking = false
                        }
                    }
                }
            }
        }
        SettingsRule()
        CacheLine()
    }
    pending?.let { release ->
        var loading by remember { mutableStateOf(false) }
        var progress by remember { mutableFloatStateOf(0f) }
        var downloaded by remember(release) { mutableStateOf<File?>(null) }
        AlertDialog(
            onDismissRequest = { if (!loading) pending = null },
            containerColor = C.SurfaceRaised, title = { Text("发现新版本 ${release.tagName}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(release.releaseNotes, style = MaterialTheme.typography.bodyMedium, color = C.TextPrimary)
                    if (loading) {
                        SettingHint("正在下载  ${(progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = C.AccentInk)
                    }
                }
            },
            confirmButton = {
                val label = when {
                    loading -> "下载中…"
                    downloaded != null -> "继续安装"
                    else -> "立即下载安装"
                }
                SettingButton(label, active = true, enabled = !loading) {
                    loading = true
                    progress = 0f
                    scope.launch {
                        try {
                            val apk = downloaded?.takeIf { it.length() == release.apkSizeBytes }
                                ?: UpdateManager.downloadApk(context, release.apkDownloadUrl, mirror) {
                                    progress = it.coerceIn(0f, 1f)
                                }.getOrThrow()
                            check(apk.length() == release.apkSizeBytes)
                            downloaded = apk
                            if (UpdateManager.installApk(context, apk)) pending = null
                            else notify("请在系统设置中允许安装应用，再返回继续安装")
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            notify("安装包下载或打开失败，请检查网络或切换下载加速")
                        } finally {
                            loading = false
                        }
                    }
                }
            },
            dismissButton = { if (!loading) SettingButton("稍后再说") { pending = null } }
        )
    }
}
