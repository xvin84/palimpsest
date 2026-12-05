package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.i18n.tr
import dev.xvin.palimpsest.playback.PlayerConnection
import dev.xvin.palimpsest.playback.PlayerUiState
import java.util.Locale

@Composable
internal fun TvNowPlaying(connection: PlayerConnection, player: PlayerUiState, focus: TvFocus, onOpenClip: (Long) -> Unit) {
    val track = player.nowPlaying
    if (track == null) {
        TvMessage(tr(R.string.tv_player_empty))
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val artworkSize = minOf(238.dp, maxWidth * 0.34f, maxHeight)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            val artwork = track.artworkData ?: track.artworkUri
            Box(
                Modifier.size(artworkSize).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(60.dp), tint = MaterialTheme.colorScheme.primary)
                if (artwork != null) AsyncImage(artwork, null, Modifier.fillMaxSize().aspectRatio(1f), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(track.title, color = MaterialTheme.colorScheme.onBackground, fontSize = 34.sp, lineHeight = 40.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (track.artist.isNotBlank()) Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TvProgress(connection, track.durationMs)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvAction(tr(R.string.tv_previous), focus.item().weight(1f)) { connection.previous() }
                    TvAction(tr(if (player.isPlaying) R.string.pause else R.string.play), Modifier.focusRequester(focus.entry).weight(1f)) { connection.toggle() }
                    TvAction(tr(R.string.next), Modifier.weight(1f)) { connection.next() }
                }
                if (track.durationMs > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvAction(tr(R.string.tv_seek_back), focus.item().weight(1f)) {
                            connection.seekTo((connection.currentPosition() - 10_000L).coerceAtLeast(0L))
                        }
                        TvAction(tr(R.string.tv_seek_forward), Modifier.weight(1f)) {
                            connection.seekTo((connection.currentPosition() + 10_000L).coerceAtMost(track.durationMs))
                        }
                    }
                }
                track.trackId?.let { id -> TvAction(tr(R.string.tv_clips), focus.item()) { onOpenClip(id) } }
                player.error?.let { TvMessage(it) }
            }
        }
    }
}

@Composable
private fun TvProgress(connection: PlayerConnection, durationMs: Long) {
    if (durationMs <= 0) return
    val positions = remember(connection) { connection.positionFlow(500) }
    val position by positions.collectAsStateWithLifecycle(initialValue = 0L to 0L)
    LinearProgressIndicator(progress = { (position.first.toFloat() / durationMs).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    Text("${duration(position.first)} / ${duration(durationMs)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
}

private fun duration(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1_000
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
}
