package dev.xvin.palimpsest.desktop

import dev.xvin.palimpsest.core.model.Service
import dev.xvin.palimpsest.core.model.StreamInfo
import dev.xvin.palimpsest.desktop.data.AudioFilesTransfer
import dev.xvin.palimpsest.desktop.data.AudioShare
import dev.xvin.palimpsest.desktop.data.Track
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AudioShareTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun clipboardGetsFilesRatherThanPathsAsPlainText() {
        val files = listOf(temp.newFile("a song.flac"), temp.newFile("другой.mp3"))
        val clipboard = Clipboard("test")
        clipboard.setContents(AudioFilesTransfer(files), null)
        assertEquals(files, clipboard.getData(DataFlavor.javaFileListFlavor))
        assertFalse(clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor))
        val uriList = DataFlavor("text/uri-list;class=java.lang.String")
        assertEquals(files.joinToString("\r\n", postfix = "\r\n") { it.toURI().toASCIIString() }, clipboard.getData(uriList))
    }

    @Test fun exportKeepsOriginalAndDoesNotOverwriteSameNamedFile() = runBlocking {
        val source = temp.newFile("song.flac").apply { writeText("original") }
        val folder = temp.newFolder().apply { resolve("song.flac").writeText("existing") }
        val staging = temp.newFolder()
        val share = AudioShare(staging, OkHttpClient()) { error("Local audio must not resolve a stream") }
        val local = Track("song", path = source.path, artist = "Someone", title = "Song")
        share.withFiles(listOf(local)) { files ->
            assertEquals(source, files.single())
            assertEquals("song (2).flac", share.exportCopies(files, folder).single().name)
            false
        }
        assertEquals("existing", folder.resolve("song.flac").readText())
        assertEquals("original", folder.resolve("song (2).flac").readText())
        assertEquals("original", source.readText())
        assertTrue(staging.listFiles()!!.isEmpty())
    }

    @Test fun completeCachedAudioWorksOfflineWithoutExposingPlaybackCache() = runBlocking {
        val cached = temp.newFile("YANDEX_42.flac").apply { writeText("cached audio") }
        val staging = temp.newFolder()
        val track = Track("YANDEX:42", artist = "Someone", title = "Song", service = Service.YANDEX, remoteId = "42")
        val share = AudioShare(staging, OkHttpClient(), cached = { cached }) { error("Cached audio must work offline") }
        share.withFiles(listOf(track)) { files ->
            val file = files.single()
            assertNotEquals(cached, file)
            assertEquals("Someone - Song.flac", file.name)
            assertEquals("cached audio", file.readText())
            false
        }
        assertEquals("cached audio", cached.readText())
    }

    @Test fun uncachedCloudAudioIsDecryptedForSharingAndRemovedAfterUse() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val source = "audio bytes".encodeToByteArray()
            val key = ByteArray(16) { it.toByte() }
            val encrypted = Cipher.getInstance("AES/CTR/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ByteArray(16)))
            }.doFinal(source)
            server.enqueue(MockResponse.Builder().body(Buffer().write(encrypted)).build())
            val track = Track("YANDEX:42", artist = "Someone", title = "One/Two", service = Service.YANDEX, remoteId = "42")
            val root = temp.newFolder()
            val share = AudioShare(root, OkHttpClient()) {
                assertEquals(track, it)
                StreamInfo(server.url("/audio").toString(), "flac", headers = mapOf("X-Signed" to "ok"), aesCtrKey = key)
            }
            share.withFiles(listOf(track)) { files ->
                val file = files.single()
                assertTrue(file.toPath().startsWith(root.toPath()))
                assertEquals("Someone - One_Two.flac", file.name)
                assertArrayEquals(source, file.readBytes())
                false
            }
            assertEquals("ok", server.takeRequest().headers["X-Signed"])
            assertTrue(root.listFiles()!!.isEmpty())
        }
    }
}
