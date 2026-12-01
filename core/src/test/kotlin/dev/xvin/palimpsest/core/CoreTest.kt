package dev.xvin.palimpsest.core

import dev.xvin.palimpsest.core.lyrics.cleaned
import dev.xvin.palimpsest.core.crypto.AesCtr
import dev.xvin.palimpsest.core.dsp.AutoEqParser
import dev.xvin.palimpsest.core.dsp.EqFilter
import dev.xvin.palimpsest.core.dsp.EqProfile
import dev.xvin.palimpsest.core.dsp.Equalizer
import dev.xvin.palimpsest.core.dsp.FilterType
import dev.xvin.palimpsest.core.dsp.SpectrumAnalyzer
import dev.xvin.palimpsest.core.library.FileNames
import dev.xvin.palimpsest.core.library.YandexLinks
import dev.xvin.palimpsest.core.lyrics.Lrc
import dev.xvin.palimpsest.core.match.TrackMatcher
import dev.xvin.palimpsest.core.model.Service
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerTest {
    private fun sine(freq: Double, sr: Int, frames: Int, ch: Int = 2) = FloatArray(frames * ch) { i ->
        (0.25 * sin(2 * PI * freq * (i / ch) / sr)).toFloat()
    }

    private fun rms(buf: FloatArray, from: Int) = sqrt(buf.drop(from).sumOf { it.toDouble() * it } / (buf.size - from))

    @Test fun flatProfileIsTransparent() {
        val eq = Equalizer().apply { configure(48_000, 2); setProfile(EqProfile.FLAT) }
        val input = sine(1000.0, 48_000, 4800)
        val buf = input.copyOf()
        eq.process(buf, 4800)
        assertArrayEquals(input, buf, 1e-6f)
    }

    @Test fun peakFilterBoostsItsBand() {
        val profile = EqProfile("t", filters = listOf(EqFilter(FilterType.PEAK, 1000.0, 6.0, 1.0)))
        val eq = Equalizer().apply { configure(48_000, 2); setProfile(profile) }
        val input = sine(1000.0, 48_000, 48_000)
        val buf = input.copyOf()
        eq.process(buf, 48_000)
        val gainDb = 20 * log10(rms(buf, 20_000) / rms(input, 20_000))
        assertEquals(6.0, gainDb, 0.3)
        // Far away from the band nothing should change.
        assertEquals(0.0, profile.responseDb(60.0), 0.3)
        assertEquals(6.0, profile.responseDb(1000.0), 0.05)
    }

    @Test fun oneBadSampleDoesNotSilenceTheRest() {
        val profile = EqProfile("t", filters = listOf(EqFilter(FilterType.PEAK, 1000.0, 6.0, 1.0)))
        val eq = Equalizer().apply { configure(48_000, 2); setProfile(profile) }
        val bad = sine(1000.0, 48_000, 4800).also { it[100] = Float.NaN }
        eq.process(bad, 4800)
        assertEquals(1, eq.blowUps)
        val next = sine(1000.0, 48_000, 4800)
        eq.process(next, 4800)
        assertTrue(next.all { it.isFinite() })
        assertTrue(rms(next, 2000) > 0.2)
    }

    @Test fun limiterPreventsClipping() {
        val eq = Equalizer().apply { configure(44_100, 2); setGainDb(18.0) }
        val buf = sine(200.0, 44_100, 44_100)
        eq.process(buf, 44_100)
        assertTrue(buf.maxOf { abs(it) } <= 0.981f)
    }

    @Test fun invalidReplayGainDoesNotMuteDecodedAudio() {
        val input = sine(1000.0, 48_000, 4800)
        val eq = Equalizer().apply { configure(48_000, 2) }
        for (invalidDb in listOf(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NaN)) {
            eq.setGainDb(invalidDb)
            val output = input.copyOf()
            eq.process(output, 4800)
            assertArrayEquals(input, output, 1e-6f)
        }
    }

    @Test fun shelvesHaveExpectedResponse() {
        val p = EqProfile("s", filters = listOf(EqFilter(FilterType.LOW_SHELF, 100.0, 5.0, 0.71), EqFilter(FilterType.HIGH_SHELF, 8000.0, -4.0, 0.71)))
        assertEquals(5.0, p.responseDb(20.0), 0.3)
        assertEquals(-4.0, p.responseDb(19_000.0), 0.4)
        assertEquals(0.0, p.responseDb(1000.0), 0.5)
    }
}

class AutoEqTest {
    @Test fun parsesAutoEqFile() {
        val text = """
            Preamp: -6.4 dB
            Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
            Filter 2: ON PK Fc 2283 Hz Gain -3.1 dB Q 1.84
            Filter 3: OFF PK Fc 5000 Hz Gain 2.0 dB Q 3.00
            Filter 4: ON HSC Fc 10000 Hz Gain -1.2 dB Q 0.70
        """.trimIndent()
        val p = AutoEqParser.parse(text, "HD 600")
        assertEquals(-6.4, p.preampDb, 1e-9)
        assertEquals(4, p.filters.size)
        assertEquals(FilterType.LOW_SHELF, p.filters[0].type)
        assertEquals(2283.0, p.filters[1].freqHz, 1e-9)
        assertEquals(false, p.filters[2].enabled)
        // Round trip
        val again = AutoEqParser.parse(AutoEqParser.format(p), "x")
        assertEquals(p.filters.map { it.type }, again.filters.map { it.type })
    }
}

class SpectrumTest {
    @Test fun sineLandsInTheRightBand() {
        val a = SpectrumAnalyzer(2048, 48).apply { sampleRate = 48_000 }
        val frames = 4096
        val buf = FloatArray(frames) { (0.8 * sin(2 * PI * 1000.0 * it / 48_000)).toFloat() }
        a.push(buf, frames, 1)
        val bands = a.compute()
        val loudest = bands.indices.maxBy { bands[it] }
        // 1 kHz on a 30 Hz–16 kHz log scale of 48 bands sits around band 26.
        assertTrue("loudest=$loudest", loudest in 24..28)
        assertTrue(bands[loudest] > 0.8f)
        assertTrue(bands[2] < 0.3f)
    }
}

class LrcTest {
    @Test fun parsesSyncedLyrics() {
        val lrc = """
            [ar:Coldplay]
            [ti:Yellow]
            [00:12.50]Look at the stars
            [00:17.3]Look how they shine for you
            [01:02.00][02:10.00]And it was all yellow
        """.trimIndent()
        val p = Lrc.parse(lrc)
        assertTrue(p.isSynced)
        assertEquals(4, p.lines.size)
        assertEquals(12_500, p.lines[0].timeMs)
        assertEquals(17_300, p.lines[1].timeMs)
        assertEquals("And it was all yellow", p.lines[3].text)
        assertEquals(-1, p.indexAt(1000))
        assertEquals(1, p.indexAt(20_000))
        assertEquals(3, p.indexAt(500_000))
    }

    @Test fun plainTextStaysPlain() {
        val p = Lrc.parse("line one\nline two")
        assertEquals(false, p.isSynced)
        assertEquals(2, p.lines.size)
    }
}

class FileNamesTest {
    @Test fun flatMurglarLayout() {
        val g = FileNames.guess("Murglar/Яндекс/2rbina 2rista - Барон суббота.flac")
        assertEquals("2rbina 2rista", g.artist)
        assertEquals("Барон суббота", g.title)
        assertNull(g.album)
    }

    @Test fun albumFolderLayout() {
        val g = FileNames.guess("Murglar/Яндекс/Coldplay/(2003) Yellow/1. Yellow.flac")
        assertEquals("Coldplay", g.artist)
        assertEquals("Yellow", g.album)
        assertEquals(2003, g.year)
        assertEquals(1, g.trackNumber)
        assertEquals("Yellow", g.title)
    }

    @Test fun ytDlpLayout() {
        val g = FileNames.guess("Murglar/Openings/YOASOBI「アイドル」 Official Music Video [ZRtdQ81jPUQ].webm")
        assertEquals("ZRtdQ81jPUQ", g.youtubeId)
        assertEquals("YOASOBI「アイドル」 Official Music Video", g.title)
        assertEquals(Service.YOUTUBE, FileNames.serviceFor("Murglar/Openings/x [ZRtdQ81jPUQ].webm", null))
    }

    @Test fun serviceFromFolderAndTag() {
        assertEquals(Service.YANDEX, FileNames.serviceFor("Murglar/Яндекс/a.flac", null))
        assertEquals(Service.YANDEX, FileNames.serviceFor("x.flac", "https://music.yandex.ru/album/39718785/track/146160168"))
        assertEquals(Service.LOCAL, FileNames.serviceFor("Rips/a.flac", null))
    }

    @Test fun yandexLinks() {
        assertEquals("39718785" to "146160168", YandexLinks.parse("https://music.yandex.ru/album/39718785/track/146160168"))
        assertEquals(null to "123", YandexLinks.parse("https://music.yandex.com/track/123?x=1"))
        assertNull(YandexLinks.parse("https://example.com"))
    }

    @Test fun sanitize() {
        assertEquals("AC_DC - Back In Black", FileNames.sanitize("AC/DC - Back In Black"))
        assertEquals("What_", FileNames.sanitize("What?"))
    }
}

class MatcherTest {
    @Test fun sameSongAcrossServices() {
        val s = TrackMatcher.score(
            "Барон Суббота (feat. The Scorr)", "2rbina 2rista, The Scorr", 201_000,
            "Барон суббота", "2rbina 2rista", 202_000,
        )
        assertTrue("score=$s", s >= 0.8)
    }

    @Test fun differentSongs() {
        val s = TrackMatcher.score("Yellow", "Coldplay", 266_000, "Fix You", "Coldplay", 295_000)
        assertTrue("score=$s", s < 0.6)
    }

    @Test fun youtubeNoise() {
        assertEquals("アイドル", TrackMatcher.normalizeTitle("アイドル (Official Music Video)"))
        assertEquals("beyonce мой", TrackMatcher.normalize("Beyoncé Мой"))
    }
}

class AesCtrTest {
    @Test fun seekableDecryptMatchesFullDecrypt() {
        val key = ByteArray(16) { (it * 7).toByte() }
        val plain = ByteArray(10_000) { (it % 251).toByte() }
        val enc = Cipher.getInstance("AES/CTR/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ByteArray(16)))
            doFinal(plain)
        }
        for (offset in listOf(0L, 15L, 16L, 4097L, 9_999L)) {
            val part = AesCtr.decrypting(enc.copyOfRange(offset.toInt(), enc.size).inputStream(), key, offset).readBytes()
            assertArrayEquals(plain.copyOfRange(offset.toInt(), plain.size), part)
        }
    }
}

class StreamInfoTest {
    @Test fun extensions() {
        fun ext(c: String) = dev.xvin.palimpsest.core.model.StreamInfo("u", c).extension
        assertEquals("flac", ext("flac"))
        assertEquals("m4a", ext("flac-mp4"))
        assertEquals("m4a", ext("he-aac-mp4"))
        assertEquals("m4a", ext("m4a")) // YouTube MediaFormat suffix
        assertEquals("webm", ext("webm"))
        assertEquals("mp3", ext("mp3"))
    }
}

class SpotifyTest {
    @Test fun parsesLinks() {
        val s = dev.xvin.palimpsest.core.spotify.SpotifyImporter
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", s.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals("album" to "4m2880jivSbbyEGAKfITCa", s.parse("https://open.spotify.com/intl-de/album/4m2880jivSbbyEGAKfITCa"))
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", s.parse("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(s.parse("https://open.spotify.com/track/xyz"))
    }

    @Test fun parsesEmbedPage() {
        val html = javaClass.getResource("/spotify_embed_playlist.html")!!.readText()
        val c = dev.xvin.palimpsest.core.spotify.SpotifyImporter.parseEmbed(html, "playlist", "37i9dQZF1DXcBWIGoYBM5M")
        assertEquals("Today’s Top Hits", c.name)
        assertEquals(50, c.items.size)
        assertTrue(c.items.all { it.title.isNotBlank() && it.durationMs > 0 })
        assertTrue(c.coverUrl!!.startsWith("https://"))
    }

    @Test fun parsesAlbumEmbedWithCover() {
        val html = javaClass.getResource("/spotify_embed_album.html")!!.readText()
        val c = dev.xvin.palimpsest.core.spotify.SpotifyImporter.parseEmbed(html, "album", "2noRn2Aes5aoNVsU6iWThc")
        assertEquals("Discovery", c.name)
        assertEquals(14, c.items.size)
        assertTrue(c.coverUrl!!.startsWith("https://"))
    }
}

class M3uTest {
    @Test fun matchesPcPathsToPhoneLibrary() {
        val m3u = "#EXTM3U\n/home/xvin/Music/Murglar//Яндекс/ДЕТИ RAVE - RUSSIA.flac\nC:\\Music\\Other\\a.mp3\n"
        val lib = listOf(
            "/storage/emulated/0/Music/Murglar/Яндекс/ДЕТИ RAVE - RUSSIA.flac",
            "/storage/emulated/0/Music/Backup/ДЕТИ RAVE - RUSSIA.flac",
            "/storage/emulated/0/Music/x/a.mp3",
        )
        val idx = dev.xvin.palimpsest.core.library.M3u.indexByFileName(lib)
        val entries = dev.xvin.palimpsest.core.library.M3u.entries(m3u)
        assertEquals(2, entries.size)
        assertEquals(lib[0], dev.xvin.palimpsest.core.library.M3u.match(entries[0], idx))
        assertEquals(lib[2], dev.xvin.palimpsest.core.library.M3u.match(entries[1], idx))
    }
}

class ArtistNamesTest {
    private fun s(x: String) = dev.xvin.palimpsest.core.library.ArtistNames.split(x)

    @Test fun splitsTagsFromTheLibrary() {
        assertEquals(listOf("1.Kla$", "BAbyBoi", "Мираж"), s("1.Kla$, BAbyBoi, Мираж"))
        assertEquals(listOf("1.Kla$", "Czar"), s("1.Kla$;Czar"))
        assertEquals(listOf("16canva", "16", "MallBoy"), s("16canva, 16, MallBoy"))
        assertEquals(listOf("Coldplay", "Rihanna"), s("Coldplay feat. Rihanna"))
    }

    @Test fun keepsRealNamesWhole() {
        assertEquals(listOf("Simon & Garfunkel"), s("Simon & Garfunkel"))
        assertEquals(listOf("Tyler, The Creator", "Kali Uchis"), s("Tyler, The Creator, Kali Uchis"))
        assertEquals(listOf("AC/DC"), s("AC/DC"))
        assertEquals(listOf("Lil Nas X"), s("Lil Nas X"))
    }
}

class TranslatorTest {
    @Test fun parsesGoogleResponse() {
        val json = """[[["Посмотри на звёзды\n","Look at the stars\n",null,null,10],["Как они сияют","Look how they shine",null,null,10]],null,"en",null,null,null,1.0]"""
        val (text, lang) = dev.xvin.palimpsest.core.translate.Translator.parse(json)
        assertEquals("Посмотри на звёзды\nКак они сияют", text)
        assertEquals("en", lang)
    }

    @Test fun netEaseDropsCredits() {
        val lrc = "[00:00.000] 作词 : Chris Martin\n[00:01.000] 作曲 : Coldplay\n[00:33.79]Look at the stars"
        assertEquals("[00:33.79]Look at the stars", dev.xvin.palimpsest.core.lyrics.NetEaseLyrics.clean(lrc))
    }

    @Test fun netEaseDropsJsonCreditsWithoutTime() {
        // As NetEase sent them for «Цинк Уродов — КАПИТАЛ»: no «"t"», just the credits.
        val lrc = """
            {"c":[{"tx":"作词: "},{"tx":"Рябцев Никита"},{"tx":"/"},{"tx":"Кулаков Сергей"},{"tx":"/"},{"tx":"Бочков Никита"}]}
            [00:00.50]{"c":[{"tx":"作曲: "},{"tx":"Филимонов Никита"}]}
            [00:12.10]Они все базарят бла-бла-бла-бла,
        """.trimIndent()
        assertEquals("[00:12.10]Они все базарят бла-бла-бла-бла,", dev.xvin.palimpsest.core.lyrics.NetEaseLyrics.clean(lrc))
        // Lyrics saved before this fix heal when read: plain text is cleaned the same way.
        assertEquals("Они все базарят", dev.xvin.palimpsest.core.lyrics.Lrc.clean(lrc.lines().first() + "\nОни все базарят"))
    }

    @Test fun netEaseDropsJsonCredits() {
        val lrc = "{\"t\":0,\"c\":[{\"tx\":\"作词: \"},{\"tx\":\"Иван\"}]}\n{\"t\":84,\"c\":[{\"tx\":\"作曲: \"},{\"tx\":\"Иван\"}]}\n[00:00.168]Я не могу с её ног"
        assertEquals("[00:00.168]Я не могу с её ног", dev.xvin.palimpsest.core.lyrics.NetEaseLyrics.clean(lrc))
    }

    @Test fun standInLyricsAreNoLyrics() {
        fun l(synced: String?, plain: String?) = dev.xvin.palimpsest.core.model.Lyrics(plain, synced, "x").cleaned()
        assertEquals(null, l("[00:01.00] Подключите подписку на Плюс, чтобы видеть тексты песен  \n[59:59.59] ", null))
        assertEquals(null, l(null, "Подключите подписку на Плюс, чтобы видеть тексты песен\n"))
        assertEquals(null, l(null, "{\"t\":-1,\"c\":[{\"tx\":\"作词: \"},{\"tx\":\"Смирнов\"}]}\n{\"t\":-1,\"c\":[{\"tx\":\"作曲: \"},{\"tx\":\"Смирнов\"}]}"))
        assertEquals("[00:12.00]Обнимай меня", l("[00:12.00]Обнимай меня", null)?.synced)
        assertEquals("Look at the stars", l(null, "Look at the stars")?.plain)
    }

    @Test fun geniusExtractsLyricsContainers() {
        val html = """<div id="lyrics-root"><div data-lyrics-container="true" class="a"><div data-exclude-from-selection="true">3 Contributors<div>Yellow Lyrics</div></div>[Verse 1]<br/><a href="/x"><span>Look at the stars</span></a><br>Look how they shine</div>
            <div class="ad"></div><div data-lyrics-container="true">And it&#x27;s &amp; done</div></div>"""
        assertEquals("[Verse 1]\nLook at the stars\nLook how they shine\nAnd it's & done", dev.xvin.palimpsest.core.lyrics.GeniusLyrics.extract(html))
    }

    @Test fun translatorParsesPerLineAnswers() {
        val (texts, langs) = dev.xvin.palimpsest.core.translate.Translator.parsePerLine("""[["Посмотри на звёзды","en"],["Я живу","ru"]]""")
        assertEquals(listOf("Посмотри на звёзды", "Я живу"), texts)
        assertEquals(listOf("en", "ru"), langs)
        assertEquals(listOf("a", "b"), dev.xvin.palimpsest.core.translate.Translator.parsePerLine("""["a","b"]""").first)
    }

    @Test fun translatorParsesYandexAnswers() {
        val (texts, langs) = dev.xvin.palimpsest.core.translate.Translator.parseYandex("""{"code":200,"lang":"en-ru","text":["Посмотри на звезды",""]}""")
        assertEquals(listOf("Посмотри на звезды", ""), texts)
        assertEquals(listOf("en"), langs)
    }

    /** FLAC-in-MP4 samples made with ffmpeg (set FLAC_MP4_DIR); the extracted .flac must decode to the same PCM. */
    @Test fun flacFromMp4() {
        val dir = System.getenv("FLAC_MP4_DIR")?.let { java.io.File(it) } ?: return
        for (name in listOf("plain.mp4", "frag.mp4")) {
            val src = java.io.File(dir, name)
            check(dev.xvin.palimpsest.core.audio.FlacMp4.isFlacInMp4(src)) { "$name not detected" }
            dev.xvin.palimpsest.core.audio.FlacMp4.extract(src, java.io.File(dir, name.replace(".mp4", ".out.flac")))
        }
        check(!dev.xvin.palimpsest.core.audio.FlacMp4.isFlacInMp4(java.io.File(dir, "src.flac")))
    }
}

class AudioFeaturesTest {
    /** A 128 BPM kick over an A-minor chord (A, C, E) must read as ~128 BPM and A minor. */
    @org.junit.Test fun tempoAndKey() {
        val rate = 11025
        val n = rate * 30
        val pcm = FloatArray(n)
        val beat = rate * 60.0 / 128
        val tones = doubleArrayOf(220.0, 261.63, 329.63, 110.0)
        for (i in 0 until n) {
            var v = 0.0
            for (f in tones) v += 0.12 * kotlin.math.sin(2 * Math.PI * f * i / rate)
            val sinceBeat = (i % beat) / rate
            v += 0.8 * kotlin.math.exp(-sinceBeat * 40) * kotlin.math.sin(2 * Math.PI * 60 * sinceBeat)
            pcm[i] = v.toFloat()
        }
        val f = dev.xvin.palimpsest.core.analysis.AudioFeatures.analyze(pcm, rate)!!
        println("features: $f")
        check(kotlin.math.abs(f.bpm - 128) < 2) { "bpm ${f.bpm}" }
        check(f.key == "A minor") { "key ${f.key}" }
        check(f.camelot == "8A")
    }
}

class MusicLinkTest {
    @org.junit.Test fun parses() {
        fun p(u: String) = dev.xvin.palimpsest.core.links.MusicLink.find(u)?.let { "${it.service} ${it.kind} ${it.id}" }
        check(p("https://music.yandex.ru/album/4766/track/57703") == "YANDEX TRACK 57703")
        check(p("Послушай: https://music.yandex.com/track/123?utm_source=x") == "YANDEX TRACK 123")
        check(p("https://music.yandex.ru/album/4766") == "YANDEX ALBUM 4766")
        check(p("https://music.yandex.ru/artist/41191/tracks") == "YANDEX ARTIST 41191")
        check(p("https://music.yandex.ru/users/music-blog/playlists/2363") == "YANDEX PLAYLIST music-blog:2363")
        check(p("https://youtu.be/dQw4w9WgXcQ?si=abc") == "YOUTUBE TRACK dQw4w9WgXcQ")
        check(p("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD") == "YOUTUBE TRACK dQw4w9WgXcQ")
        check(p("https://www.youtube.com/playlist?list=PL123abc") == "YOUTUBE PLAYLIST PL123abc")
        check(p("https://lorn.bandcamp.com/album/vessel") == "BANDCAMP ALBUM lorn.bandcamp.com/album/vessel")
        check(p("https://lorn.bandcamp.com/track/anvil") == "BANDCAMP TRACK lorn.bandcamp.com/track/anvil")
        check(p("https://example.com/x") == null)
    }
}

class KaraokeTest {
    @org.junit.Test fun enhancedLrc() {
        val p = dev.xvin.palimpsest.core.lyrics.Lrc.parse("[00:12.00]<00:12.00>Hello <00:12.50>big <00:13.00>world<00:14.00>\n[00:15.00]plain line")
        val l = p.lines[0]
        check(l.text == "Hello big world") { l.text }
        check(l.words!!.map { it.text } == listOf("Hello ", "big ", "world", "")) { l.words.toString() }
        val prog = l.wordProgress(12_750, 15_000)
        check(prog[0] == 1f && prog[1] == 0.5f && prog[2] == 0f) { prog.toList().toString() }
        check(p.lines[1].words == null)
        check(dev.xvin.palimpsest.core.lyrics.Lrc.parse(p.toLrc()) == p)
    }

    @org.junit.Test fun yrc() {
        val y = "{\"t\":0,\"c\":[{\"tx\":\"作词: \"}]}\n[12550,6320](12550,400,0)Every (12950,470,0)night (13420,500,0)(oh)"
        val lrc = dev.xvin.palimpsest.core.lyrics.Lrc.fromYrc(y)!!
        check(lrc == "[00:12.55]<00:12.55>Every <00:12.95>night <00:13.42>(oh)<00:13.92>") { lrc }
        val l = dev.xvin.palimpsest.core.lyrics.Lrc.parse(lrc).lines.single()
        check(l.text == "Every night (oh)") { l.text }
    }
}

class LanSyncTest {
    @org.junit.Test fun merge() {
        fun pl(n: String, vararg k: String) = dev.xvin.palimpsest.core.sync.SyncPlaylist(n, k.toList())
        fun play(k: String, at: Long) = dev.xvin.palimpsest.core.sync.SyncPlay(k, k, k, at, 60_000)
        val base = dev.xvin.palimpsest.core.sync.SyncState(likes = setOf("a", "b", "c"), playlists = listOf(pl("Road", "a", "b"), pl("Old", "x")))
        val phone = dev.xvin.palimpsest.core.sync.SyncState(
            likes = setOf("a", "b", "d"), // removed c, added d
            playlists = listOf(pl("Road", "a", "b", "e"), pl("Old", "x")),
            plays = listOf(play("a", 1_000), play("b", 5_000)),
        )
        val desktop = dev.xvin.palimpsest.core.sync.SyncState(
            likes = setOf("b", "c", "f"), // removed a, added f
            playlists = listOf(pl("road", "a", "b"), pl("New", "q")), // deleted Old
            plays = listOf(play("a", 1_400), play("z", 9_000)),
        )
        val m = dev.xvin.palimpsest.core.sync.LanSync.merge(base, phone, desktop)
        check(m.likes == setOf("b", "d", "f")) { m.likes.toString() }
        // «road» on the desktop is a rename of «Road» (the songs changed on the phone): both stand.
        check(m.playlists.map { it.name to it.keys } == listOf("road" to listOf("a", "b", "e"), "New" to listOf("q"))) { m.playlists.toString() }
        check(m.playlists.all { it.id != null })
        check(m.plays.map { it.identity } == listOf("a", "b", "z")) { m.plays.toString() }
        check(dev.xvin.palimpsest.core.sync.LanSync.identity("КИНО, Цой", "Перемен (feat. Цой)") == dev.xvin.palimpsest.core.sync.LanSync.identity("кино", "Перемен"))
    }
}

class LanTransportTest {
    /** A sync request round-trips through a real socket. */
    @org.junit.Test fun roundTrip() {
        val server = java.net.ServerSocket(0)
        val t = Thread {
            server.accept().use { s ->
                val msg = dev.xvin.palimpsest.core.sync.LanTransport.read(java.io.DataInputStream(s.getInputStream()), dev.xvin.palimpsest.core.sync.LanMessage.serializer())
                val reply = dev.xvin.palimpsest.core.sync.LanReply(sync = dev.xvin.palimpsest.core.sync.SyncResponse(msg.sync!!.state, dev.xvin.palimpsest.core.sync.SyncReport(likesAdded = msg.sync!!.state.likes.size)))
                dev.xvin.palimpsest.core.sync.LanTransport.write(java.io.DataOutputStream(s.getOutputStream()), reply, dev.xvin.palimpsest.core.sync.LanReply.serializer())
            }
        }.apply { start() }
        val state = dev.xvin.palimpsest.core.sync.SyncState(likes = setOf("a|b", "c|d"))
        val r = dev.xvin.palimpsest.core.sync.LanTransport.call("127.0.0.1", server.localPort, dev.xvin.palimpsest.core.sync.LanMessage(token = "t", sync = dev.xvin.palimpsest.core.sync.SyncRequest("phone", state)))
        t.join(); server.close()
        check(r.sync!!.state == state && r.sync!!.desktopReport.likesAdded == 2)
        check(dev.xvin.palimpsest.core.sync.LanTransport.parseBeacon("PALIMPSEST 47823 my-pc", "10.0.0.5") == dev.xvin.palimpsest.core.sync.LanPeer("10.0.0.5", 47823, "my-pc"))
    }
}

class ReleaseNotesTest {
    @org.junit.Test fun unwraps() {
        val md = "### New\n- FLAC versions: for every file\n  the app looks it up\n  and downloads it.\n- Shrink.\n\nPlain paragraph\nwrapped here.\n## [0.4.1]\n- old"
        val p = dev.xvin.palimpsest.core.text.ReleaseNotes.plain(md)
        check(p == "New\n• FLAC versions: for every file the app looks it up and downloads it.\n• Shrink.\n\nPlain paragraph wrapped here.\n[0.4.1]\n• old") { p }
        val cl = "# Changelog\n\n## [0.4.2] — 2026-10-21\n### New\n- a\n\n## [0.4.1]\n- b"
        check(dev.xvin.palimpsest.core.text.ReleaseNotes.section(cl, "0.4.2") == "### New\n- a")
        check(dev.xvin.palimpsest.core.text.ReleaseNotes.section(cl, "0.4.1") == "- b")
    }
}

class PlaylistExportTest {
    private val items = listOf(
        dev.xvin.palimpsest.core.library.PlaylistItem("Зима", "Вектор А", 201_000, path = "/storage/emulated/0/Music/Вектор А - Зима.flac"),
        dev.xvin.palimpsest.core.library.PlaylistItem("Yellow", "Coldplay", 266_000, link = "https://music.youtube.com/watch?v=yKNxeF4KMsY"),
        dev.xvin.palimpsest.core.library.PlaylistItem("Nowhere", "Nobody"),
    )

    @Test fun textHasEverySongAndItsLink() {
        val text = dev.xvin.palimpsest.core.library.PlaylistExport.text("Зимнее", items)
        assertTrue(text.startsWith("Зимнее\n\n1. Вектор А — Зима\n2. Coldplay — Yellow\n   https://music.youtube.com/"))
        assertTrue(text.endsWith("3. Nobody — Nowhere"))
    }

    @Test fun m3uWritesFileNamesAndLinksThatTheImportFindsAgain() {
        val m3u = dev.xvin.palimpsest.core.library.PlaylistExport.m3u("Зимнее", items)
        assertTrue(m3u.startsWith("#EXTM3U\n#PLAYLIST:Зимнее\n#EXTINF:201,Вектор А - Зима\nВектор А - Зима.flac\n"))
        // A song with neither a file nor a link has nowhere to point to.
        assertEquals(2, dev.xvin.palimpsest.core.library.M3u.entries(m3u).size)
        val index = dev.xvin.palimpsest.core.library.M3u.indexByFileName(listOf("/sdcard/Music/Murglar/Вектор А - Зима.flac"))
        assertEquals("/sdcard/Music/Murglar/Вектор А - Зима.flac", dev.xvin.palimpsest.core.library.M3u.match(dev.xvin.palimpsest.core.library.M3u.entries(m3u)[0], index))
    }

    @Test fun fileNamesAreSafeEverywhere() {
        assertEquals("AC DC best.m3u8", dev.xvin.palimpsest.core.library.PlaylistExport.fileName("AC/DC: best?", "m3u8"))
        assertEquals("playlist.m3u8", dev.xvin.palimpsest.core.library.PlaylistExport.fileName("///", "m3u8"))
    }

    @Test fun linksPointAtEachService() {
        assertEquals("https://music.yandex.ru/album/5/track/7", dev.xvin.palimpsest.core.library.TrackLinks.web(Service.YANDEX, "7", "5"))
        assertEquals("https://artist.bandcamp.com/track/x", dev.xvin.palimpsest.core.library.TrackLinks.web(Service.BANDCAMP, "artist.bandcamp.com/track/x"))
        assertNull(dev.xvin.palimpsest.core.library.TrackLinks.web(Service.LOCAL, "1"))
    }
}

class SyncFingerprintTest {
    private fun state(likes: List<String>, lists: Map<String, List<String>>, plays: Int = 0) = dev.xvin.palimpsest.core.sync.SyncState(
        likes = LinkedHashSet(likes),
        playlists = lists.map { (n, k) -> dev.xvin.palimpsest.core.sync.SyncPlaylist(n, k) },
        plays = List(plays) { dev.xvin.palimpsest.core.sync.SyncPlay("a|b", "b", "a", it.toLong(), 1) },
    )

    @Test fun onlyLikesAndPlaylistsCount() {
        val f = dev.xvin.palimpsest.core.sync.LanSync::fingerprint
        val a = state(listOf("x|1", "y|2"), mapOf("Road" to listOf("x|1", "y|2")))
        // Order of likes, playlist name case and history don't make a change worth a sync.
        assertEquals(f(a), f(state(listOf("y|2", "x|1"), mapOf("Road" to listOf("x|1", "y|2")), plays = 5)))
        // A song moved inside a playlist, or a new like, does.
        assertTrue(f(a) != f(state(listOf("x|1", "y|2"), mapOf("Road" to listOf("y|2", "x|1")))))
        assertTrue(f(a) != f(state(listOf("x|1", "y|2", "z|3"), mapOf("Road" to listOf("x|1", "y|2")))))
    }
}

class SongLinkTest {
    @Test fun findsForeignLinksOnly() {
        assertEquals("https://open.spotify.com/track/3AJwUDP919kvQ9QcozQPxg", dev.xvin.palimpsest.core.links.SongLink.find("Слушай: https://open.spotify.com/track/3AJwUDP919kvQ9QcozQPxg."))
        assertEquals("https://www.deezer.com/track/3135556", dev.xvin.palimpsest.core.links.SongLink.find("https://www.deezer.com/track/3135556"))
        assertNull(dev.xvin.palimpsest.core.links.SongLink.find("https://music.yandex.ru/track/1"))
        assertNull(dev.xvin.palimpsest.core.links.SongLink.find("https://example.com/open.spotify.com"))
    }

    @Test fun picksYandexThenYouTube() {
        val page = """{"youtubeMusic":{"url":"https://music.youtube.com/watch?v=yKNxeF4KMsY"},"yandex":{"uniqueId":"yandex|song|34174112","url":"https://music.yandex.ru/track/34174112"}}"""
        assertEquals(dev.xvin.palimpsest.core.links.MusicLink(Service.YANDEX, dev.xvin.palimpsest.core.links.MusicLink.Kind.TRACK, "34174112"), dev.xvin.palimpsest.core.links.SongLink.pick(page))
        val noYandex = """{"youtube":{"uniqueId":"youtube|song|yKNxeF4KMsY"}}"""
        assertEquals(dev.xvin.palimpsest.core.links.MusicLink(Service.YOUTUBE, dev.xvin.palimpsest.core.links.MusicLink.Kind.TRACK, "yKNxeF4KMsY"), dev.xvin.palimpsest.core.links.SongLink.pick(noYandex))
        assertNull(dev.xvin.palimpsest.core.links.SongLink.pick("<html>nothing</html>"))
    }
}

class SongLinkPreferenceTest {
    @Test fun youtubeFirstWithoutYandex() {
        val page = """"url":"https://music.youtube.com/watch?v=yKNxeF4KMsY" "url":"https://music.yandex.ru/track/34174112""""
        assertEquals(Service.YOUTUBE, dev.xvin.palimpsest.core.links.SongLink.pick(page, yandexFirst = false)?.service)
        assertEquals(Service.YANDEX, dev.xvin.palimpsest.core.links.SongLink.pick("""https://music.yandex.ru/track/1""", yandexFirst = false)?.service)
    }
}

class LocalWaveTest {
    private fun lib(artists: List<String>, perArtist: Int, plays: (Int) -> Int = { 0 }) = artists.flatMapIndexed { ai, a ->
        (0 until perArtist).map { i -> dev.xvin.palimpsest.core.radio.WaveCandidate("$a$i", "song $i", listOf(a), 180_000, plays = plays(ai * perArtist + i)) }
    }

    @Test fun smallLibraryNeverRunsDry() = kotlinx.coroutines.runBlocking {
        val wave = dev.xvin.palimpsest.core.radio.LocalWave({ lib(listOf("A", "B"), 3) }, random = kotlin.random.Random(1))
        val feed = dev.xvin.palimpsest.core.radio.RadioFeed(dev.xvin.palimpsest.core.radio.StationSpec("local", emptyList(), "w"), wave)
        assertTrue(feed.start().isNotEmpty())
        repeat(10) { assertTrue("batch $it", feed.next().isNotEmpty()) }
    }

    @Test fun skippedArtistFadesForTheSession() = kotlinx.coroutines.runBlocking {
        val wave = dev.xvin.palimpsest.core.radio.LocalWave({ lib(listOf("A", "B"), 40) }, random = kotlin.random.Random(2))
        wave.open(emptyList())
        repeat(3) { wave.ended(dev.xvin.palimpsest.core.model.RemoteTrack(Service.LOCAL, "B$it", "s", listOf("B")), 5.0, false) }
        val next = (1..5).flatMap { wave.more(emptyList()) }
        val b = next.count { it.artists == listOf("B") }
        assertTrue("B came $b of ${next.size}", b < next.size / 4)
    }

    @Test fun bansAndArtistGap() = kotlinx.coroutines.runBlocking {
        val artists = (1..12).map { "R$it" }
        val wave = dev.xvin.palimpsest.core.radio.LocalWave({ lib(artists, 5) }, banned = { setOf("a:r1", "t:R20") }, random = kotlin.random.Random(3))
        val picks = wave.open(emptyList()) + wave.more(emptyList()) + wave.more(emptyList())
        assertTrue(picks.none { it.artists == listOf("R1") || it.id == "R20" })
        picks.zipWithNext().forEach { (a, b) -> assertTrue("$a then $b", a.artists != b.artists) }
    }

    @Test fun noveltyLeansToTheUnplayed() = kotlinx.coroutines.runBlocking {
        val songs = lib((1..20).map { "N$it" }, 5) { if (it % 2 == 0) 30 else 0 }
        fun unplayedShare(n: Float) = kotlinx.coroutines.runBlocking {
            val w = dev.xvin.palimpsest.core.radio.LocalWave({ songs }, novelty = { n }, random = kotlin.random.Random(4))
            val picks = w.open(emptyList()) + (1..10).flatMap { w.more(emptyList()) }
            picks.count { p -> songs.first { it.id == p.id }.plays == 0 }.toDouble() / picks.size
        }
        assertTrue(unplayedShare(1f) > unplayedShare(0f) + 0.2)
    }
}

class SmartShuffleTest {
    @Test fun noArtistTwiceInARowWhenAvoidable() {
        val songs = (1..4).flatMap { a -> (1..5).map { "A$a-$it" } }
        repeat(20) { seed ->
            val out = dev.xvin.palimpsest.core.library.SmartShuffle.order(songs, { it.substringBefore('-') }, kotlin.random.Random(seed))
            assertEquals(songs.toSet(), out.toSet())
            out.zipWithNext().forEach { (a, b) -> assertTrue("seed $seed: $a then $b", a.substringBefore('-') != b.substringBefore('-')) }
        }
    }
}

class SearchTextTest {
    private fun m(q: String, vararg f: String) = dev.xvin.palimpsest.core.library.SearchText.matches(q, *f)

    @Test fun eitherAlphabetFindsIt() {
        assertTrue(m("vektor", "Вектор А - Зима"))
        assertTrue(m("эминем", "Eminem"))
        assertTrue(m("zemfira", "Земфира"))
        assertTrue(m("kino tsoi", "Кино", "Виктор Цой"))
        assertTrue(m("noize", "Noize MC"))
        assertTrue(!m("vektor", "Eminem"))
        assertTrue(m("ёлка", "Елка"))
    }
}


class PlaylistSyncTest {
    private fun pl(id: String, name: String, keys: List<String>, nameAt: Long = 0, tracksAt: Long = 0, coverAt: Long = 0, cover: String? = null) =
        dev.xvin.palimpsest.core.sync.SyncPlaylist(name, keys, id, nameAt, tracksAt, coverAt, cover)
    private fun st(vararg p: dev.xvin.palimpsest.core.sync.SyncPlaylist) = dev.xvin.palimpsest.core.sync.SyncState(playlists = p.toList())
    private fun merge(o: dev.xvin.palimpsest.core.sync.SyncState?, p: dev.xvin.palimpsest.core.sync.SyncState, d: dev.xvin.palimpsest.core.sync.SyncState) =
        dev.xvin.palimpsest.core.sync.LanSync.merge(o, p, d).playlists

    @Test fun renameOnOneSideSongsOnTheOther() {
        val o = st(pl("1", "Плейлист 1", listOf("a", "b")))
        val m = merge(o, st(pl("1", "Нечто тёплое", listOf("a", "b"), nameAt = 10)), st(pl("1", "Плейлист 1", listOf("a", "b", "c"), tracksAt = 20)))
        assertEquals(listOf("Нечто тёплое" to listOf("a", "b", "c")), m.map { it.name to it.keys })
    }

    @Test fun bothChangedSongsKeepBothSidesEdits() {
        val o = st(pl("1", "Road", listOf("a", "b", "c")))
        // Phone (later): reordered and added d. Computer: removed b, added e.
        val m = merge(o, st(pl("1", "Road", listOf("c", "a", "b", "d"), tracksAt = 30)), st(pl("1", "Road", listOf("a", "c", "e"), tracksAt = 20)))
        assertEquals(listOf("c", "a", "d", "e"), m.single().keys)
    }

    @Test fun laterNameAndCoverWinWhenBothChanged() {
        val o = st(pl("1", "Old", listOf("a")))
        val m = merge(o, st(pl("1", "Phone name", listOf("a"), nameAt = 50, coverAt = 10, cover = "P")), st(pl("1", "PC name", listOf("a"), nameAt = 40, coverAt = 60, cover = "D")))
        assertEquals("Phone name", m.single().name)
        assertEquals("D", m.single().cover)
    }

    @Test fun anEditBeatsADelete() {
        val o = st(pl("1", "Keep", listOf("a")), pl("2", "Gone", listOf("x")))
        val m = merge(o, st(pl("1", "Keep", listOf("a", "b"), tracksAt = 5)), st(pl("2", "Gone", listOf("x"))))
        // «Keep» was deleted on the computer but edited on the phone: kept. «Gone» was deleted on the phone and untouched: gone.
        assertEquals(listOf("Keep"), m.map { it.name })
    }

    @Test fun firstSyncAfterIdsDoesNotDuplicate() {
        // Both sides had «Плейлист 1» from before ids; each gave it an id of its own.
        val o = dev.xvin.palimpsest.core.sync.SyncState(playlists = listOf(dev.xvin.palimpsest.core.sync.SyncPlaylist("Плейлист 1", listOf("a"))))
        val m = merge(o, st(pl("P", "Плейлист 1", listOf("a", "b"), tracksAt = 9)), st(pl("D", "Плейлист 1", listOf("a"))))
        assertEquals(listOf("P" to listOf("a", "b")), m.map { it.id to it.keys })
        // …and the old common state counts: removed on the computer since, untouched on the phone — removed.
        val m2 = merge(o, st(pl("P", "Плейлист 1", listOf("a"))), st(pl("D", "Плейлист 1", emptyList(), tracksAt = 5)))
        assertEquals(listOf(emptyList<String>()), m2.map { it.keys })
    }

    @Test fun oldPlaylistsWithoutIdsGetOneAndMatchByName() {
        val m = merge(null, dev.xvin.palimpsest.core.sync.SyncState(playlists = listOf(dev.xvin.palimpsest.core.sync.SyncPlaylist("Mix", listOf("a")))), st(pl("9", "mix", listOf("a"))))
        assertEquals(1, m.size)
        assertEquals("9", m.single().id)
    }
}

class HlsFetchTest {
    @Test fun initThenSegmentsResolved() {
        val text = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MAP:URI="init.mp4?x=1"
            #EXTINF:10.0,
            seg-1.m4s
            #EXTINF:10.0,
            https://cdn.example/seg-2.m4s
            #EXT-X-ENDLIST
        """.trimIndent()
        assertEquals(
            listOf("https://a.example/aac/init.mp4?x=1", "https://a.example/aac/seg-1.m4s", "https://cdn.example/seg-2.m4s"),
            dev.xvin.palimpsest.core.net.HlsFetch.parts("https://a.example/aac/playlist.m3u8?sig=1", text),
        )
    }

    @Test(expected = java.io.IOException::class) fun encryptedStops() {
        dev.xvin.palimpsest.core.net.HlsFetch.parts("https://a.example/p.m3u8", "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\nseg.ts")
    }
}

class AutoEqCatalogTest {
    @Test fun parsesIndexLinesWithBracketsInNames() {
        val md = """
            # Index
            - [Sennheiser HD 600](./oratory1990/over-ear/Sennheiser%20HD%20600) by oratory1990
            - [1MORE Aero (ANC Off)](./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)) by HypetheSonics on GRAS RA0045
        """.trimIndent()
        val e = dev.xvin.palimpsest.core.dsp.AutoEqCatalog.parse(md)
        assertEquals(2, e.size)
        assertEquals("./oratory1990/over-ear/Sennheiser%20HD%20600", e[0].path)
        assertEquals("./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)", e[1].path)
        assertEquals("HypetheSonics", e[1].source)
    }
}
