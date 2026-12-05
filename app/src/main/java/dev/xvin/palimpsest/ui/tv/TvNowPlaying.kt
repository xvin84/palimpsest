package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xvin.palimpsest.AppGraph
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.data.db.TrackEntity
import dev.xvin.palimpsest.data.settings.UiStyle
import dev.xvin.palimpsest.data.settings.VisualizerMode
import dev.xvin.palimpsest.i18n.tr
import dev.xvin.palimpsest.playback.PlayerConnection
import dev.xvin.palimpsest.playback.PlayerUiState
import dev.xvin.palimpsest.ui.components.Artwork
import dev.xvin.palimpsest.ui.components.Visualizer
import dev.xvin.palimpsest.ui.theme.Ink
import dev.xvin.palimpsest.ui.theme.LocalAccent
import dev.xvin.palimpsest.ui.theme.LocalUiStyle
import java.util.Locale

@Composable
internal fun TvNowPlaying(graph: AppGraph, player: PlayerUiState, focus: TvFocus, onOpenClip: (Long) -> Unit) {
    val connection = graph.player
    val track = player.nowPlaying
    if (track == null) {
        TvMessage(tr(R.string.tv_player_empty))
        return
    }
    val style = LocalUiStyle.current
    val cover = style == UiStyle.GLASS || style == UiStyle.LANE
    val console = style == UiStyle.CONSOLE
    val corner = when (style) {
        UiStyle.GLASS -> 28.dp
        UiStyle.LANE -> 18.dp
        UiStyle.CONSOLE -> 8.dp
        UiStyle.PALIMPSEST -> 16.dp
    }
    val accent = LocalAccent.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val viz = settings?.visualizer ?: VisualizerMode.BARS
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = if (cover) Alignment.CenterStart else Alignment.TopStart) {
        // Grow the cover without squeezing out the remote's three transport buttons.
        val artworkSize = minOf(if (cover) 320.dp else 250.dp, maxWidth * (if (cover) 0.42f else 0.34f), maxHeight)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Artwork(
                track.artworkUri ?: track.artworkData, track.album ?: track.title,
                Modifier.size(artworkSize).shadow(if (cover) 24.dp else 6.dp, RoundedCornerShape(corner)),
                corner = corner, artist = track.artist,
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(track.title, color = Ink.Text, style = MaterialTheme.typography.displayMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (track.artist.isNotBlank()) Text(track.artist, color = Ink.Muted, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    track.album?.takeIf { it.isNotBlank() && it != track.title }?.let { album ->
                        Text(album, color = Ink.Muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (console) {
                    track.trackId?.takeIf { track.variant == null }?.let { id ->
                        val source by remember(graph, id) { graph.db.tracks().observe(id) }.collectAsStateWithLifecycle(initialValue = null)
                        source?.let { TvConsoleFormat(it) }
                    }
                    if (viz != VisualizerMode.OFF) Visualizer(
                        graph.effects, if (viz == VisualizerMode.RING) VisualizerMode.BARS else viz,
                        accent.copy(alpha = 0.55f), player.isPlaying, Modifier.fillMaxWidth().height(32.dp),
                    )
                }
                TvProgress(connection, track.durationMs, cover, console)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvAction(tr(R.string.tv_previous), focus.item().weight(1f), transport = true) { connection.previous() }
                    TvAction(tr(if (player.isPlaying) R.string.pause else R.string.play), Modifier.focusRequester(focus.entry).weight(1f), primary = true, transport = true) { connection.toggle() }
                    TvAction(tr(R.string.next), Modifier.weight(1f), transport = true) { connection.next() }
                }
                if (track.durationMs > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvAction(tr(R.string.tv_seek_back), focus.item().weight(1f), transport = true) {
                            connection.seekTo((connection.currentPosition() - 10_000L).coerceAtLeast(0L))
                        }
                        TvAction(tr(R.string.tv_seek_forward), Modifier.weight(1f), transport = true) {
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
private fun TvProgress(connection: PlayerConnection, durationMs: Long, cover: Boolean, console: Boolean) {
    if (durationMs <= 0) return
    val positions = remember(connection) { connection.positionFlow(500) }
    val position by positions.collectAsStateWithLifecycle(initialValue = 0L to 0L)
    val color = if (cover) Ink.Text else LocalAccent.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LinearProgressIndicator(
            progress = { (position.first.toFloat() / durationMs).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(if (cover) 6.dp else 4.dp),
            color = color, trackColor = Ink.Text.copy(alpha = 0.22f), gapSize = 0.dp, drawStopIndicator = {},
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val type = MaterialTheme.typography.labelMedium.copy(fontSize = 15.sp)
            Text(duration(position.first), color = if (console) color else Ink.Muted, style = type)
            Text(duration(durationMs), color = Ink.Muted, style = type)
        }
    }
}

@Composable
private fun TvConsoleFormat(track: TrackEntity) {
    val details = listOfNotNull(
        track.codec?.takeIf(String::isNotBlank)?.uppercase(),
        track.bitsPerSample?.takeIf { it > 0 }?.let { tr(R.string.tech_bits, it) },
        track.sampleRate?.takeIf { it > 0 }?.let { String.format(Locale.getDefault(), tr(R.string.tech_khz), it / 1000.0) },
        track.bitrateKbps?.takeIf { it > 0 }?.let { tr(R.string.tech_kbps, it) },
    )
    if (details.isEmpty()) return
    val shape = RoundedCornerShape(4.dp)
    Box(Modifier.background(Ink.Paper2, shape).border(1.dp, Ink.Line, shape).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(details.joinToString(" · "), color = Ink.Text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun duration(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1_000
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
}
