package dev.xvin.palimpsest.core.audio

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** jaudiotagger can move a fragment without updating its absolute sample offsets. */
object Mp4TagWriteGuard {
    enum class Layout { PLAIN, FRAGMENTED, UNVERIFIED }

    fun appliesTo(extension: String) = extension.equals("m4a", ignoreCase = true) || extension.equals("mp4", ignoreCase = true)

    /** Scans top-level boxes by seeking past payloads, even for large media files. */
    fun inspect(file: File): Layout = try {
        RandomAccessFile(file, "r").use { input ->
            val length = input.length()
            var pos = 0L
            var moov = false
            var mdat = false
            while (pos < length) {
                val remaining = length - pos
                if (remaining < 8) return Layout.UNVERIFIED
                input.seek(pos)
                val size32 = input.readInt().toLong() and 0xffffffffL
                val type = input.readInt()
                var header = 8L
                val size = when (size32) {
                    0L -> remaining
                    1L -> {
                        header += 8
                        if (remaining < header) return Layout.UNVERIFIED
                        input.readLong()
                    }
                    else -> size32
                }
                if (type == 0x75756964) header += 16 // uuid includes a user type in its header
                if (size < header || size > remaining) return Layout.UNVERIFIED
                when (type) {
                    0x6d6f6f66 -> return Layout.FRAGMENTED // moof
                    0x6d6f6f76 -> moov = true // moov
                    0x6d646174 -> mdat = true // mdat
                }
                pos += size
            }
            if (moov && mdat) Layout.PLAIN else Layout.UNVERIFIED
        }
    } catch (_: IOException) {
        Layout.UNVERIFIED
    } catch (_: SecurityException) {
        Layout.UNVERIFIED
    }

    fun requireSafe(file: File) {
        if (!appliesTo(file.extension)) return
        val layout = inspect(file)
        if (layout != Layout.PLAIN) throw Mp4TagWriteBlocked(layout)
    }
}

class Mp4TagWriteBlocked(val layout: Mp4TagWriteGuard.Layout) : IOException(
    if (layout == Mp4TagWriteGuard.Layout.FRAGMENTED) "Tags cannot be written safely to fragmented MP4/M4A files."
    else "Tags cannot be written because the MP4/M4A file structure could not be verified.",
)
