package dev.xvin.palimpsest.data.remote

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import dev.xvin.palimpsest.core.audio.Mp4TagWriteGuard
import dev.xvin.palimpsest.core.audio.Mp4TagWriteGuard.Layout
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.ByteBuffer

/**
 * YouTube serves audio as fragmented (DASH) MP4. Players handle it, but tag writers and some
 * older players don't. Re-muxing into a plain MP4 is lossless (no re-encoding) and quick.
 */
object Remux {
    /** Copies the audio track of [src] into a regular MP4 at [dst]. */
    fun toPlainMp4(src: File, dst: File, isCancelled: () -> Boolean = { false }) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(src.absolutePath)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            muxer = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()
            val maxSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 1 shl 20
            val buf = ByteBuffer.allocate(maxSize.coerceAtLeast(256 * 1024))
            val info = MediaCodec.BufferInfo()
            var hasAudio = false
            while (true) {
                info.size = extractor.readSampleData(buf, 0)
                if (info.size < 0) break
                if (isCancelled()) throw CancellationException("remux cancelled")
                info.offset = 0
                info.presentationTimeUs = extractor.sampleTime
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(outTrack, buf, info)
                if (info.size > 0) hasAudio = true
                extractor.advance()
            }
            if (!hasAudio) throw IOException("No audio samples in remux")
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }
}

/** Stages a download under its real extension; false means publish it without touching its tags. */
internal fun stageMp4Download(src: File, dst: File, onRemuxFailure: (Exception) -> Unit, remux: (File, File) -> Unit): Boolean {
    val layout = Mp4TagWriteGuard.inspect(src)
    if (layout == Layout.FRAGMENTED) {
        try {
            remux(src, dst)
            if (Mp4TagWriteGuard.inspect(dst) != Layout.PLAIN) throw IOException("Remux did not produce a plain MP4")
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onRemuxFailure(e)
        }
    }
    // Replace any partial remux with the original. A staging error must stop publication.
    Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
    return layout == Layout.PLAIN
}
