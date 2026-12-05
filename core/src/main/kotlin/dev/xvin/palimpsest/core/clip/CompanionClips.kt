package dev.xvin.palimpsest.core.clip

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
data class ClipSource(val location: String, val direct: Boolean = false)

@Serializable
data class CompanionClip(
    val source: ClipSource? = null,
    val youTube: String? = null,
    val apiLinkExpiresAt: Long? = null,
)

class CompanionClips(
    private val directory: File,
    private val offline: File = File(directory, "offline"),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val catalog = File(directory, "clips.json")
    private val state = MutableStateFlow(if (catalog.isFile) {
        runCatching { Json.decodeFromString<Map<String, CompanionClip>>(catalog.readText()) }.getOrDefault(emptyMap())
    } else emptyMap())
    val entries = state.asStateFlow()

    init { pruneExpiredYouTubeLinks() }

    fun attachLocal(id: String, location: String) = change(id) { it.copy(source = ClipSource(location)) }
    fun attachDirect(id: String, url: String) = change(id) {
        require(isDirectClipUrl(url))
        it.copy(source = ClipSource(url.trim(), direct = true))
    }
    fun removeSource(id: String) = change(id) { it.copy(source = null) }
    fun setYouTube(id: String, url: String?) = change(id) {
        require(url == null || isYouTubeLink(url))
        it.copy(youTube = url?.trim(), apiLinkExpiresAt = null)
    }

    fun setDiscoveredYouTube(id: String, url: String) = change(id) {
        require(isYouTubeLink(url))
        it.copy(youTube = url, apiLinkExpiresAt = now() + TimeUnit.DAYS.toMillis(30))
    }

    /** Do not retain Data API results indefinitely; manually pasted bookmarks are unaffected. */
    @Synchronized
    fun pruneExpiredYouTubeLinks() {
        val nowMs = now()
        val before = state.value
        val after = before.mapNotNull { (id, clip) ->
            val retained = if (clip.apiLinkExpiresAt?.let { it <= nowMs } == true) {
                clip.copy(youTube = null, apiLinkExpiresAt = null)
            } else clip
            if (retained == CompanionClip()) null else id to retained
        }.toMap()
        if (before != after) {
            // Still hide expired links if storage is read-only; retry the write when next opened.
            runCatching { save(after) }
            state.value = after
        }
    }

    @Synchronized
    fun cachedFile(id: String, source: ClipSource): File? =
        if (source.direct && state.value[id]?.source == source) offlineFile(id, source).takeIf { it.isFile } else null

    suspend fun download(id: String, source: ClipSource) = runInterruptible(Dispatchers.IO) {
        require(source.direct && isDirectClipUrl(source.location))
        val target = offlineFile(id, source)
        offline.mkdirs()
        val temp = File.createTempFile("clip-", ".part", offline)
        try {
            clipHttp.newCall(Request.Builder().url(source.location).build()).execute().use { result ->
                val body = result.body
                if (result.code != 200 || body.contentLength() > DOWNLOAD_LIMIT) throw IOException("Clip download failed")
                val written = temp.outputStream().use { out ->
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var count = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        val n = input.read(buffer)
                        if (n < 0) break
                        count += n
                        if (count > DOWNLOAD_LIMIT) throw IOException("Clip exceeds download limit")
                        out.write(buffer, 0, n)
                    }
                    count
                }
                if (written == 0L || body.contentLength().let { it >= 0 && it != written }) {
                    throw IOException("Incomplete clip download")
                }
            }
            synchronized(this) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException()
                if (state.value[id]?.source != source) throw IOException("Clip source changed")
                replace(temp, target)
            }
        } finally {
            temp.delete()
        }
    }

    private fun offlineFile(id: String, source: ClipSource): File {
        val hash = MessageDigest.getInstance("SHA-256").digest("$id\u0000${source.location}".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(offline, "$hash.video")
    }

    @Synchronized
    private fun change(id: String, update: (CompanionClip) -> CompanionClip) {
        val old = state.value[id]
        val entry = update(old ?: CompanionClip())
        val updated = if (entry == CompanionClip()) state.value - id else state.value + (id to entry)
        save(updated)
        state.value = updated
        old?.source?.takeIf { it.direct && it != entry.source }?.let { offlineFile(id, it).delete() }
    }

    private fun save(updated: Map<String, CompanionClip>) {
        directory.mkdirs()
        val temp = File.createTempFile("clips-", ".tmp", directory)
        try {
            temp.writeText(Json.encodeToString(updated))
            replace(temp, catalog)
        } finally {
            temp.delete()
        }
    }
}

private fun replace(temp: File, target: File) {
    try {
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

private const val DOWNLOAD_LIMIT = 512L * 1024 * 1024

/** Validate every redirect before connecting; companion URLs must point to a progressive file, not a player page. */
val clipHttp: OkHttpClient = OkHttpClient.Builder()
    .followRedirects(false)
    .addInterceptor { chain ->
        var request = chain.request()
        repeat(8) {
            if (!isDirectClipUrl(request.url.toString())) throw IOException("Not a direct clip URL")
            val response = chain.proceed(request)
            if (response.code in listOf(301, 302, 303, 307, 308)) {
                val next = response.use { r -> r.header("Location")?.let(request.url::resolve) }
                    ?: throw IOException("Invalid clip redirect")
                request = request.newBuilder().url(next).build()
            } else {
                val mime = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                if (response.isSuccessful && mime != "application/octet-stream" && mime?.startsWith("video/") != true) {
                    response.close()
                    throw IOException("URL does not point to a video file")
                }
                return@addInterceptor response
            }
        }
        throw IOException("Too many clip redirects")
    }.build()

private fun HttpUrl.on(domain: String) = host.trimEnd('.').let { it == domain || it.endsWith(".$domain") }
private fun parse(url: String): HttpUrl? = url.trim().toHttpUrlOrNull()?.takeIf {
    it.username.isEmpty() && it.password.isEmpty() && '\\' !in url
}

fun isYouTubeLink(url: String): Boolean = parse(url)?.let {
    it.isHttps && (it.on("youtube.com") || it.on("youtu.be"))
} == true

internal val youtubeVideoId = Regex("[A-Za-z0-9_-]{11}")

private fun isYouTubeVideoLink(url: String): Boolean {
    val parsed = parse(url)?.takeIf { it.isHttps } ?: return false
    val path = parsed.pathSegments.dropLastWhile { it.isEmpty() }
    val id = when {
        parsed.on("youtu.be") -> path.singleOrNull()
        !parsed.on("youtube.com") -> null
        path == listOf("watch") -> parsed.queryParameter("v")
        path.size == 2 && path[0] in listOf("shorts", "live", "embed") -> path[1]
        else -> null
    }
    return id?.let(youtubeVideoId::matches) == true
}

fun isDirectClipUrl(url: String): Boolean = parse(url)?.let {
    listOf("youtube.com", "youtu.be", "googlevideo.com", "youtube-nocookie.com", "youtube.googleapis.com", "ytimg.com")
        .none(it::on)
} == true

enum class ClipLinkKind { YOUTUBE, DIRECT, INVALID }

/** A direct candidate is still checked for video content when it is opened. */
fun clipLinkKind(url: String): ClipLinkKind = when {
    isYouTubeVideoLink(url) -> ClipLinkKind.YOUTUBE
    parse(url)?.isHttps == true && isDirectClipUrl(url) -> ClipLinkKind.DIRECT
    else -> ClipLinkKind.INVALID
}

data class ClipSync(val seekMs: Long?, val play: Boolean)

/** Keeps a muted video subordinate to the audio clock; the final frame holds if it is shorter. */
class ClipClock {
    private var lastAudio: Long? = null
    private var lastTime = 0L
    private var wasPlaying = false
    private var wasPastEnd = false

    fun update(audioMs: Long, videoMs: Long, playing: Boolean, durationMs: Long, speed: Float, nowMs: Long): ClipSync {
        val pastEnd = durationMs > 0 && audioMs >= durationMs
        val target = audioMs.coerceIn(0, if (durationMs > 0) durationMs - 1 else Long.MAX_VALUE)
        val prior = lastAudio
        val expected = prior?.plus(if (wasPlaying) ((nowMs - lastTime) * speed).toLong() else 0)
        val jump = if (playing && wasPlaying) abs(audioMs - (expected ?: audioMs)) > 150 else prior != audioMs
        val seek = prior == null || pastEnd != wasPastEnd || (!pastEnd && (jump || wasPlaying != playing || abs(videoMs - target) > 250))
        lastAudio = audioMs
        lastTime = nowMs
        wasPlaying = playing
        wasPastEnd = pastEnd
        return ClipSync(target.takeIf { seek }, playing && !pastEnd)
    }
}