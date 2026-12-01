package dev.xvin.palimpsest.desktop.data

import dev.xvin.palimpsest.core.audio.TransientShare
import dev.xvin.palimpsest.core.library.FileNames
import dev.xvin.palimpsest.core.model.StreamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.time.Duration

/** Audio attachments are independent of library downloads and the playback cache. */
internal class AudioShare(
    private val root: File,
    private val http: OkHttpClient,
    private val cached: (Track) -> File? = { null },
    private val resolve: suspend (Track) -> StreamInfo,
) {
    /** [useFiles] returns true if a recipient (e.g. the clipboard) may open the files later. */
    suspend fun withFiles(tracks: List<Track>, useFiles: suspend (List<File>) -> Boolean) {
        var staging: File? = null
        var retain = false
        try {
            val files = withContext(Dispatchers.IO) {
                pruneExpired()
                tracks.map { track ->
                    track.path?.let(::File)?.takeIf(File::isFile) ?: run {
                        val dir = staging ?: Files.createTempDirectory(Files.createDirectories(root.toPath()), "share-").toFile()
                            .also { staging = it }
                        val part = File(dir, "audio.part")
                        val ext = copyCached(track, part) ?: TransientShare.fetch(http, resolve(track), part)
                        if (part.length() == 0L) throw IOException("Empty audio file")
                        val name = FileNames.sanitize("${track.artist} - ${track.title}").take(60) + ".$ext"
                        Files.move(part.toPath(), FileOps.freeName(dir, name).toPath()).toFile()
                    }
                }.also { staging?.setLastModified(System.currentTimeMillis()) }
            }
            retain = useFiles(files)
        } finally {
            if (!retain) withContext(NonCancellable + Dispatchers.IO) { staging?.let(::removeStaging) }
        }
    }

    suspend fun exportCopies(files: List<File>, folder: File): List<File> = withContext(Dispatchers.IO) {
        val copies = mutableListOf<File>()
        val context = currentCoroutineContext()
        try {
            for (file in files) {
                context.ensureActive()
                val target = FileOps.freeName(folder, file.name)
                // Claim the name before writing so even a concurrent export can't overwrite a file.
                Files.newOutputStream(target.toPath(), CREATE_NEW, WRITE).use { out ->
                    copies += target
                    file.inputStream().use { input -> copy(input, out) }
                }
            }
            copies
        } catch (e: Throwable) {
            copies.forEach(File::delete)
            throw e
        }
    }

    fun pruneExpired() {
        val cutoff = System.currentTimeMillis() - Duration.ofDays(1).toMillis()
        root.listFiles()?.filter { it.name.startsWith("share-") && Files.isDirectory(it.toPath(), NOFOLLOW_LINKS) && it.lastModified() < cutoff }
            ?.forEach(::removeStaging)
    }

    private fun removeStaging(dir: File) {
        // Share directories are flat; don't follow anything added to them from outside.
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }

    private suspend fun copyCached(track: Track, part: File): String? {
        val source = cached(track)?.takeIf { it.isFile && it.length() > 0 } ?: return null
        val ext = source.extension.lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: return null
        return try {
            source.inputStream().use { input -> part.outputStream().use { out -> copy(input, out) } }
            ext
        } catch (_: IOException) {
            // Playback cache eviction can race a share. A miss just means fetching the stream.
            part.delete()
            null
        }
    }

    private suspend fun copy(input: InputStream, out: OutputStream) {
        val context = currentCoroutineContext()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            context.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            out.write(buffer, 0, count)
        }
    }
}
