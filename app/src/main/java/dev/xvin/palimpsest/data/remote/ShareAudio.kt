package dev.xvin.palimpsest.data.remote

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import dev.xvin.palimpsest.AppGraph
import dev.xvin.palimpsest.core.audio.TransientShare
import dev.xvin.palimpsest.core.model.Quality
import dev.xvin.palimpsest.core.model.Service
import dev.xvin.palimpsest.playback.MediaItems
import dev.xvin.palimpsest.playback.NowPlaying
import dev.xvin.palimpsest.playback.StreamResolver
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

internal sealed interface ShareAudio {
    data class Local(val file: File) : ShareAudio
    data class Cloud(val service: Service, val id: String) : ShareAudio

    suspend fun file(graph: AppGraph, name: String): File = when (this) {
        is Local -> file
        is Cloud -> TransientShare.prepare(
            File(graph.app.cacheDir, "share/audio"), name,
            cached = { copyCached(graph, it) },
            fetch = { target ->
                val provider = graph.providers[service] ?: throw IOException("No audio provider")
                val quality = graph.settings.state.value?.quality ?: Quality.LOSSLESS
                val info = provider.resolveStream(id, quality, forDownload = true)
                TransientShare.fetch(graph.http, info, target)
            },
        )
    }

    companion object {
        suspend fun from(graph: AppGraph, np: NowPlaying): ShareAudio? {
            if (np.mediaId.startsWith(MediaItems.VERSION_PREFIX)) {
                // An archived version must never silently share a different recording instead.
                val id = np.mediaId.removePrefix(MediaItems.VERSION_PREFIX).toLongOrNull() ?: return null
                return graph.db.versions().byId(id)?.path?.let(::File)?.takeIf(File::isFile)?.let(::Local)
            }
            val track = np.trackId?.let { graph.db.tracks().get(it) } ?: return null
            if (!np.mediaId.startsWith(MediaItems.NEW_PREFIX)) {
                track.path?.let(::File)?.takeIf(File::isFile)?.let { return Local(it) }
            }
            val remoteId = track.remoteId?.takeIf { it.isNotBlank() } ?: return null
            return when (track.service) {
                Service.YANDEX, Service.YOUTUBE, Service.BANDCAMP, Service.SOUNDCLOUD -> Cloud(track.service, remoteId)
                else -> null
            }
        }
    }
}

@OptIn(UnstableApi::class)
private suspend fun ShareAudio.Cloud.copyCached(graph: AppGraph, target: File): Boolean {
    if (service == Service.SOUNDCLOUD) return false // Playback bypasses the file cache for HLS.
    val uri = StreamResolver.uriFor(service, id)
    val key = uri.toString()
    if (!graph.isFullyCached(key)) return false
    val cache = graph.streamCache
    val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
    if (length <= 0) return false
    // No upstream: a span evicted during the copy must trigger a fresh fetch, not splice two qualities.
    val source = CacheDataSource.Factory().setCache(cache).createDataSource()
    return try {
        try {
            source.open(DataSpec.Builder().setUri(uri).setLength(length).build())
            target.outputStream().buffered().use { out ->
                val bytes = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = source.read(bytes, 0, bytes.size)
                    if (n < 0) break
                    out.write(bytes, 0, n)
                }
            }
            target.length() == length
        } finally {
            source.close()
        }
    } catch (_: IOException) {
        false
    }
}
