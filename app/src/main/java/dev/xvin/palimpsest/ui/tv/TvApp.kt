package dev.xvin.palimpsest.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.xvin.palimpsest.AppGraph
import dev.xvin.palimpsest.MainActivity
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.core.links.MusicLink
import dev.xvin.palimpsest.data.settings.ThemeMode
import dev.xvin.palimpsest.data.settings.UiStyle
import dev.xvin.palimpsest.i18n.tr
import dev.xvin.palimpsest.ui.components.CompanionClipEditor
import dev.xvin.palimpsest.ui.components.LocalGraph
import dev.xvin.palimpsest.ui.theme.Ink
import dev.xvin.palimpsest.ui.theme.LocalAccent
import dev.xvin.palimpsest.ui.theme.PalimpsestTheme
import dev.xvin.palimpsest.ui.theme.rememberCoverColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

private enum class TvPage(val title: Int) {
    LIBRARY(R.string.tab_library), SEARCH(R.string.tab_search), PLAYER(R.string.tv_now_playing),
    QUEUE(R.string.queue), SETTINGS(R.string.settings),
}

@Composable
internal fun TvApp(graph: AppGraph, activity: MainActivity) {
    val hasAccess by activity.hasStorageAccess
    val player by graph.player.state.collectAsStateWithLifecycle()
    val tracksFlow = remember(graph) { graph.db.tracks().observeAll() }
    val tracks by tracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val queue by graph.player.queue.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val (accent, tint, mood) = rememberCoverColors(
        player.nowPlaying?.artworkUri ?: player.nowPlaying?.artworkData,
        settings?.dynamicColor != false,
    )
    var page by rememberSaveable { mutableStateOf(TvPage.LIBRARY) }
    var focusContent by remember { mutableStateOf(false) }
    var focusRequest by remember { mutableIntStateOf(0) }
    var openPlayerHandled by remember { mutableIntStateOf(0) }
    var linkStatus by remember { mutableStateOf<String?>(null) }
    var editingClipFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val rail = remember { TvPage.entries.associateWith { FocusRequester() } }
    val entry = remember(page) { FocusRequester() }
    val focus = TvFocus(rail.getValue(page), entry)
    val hasEntry = when (page) {
        TvPage.LIBRARY -> !hasAccess || tracks.isNotEmpty()
        TvPage.PLAYER -> player.nowPlaying != null
        TvPage.QUEUE -> queue.isNotEmpty()
        else -> true
    }

    fun open(target: TvPage, content: Boolean = true) {
        page = target
        focusContent = content
        focusRequest++
    }

    // A playback request can select the page before the controller publishes its metadata.
    LaunchedEffect(page, focusRequest, hasEntry) {
        if (focusContent && hasEntry) {
            entry.requestFocus()
            focusContent = false
        } else if (focusRequest == 0 || !hasEntry || page == TvPage.LIBRARY) {
            rail.getValue(page).requestFocus()
        }
    }
    LaunchedEffect(hasAccess) { if (hasAccess) graph.scanner.scan() }
    BackHandler(enabled = page != TvPage.LIBRARY) { open(TvPage.LIBRARY, content = false) }

    val playerRequest by activity.openPlayerRequests
    LaunchedEffect(playerRequest) {
        if (playerRequest > 0 && playerRequest != openPlayerHandled) {
            openPlayerHandled = playerRequest
            open(TvPage.PLAYER)
        }
    }
    val settingsRequest by activity.openSettingsRequest
    LaunchedEffect(settingsRequest) {
        if (settingsRequest) {
            activity.openSettingsRequest.value = false
            open(TvPage.SETTINGS)
        }
    }
    val albumRequest by activity.openAlbumRequest
    val linkRequest by activity.openLinkRequest
    LaunchedEffect(albumRequest, linkRequest) {
        val link = linkRequest ?: albumRequest?.let { MusicLink(dev.xvin.palimpsest.core.model.Service.YANDEX, MusicLink.Kind.ALBUM, it) }
            ?: return@LaunchedEffect
        linkStatus = tr(R.string.link_opening)
        try {
            val remoteTracks = withTimeoutOrNull(40_000L) {
                when (link.kind) {
                    MusicLink.Kind.TRACK -> listOfNotNull(graph.remote.track(link.service, link.id))
                    MusicLink.Kind.ALBUM -> graph.remote.album(link.id, link.service).tracks
                    MusicLink.Kind.ARTIST -> graph.remote.artistInfo("", link.id, link.service)?.popular.orEmpty()
                    MusicLink.Kind.PLAYLIST -> graph.remote.playlist(link.service, link.id)
                }.filter { it.available }.take(100).map { graph.remote.ensureTrack(it) }
            }.orEmpty()
            if (remoteTracks.isEmpty()) linkStatus = tr(R.string.link_failed, link.service.displayName)
            else {
                graph.player.play(remoteTracks)
                linkStatus = null
                open(TvPage.PLAYER)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            linkStatus = tr(R.string.link_failed, link.service.displayName)
        }
        activity.openAlbumRequest.value = null
        activity.openLinkRequest.value = null
    }

    PalimpsestTheme(accent, settings?.theme ?: ThemeMode.DARK, settings?.uiStyle ?: UiStyle.PALIMPSEST, tint, mood) {
        editingClipFor?.let { trackId ->
            CompositionLocalProvider(LocalGraph provides graph) {
                CompanionClipEditor(trackId) { editingClipFor = null }
            }
        }
        Row(
            Modifier.fillMaxSize().tvBackdrop(playing = page == TvPage.PLAYER && player.nowPlaying != null)
                // Keep labels outside the edges of a TV set with overscan.
                .padding(horizontal = 48.dp, vertical = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(Modifier.width(180.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    tr(R.string.app_name), Modifier.padding(start = 4.dp, bottom = 8.dp),
                    color = if (settings?.uiStyle == UiStyle.GLASS) Ink.Text else LocalAccent.current,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp), maxLines = 1,
                )
                TvPage.entries.forEachIndexed { index, item ->
                    TvAction(
                        tr(item.title),
                        Modifier.fillMaxWidth().focusRequester(rail.getValue(item)).focusProperties {
                            up = TvPage.entries.getOrNull(index - 1)?.let(rail::getValue) ?: FocusRequester.Cancel
                            down = TvPage.entries.getOrNull(index + 1)?.let(rail::getValue) ?: FocusRequester.Cancel
                            right = if (item == page && hasEntry) entry else FocusRequester.Cancel
                        },
                        selected = page == item,
                        onClick = { linkStatus = null; open(item) },
                    )
                }
                if (page != TvPage.PLAYER) player.nowPlaying?.let { current ->
                    Text(
                        current.title,
                        Modifier.padding(start = 4.dp, top = 10.dp),
                        color = Ink.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TvHeading(tr(page.title))
                linkStatus?.let { TvMessage(it) }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (page) {
                        TvPage.LIBRARY -> TvLibrary(tracks, hasAccess, focus, activity::requestReadOnlyAccess) { chosen, index ->
                            graph.player.play(chosen, index)
                            open(TvPage.PLAYER)
                        }
                        TvPage.SEARCH -> TvSearch(graph, focus, !settings?.yandexToken.isNullOrBlank()) { chosen ->
                            graph.player.play(chosen)
                            open(TvPage.PLAYER)
                        }
                        TvPage.PLAYER -> TvNowPlaying(graph, player, focus) { editingClipFor = it }
                        TvPage.QUEUE -> TvQueue(queue, player.index, focus) { index ->
                            graph.player.skipTo(index)
                            open(TvPage.PLAYER)
                        }
                        TvPage.SETTINGS -> TvSettings(graph, activity, hasAccess, focus, !settings?.yandexToken.isNullOrBlank())
                    }
                }
            }
        }
    }
}
