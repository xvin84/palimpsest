package dev.xvin.palimpsest.desktop.data

import dev.xvin.palimpsest.core.lyrics.GeniusLyrics
import dev.xvin.palimpsest.core.lyrics.LrcLibClient
import dev.xvin.palimpsest.core.lyrics.NetEaseLyrics
import dev.xvin.palimpsest.core.model.MusicProvider
import dev.xvin.palimpsest.core.model.Service
import dev.xvin.palimpsest.core.newpipe.NewPipeProvider
import dev.xvin.palimpsest.core.translate.Translator
import dev.xvin.palimpsest.core.yandex.YandexAuth
import dev.xvin.palimpsest.core.yandex.YandexMusicProvider
import dev.xvin.palimpsest.core.youtube.YouTubeProvider
import dev.xvin.palimpsest.desktop.playback.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

/** Everything long-lived, created once (the desktop twin of the Android AppGraph). */
class Graph {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore()
    val library = LibraryStore(settings)
    val history = HistoryStore()
    val playlists = PlaylistStore()
    val companionClips by lazy { dev.xvin.palimpsest.core.clip.CompanionClips(File(Paths.config, "companion-clips")) }
    val clipDiscovery by lazy {
        dev.xvin.palimpsest.core.clip.ClipDiscovery(System.getenv("PALIMPSEST_YOUTUBE_DATA_API_KEY"), http)
    }

    /** The proxy only for hosts that are often blocked (YouTube, Spotify, Bandcamp, cover databases). */
    private val proxySelector = object : ProxySelector() {
        private val hosts = listOf(
            "youtube.com", "googlevideo.com", "ytimg.com", "youtu.be", "ggpht.com", "googleapis.com", "googleusercontent.com",
            "spotify.com", "scdn.co", "spotifycdn.com", "musicbrainz.org", "coverartarchive.org", "archive.org", "bandcamp.com", "bcbits.com", "soundcloud.com", "sndcdn.com", "soundcloud.cloud", "radio-browser.info",
        )
        override fun select(uri: URI?): List<Proxy> {
            val proxy = settings.value.proxy
            val host = uri?.host.orEmpty()
            if (proxy.isNullOrBlank() || hosts.none { host == it || host.endsWith(".$it") }) return listOf(Proxy.NO_PROXY)
            val (h, p) = proxy.removePrefix("http://").removePrefix("socks://").split(':').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 1080) }
            val type = if (proxy.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP
            return listOf(Proxy(type, InetSocketAddress.createUnresolved(h, p)))
        }
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    val http: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(proxySelector)
        .dns { host -> okhttp3.Dns.SYSTEM.lookup(host).sortedBy { it is java.net.Inet6Address } }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val yandexAuth = YandexAuth(http)
    val yandex = YandexMusicProvider({ settings.value.yandexToken }, http)
    val youtube by lazy { YouTubeProvider(http) }
    val bandcamp by lazy { NewPipeProvider.bandcamp(http) }
    val soundcloud by lazy { NewPipeProvider.soundcloud(http) }

    fun provider(s: Service): MusicProvider? = when (s) {
        Service.YANDEX -> yandex
        Service.YOUTUBE -> youtube
        Service.BANDCAMP -> bandcamp
        Service.SOUNDCLOUD -> soundcloud
        else -> null
    }

    val lrclib = LrcLibClient(http)
    val autoEq = dev.xvin.palimpsest.core.dsp.AutoEqCatalog(http)
    val netEase = NetEaseLyrics(http)
    val genius = GeniusLyrics(http)
    val translator = Translator(http)
    val covers = Covers(this)
    val lyrics = LyricsService(this)
    val downloads = Downloads(this)
    val flacUpgrade by lazy { FlacUpgrade(this) }
    val player = Player(this)
    internal val audioShare = AudioShare(File(Paths.cache, "audio-share"), http, player::cachedAudioFile) { track ->
        val id = track.remoteId ?: throw IOException("No audio file")
        val provider = provider(track.service) ?: throw IOException("No audio provider")
        provider.resolveStream(id, settings.value.quality, forDownload = true)
    }
    val preview = PlaylistPreview(this)
    val videos by lazy { dev.xvin.palimpsest.desktop.render.VideoRenders(this) }
    val handoff = HandoffDesk(this)
    val radioBrowser = dev.xvin.palimpsest.core.radio.RadioBrowser(http)
    val lanSync = LanSyncServer(this).also { if (settings.value.lanSync) it.setEnabled(true) }

    init {
        scope.launch(Dispatchers.IO) { audioShare.pruneExpired() }
        library.onFilled = { t -> player.replaced(mapOf(t.id to t)) }
        fillInServiceTracks()
        // Likes from the Yandex account at start and every three hours, like the phone does — they
        // used to come only with the «Sync likes» button, so a like made on the phone never showed here.
        scope.launch {
            while (true) {
                if (yandex.isReady) runCatching { library.syncLikes(Service.YANDEX, yandex.likedTracks()) }
                kotlinx.coroutines.delay(3 * 3_600_000L)
            }
        }
        // A like or a playlist edit here: the phone is asked to sync a few seconds later.
        scope.launch {
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            kotlinx.coroutines.flow.combine(library.liked, playlists.lists) { _, _ -> Unit }
                .drop(1)
                .debounce(4_000)
                .collect { lanSync.nudgePhone() }
        }
    }

    /**
     * Covers, albums and years for Yandex tracks that came without them (a phone sync sends only
     * the title and artist), in batches, when signed in. Run at start and after a sync.
     */
    fun fillInServiceTracks() {
        scope.launch {
            if (!yandex.isReady) return@launch
            val bare = library.bare(Service.YANDEX)
            for (chunk in bare.chunked(200)) {
                val got = runCatching { yandex.tracksByIds(chunk.mapNotNull { it.remoteId }) }.getOrNull() ?: return@launch
                // The queue holds its own copies of the tracks: they get the cover too.
                player.replaced(library.fillIn(got).associateBy { it.id })
            }
        }
    }
}
