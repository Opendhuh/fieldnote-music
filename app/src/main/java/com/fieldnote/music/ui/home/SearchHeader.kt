package com.fieldnote.music.ui.home

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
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
private val searchLime = Color(0xFFC6FF00)

@Composable
internal fun SearchHeader(
    authMap: Map<SourceType, Boolean>,
    expanded: Boolean,
    query: String,
    selectedFilter: SourceType?,
    onToggle: () -> Unit,
    onOpenAccounts: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SourceType?) -> Unit,
    onSubmit: () -> Unit,
    onImportLocal: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "FIELDNOTE // MK-I",
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.4.sp,
                    color = FieldnoteColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "曲库总览",
                    fontFamily = SansFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = FieldnoteColors.TextPrimary
                )
            }
            HardwarePanel(
                backgroundColor = Color(0xFF242629),
                borderColor = if (expanded) searchLime else Color(0xFF3A3D42),
                modifier = Modifier.size(34.dp).clickable(role = Role.Button, onClick = onToggle)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (expanded) "收起搜索" else "检索音乐",
                    tint = if (expanded) searchLime else Color.White,
                    modifier = Modifier.align(Alignment.Center).size(18.dp)
                )
            }
            HardwarePanel(
                modifier = Modifier.height(34.dp).clickable(
                    role = Role.Button, onClickLabel = "打开账号", onClick = onOpenAccounts
                )
            ) {
                Row(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SRC",
                        fontFamily = MonoFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = FieldnoteColors.TextTertiary
                    )
                    LedIndicator(isActive = authMap[SourceType.BILI] == true, size = 6.dp)
                    LedIndicator(isActive = authMap[SourceType.NCM] == true, size = 6.dp)
                    LedIndicator(isActive = authMap[SourceType.QQ] == true, size = 6.dp)
                }
            }
        }
        AnimatedVisibility(visible = expanded) {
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

                SourceSelector(selectedFilter, onSelectFilter)
            }
        }
    }
}

@Composable
private fun MusicSearchField(
    modifier: Modifier,
    query: String,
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
                                "检索音乐...",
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
        val shape = RoundedCornerShape(50)
        searchSources.forEach { (source, label) ->
            val active = source == selectedFilter
            Box(
                modifier = Modifier.weight(1f).heightIn(min = 32.dp)
                    .clip(shape)
                    .background(if (active) searchLime else FieldnoteColors.SurfaceRaised)
                    .border(1.dp, if (active) searchLime else FieldnoteColors.BorderHairline, shape)
                    .selectable(selected = active, role = Role.RadioButton) { onSelectFilter(source) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontFamily = SansFont,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp,
                    color = if (active) Color(0xFF141517) else FieldnoteColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
