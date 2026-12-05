package dev.xvin.palimpsest.ui.components

import android.content.Intent
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.core.clip.ClipClock
import dev.xvin.palimpsest.core.clip.clipHttp
import dev.xvin.palimpsest.core.clip.isDirectClipUrl
import dev.xvin.palimpsest.core.clip.isYouTubeLink
import dev.xvin.palimpsest.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Muted companion surface for the current library track; falls back when no clip is attached. */
@Composable
fun CompanionVideo(modifier: Modifier = Modifier, fallback: @Composable () -> Unit = {}) {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val entries by graph.companionClips.entries.collectAsStateWithLifecycle()
    val np = state.nowPlaying
    val id = np?.trackId?.toString()
    val source = entries[id]?.source
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsState()
    if (id == null || source == null || !lifecycle.isAtLeast(Lifecycle.State.STARTED)) {
        fallback()
        return
    }
    val activeMedia = requireNotNull(np).mediaId
    val cached = graph.companionClips.cachedFile(id, source)
    val context = LocalContext.current
    key(id, activeMedia, source, cached) {
        var error by remember { mutableStateOf(false) }
        var aspect by remember { mutableFloatStateOf(16f / 9f) }
        val video by produceState<ExoPlayer?>(null) {
            // Construct in an effect, and release as soon as the surface leaves the composition.
            val player = ExoPlayer.Builder(context).build()
            try {
                player.volume = 0f
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
                player.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) { playerFailed() }
                    override fun onTracksChanged(tracks: Tracks) {
                        if (!tracks.isEmpty && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO)) playerFailed()
                    }
                    private fun playerFailed() { error = true }
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0 && videoSize.pixelWidthHeightRatio > 0) {
                            aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                        }
                    }
                })
                val item = MediaItem.fromUri(cached?.let(Uri::fromFile) ?: Uri.parse(source.location))
                if (source.direct && cached == null) {
                    player.setMediaSource(ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(clipHttp)).createMediaSource(item))
                } else player.setMediaItem(item)
                player.prepare()
                value = player
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val sync = ClipClock()
                    try {
                        while (true) {
                            val audio = graph.player.state.value
                            if (audio.nowPlaying?.mediaId != activeMedia || error) break
                            if (player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_BUFFERING) {
                                val cue = sync.update(graph.player.currentPosition(), player.currentPosition,
                                    audio.isPlaying, player.duration, audio.speed, android.os.SystemClock.elapsedRealtime())
                                cue.seekMs?.let { player.seekTo(it) }
                                if (player.playbackParameters.speed != audio.speed) player.setPlaybackSpeed(audio.speed)
                                player.playWhenReady = cue.play
                            } else if (!audio.isPlaying) player.pause()
                            delay(75)
                        }
                    } finally { player.pause() }
                }
            } finally { player.release() }
        }
        BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            val player = video
            if (error) Text(tr(R.string.clip_play_failed), color = Color.White, modifier = Modifier.padding(12.dp))
            else if (player != null) AndroidView(
                modifier = Modifier.size(minOf(maxWidth, maxHeight * aspect), minOf(maxHeight, maxWidth / aspect)),
                factory = { TextureView(it).also(player::setVideoTextureView) },
                onRelease = player::clearVideoTextureView,
            ) else CircularProgressIndicator()
        }
    }
}

@Composable
fun CompanionVideoDialog(trackId: Long, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val position by remember { graph.player.positionFlow(100) }.collectAsStateWithLifecycle(0L to 0L)
    val item = state.nowPlaying?.takeIf { it.trackId == trackId }
    val duration = item?.durationMs ?: 0L
    var scrub by remember(item?.mediaId) { mutableStateOf<Float?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.clip_title)) },
        text = {
            Column {
                if (item != null) {
                    CompanionVideo(Modifier.fillMaxWidth().aspectRatio(16f / 9))
                    if (duration > 0) Slider(
                        value = scrub ?: (position.first.toFloat() / duration).coerceIn(0f, 1f),
                        onValueChange = { scrub = it },
                        onValueChangeFinished = { scrub?.let { graph.player.seekTo((it * duration).toLong()) }; scrub = null },
                    )
                    TextButton(onClick = { graph.player.toggle() }) { Text(tr(if (state.isPlaying) R.string.pause else R.string.play)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.clip_close)) } },
    )
}

@Composable
fun CompanionClipEditor(trackId: Long, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val clips = graph.companionClips
    val id = trackId.toString()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by clips.entries.collectAsStateWithLifecycle()
    val playing by graph.player.state.collectAsStateWithLifecycle()
    val entry = entries[id]
    var direct by remember(id) { mutableStateOf(entry?.source?.takeIf { it.direct }?.location.orEmpty()) }
    var youtube by remember(id) { mutableStateOf(entry?.youTube.orEmpty()) }
    var message by remember(id) { mutableStateOf<Int?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    var watching by remember(id) { mutableStateOf(false) }
    fun edit(success: Int? = null, action: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                message = success
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = R.string.clip_failed }
            finally { busy = false }
        }
    }
    fun releaseUnused(old: String?) {
        if (old != null && clips.entries.value.values.none { it.source?.location == old }) {
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) edit {
            val prior = clips.entries.value[id]?.source?.takeUnless { it.direct }?.location
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try { clips.attachLocal(id, uri.toString()) }
            finally { releaseUnused(uri.toString()); releaseUnused(prior) }
        }
    }
    if (watching) {
        CompanionVideoDialog(trackId) { watching = false }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.clip_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr(R.string.clip_help))
                entry?.source?.let { Text(tr(if (it.direct) R.string.clip_direct_attached else R.string.clip_local_attached)) }
                if (entry?.source != null && playing.nowPlaying?.trackId == trackId) {
                    TextButton(onClick = { watching = true }, enabled = !busy) { Text(tr(R.string.clip_watch)) }
                }
                TextButton(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !busy) { Text(tr(R.string.clip_pick)) }
                OutlinedTextField(direct, { direct = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("https://…") },
                    label = { Text(tr(R.string.clip_direct)) })
                TextButton(enabled = !busy && direct.trim().startsWith("https://", ignoreCase = true) && isDirectClipUrl(direct), onClick = {
                    val url = direct
                    val old = entry?.source?.takeUnless { it.direct }?.location
                    edit { clips.attachDirect(id, url); releaseUnused(old) }
                }) { Text(tr(R.string.clip_attach)) }
                entry?.source?.takeIf { it.direct }?.let { source ->
                    TextButton(enabled = !busy && clips.cachedFile(id, source) == null, onClick = {
                        edit(R.string.clip_cached) { clips.download(id, source) }
                    }) { Text(tr(if (clips.cachedFile(id, source) != null) R.string.clip_cached else R.string.clip_cache)) }
                }
                entry?.source?.let { old ->
                    TextButton(enabled = !busy, onClick = { edit { clips.removeSource(id); releaseUnused(old.takeUnless { it.direct }?.location) } }) {
                        Text(tr(R.string.clip_remove))
                    }
                }
                HorizontalDivider()
                OutlinedTextField(youtube, { youtube = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr(R.string.clip_youtube)) })
                TextButton(enabled = !busy && (youtube.isBlank() || isYouTubeLink(youtube)), onClick = {
                    val url = youtube.takeUnless { it.isBlank() }
                    edit { clips.setYouTube(id, url) }
                }) { Text(tr(R.string.clip_save_link)) }
                entry?.youTube?.takeIf(::isYouTubeLink)?.let { url ->
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            .onFailure { message = R.string.clip_failed }
                    }) { Text(tr(R.string.clip_open_youtube)) }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(tr(it)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.clip_close)) } },
    )
}
