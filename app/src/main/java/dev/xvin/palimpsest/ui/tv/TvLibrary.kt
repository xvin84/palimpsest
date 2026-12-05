package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.data.db.TrackEntity
import dev.xvin.palimpsest.i18n.tr

@Composable
internal fun TvLibrary(tracks: List<TrackEntity>, hasAccess: Boolean, focus: TvFocus, grantAccess: () -> Unit, play: (List<TrackEntity>, Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().focusRequester(focus.entry).focusRestorer().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!hasAccess) TvAction(tr(R.string.tv_allow_audio), focus.item(), onClick = grantAccess)
        if (tracks.isEmpty()) TvMessage(tr(R.string.tv_library_empty))
        else LazyColumn(modifier = Modifier.weight(1f).focusRestorer(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                TvAction(track.title, focus.item().fillMaxWidth(), secondary = track.artist) {
                    play(tracks, index)
                }
            }
        }
    }
}

@Composable
internal fun TvQueue(queue: List<MediaItem>, activeIndex: Int, focus: TvFocus, play: (Int) -> Unit) {
    if (queue.isEmpty()) TvMessage(tr(R.string.tv_queue_empty))
    else LazyColumn(
        Modifier.fillMaxSize().focusRequester(focus.entry).focusRestorer().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(queue) { index, item ->
            TvAction(
                item.mediaMetadata.title?.toString() ?: "—",
                focus.item().fillMaxWidth(),
                secondary = item.mediaMetadata.artist?.toString(), selected = activeIndex == index,
            ) { play(index) }
        }
    }
}
