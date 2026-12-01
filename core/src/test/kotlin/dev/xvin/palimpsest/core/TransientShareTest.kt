package dev.xvin.palimpsest.core

import dev.xvin.palimpsest.core.audio.TransientShare
import dev.xvin.palimpsest.core.crypto.AesCtr
import dev.xvin.palimpsest.core.model.StreamInfo
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransientShareTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `complete playback cache can be shared offline in its own format`() = runBlocking {
        val audio = "fLaC1234".toByteArray()
        val shared = TransientShare.prepare(folder.root, "Artist - Track", cached = {
            it.writeBytes(audio)
            true
        }, fetch = { error("Not needed offline") })

        assertEquals("Artist - Track.flac", shared.name)
        assertArrayEquals(audio, shared.readBytes())
    }

    @Test fun `partial cache is discarded before fetching and decrypting the whole cloud audio`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val key = ByteArray(16) { it.toByte() }
            val audio = "fLaC1234567890123456789".toByteArray()
            val encrypted = AesCtr.cipherAt(key, 0).doFinal(audio)
            server.enqueue(MockResponse.Builder().code(206).addHeader("Content-Range", "bytes 0-6/${audio.size}")
                .body(Buffer().write(encrypted, 0, 7)).build())
            server.enqueue(MockResponse.Builder().code(206).addHeader("Content-Range", "bytes 7-${audio.lastIndex}/${audio.size}")
                .body(Buffer().write(encrypted, 7, encrypted.size - 7)).build())
            val info = StreamInfo(server.url("/audio").toString(), "flac", headers = mapOf("Referer" to "test"), aesCtrKey = key)
            val file = TransientShare.prepare(folder.root, "Track", cached = {
                it.writeText("fLaCpartial")
                false
            }, fetch = { TransientShare.fetch(OkHttpClient(), info, it) })

            assertEquals("Track.flac", file.name)
            assertArrayEquals(audio, file.readBytes())
            assertEquals("test", server.takeRequest().headers["Referer"])
            assertTrue(server.takeRequest().headers["Range"]!!.startsWith("bytes=7-"))
        }
    }
}
