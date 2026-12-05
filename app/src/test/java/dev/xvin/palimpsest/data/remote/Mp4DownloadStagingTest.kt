package dev.xvin.palimpsest.data.remote

import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

class Mp4DownloadStagingTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun failedRemuxStagesOriginalBytesInsteadOfPartialOutput() {
        val original = input("moof", "mdat")
        val bytes = original.readBytes()
        val staged = File(folder.root, ".download.m4a")
        var failure: Exception? = null
        val canTag = stageMp4Download(original, staged, { failure = it }) { _, output ->
            output.writeText("partial remux")
            throw IOException("unsupported codec")
        }
        assertFalse(canTag)
        assertEquals("unsupported codec", failure?.message)
        assertArrayEquals(bytes, staged.readBytes())
    }

    @Test fun unverifiedRemuxOutputDoesNotReplaceOriginal() {
        val original = input("moof", "mdat")
        val bytes = original.readBytes()
        val staged = File(folder.root, ".download.mp4")
        assertFalse(stageMp4Download(original, staged, {}) { _, output -> output.writeText("truncated output") })
        assertArrayEquals(bytes, staged.readBytes())
    }

    @Test fun validRemuxLeavesOriginalAloneUntilCleanup() {
        val original = input("moof", "mdat")
        val bytes = original.readBytes()
        val staged = File(folder.root, ".download.m4a")
        assertTrue(stageMp4Download(original, staged, { throw AssertionError(it) }) { _, output ->
            writeBoxes(output, "moov", "mdat")
        })
        assertArrayEquals(bytes, original.readBytes())
        assertTrue(staged.isFile)
    }

    @Test fun cancellationPropagatesWithoutMovingOriginal() {
        val original = input("moof", "mdat")
        val staged = File(folder.root, ".download.m4a")
        assertThrows(CancellationException::class.java) {
            stageMp4Download(original, staged, { throw AssertionError(it) }) { _, _ -> throw CancellationException() }
        }
        assertTrue(original.isFile)
        assertFalse(staged.exists())
    }

    private fun input(vararg types: String) = File(folder.root, ".download.part").also { writeBoxes(it, *types) }

    private fun writeBoxes(file: File, vararg types: String) {
        DataOutputStream(file.outputStream()).use { out ->
            for (type in types) {
                out.writeInt(8)
                out.writeBytes(type)
            }
        }
    }
}
