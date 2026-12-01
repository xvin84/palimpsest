package dev.xvin.palimpsest.desktop

import dev.xvin.palimpsest.desktop.playback.AudioEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

class AudioEngineTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun unreadableArchiveIsNotReportedAsANaturalEnd() = runBlocking {
        assumeTrue(AudioEngine.ffmpegAvailable())
        val file = folder.newFile("earlier version.mp3").apply { writeText("not an audio stream") }
        val engine = AudioEngine().apply { output = AudioEngine.Output { _, _ -> } }
        try {
            engine.play(file)
            val state = withTimeout(5_000) { engine.state.first { !it.playing && it.file == file } }
            assertFalse("ffmpeg couldn't decode this file", state.ended)
            assertTrue("show a decoder error", !state.error.isNullOrBlank())
        } finally { engine.stop() }
    }

    @Test fun archivedWavProducesAudiblePcm() = runBlocking {
        assumeTrue(AudioEngine.ffmpegAvailable())
        val file = archivedWav()
        val nonZero = AtomicBoolean()
        val engine = AudioEngine().apply { output = AudioEngine.Output { bytes, n -> if ((0 until n).any { bytes[it] != 0.toByte() }) nonZero.set(true) } }
        try {
            engine.play(file)
            withTimeout(5_000) { engine.state.first { it.file == file && it.ended } }
            assertTrue(nonZero.get())
        } finally { engine.stop() }
    }

    @Test fun seekingToTheEndOfAnArchiveIsNotADecoderError() = runBlocking {
        assumeTrue(AudioEngine.ffmpegAvailable())
        val file = archivedWav()
        val engine = AudioEngine().apply { output = AudioEngine.Output { _, _ -> } }
        try {
            engine.play(file, fromMs = 100)
            val state = withTimeout(5_000) { engine.state.first { !it.playing && it.file == file } }
            assertTrue("a valid file seeked to EOF should end normally", state.ended)
        } finally { engine.stop() }
    }

    private fun archivedWav(): File {
        val file = folder.newFile("earlier version.wav")
        val format = AudioFormat(44_100f, 16, 1, true, false)
        val frames = 4_410
        val samples = ByteArray(frames * 2) { i -> if (i % 2 == 1) (if (i / 100 % 2 == 0) 48 else -48).toByte() else 0 }
        AudioInputStream(ByteArrayInputStream(samples), format, frames.toLong()).use { AudioSystem.write(it, AudioFileFormat.Type.WAVE, file) }
        return file
    }
}