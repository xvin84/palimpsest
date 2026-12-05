package dev.xvin.palimpsest.desktop.playback

import com.sun.net.httpserver.HttpServer
import dev.xvin.palimpsest.core.clip.clipHttp
import dev.xvin.palimpsest.core.clip.isDirectClipUrl
import okhttp3.Call
import okhttp3.Request
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** FFmpeg reads a seekable local endpoint. Only the fixed authorized URL and byte ranges are relayed. */
internal class ClipStream(url: String) : AutoCloseable {
    private val source = url.also { require(isDirectClipUrl(it)) }
    private val closed = AtomicBoolean()
    private val active = ConcurrentHashMap.newKeySet<Call>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val executor = Executors.newFixedThreadPool(2) { task -> Thread(task, "companion-clip-http").apply { isDaemon = true } }
    private val path = "/${UUID.randomUUID()}/video"
    val location = "http://127.0.0.1:${server.address.port}$path"

    init {
        server.executor = executor
        server.createContext(path) { exchange ->
            exchange.use {
                if (exchange.requestURI.path != path || exchange.requestMethod != "GET") {
                    exchange.sendResponseHeaders(404, -1)
                    return@createContext
                }
                val request = Request.Builder().url(source).header("Accept-Encoding", "identity").apply {
                    exchange.requestHeaders.getFirst("Range")?.let { header("Range", it) }
                }.build()
                val call = clipHttp.newCall(request)
                active += call
                try {
                    if (closed.get()) return@createContext
                    call.execute().use { upstream ->
                        if (upstream.code != 200 && upstream.code != 206) {
                            exchange.sendResponseHeaders(upstream.code, -1)
                            return@use
                        }
                        listOf("Content-Type", "Content-Range", "Accept-Ranges").forEach { header ->
                            upstream.header(header)?.let { exchange.responseHeaders.set(header, it) }
                        }
                        val length = upstream.body.contentLength()
                        exchange.sendResponseHeaders(upstream.code, if (length < 0) 0 else if (length == 0L) -1 else length)
                        upstream.body.byteStream().copyTo(exchange.responseBody)
                    }
                } catch (_: IOException) {
                    // If the decoder already closed a range, there is nothing to report to it.
                    runCatching { exchange.sendResponseHeaders(502, -1) }
                } finally { active -= call }
            }
        }
        server.start()
    }

    override fun close() {
        closed.set(true)
        active.forEach(Call::cancel)
        server.stop(0)
        executor.shutdownNow()
    }
}

internal const val CLIP_WIDTH = 480
internal const val CLIP_HEIGHT = 270
internal const val CLIP_FRAME_MS = 50L

internal class ClipFrames(location: String, startMs: Long, direct: Boolean = false) : AutoCloseable {
    private val process = ProcessBuilder(
        AudioEngine.ffmpeg, "-nostdin", "-v", "error",
        "-protocol_whitelist", if (direct) "http,tcp" else "file",
        // Force FFmpeg to consider only standalone video containers, not playlists or nested inputs.
        "-format_whitelist", "mov,mp4,m4a,3gp,3g2,mj2,matroska,webm,avi,mpeg,mpegts,ogg,flv,asf",
        "-ss", "${startMs / 1000}.${(startMs % 1000).toString().padStart(3, '0')}", "-i", location,
        "-map", "0:V:0", "-an", "-sn", "-dn", "-filter_threads", "1",
        "-vf", "fps=20,scale=$CLIP_WIDTH:$CLIP_HEIGHT:force_original_aspect_ratio=decrease:force_divisible_by=2,pad=$CLIP_WIDTH:$CLIP_HEIGHT:(ow-iw)/2:(oh-ih)/2,setsar=1",
        "-threads:v", "1", "-f", "rawvideo", "-pix_fmt", "bgr24", "pipe:1",
    ).redirectError(ProcessBuilder.Redirect.DISCARD)
        .apply { if (direct) environment().keys.removeIf { it.equals("http_proxy", ignoreCase = true) } }
        .start()

    fun read(): ByteArray? {
        val size = CLIP_WIDTH * CLIP_HEIGHT * 3
        val frame = process.inputStream.readNBytes(size)
        if (frame.isEmpty()) return null
        if (frame.size != size) throw EOFException("Incomplete clip frame")
        return frame
    }

    override fun close() { process.destroyForcibly() }
}
