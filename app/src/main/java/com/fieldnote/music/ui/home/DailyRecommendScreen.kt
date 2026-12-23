package com.fieldnote.music.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.ui.Mk1ScreenBlack
import com.fieldnote.music.core.ui.TactileKey
import com.fieldnote.music.domain.model.Track
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun DailyRecommendScreen(
    date: LocalDate,
    tracks: List<Track>,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    refreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit
) {
    val optical = opticalLibrary
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(FieldnoteColors.CanvasBase)
            .systemBarsPadding().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TactileKey(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回曲库", tint = FieldnoteColors.TextPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "UR // DAILY   ${date.format(DateTimeFormatter.ofPattern("MM/dd"))}",
                    fontFamily = MonoFont, fontSize = 11.sp, color = FieldnoteColors.TextSecondary
                )
                Text(
                    "网易云日推", fontFamily = SansFont, fontWeight = FontWeight.Bold,
                    fontSize = 21.sp, color = FieldnoteColors.TextPrimary
                )
            }
            if (optical) OpticalOrbit(true, FieldnoteColors.AccentInk, Modifier.size(56.dp, 48.dp))
            TactileKey(onClick = onRefresh, modifier = Modifier.size(42.dp)) {
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(19.dp), color = FieldnoteColors.TextPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, "刷新日推", tint = FieldnoteColors.TextPrimary)
                }
            }
        }
        TactileKey(
            onClick = { onPlay(0) }, modifier = Modifier.fillMaxWidth().height(48.dp),
            backgroundColor = if (optical) Color.Transparent else Mk1ScreenBlack, cornerRadius = 12.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, tint = if (optical) FieldnoteColors.AccentInk else Color(0xFFC6FF00))
                Text("播放全部 · ${tracks.size} 首", color = Color.White, fontFamily = SansFont, fontSize = 14.sp)
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(tracks) { index, track ->
                TrackRow(
                    index = index + 1,
                    track = track,
                    isActive = currentTrackId == track.id,
                    isFav = track.id in favoriteTrackIds,
                    onClick = { onPlay(index) },
                    onToggleFav = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
                if (index < tracks.lastIndex) HorizontalDivider(color = FieldnoteColors.BorderHairline)
            }
        }
    }
}
