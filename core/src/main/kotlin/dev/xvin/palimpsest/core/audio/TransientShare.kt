package dev.xvin.palimpsest.core.audio

import dev.xvin.palimpsest.core.crypto.AesCtr
import dev.xvin.palimpsest.core.library.FileNames
import dev.xvin.palimpsest.core.model.StreamInfo
import dev.xvin.palimpsest.core.net.HlsFetch
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.Files
import javax.crypto.CipherOutputStream

/** Stage a share in the platform's cache, independently of the library and download queue. */
object TransientShare {
    suspend fun prepare(
        root: File,
        name: String,
        cached: suspend (File) -> Boolean,
        fetch: suspend (File) -> String,
    ): File {
        root.mkdirs()
        // Receivers may open the URI after the chooser closes, so keep successful exports for a while.
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60_000L
        root.listFiles()?.filter { it.name.startsWith("track-") && it.lastModified() < cutoff }
            ?.forEach { it.deleteRecursively() }
        val dir = Files.createTempDirectory(root.toPath(), "track-").toFile()
        var ready = false
        try {
            val partial = File(dir, "audio.part")
            // Playback caches do not record the codec and the provider may be unavailable offline.
            val cachedExtension = if (cached(partial)) audioExtension(partial) else null
            val extension = cachedExtension ?: run {
                partial.delete()
                val fallback = fetch(partial)
                audioExtension(partial) ?: fallback
            }
            currentCoroutineContext().ensureActive()
            if (partial.length() == 0L || !extension.matches(Regex("[a-z0-9]{1,8}"))) throw IOException("No shareable audio")
            val safeName = FileNames.sanitize(name).take(60)
            val shared = File(dir, "$safeName.$extension")
            if (!partial.renameTo(shared)) throw IOException("Cannot finalize audio share")
            ready = true
            return shared
        } finally {
            if (!ready) dir.deleteRecursively()
        }
    }

    /** Fetch directly into the share staging area, never into the normal download/playback caches. */
    suspend fun fetch(http: OkHttpClient, info: StreamInfo, target: File): String = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        target.outputStream().buffered().use { out ->
            if (info.hls) {
                HlsFetch.download(http, info.url, out) { job.ensureActive() }
            } else {
                // Keep one cipher across chunks: some providers return a range ending mid-block.
                val sink = info.aesCtrKey?.let { CipherOutputStream(out, AesCtr.cipherAt(it, 0)) } ?: out
                sink.use {
                    var pos = 0L
                    var total: Long? = null
                    val buffer = ByteArray(64 * 1024)
                    do {
                        job.ensureActive()
                        val request = Request.Builder().url(info.url).apply {
                            info.headers.forEach { (key, value) -> header(key, value) }
                            header("Range", "bytes=$pos-${pos + (4L shl 20) - 1}")
                        }.build()
                        val call = http.newCall(request)
                        coroutineScope {
                            val cancelCall = launch(start = CoroutineStart.UNDISPATCHED) {
                                try { awaitCancellation() } finally { call.cancel() }
                            }
                            try {
                                call.execute().use { response ->
                                    val expected = when (response.code) {
                                        200 -> {
                                            if (pos != 0L) throw IOException("Server ignored range mid-transfer")
                                            response.body.contentLength().takeIf { it >= 0 }
                                        }
                                        206 -> {
                                            val range = CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty())
                                            val start = range?.groupValues?.get(1)?.toLongOrNull()
                                            val end = range?.groupValues?.get(2)?.toLongOrNull()
                                            val size = range?.groupValues?.get(3)?.toLongOrNull()
                                            if (start != pos || end == null || end < pos || size == null || end >= size || (total != null && total != size)) {
                                                throw IOException("Invalid audio range")
                                            }
                                            total = size
                                            end - pos + 1
                                        }
                                        else -> throw IOException("HTTP ${response.code}")
                                    }
                                    val start = pos
                                    val input = response.body.byteStream()
                                    while (true) {
                                        job.ensureActive()
                                        val n = input.read(buffer)
                                        if (n == -1) break
                                        sink.write(buffer, 0, n)
                                        pos += n
                                    }
                                    if (expected != null && pos - start != expected) throw IOException("Incomplete audio response")
                                }
                            } finally {
                                cancelCall.cancel()
                            }
                        }
                    } while (total?.let { pos < it } == true)
                }
            }
        }
        info.extension
    }

    private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)")

    private fun audioExtension(file: File): String? {
        val header = file.inputStream().use { it.readNBytes(12) }
        val magic = header.toString(Charsets.ISO_8859_1)
        return when {
            magic.startsWith("fLaC") -> "flac"
            magic.startsWith("OggS") -> "ogg"
            magic.startsWith("RIFF") && magic.endsWith("WAVE") -> "wav"
            magic.startsWith("ID3") -> "mp3"
            magic.drop(4).startsWith("ftyp") -> "m4a"
            magic.startsWith("\u001a\u0045\u00df\u00a3") -> "webm"
            header.size >= 2 && header[0].toInt() and 0xff == 0xff && header[1].toInt() and 0xf6 == 0xf0 -> "aac"
            header.size >= 2 && header[0].toInt() and 0xff == 0xff && header[1].toInt() and 0xe6 >= 0xe2 -> "mp3"
            else -> null
        }
    }
}
