package dev.xvin.palimpsest.ui.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.xvin.palimpsest.AppGraph
import dev.xvin.palimpsest.R
import dev.xvin.palimpsest.core.model.RemoteTrack
import dev.xvin.palimpsest.core.model.SearchType
import dev.xvin.palimpsest.core.model.Service
import dev.xvin.palimpsest.data.db.TrackEntity
import dev.xvin.palimpsest.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private data class TvSearchResult(val title: String, val artist: String, val local: TrackEntity? = null, val remote: RemoteTrack? = null)

@Composable
internal fun TvSearch(graph: AppGraph, focus: TvFocus, yandexReady: Boolean, play: (List<TrackEntity>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val services = remember(yandexReady) { listOf(Service.YOUTUBE, Service.BANDCAMP) + listOfNotNull(Service.YANDEX.takeIf { yandexReady }) }
    var service by rememberSaveable { mutableStateOf(Service.YOUTUBE) }
    val chosen = service.takeIf { it in services } ?: Service.YOUTUBE
    var results by remember { mutableStateOf(emptyList<TvSearchResult>()) }
    var request by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val input = remember { FocusRequester() }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) {
            input.requestFocus()
            keyboard?.show()
            return
        }
        keyboard?.hide()
        focus.entry.requestFocus()
        request?.cancel()
        request = scope.launch {
            status = R.string.loading
            results = emptyList()
            try {
                val local = graph.db.tracks().search(text).take(30).map { TvSearchResult(it.title, it.artist, local = it) }
                results = local
                val remote = withTimeoutOrNull(25_000L) { graph.remote.searchAll(chosen, text, SearchType.TRACKS).tracks }
                    ?: error("Search timed out")
                results = local + remote.filter { it.available }.take(50).map { TvSearchResult(it.title, it.artistLine, remote = it) }
                status = if (results.isEmpty()) R.string.search_nothing else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = R.string.tv_search_failed
            }
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            query, { query = it }, modifier = focus.item().focusRequester(input).fillMaxWidth(),
            label = { Text(tr(R.string.search_hint)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvAction(tr(R.string.tv_search_online), focus.item(first = true), onClick = ::search)
            TvAction(chosen.displayName) {
                service = services[(services.indexOf(chosen) + 1) % services.size]
            }
        }
        status?.let { TvMessage(tr(it)) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(results) { _, result ->
                TvAction(result.title, focus.item().fillMaxWidth(), secondary = result.artist) {
                    scope.launch {
                        try {
                            val entity = result.local ?: result.remote?.let { graph.remote.ensureTrack(it) }
                            if (entity != null) play(listOf(entity))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            status = R.string.tv_play_failed
                        }
                    }
                }
            }
        }
    }
}
