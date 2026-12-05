package dev.xvin.palimpsest.desktop

import dev.xvin.palimpsest.desktop.playback.AudioEngine
import dev.xvin.palimpsest.desktop.playback.ClipFrames
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompanionVideoTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun ffmpegDecodesDifferentFramesAfterAudioSeek() {
        assumeTrue(AudioEngine.ffmpegAvailable())
        val file = clipFixture()
        val first = ClipFrames(file.absolutePath, 0).use { it.read() }
        val later = ClipFrames(file.absolutePath, 1_000).use { it.read() }
        assertNotNull(first)
        assertNotNull(later)
        assertFalse(first!!.contentEquals(later!!))
    }

    @Test fun ffmpegDecodesDirectVideoThroughTheRelay() {
        assumeTrue(AudioEngine.ffmpegAvailable())
        val file = clipFixture()
        mockwebserver3.MockWebServer().apply { start() }.use { server ->
            server.enqueue(mockwebserver3.MockResponse.Builder().addHeader("Content-Type", "video/mp4")
                .body(okio.Buffer().write(file.readBytes())).build())
            dev.xvin.palimpsest.desktop.playback.ClipStream(server.url("/clip.mp4").toString()).use { stream ->
                val remote = ClipFrames(stream.location, 0, direct = true).use { it.read() }
                val local = ClipFrames(file.absolutePath, 0).use { it.read() }
                assertNotNull(remote)
                assertArrayEquals(local, remote)
            }
        }
    }

    private fun clipFixture(): java.io.File {
        val file = folder.newFile("clip.mp4")
        val source = ProcessBuilder(AudioEngine.ffmpeg, "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc2=s=160x90:r=20:d=2", "-c:v", "mpeg4", "-movflags", "+faststart", file.absolutePath)
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        assertEquals(0, source.waitFor())
        return file
    }

    @Test fun desktopStreamForwardsRangeWithoutPersistingBytes() {
        mockwebserver3.MockWebServer().apply { start() }.use { server ->
            server.enqueue(mockwebserver3.MockResponse.Builder().code(206).addHeader("Content-Type", "video/mp4")
                .addHeader("Content-Range", "bytes 10-12/13").body("abc").build())
            dev.xvin.palimpsest.desktop.playback.ClipStream(server.url("/clip.mp4").toString()).use { stream ->
                val connection = java.net.URI(stream.location).toURL().openConnection() as java.net.HttpURLConnection
                connection.setRequestProperty("Range", "bytes=10-")
                assertEquals(206, connection.responseCode)
                assertEquals("bytes 10-12/13", connection.getHeaderField("Content-Range"))
                assertEquals("abc", connection.inputStream.bufferedReader().use { it.readText() })
                assertEquals("bytes=10-", server.takeRequest().headers["Range"])
            }
        }
    }
}
