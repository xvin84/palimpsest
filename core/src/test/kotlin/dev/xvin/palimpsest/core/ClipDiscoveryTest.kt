package dev.xvin.palimpsest.core

import dev.xvin.palimpsest.core.clip.ClipDiscovery
import dev.xvin.palimpsest.core.clip.ClipSearchResult
import dev.xvin.palimpsest.core.clip.clipSearch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class ClipDiscoveryTest {
    @Test fun distinguishesPastedYouTubePagesFromDirectVideoUrls() {
        fun kind(url: String) = dev.xvin.palimpsest.core.clip.clipLinkKind(url)
        assertEquals("YOUTUBE", kind(" https://youtu.be/abcDEF_1234?t=12 ").name)
        assertEquals("YOUTUBE", kind("https://www.youtube.com/shorts/abcDEF_1234").name)
        assertEquals("YOUTUBE", kind("https://music.youtube.com/watch?v=abcDEF_1234&list=PLabc").name)
        assertEquals("INVALID", kind("https://www.youtube.com/results?search_query=track").name)
        assertEquals("DIRECT", kind("https://example.test/clip.mp4?token=3").name)
        assertEquals("INVALID", kind("https://r1.googlevideo.com/videoplayback").name)
        assertEquals("INVALID", kind("http://example.test/clip.mp4").name)
    }

    @Test fun buildsOfficialSearchFromArtistAndTitle() {
        val search = clipSearch("  AC/DC  ", "  Гроза & свет  ")!!
        val url = search.externalUrl.toHttpUrl()
        assertEquals("www.youtube.com", url.host)
        assertEquals("/results", url.encodedPath)
        assertEquals("AC/DC Гроза & свет official music video", url.queryParameter("search_query"))
    }

    @Test fun usesOnlyAvailableMetadata() {
        assertNull(clipSearch("  ", "\n"))
        assertEquals("Title official music video", clipSearch("", "Title")?.query)
    }

    @Test fun noKeyReturnsExternalFallbackWithoutNetwork() = runBlocking {
        MockWebServer().apply { start() }.use { server ->
            val result = ClipDiscovery("  ", OkHttpClient(), server.url("/search")).find(clipSearch("Artist", "Track")!!)
            assertEquals(ClipSearchResult.Unavailable, result)
            assertEquals(ClipSearchResult.Unavailable, ClipDiscovery("malformed\nkey", OkHttpClient(), server.url("/search"))
                .find(clipSearch("Artist", "Track")!!))
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun returnsVideoResultsWithCanonicalWatchLinks() = runBlocking {
        MockWebServer().apply { start() }.use { server ->
            server.enqueue(MockResponse(body = """{"items":[
                {"id":{"videoId":"abcDEF_1234"},"snippet":{"title":"A &amp; B &#39;Clip&#39;","channelTitle":"Official channel"}},
                {"id":{"playlistId":"abc"},"snippet":{"title":"Playlist"}},
                {"id":{"videoId":"bad&x=1"},"snippet":{"title":"Invalid"}},
                {"id":{"videoId":"abcDEF_1234"},"snippet":{"title":"Duplicate"}}
            ]}"""))
            val result = ClipDiscovery("test-key", OkHttpClient(), server.url("/youtube/v3/search"))
                .find(clipSearch("Artist", "Track")!!) as ClipSearchResult.Matches
            val video = result.videos.single()
            assertEquals("A & B 'Clip'", video.title)
            assertEquals("Official channel", video.channel)
            assertEquals("https://www.youtube.com/watch?v=abcDEF_1234", video.url)
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/youtube/v3/search", request.url.encodedPath)
            assertEquals("Artist Track official music video", request.url.queryParameter("q"))
            assertEquals("snippet", request.url.queryParameter("part"))
            assertEquals("video", request.url.queryParameter("type"))
            assertNull(request.url.queryParameter("key"))
            assertEquals("test-key", request.headers["x-goog-api-key"])
        }
    }

    @Test fun unavailableApiLeavesExternalSearchUsable() = runBlocking {
        MockWebServer().apply { start() }.use { server ->
            val search = clipSearch("Artist", "Track")!!
            val discovery = ClipDiscovery("test-key", OkHttpClient(), server.url("/search"))
            server.enqueue(MockResponse(code = 403))
            assertEquals(ClipSearchResult.Unavailable, discovery.find(search))
            server.enqueue(MockResponse(body = "not JSON"))
            assertEquals(ClipSearchResult.Unavailable, discovery.find(search))
            server.enqueue(MockResponse(body = """{"items":[]}"""))
            assertEquals(ClipSearchResult.Matches(emptyList()), discovery.find(search))
            assertEquals("Artist Track official music video", search.externalUrl.toHttpUrl().queryParameter("search_query"))
        }
    }
}
