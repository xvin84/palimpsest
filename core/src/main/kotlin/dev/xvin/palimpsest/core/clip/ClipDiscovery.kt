package dev.xvin.palimpsest.core.clip

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class ClipSearch internal constructor(val query: String) {
    val externalUrl: String get() = "https://www.youtube.com/results".toHttpUrl().newBuilder()
        .addQueryParameter("search_query", query).build().toString()
}

fun clipSearch(artist: String, title: String): ClipSearch? {
    val metadata = listOf(artist.trim(), title.trim()).filter { it.isNotEmpty() }
    if (metadata.isEmpty()) return null
    return ClipSearch(metadata.joinToString(" ") + " official music video")
}

data class ClipMatch(val url: String, val title: String, val channel: String)

sealed interface ClipSearchResult {
    data class Matches(val videos: List<ClipMatch>) : ClipSearchResult
    data object Unavailable : ClipSearchResult
}

class ClipDiscovery internal constructor(
    key: String?,
    http: OkHttpClient,
    private val endpoint: HttpUrl,
) {
    constructor(key: String?, http: OkHttpClient) : this(key, http, "https://youtube.googleapis.com/youtube/v3/search".toHttpUrl())

    private val apiKey = key?.trim()?.takeIf(keyFormat::matches)
    private val client = http.newBuilder().callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).cache(null).build()
    val configured: Boolean get() = apiKey != null

    suspend fun find(search: ClipSearch): ClipSearchResult {
        val key = apiKey ?: return ClipSearchResult.Unavailable
        val url = endpoint.newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("q", search.query)
            .addQueryParameter("maxResults", "6")
            .addQueryParameter("fields", "items(id/videoId,snippet(title,channelTitle))")
            .build()
        val call = client.newCall(Request.Builder().url(url).header("x-goog-api-key", key).build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resume(ClipSearchResult.Unavailable)

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use {
                            if (it.isSuccessful) {
                                val items = json.decodeFromString<SearchResponse>(it.body.string()).items
                                ClipSearchResult.Matches(items.mapNotNull { item ->
                                    val id = item.id?.videoId?.takeIf(youtubeVideoId::matches) ?: return@mapNotNull null
                                    val snippet = item.snippet ?: return@mapNotNull null
                                    val title = snippet.title.takeIf(String::isNotBlank) ?: return@mapNotNull null
                                    ClipMatch("https://www.youtube.com/watch?v=$id", decodeEntities(title), decodeEntities(snippet.channelTitle))
                                }.distinctBy { it.url })
                            } else ClipSearchResult.Unavailable
                        }
                    } catch (_: IOException) {
                        ClipSearchResult.Unavailable
                    } catch (_: SerializationException) {
                        ClipSearchResult.Unavailable
                    }
                    continuation.resume(result)
                }
            })
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val keyFormat = Regex("[A-Za-z0-9_-]+")
        val entity = Regex("&(amp|quot|apos|lt|gt|#(?:[0-9]+|[xX][0-9a-fA-F]+));")

        // Search snippets can return HTML escapes; render the corresponding plain text once.
        fun decodeEntities(text: String): String = entity.replace(text) { match ->
            when (val value = match.groupValues[1]) {
                "amp" -> "&"
                "quot" -> "\""
                "apos" -> "'"
                "lt" -> "<"
                "gt" -> ">"
                else -> {
                    val hex = value.startsWith("#x", ignoreCase = true)
                    value.drop(if (hex) 2 else 1).toIntOrNull(if (hex) 16 else 10)
                        ?.takeIf { it in 0x20..0x10FFFF && it !in 0xD800..0xDFFF }
                        ?.let { String(Character.toChars(it)) } ?: match.value
                }
            }
        }
    }

    @Serializable private data class SearchResponse(val items: List<Item>)
    @Serializable private data class Item(val id: VideoId? = null, val snippet: Snippet? = null)
    @Serializable private data class VideoId(val videoId: String? = null)
    @Serializable private data class Snippet(val title: String = "", val channelTitle: String = "")
}
