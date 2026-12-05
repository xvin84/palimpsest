package dev.xvin.palimpsest.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.xvin.palimpsest.core.clip.isDirectClipUrl
import dev.xvin.palimpsest.core.clip.isYouTubeLink
import dev.xvin.palimpsest.desktop.data.Track
import dev.xvin.palimpsest.desktop.playback.CLIP_FRAME_MS
import dev.xvin.palimpsest.desktop.playback.CLIP_HEIGHT
import dev.xvin.palimpsest.desktop.playback.CLIP_WIDTH
import dev.xvin.palimpsest.desktop.playback.ClipFrames
import dev.xvin.palimpsest.desktop.playback.ClipStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.math.abs

@Composable
private fun DesktopCompanionVideo(trackId: String, modifier: Modifier) {
    val graph = LocalGraph.current
    val entries by graph.companionClips.entries.collectAsState()
    val source = entries[trackId]?.source ?: return
    val cached = graph.companionClips.cachedFile(trackId, source)
    key(trackId, source, cached) {
        var failed by remember { mutableStateOf(false) }
        val image by produceState<ImageBitmap?>(null) {
            var relay: ClipStream? = null
            var decoder: ClipFrames? = null
            var decoded = Channel<ByteArray>(3)
            var reader: kotlinx.coroutines.Job? = null
            var start = -1L
            var frame = 0L
            var lastMaster = -1L
            var lastTime = 0L
            var clipEnd = Long.MAX_VALUE
            var shownFrame = false
            try {
                if (cached == null && source.direct) relay = ClipStream(source.location)
                val location = relay?.location ?: cached?.absolutePath ?: source.location
                while (true) {
                    val audio = graph.player.state.value
                    if (audio.current?.id != trackId) break
                    val now = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
                    val master = audio.positionMs.coerceAtLeast(0)
                    val jump = lastMaster >= 0 && (master + 125 < lastMaster || master - lastMaster > (now - lastTime) * 2 + 150)
                    val target = minOf(master, clipEnd)
                    // Read ahead only a few frames. The audio clock decides which frame is visible, even paused.
                    val lagging = frame > 0 && start + frame * CLIP_FRAME_MS < target - 1_000
                    if (start < 0 || (jump && target != clipEnd) || lagging) {
                        decoder?.close()
                        reader?.cancel()
                        decoded.cancel()
                        decoded = Channel(3)
                        start = target
                        frame = 0L
                        val output = decoded
                        val frames = ClipFrames(location, start, direct = relay != null)
                        decoder = frames
                        reader = launch(Dispatchers.IO) {
                            try { while (true) output.send(frames.read() ?: break) }
                            catch (e: IOException) { output.close(e) }
                            finally { output.close(); frames.close() }
                        }
                    }
                    lastMaster = master
                    lastTime = now
                    var latest: ByteArray? = null
                    while (start + frame * CLIP_FRAME_MS <= target) {
                        val next = decoded.tryReceive()
                        if (next.isClosed) {
                            if (next.exceptionOrNull() != null || (!shownFrame && frame == 0L)) failed = true
                            clipEnd = minOf(clipEnd, start + (frame - 1).coerceAtLeast(0) * CLIP_FRAME_MS)
                            break
                        }
                        latest = next.getOrNull() ?: break
                        frame++
                    }
                    if (latest != null) {
                        val image = BufferedImage(CLIP_WIDTH, CLIP_HEIGHT, BufferedImage.TYPE_3BYTE_BGR)
                        latest.copyInto((image.raster.dataBuffer as DataBufferByte).data)
                        value = image.toComposeImageBitmap()
                        shownFrame = true
                    }
                    if (failed) break
                    delay(25)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            finally {
                decoder?.close()
                reader?.cancel()
                decoded.cancel()
                relay?.close()
            }
        }
        Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            val next = image
            if (failed) Text(t("Не удалось воспроизвести клип.", "Could not play the companion clip."), color = Color.White)
            else if (next != null) Image(next, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else CircularProgressIndicator()
        }
    }
}

@Composable
fun DesktopClipEditor(track: Track, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val clips = graph.companionClips
    val id = track.id
    val entries by clips.entries.collectAsState()
    val audio by graph.player.state.collectAsState()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val entry = entries[id]
    var direct by remember(id) { mutableStateOf(entry?.source?.takeIf { it.direct }?.location.orEmpty()) }
    var youtube by remember(id) { mutableStateOf(entry?.youTube.orEmpty()) }
    var watching by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    var scrub by remember(id) { mutableStateOf<Float?>(null) }
    fun edit(action: suspend () -> Unit) {
        busy = true
        failed = false
        scope.launch {
            try { withContext(Dispatchers.IO) { action() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Клип к треку", "Companion clip")) },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                if (watching && audio.current?.id == id && entry?.source != null) {
                    DesktopCompanionVideo(id, Modifier.fillMaxWidth().aspectRatio(16f / 9))
                    if (track.durationMs > 0) Slider(
                        value = scrub ?: (audio.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f),
                        onValueChange = { scrub = it },
                        onValueChangeFinished = { scrub?.let { graph.player.seek((it * track.durationMs).toLong()) }; scrub = null },
                    )
                    TextButton(onClick = { graph.player.toggle() }) {
                        Text(if (audio.playing) t("Пауза", "Pause") else t("Играть", "Play"))
                    }
                    return@Column
                }
                Text(t("Выберите видеофайл или прямую ссылку, которую вам разрешено использовать. Ссылка YouTube открывается отдельно.",
                    "Choose a video file or a direct link you are authorized to use. A YouTube link opens separately."))
                entry?.source?.let { source ->
                    Text(if (source.direct) t("Прикреплено видео по ссылке", "Direct video attached") else
                        t("Видео: ${File(source.location).name}", "Video: ${File(source.location).name}"))
                    if (audio.current?.id == id) TextButton(onClick = { watching = true }, enabled = !busy) {
                        Text(t("Смотреть вместе с треком", "Watch with this track"))
                    }
                }
                TextButton(enabled = !busy, onClick = {
                    edit {
                        var chosen: File? = null
                        SwingUtilities.invokeAndWait {
                            val dialog = FileDialog(null as Frame?, t("Выбрать видеофайл", "Choose video file"), FileDialog.LOAD)
                            try { dialog.isVisible = true; chosen = dialog.files.firstOrNull() } finally { dialog.dispose() }
                        }
                        chosen?.let { clips.attachLocal(id, it.absolutePath) }
                    }
                }) { Text(t("Выбрать видеофайл", "Choose video file")) }
                OutlinedTextField(direct, { direct = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(t("Прямая ссылка на видеофайл", "Direct video file URL")) })
                TextButton(enabled = !busy && isDirectClipUrl(direct), onClick = {
                    val url = direct
                    edit { clips.attachDirect(id, url) }
                }) { Text(t("Прикрепить ссылку", "Attach direct URL")) }
                entry?.source?.takeIf { it.direct }?.let { source ->
                    val offline = clips.cachedFile(id, source) != null
                    TextButton(enabled = !busy && !offline, onClick = { edit { clips.download(id, source) } }) {
                        Text(if (offline) t("Копия для офлайн-просмотра готова", "Offline copy ready") else
                            t("Загрузить для офлайн-просмотра", "Download for offline use"))
                    }
                }
                if (entry?.source != null) TextButton(enabled = !busy, onClick = { edit { clips.removeSource(id) } }) {
                    Text(t("Открепить клип", "Detach clip"))
                }
                HorizontalDivider()
                OutlinedTextField(youtube, { youtube = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(t("Ссылка YouTube (необязательно)", "YouTube link (optional)")) })
                TextButton(enabled = !busy && (youtube.isBlank() || isYouTubeLink(youtube)), onClick = {
                    val url = youtube.takeUnless { it.isBlank() }
                    edit { clips.setYouTube(id, url) }
                }) { Text(t("Сохранить или очистить ссылку YouTube", "Save or clear YouTube link")) }
                entry?.youTube?.takeIf(::isYouTubeLink)?.let { url ->
                    TextButton(onClick = { runCatching { uriHandler.openUri(url) }.onFailure { failed = true } }) {
                        Text(t("Открыть на YouTube", "Open on YouTube"))
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) Text(t("Не удалось выполнить действие. Проверьте файл или ссылку.", "Could not complete the clip action. Check the file or link."))
            }
        },
        dismissButton = if (watching) ({ TextButton(onClick = { watching = false }) { Text(t("К настройкам", "Back to setup")) } }) else null,
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Close")) } },
    )
}
