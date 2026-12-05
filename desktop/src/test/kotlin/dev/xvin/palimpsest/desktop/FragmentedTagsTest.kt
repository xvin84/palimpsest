package dev.xvin.palimpsest.desktop

import dev.xvin.palimpsest.desktop.data.Tags
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class FragmentedTagsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun downloadTaggingPreservesFragmentedAudio() {
        val file = tone("download.m4a", "frag_keyframe+empty_moov")
        val original = file.readBytes()
        val pcm = decode(file)
        assertTrue(pcm.any { it != 0.toByte() })

        Tags.write(file, "Long tag ".repeat(512), "Test", null, null, null, null, null, null)
        assertArrayEquals("Decoded PCM changed after tagging", pcm, decode(file))
        assertArrayEquals("Fragmented input was modified", original, file.readBytes())
    }

    private fun tone(name: String, flags: String): File {
        assumeTrue("ffmpeg is required for the tag regression", try {
            ProcessBuilder("ffmpeg", "-version").redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectErrorStream(true).start().waitFor(10, TimeUnit.SECONDS)
        } catch (_: IOException) { false })
        return File(folder.root, name).also { file ->
            ffmpeg("-f", "lavfi", "-i", "sine=frequency=997:duration=1", "-c:a", "aac", "-movflags", flags, file.path)
        }
    }

    private fun decode(file: File): ByteArray = File(folder.root, "decoded.pcm").let { pcm ->
        ffmpeg("-i", file.path, "-map", "0:a:0", "-f", "s16le", pcm.path)
        pcm.readBytes()
    }

    private fun ffmpeg(vararg args: String) {
        val stderr = File(folder.root, "ffmpeg.log")
        val process = ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-xerror", "-y", *args)
            .redirectError(stderr).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            fail("ffmpeg timed out")
        }
        assertEquals(stderr.readText(), 0, process.exitValue())
    }
}
