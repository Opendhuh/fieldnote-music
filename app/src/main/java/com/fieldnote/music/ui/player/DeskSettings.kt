package com.fieldnote.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.AppearanceStore
import com.fieldnote.music.core.prefs.ProgressStyle
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.builtInImage

private val panel = Color(0xFF121819)
private val paper = Color(0xFFF1F5F5)
private val secondary = Color(0xFFB7C4C2)
private val hairline = Color(0xFF374143)
private val images = listOf("草浪", "灯塔", "赤岸", "雾岭", "拱廊")
private val waveLabels = listOf("声波", "能量", "极光", "卡尺", "示波器", "星轨")

@Composable
internal fun DeskSettings(
    appearance: AppearanceConfig,
    store: AppearanceStore,
    accent: Color,
    orientation: DeskOrientation,
    stayAwake: Boolean,
    onOrientation: (DeskOrientation) -> Unit,
    onWake: () -> Unit,
    onClose: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onOpenAscii: (() -> Unit)?
) {
    val optical = appearance.framework == UiFramework.VOID_SHARDS
    // Dialog handles back/outside touches before the desk's back handler.
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(if (optical) 0.dp else 20.dp)
        Column(
            Modifier.padding(16.dp).widthIn(max = 454.dp).fillMaxWidth()
                .clip(shape).background(if (optical) Color(0xEE030508) else panel)
                .then(if (optical) Modifier else Modifier.border(1.dp, hairline, shape))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 19.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("桌搭设置", fontSize = 18.sp, color = paper, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                DeskKey(Icons.Rounded.Close, "关闭桌搭设置", accent, plain = true, onClick = onClose)
            }
            HorizontalDivider(color = hairline)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) options@{
                DeskRow {
                    DeskOrientation.entries.forEach { direction ->
                        Option(direction.title, accent, orientation == direction) { onOrientation(direction) }
                    }
                }
                DeskRow {
                    Option("减弱动效", accent, appearance.reduceMotion) {
                        store.update { it.copy(reduceMotion = !it.reduceMotion) }
                    }
                    Option("保持常亮", accent, stayAwake, onClick = onWake)
                }
                Hint("轻触空白可收起或显示控件。屏幕方向与常亮只在本次桌搭生效。")
                if (optical) {
                    DeskSection("信息显示", "VOID SHARDS")
                    DeskRow {
                        Option("时钟", accent, appearance.voidDeskClock) {
                            store.update { it.copy(voidDeskClock = !it.voidDeskClock) }
                        }
                        Option("显示秒数", accent, appearance.voidDeskSeconds) {
                            store.update { it.copy(voidDeskSeconds = !it.voidDeskSeconds) }
                        }
                        Option("同步歌词", accent, appearance.voidDeskLyrics) {
                            store.update { it.copy(voidDeskLyrics = !it.voidDeskLyrics) }
                        }
                    }
                    Hint("CLEAN 可暂时只看玻璃与光幕。轻触屏幕或返回键恢复桌搭。")
                    if (onOpenSettings != null) DeskRow {
                        Option("完整设置 ↗", accent, onClick = onOpenSettings)
                    }
                    return@options
                }
                val selection = when (val path = appearance.asciiImagePath) {
                    null -> 0
                    else -> if (builtInImage(path) != null) path.last().digitToInt() + 1 else -1
                }
                DeskSection("字符画底图", images.getOrNull(selection) ?: "自选图片")
                DeskRow {
                    images.forEachIndexed { i, name ->
                        val path = if (i == 0) null else "builtin:${i - 1}"
                        Option(name, accent, i == selection, thumbnail = i) {
                            store.update { it.copy(asciiImagePath = path) }
                        }
                    }
                }
                DeskRow {
                    Option("草浪跟随配色", accent, appearance.deskTint) {
                        store.update { it.copy(deskTint = !it.deskTint) }
                    }
                    if (onOpenAscii != null) {
                        Option("选图与字符密度 ↗", accent, onClick = onOpenAscii)
                    }
                }
                DeskSection("进度条", if (appearance.followProgress) "跟随框架" else appearance.progressStyle.label)
                ProgressStyle.entries.chunked(3).forEach { group ->
                    DeskRow {
                        group.forEach { style ->
                            Option(
                                waveLabels.getOrNull(style.ordinal) ?: style.label, accent,
                                !appearance.followProgress && style == appearance.progressStyle
                            ) {
                                store.update { it.copy(progressStyle = style, followProgress = false) }
                            }
                        }
                    }
                }
                DeskRow {
                    Option("跟随框架", accent, appearance.followProgress) {
                        store.update { it.copy(followProgress = true) }
                    }
                    if (onOpenSettings != null) Option("完整设置 ↗", accent, onClick = onOpenSettings)
                }
                Hint("曲库和桌搭共用字符画底图。进度条样式会同步到当前框架的播放页。")
            }
        }
    }
}

@Composable
private fun DeskSection(title: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = paper, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(value, color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = secondary, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun DeskRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
private fun RowScope.Option(
    title: String,
    accent: Color,
    checked: Boolean? = null,
    thumbnail: Int? = null,
    onClick: () -> Unit
) {
    if (FieldnoteColors.IsVoid) {
        HudKey(title, onClick, Modifier.weight(1f).semantics { if (checked != null) selected = checked },
            text = title, tint = if (checked == true) accent else paper, active = checked == true, mono = false)
        return
    }
    val shape = RoundedCornerShape(8.dp)
    val on = checked == true
    Column(
        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            .clip(shape)
            .background(if (on) lerp(panel, accent, .12f) else Color(0xFF202729))
            .border(1.dp, if (on) accent else hairline, shape)
            .semantics { if (checked != null) selected = checked }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (thumbnail != null) {
            val thumb = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(5.dp))
            if (thumbnail == 0) {
                Canvas(thumb.background(Color(0xFF10291E))) {
                    repeat(9) { i ->
                        drawCircle(
                            color = if (i % 3 == 1) Color(0xFFB5EF47) else Color(0xFF409760),
                            radius = size.width * (.16f + i * .17f),
                            center = Offset(size.width * .08f, size.height * 1.05f),
                            style = Stroke(size.width * .052f)
                        )
                    }
                }
            } else {
                AsyncImage(
                    model = builtInImage("builtin:${thumbnail - 1}"), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = thumb
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Text(
            title, color = if (on) accent else paper, textAlign = TextAlign.Center,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = if (thumbnail != null) 12.sp else 13.sp, lineHeight = 17.sp
        )
    }
}
