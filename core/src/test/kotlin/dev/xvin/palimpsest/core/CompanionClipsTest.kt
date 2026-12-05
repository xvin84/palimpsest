package dev.xvin.palimpsest.core

import dev.xvin.palimpsest.core.clip.CompanionClips
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompanionClipsTest {
    @Test fun explicitDownloadPublishesOfflineCopyOnlyAfterSuccess() = kotlinx.coroutines.runBlocking {
        mockwebserver3.MockWebServer().apply { start() }.use { server ->
            val clips = CompanionClips(folder.root)
            clips.attachDirect("1", server.url("/clip.mp4").toString())
            val source = clips.entries.value.getValue("1").source!!
            assertNull(clips.cachedFile("1", source))
            server.enqueue(mockwebserver3.MockResponse.Builder().addHeader("Content-Type", "text/html").body("page").build())
            assertTrue(runCatching { clips.download("1", source) }.isFailure)
            assertNull(clips.cachedFile("1", source))
            server.enqueue(mockwebserver3.MockResponse.Builder().addHeader("Content-Type", "video/mp4").body("example media bytes").build())
            clips.download("1", source)
            assertEquals("example media bytes", CompanionClips(folder.root).cachedFile("1", source)?.readText())
            clips.removeSource("1")
            assertNull(clips.cachedFile("1", source))
        }
    }

    @Test fun redirectsToYouTubeAreRejected() = kotlinx.coroutines.runBlocking<Unit> {
        mockwebserver3.MockWebServer().apply { start() }.use { server ->
            val clips = CompanionClips(folder.root)
            clips.attachDirect("1", server.url("/clip.mp4").toString())
            server.enqueue(mockwebserver3.MockResponse.Builder().code(302).addHeader("Location", "https://r1.googlevideo.com/videoplayback").build())
            assertTrue(runCatching { clips.download("1", clips.entries.value.getValue("1").source!!) }
                .exceptionOrNull()?.message.orEmpty().contains("clip URL"))
        }
    }

    @Test fun audioClockControlsVideoSeekAndClampsShortClip() {
        val sync = dev.xvin.palimpsest.core.clip.ClipClock()
        assertEquals(2_000L, sync.update(2_000, 0, true, 10_000, 1f, 0).seekMs)
        assertNull(sync.update(2_100, 2_080, true, 10_000, 1f, 100).seekMs)
        val paused = sync.update(2_100, 2_140, false, 10_000, 1f, 200)
        assertFalse(paused.play)
        assertEquals(2_100L, paused.seekMs)
        assertEquals(800L, sync.update(800, 2_100, false, 10_000, 1f, 300).seekMs)
        val ended = sync.update(12_000, 800, true, 10_000, 1f, 400)
        assertFalse(ended.play)
        assertEquals(9_999L, ended.seekMs)
    }

    @get:Rule val folder = TemporaryFolder()

    @Test fun apiSelectedLinkExpiresWithoutRemovingManualLinkOrSyncedVideo() {
        val root = folder.root
        val initial = 1_000L
        val clips = CompanionClips(root, now = { initial })
        val url = "https://www.youtube.com/watch?v=abcDEF_1234"
        clips.attachLocal("1", "clip.mp4")
        clips.setDiscoveredYouTube("1", url)
        clips.setYouTube("2", url)
        val expiry = initial + java.time.Duration.ofDays(30).toMillis()
        assertEquals(url, CompanionClips(root, now = { expiry - 1 }).entries.value["1"]?.youTube)
        val expired = CompanionClips(root, now = { expiry })
        assertNull(expired.entries.value["1"]?.youTube)
        assertEquals("clip.mp4", expired.entries.value["1"]?.source?.location)
        assertEquals(url, expired.entries.value["2"]?.youTube)
        assertNull(CompanionClips(root, now = { initial }).entries.value["1"]?.youTube)
    }

    @Test fun savesIndependentSourcesAcrossRestart() {
        val root = folder.root
        val clips = CompanionClips(root)
        clips.attachLocal("1", "content://documents/video/5")
        clips.setYouTube("1", "https://youtu.be/abcdef01234")
        clips.attachDirect("2", "https://example.org/clip.mp4?token=abc")
        val reopened = CompanionClips(root)
        assertEquals("content://documents/video/5", reopened.entries.value["1"]?.source?.location)
        assertEquals("https://youtu.be/abcdef01234", reopened.entries.value["1"]?.youTube)
        assertEquals("https://example.org/clip.mp4?token=abc", reopened.entries.value["2"]?.source?.location)
        reopened.removeSource("1")
        assertNull(CompanionClips(root).entries.value["1"]?.source)
        assertNotNull(CompanionClips(root).entries.value["1"]?.youTube)
    }

    @Test fun youtubeHostsCannotBeAttachedAsDirectMedia() {
        val clips = CompanionClips(folder.root)
        for (link in listOf("https://music.youtube.com/watch?v=abc", "https://youtu.be/abc",
            "https://r1.googlevideo.com/videoplayback", "https://www.youtube-nocookie.com/embed/abc",
            "file:///tmp/clip.mp4", "https://name:password@example.org/video.mp4")) {
            assertThrows(link, IllegalArgumentException::class.java) { clips.attachDirect("1", link) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            clips.setYouTube("1", "https://youtube.com.example.org/watch?v=abc")
        }
    }
}
