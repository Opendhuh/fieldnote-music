package com.fieldnote.music.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.ui.HardwarePanel
import com.fieldnote.music.core.ui.LedIndicator
import com.fieldnote.music.core.ui.TactileKey
import com.fieldnote.music.domain.model.SourceType

private val searchSources = listOf(
    null to "全部",
    SourceType.BILI to "B站",
    SourceType.NCM to "网易云",
    SourceType.QQ to "QQ",
    SourceType.LOCAL to "本地"
)

@Composable
internal fun SearchHeader(
    authMap: Map<SourceType, Boolean>,
    expanded: Boolean,
    artistMode: Boolean,
    onArtistModeChange: (Boolean) -> Unit,
    query: String,
    selectedFilter: SourceType?,
    onToggle: () -> Unit,
    onOpenAccounts: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SourceType?) -> Unit,
    onSubmit: () -> Unit,
    onImportLocal: () -> Unit
) {
    val framework = FieldnoteColors.FrameworkId
    val optical = opticalLibrary
    val heavy = framework == "brutal" || framework == "construct"
    val primary = FieldnoteColors.TextPrimary
    val accent = FieldnoteColors.AccentInk
    Column(Modifier.fillMaxWidth().padding(horizontal = if (optical) 23.dp else 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 49.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(30.dp, 25.dp)) {
                if (framework == "construct") {
                    drawPath(Path().apply {
                        moveTo(0f, size.height * .2f)
                        lineTo(size.width, 0f)
                        lineTo(size.width * .25f, size.height)
                        close()
                    }, accent)
                } else {
                    listOf(12, 18, 25, 17, 12).forEachIndexed { index, height ->
                        val x = (2 + index * 6.4f).dp.toPx()
                        val half = (height.dp.toPx() - 3.dp.toPx()) * .5f
                        drawLine(if (heavy) primary else accent, Offset(x, center.y - half),
                            Offset(x, center.y + half), strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
            Text(
                "FIELDNOTE", Modifier.weight(1f).padding(start = 10.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
                fontSize = if (optical) 14.sp else if (framework == "brutal") 22.sp else 17.sp,
                letterSpacing = if (framework == "brutal") (-1).sp else 2.7.sp,
                color = if (framework in listOf("scope", "maximal")) accent else primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.Search,
                contentDescription = if (expanded) "收起搜索" else "搜索歌曲或歌手",
                tint = if (expanded) accent else primary,
                modifier = Modifier.size(48.dp).clickable(role = Role.Button, onClick = onToggle).padding(12.dp)
            )
            if (!optical) Box(Modifier.size(1.dp, 19.dp).background(FieldnoteColors.BorderHairline))
            Row(
                modifier = Modifier.heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "打开账号", onClick = onOpenAccounts)
                    .padding(start = 12.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SRC", fontFamily = MonoFont, fontSize = if (optical) 10.sp else 13.sp, letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold, color = primary)
                listOf(SourceType.BILI, SourceType.NCM, SourceType.QQ).forEach { source ->
                    LedIndicator(isActive = authMap[source] == true, size = if (optical) 4.dp else 6.dp)
                }
            }
        }
        if (!optical) HorizontalDivider(
            thickness = if (heavy) 3.dp else 1.dp,
            color = if (heavy) primary else FieldnoteColors.BorderHairline
        )
        if (framework == "paper" || framework == "maximal") {
            Spacer(Modifier.height(2.dp))
            HorizontalDivider(color = FieldnoteColors.BorderHairline)
        }
        if (!expanded) {
            Row(Modifier.fillMaxWidth().heightIn(min = 49.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "曲库总览", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.6).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val sticker = framework == "brutal"
                Text(
                    "LIBRARY  /  01",
                    modifier = if (sticker) Modifier.border(2.dp, primary).background(FieldnoteColors.AccentLime)
                        .padding(horizontal = 8.dp, vertical = 4.dp) else Modifier,
                    fontFamily = MonoFont, fontWeight = FontWeight.SemiBold,
                    fontSize = if (optical) 10.sp else 12.sp, letterSpacing = 1.4.sp,
                    color = if (sticker) FieldnoteColors.OnAccent else FieldnoteColors.TextSecondary
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MusicSearchField(
                        modifier = Modifier.weight(1f),
                        query = query,
                        artistMode = artistMode,
                        onQueryChange = onQueryChange,
                        onSubmit = onSubmit,
                        onCollapse = onToggle
                    )
                    if (selectedFilter == SourceType.LOCAL) {
                        TactileKey(onClick = onImportLocal, modifier = Modifier.height(40.dp)) {
                            Text(
                                "扫描",
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                                color = FieldnoteColors.TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = SansFont,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("歌曲", "歌手").forEachIndexed { index, label ->
                        val selected = artistMode == (index == 1)
                        Box(
                            Modifier.weight(1f).heightIn(min = if (optical) 48.dp else 40.dp)
                                .selectable(selected = selected, role = Role.Tab) { onArtistModeChange(index == 1) }
                        ) {
                            Text(label, modifier = Modifier.align(Alignment.Center),
                                color = if (selected) accent else FieldnoteColors.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 15.sp)
                            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .height(if (selected && !optical) 3.dp else 1.dp)
                                .background(if (selected) accent else FieldnoteColors.BorderHairline))
                        }
                    }
                }
                SourceSelector(selectedFilter, onSelectFilter)
            }
        }
    }
}

@Composable
private fun MusicSearchField(
    modifier: Modifier,
    query: String,
    artistMode: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCollapse: () -> Unit
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    HardwarePanel(
        modifier = modifier,
        backgroundColor = FieldnoteColors.SurfaceRecessed
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "提交搜索",
                tint = FieldnoteColors.TextPrimary,
                modifier = Modifier.size(40.dp)
                    .clickable(enabled = query.isNotBlank(), role = Role.Button, onClick = onSubmit)
                    .padding(10.dp)
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                cursorBrush = SolidColor(FieldnoteColors.TextPrimary),
                textStyle = TextStyle(
                    color = FieldnoteColors.TextPrimary,
                    fontFamily = SansFont,
                    fontSize = 14.sp
                ),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                if (artistMode) "搜索歌手或 UP 主" else "搜索歌曲",
                                color = FieldnoteColors.TextTertiary,
                                fontFamily = SansFont,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                        }
                        field()
                    }
                }
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = if (query.isEmpty()) "收起搜索" else "清空搜索",
                tint = FieldnoteColors.TextSecondary,
                modifier = Modifier.size(40.dp).clickable(role = Role.Button) {
                    if (query.isEmpty()) {
                        onCollapse()
                    } else {
                        onQueryChange("")
                        focus.requestFocus()
                    }
                }.padding(11.dp)
            )
        }
    }
}

@Composable
private fun SourceSelector(selectedFilter: SourceType?, onSelectFilter: (SourceType?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val optical = opticalLibrary
        val shape = RoundedCornerShape(if (FieldnoteColors.FrameworkId in listOf("brutal", "construct")) 0.dp else 20.dp)
        searchSources.forEach { (source, label) ->
            val active = source == selectedFilter
            val surface = if (optical) Modifier else Modifier
                .clip(shape)
                .background(if (active) FieldnoteColors.AccentLime else FieldnoteColors.SurfaceRaised)
                .border(1.dp, if (active) FieldnoteColors.AccentLime else FieldnoteColors.BorderHairline, shape)
            Box(
                modifier = Modifier.weight(1f).heightIn(min = if (optical) 44.dp else 32.dp)
                    .then(surface).selectable(selected = active, role = Role.RadioButton) { onSelectFilter(source) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontFamily = SansFont,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp,
                    color = when {
                        !active -> FieldnoteColors.TextSecondary
                        optical -> FieldnoteColors.AccentInk
                        else -> FieldnoteColors.OnAccent
                    },
                    maxLines = 1
                )
            }
        }
    }
}
