package dev.xvin.palimpsest.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.xvin.palimpsest.core.clip.ClipLinkKind
import dev.xvin.palimpsest.core.clip.ClipSearchResult
import dev.xvin.palimpsest.core.clip.clipLinkKind
import dev.xvin.palimpsest.core.clip.clipSearch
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
import javax.imageio.ImageIO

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
    val search = clipSearch(track.artist, track.title)
    val current = audio.current?.id == id
    var link by remember(id) { mutableStateOf("") }
    val kind = clipLinkKind(link)
    var watching by remember(id) { mutableStateOf(false) }
    var searching by remember(id) { mutableStateOf(false) }
    var showPolicy by remember(id) { mutableStateOf(false) }
    LaunchedEffect(clips, id) { withContext(Dispatchers.IO) { clips.pruneExpiredYouTubeLinks() } }
    var busy by remember(id) { mutableStateOf(false) }
    var message by remember(id) { mutableStateOf<String?>(null) }
    var scrub by remember(id) { mutableStateOf<Float?>(null) }
    val openFailure = t("Не удалось открыть YouTube на этом устройстве.", "Could not open YouTube on this device.")
    val editFailure = t("Не удалось выполнить действие. Проверьте файл или ссылку.", "Could not complete the clip action. Check the file or link.")
    val saved = t("Ссылка YouTube сохранена.", "YouTube link saved.")
    fun open(url: String) {
        runCatching { uriHandler.openUri(url) }.onFailure { message = openFailure }
    }
    fun edit(success: String? = null, after: () -> Unit = {}, action: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                message = success
                after()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = editFailure }
            finally { busy = false }
        }
    }
    if (showPolicy && search != null) {
        AlertDialog(
            onDismissRequest = { showPolicy = false },
            title = { Text(t("Конфиденциальность поиска клипов", "Clip search privacy")) },
            text = {
                Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                    Text(t("Поиск в Palimpsest использует YouTube API Services. При поиске в Google передаются исполнитель, название трека и поисковая фраза. Аккаунт YouTube не нужен. Результаты не кэшируются. Если сохранить найденную ссылку, она хранится на этом устройстве до 30 дней; её можно удалить раньше, не затрагивая данные YouTube.",
                        "Palimpsest uses YouTube API Services for in-app search. Searching sends the artist, track title and search phrase to Google. No YouTube account is used. Results are not cached. If you save a result, its URL is kept on this device for up to 30 days. You can remove it sooner without affecting YouTube data."))
                    TextButton(onClick = { open("https://policies.google.com/privacy") }) { Text(t("Политика конфиденциальности Google", "Google Privacy Policy")) }
                    TextButton(onClick = { open("https://www.youtube.com/t/terms") }) { Text(t("Условия использования YouTube", "YouTube Terms of Service")) }
                    TextButton(onClick = { open(search.externalUrl) }) { Text(t("Искать на YouTube", "Search on YouTube")) }
                    message?.let { Text(it) }
                }
            },
            confirmButton = { TextButton(onClick = { showPolicy = false; searching = true }) { Text(t("Согласиться и искать", "Agree and search")) } },
            dismissButton = { TextButton(onClick = { showPolicy = false }) { Text(t("Назад", "Back")) } },
        )
        return
    }
    if (searching && search != null) {
        val result by produceState<ClipSearchResult?>(null, search.query) { value = graph.clipDiscovery.find(search) }
        AlertDialog(
            onDismissRequest = { searching = false },
            title = { Text(t("Клипы на YouTube", "YouTube clips")) },
            text = {
                Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                    when (val found = result) {
                        null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        ClipSearchResult.Unavailable -> Text(t("Поиск в приложении недоступен. Попробуйте поиск на YouTube.",
                            "In-app search is unavailable. Try searching on YouTube."))
                        is ClipSearchResult.Matches -> if (found.videos.isEmpty()) Text(t("Клипы не найдены.", "No clips found.")) else {
                            val logo = remember {
                                requireNotNull(Track::class.java.getResourceAsStream("/yt_logo_fullcolor_almostblack_digital.png"))
                                    .use { ImageIO.read(it).toComposeImageBitmap() }
                            }
                            Image(logo, "YouTube", Modifier.clickable { open(search.externalUrl) }.width(102.dp).background(Color.White).padding(4.dp))
                            Text(t("Выберите клип, чтобы сохранить ссылку YouTube.", "Choose a clip to save its YouTube link."))
                            found.videos.forEach { video ->
                                TextButton(enabled = !busy, onClick = {
                                    edit(saved, after = { link = ""; searching = false }) { clips.setDiscoveredYouTube(id, video.url) }
                                }) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (video.channel.isNotBlank()) Text(video.channel, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    message?.let { Text(it) }
                    TextButton(onClick = { open(search.externalUrl) }) { Text(t("Искать на YouTube", "Search on YouTube")) }
                }
            },
            confirmButton = { TextButton(onClick = { searching = false }) { Text(t("Назад", "Back")) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Клип к треку", "Companion clip")) },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (watching && current && entry?.source != null) {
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
                Text(t("Клипы YouTube открываются отдельно — они не играют синхронно с треком.",
                    "YouTube clips open separately and do not play in sync with the track."))
                Button(enabled = search != null && !busy, onClick = {
                    search?.let { query ->
                        if (!graph.clipDiscovery.configured) open(query.externalUrl)
                        else { message = null; showPolicy = true }
                    }
                }) { Text(t("Найти клип", "Find clip")) }
                entry?.youTube?.takeIf(::isYouTubeLink)?.let { url ->
                    TextButton(onClick = { open(url) }) { Text(t("Открыть на YouTube", "Open on YouTube")) }
                }
                OutlinedTextField(link, { link = it; message = null }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(t("Вставить ссылку", "Paste link")) }, supportingText = {
                        Text(when (kind) {
                            ClipLinkKind.YOUTUBE -> t("Откроется отдельно на YouTube.", "This will open separately on YouTube.")
                            ClipLinkKind.DIRECT -> t("Подойдёт для синхронизации, если ссылка ведёт прямо на видеофайл.",
                                "This can sync if the URL points directly to a video file.")
                            ClipLinkKind.INVALID -> if (link.isBlank()) t("YouTube или прямая ссылка на видеофайл.", "YouTube or a direct video file URL.")
                                else t("Нужна ссылка YouTube или прямая HTTPS-ссылка на видеофайл.", "Enter a YouTube link or a direct HTTPS video file URL.")
                        })
                    })
                if (kind != ClipLinkKind.INVALID) TextButton(enabled = !busy, onClick = {
                    val url = link
                    edit(saved.takeIf { kind == ClipLinkKind.YOUTUBE }, after = { link = "" }) {
                        if (kind == ClipLinkKind.YOUTUBE) clips.setYouTube(id, url) else clips.attachDirect(id, url)
                    }
                }) {
                    Text(if (kind == ClipLinkKind.YOUTUBE) t("Сохранить ссылку YouTube", "Save YouTube link") else
                        t("Прикрепить видео по ссылке", "Attach direct video"))
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it) }
                HorizontalDivider()
                Text(t("Синхронное видео", "Synced video"), style = MaterialTheme.typography.titleSmall)
                Text(t("Файл или разрешённая прямая HTTPS-ссылка на видео. Клип без звука следует за треком.",
                    "Use a video file or an authorized direct HTTPS video URL. The muted clip follows the track."))
                entry?.source?.let { source ->
                    Text(if (source.direct) t("Прикреплено видео по ссылке", "Direct video attached") else
                        t("Видео: ${File(source.location).name}", "Video: ${File(source.location).name}"))
                }
                TextButton(enabled = !busy, onClick = {
                    val choose = t("Выбрать видеофайл", "Choose video file")
                    edit {
                        var chosen: File? = null
                        SwingUtilities.invokeAndWait {
                            val dialog = FileDialog(null as Frame?, choose, FileDialog.LOAD)
                            try { dialog.isVisible = true; chosen = dialog.files.firstOrNull() } finally { dialog.dispose() }
                        }
                        chosen?.let { clips.attachLocal(id, it.absolutePath) }
                    }
                }) { Text(t("Выбрать видеофайл", "Choose video file")) }
                entry?.source?.takeIf { it.direct }?.let { source ->
                    val offline = clips.cachedFile(id, source) != null
                    TextButton(enabled = !busy && !offline, onClick = { edit { clips.download(id, source) } }) {
                        Text(if (offline) t("Копия для офлайн-просмотра готова", "Offline copy ready") else
                            t("Загрузить для офлайн-просмотра", "Download for offline use"))
                    }
                }
                if (entry?.source != null) TextButton(enabled = !busy, onClick = { edit { clips.removeSource(id) } }) {
                    Text(t("Открепить синхронное видео", "Detach synced video"))
                }
                if (entry?.youTube != null) TextButton(enabled = !busy, onClick = { edit { clips.setYouTube(id, null) } }) {
                    Text(t("Удалить ссылку YouTube", "Remove YouTube link"))
                }
            }
        },
        dismissButton = when {
            watching && current && entry?.source != null -> ({
                TextButton(onClick = { watching = false }) { Text(t("К настройкам", "Back to setup")) }
            })
            entry?.source != null -> ({
                Button(enabled = !busy, onClick = {
                    if (!current) graph.player.play(listOf(track))
                    scrub = null
                    watching = true
                }) {
                    Text(if (current) t("Смотреть вместе с треком", "Watch with this track") else t("Запустить трек и клип", "Play track and watch"))
                }
            })
            else -> null
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Close")) } },
    )
}