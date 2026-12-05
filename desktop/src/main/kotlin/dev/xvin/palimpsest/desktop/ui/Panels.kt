package dev.xvin.palimpsest.desktop.ui

import androidx.compose.ui.text.withLink
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.foundation.lazy.items
import dev.xvin.palimpsest.desktop.playback.Repeat
import sh.calvin.reorderable.ReorderableItem
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.xvin.palimpsest.core.lyrics.Lrc
import dev.xvin.palimpsest.core.lyrics.ParsedLyrics
import dev.xvin.palimpsest.core.model.Lyrics
import dev.xvin.palimpsest.desktop.data.LyricsService
import dev.xvin.palimpsest.desktop.data.Track
import dev.xvin.palimpsest.desktop.data.DesktopStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun RightPanel(panel: String, modifier: Modifier) {
    val pal = LocalPal.current
    val nav = LocalNav.current
    Column(modifier.background(pal.paper2).drawBehind { drawLine(pal.line, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tabs(listOf("lyrics" to t("Текст", "Lyrics"), "queue" to t("Очередь", "Queue")), panel, { nav.rightPanel = it })
            Spacer(Modifier.weight(1f))
            PIconButton(Icons.Rounded.Close, t("Закрыть", "Close"), { nav.rightPanel = null }, iconSize = 18.dp)
        }
        Spacer(Modifier.height(12.dp))
        if (panel == "queue") QueueList() else LyricsView(Modifier.fillMaxSize(), big = false)
    }
}

/**
 * The queue in parts, as on the phone: what played (folded), what plays now, what's next — rows
 * dragged by the handle, the player told once on drop — and a line on what comes after the end.
 */
@Composable
private fun QueueList() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val pal = LocalPal.current
    val accent = LocalAccent.current
    val st by graph.player.state.collectAsState()
    val settings by graph.settings.state.collectAsState()
    var showPlayed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // Rows carry keys of their own (the same song can be queued twice), kept across queue changes.
    val uids = remember { intArrayOf(0) }
    val rows = remember { androidx.compose.runtime.mutableStateListOf<Pair<Int, Track>>() }
    var dragFrom by remember { mutableStateOf(-1) }
    LaunchedEffect(st.queue) {
        if (dragFrom >= 0) return@LaunchedEffect
        val kept = rows.groupBy { it.second.id }.mapValues { it.value.toMutableList() }
        val fresh = st.queue.map { t -> kept[t.id]?.removeFirstOrNull()?.let { it.first to t } ?: (uids[0]++ to t) }
        rows.clear(); rows.addAll(fresh)
    }
    val list = rememberLazyListState()
    val reorder = sh.calvin.reorderable.rememberReorderableLazyListState(list) { from, to ->
        val a = rows.indexOfFirst { "u${it.first}" == from.key }
        val b = rows.indexOfFirst { "u${it.first}" == to.key }
        if (a >= 0 && b >= 0) rows.add(b, rows.removeAt(a))
    }
    val played = st.index.coerceIn(0, rows.size)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (st.queue.isEmpty()) "" else "${st.index + 1} / ${st.queue.size}", style = Type.meta, color = pal.faint, modifier = Modifier.weight(1f))
        Box {
            PIconButton(Icons.Rounded.MoreHoriz, t("Ещё", "More"), { menu = true }, iconSize = 18.dp)
            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t("Остановиться после этой песни", "Stop after this song")) },
                    leadingIcon = { Icon(if (st.stopAfter) Icons.Rounded.Check else Icons.Rounded.Stop, null) },
                    onClick = { menu = false; graph.player.setStopAfter(!st.stopAfter) },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t("Сохранить как плейлист", "Save as a playlist")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    enabled = st.queue.isNotEmpty(),
                    onClick = {
                        menu = false
                        val p = graph.playlists.create(st.radio ?: t("Очередь", "Queue"))
                        graph.playlists.setTracks(p.id, st.queue.map { it.id })
                        nav.toast(t("Сохранил как «${p.name}»", "Saved as «${p.name}»"), t("Открыть", "Open")) { nav.go(Screen.Playlist(p.id)) }
                    },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t("Очистить «Дальше»", "Clear «Next»")) },
                    leadingIcon = { Icon(Icons.Rounded.ClearAll, null) },
                    enabled = st.index < st.queue.lastIndex,
                    onClick = { menu = false; graph.player.clearUpcoming() },
                )
            }
        }
    }
    @Composable
    fun Section(text: String, modifier: Modifier = Modifier) =
        Caption(text, modifier.fillMaxWidth().padding(start = 6.dp, top = 12.dp, bottom = 4.dp))

    LazyColumn(state = list) {
        if (played > 0) item(key = "h-played") {
            Section(
                if (showPlayed) t("Сыграно", "Played") else t("Сыграно · $played", "Played · $played"),
                Modifier.clip(RoundedCornerShape(Radius.xs)).clickable { showPlayed = !showPlayed },
            )
        }
        fun androidx.compose.foundation.lazy.LazyListScope.rowsOf(part: List<Pair<Int, Track>>) = items(part, key = { "u${it.first}" }) { (uid, tr) ->
            val i = rows.indexOfFirst { it.first == uid }
            val now = i == st.index && dragFrom < 0
            val hover = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val hovered by hover.collectIsHoveredAsState()
            ReorderableItem(reorder, key = "u$uid") { dragging ->
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(Radius.md))
                        .background(if (dragging) pal.paper3 else if (hovered) pal.text.copy(alpha = 0.05f) else Color.Transparent)
                        .hoverable(hover).clickable { graph.player.skipTo(i) }.padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        TrackArt(tr, Modifier.size(36.dp), Radius.xs)
                        if (now) Box(Modifier.size(36.dp).clip(RoundedCornerShape(Radius.xs)).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            PlayingBars(st.playing, color = Color.White)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr.title, style = Type.rowTitle.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (now) accent else if (i < st.index) pal.muted else pal.text)
                        Text(tr.artist, style = Type.rowSub.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, color = pal.muted)
                    }
                    if (!now && hovered) PIconButton(Icons.Rounded.Close, t("Убрать из очереди", "Remove from the queue"), { graph.player.removeAt(i) }, size = 26.dp, iconSize = 15.dp)
                    Icon(
                        Icons.Rounded.DragHandle, t("Перетащить", "Drag to move"),
                        Modifier.draggableHandle(
                            onDragStarted = { dragFrom = rows.indexOfFirst { it.first == uid } },
                            onDragStopped = {
                                val to = rows.indexOfFirst { it.first == uid }
                                if (dragFrom >= 0 && to >= 0 && to != dragFrom) graph.player.move(dragFrom, to)
                                dragFrom = -1
                            },
                        ).padding(horizontal = 6.dp).size(18.dp),
                        tint = if (hovered || dragging) pal.muted else pal.faint.copy(alpha = 0.5f),
                    )
                }
            }
        }
        if (showPlayed) rowsOf(rows.take(played))
        if (rows.isNotEmpty()) {
            item(key = "h-now") { Section(t("Сейчас", "Now playing")) }
            rowsOf(rows.drop(played).take(1))
        }
        if (rows.size > played + 1) {
            item(key = "h-next") { Section(if (st.shuffle) t("Дальше · вперемешку", "Next · shuffled") else t("Дальше", "Next")) }
            rowsOf(rows.drop(played + 1))
        }
        if (rows.isNotEmpty()) item(key = "h-after") {
            Text(
                when {
                    st.stopAfter -> t("После этой песни музыка остановится.", "The music stops after this song.")
                    st.radio != null -> t("Потом — дальше «${st.radio}», она не кончается.", "Then more of «${st.radio}» — it doesn’t end.")
                    st.repeat == Repeat.ALL -> t("Потом — всё сначала.", "Then it all starts over.")
                    settings.continueSimilar -> t("Потом — похожие песни.", "Then songs like these.")
                    else -> t("Потом — тишина.", "Then silence.")
                },
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 16.dp), style = Type.meta, color = pal.faint,
            )
        }
    }
}

/** Synced lyrics that follow the music (click a line to jump there); plain text just scrolls. */
@Composable
fun LyricsView(modifier: Modifier, big: Boolean, scale: Float = 1f) {
    val graph = LocalGraph.current
    val pal = LocalPal.current
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val st by graph.player.state.collectAsState()
    val track = st.current
    // A radio station: the lyrics of the song it says is on air.
    if (graph.player.stationOf(track) != null) { OnAirLyrics(st.onAir, modifier, big, scale); return }
    var loading by remember { mutableStateOf(false) }
    // A variant picked with «Source» replaces what was found.
    var picked by remember(track?.id) { mutableStateOf<Lyrics?>(null) }
    val found by produceState<Lyrics?>(null, track?.id) {
        value = null
        val t = track ?: return@produceState
        loading = true
        value = runCatching { graph.lyrics.best(t) }.getOrNull()
        loading = false
    }
    val shown = picked ?: found
    val parsed = remember(shown, loading, track?.id) {
        if (track == null || loading) null else shown?.let { Lrc.parse(it.synced ?: it.plain.orEmpty()) } ?: ParsedLyrics(emptyList(), false)
    }
    var translated by remember(track?.id, shown) { mutableStateOf<List<String>?>(null) }
    var translating by remember(track?.id) { mutableStateOf(false) }
    val p = parsed
    when {
        track == null -> EmptyState(t("Ничего не играет", "Nothing playing"), "")
        p == null -> Box(modifier, contentAlignment = Alignment.Center) { Spinner(size = 24.dp) }
        p.lines.isEmpty() -> Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Art("empty-lyrics", Modifier.size(120.dp, 96.dp).padding(bottom = 12.dp), pal.faint)
                Text(t("Текста не нашлось", "No lyrics found"), style = MaterialTheme.typography.bodyLarge, color = pal.muted)
                LyricsSourceButton(track, shown) { picked = it }
            }
        }
        else -> LyricsBody(p, track, shown, big, scale, modifier) { picked = it }
    }
}

/**
 * Lyrics for internet radio: stations send only «Artist - Song», so that's looked up like any song;
 * shown as plain text (where the station is in the song, nobody knows), and again when the song changes.
 */
@Composable
private fun OnAirLyrics(line: String?, modifier: Modifier, big: Boolean, scale: Float) {
    val graph = LocalGraph.current
    val pal = LocalPal.current
    val song = remember(line) { dev.xvin.palimpsest.core.radio.OnAir.split(line) }
    val lines by produceState<List<String>?>(null, song) {
        value = null
        val (artist, title) = song ?: return@produceState
        value = runCatching { dev.xvin.palimpsest.core.radio.OnAir.lyrics(artist, title, graph.lrclib, graph.netEase, graph.genius) }.getOrNull() ?: emptyList()
    }
    Column(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
        Caption(t("Сейчас в эфире", "On air now"))
        Spacer(Modifier.height(6.dp))
        Text(line ?: "—", style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(18.dp))
        val body = if (big) MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize * scale) else MaterialTheme.typography.bodyLarge
        when {
            song == null -> Text(t("Станция не говорит, что сейчас играет, — искать текст не по чему.", "The station doesn’t say what’s playing — nothing to look the lyrics up by."), color = pal.muted)
            lines == null -> Spinner(size = 24.dp)
            lines!!.isEmpty() -> Text(t("Текста этой песни не нашлось", "No lyrics found for this song"), color = pal.muted)
            else -> lines!!.forEach { Text(it, style = body, color = pal.text, modifier = Modifier.padding(vertical = if (big) 6.dp else 3.dp)) }
        }
    }
}

/**
 * The lyrics themselves. Synced ones follow the music: the sung line is bright and fills as it's
 * sung (word by word where the lyrics know the words), the others fade with distance, the list glides
 * to keep the line a third of the way down and fades out at the edges. Scroll it yourself and it stays
 * put until «Back to the line»; a click on a line jumps there; pauses in the singing show as dots.
 */
@Composable
private fun LyricsBody(p: ParsedLyrics, track: Track, shown: Lyrics?, big: Boolean, scale: Float, modifier: Modifier, onPick: (Lyrics) -> Unit) {
    val graph = LocalGraph.current
    val pal = LocalPal.current
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    var translated by remember(track.id, shown) { mutableStateOf<List<String>?>(null) }
    var translating by remember(track.id) { mutableStateOf(false) }
    val pos by rememberSmoothPosition()
    val active = if (p.isSynced) p.indexAt(pos) else -1
    val karaoke = graph.settings.state.collectAsState().value.lyricsKaraoke
    val list = rememberLazyListState()
    var follow by remember(track.id) { mutableStateOf(true) }
    var gliding by remember { mutableStateOf(false) }
    // A scroll that isn't ours means the reader wants to look around: stop following.
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress && !gliding) follow = false }
    LaunchedEffect(active, follow, translated != null) {
        if (!follow || active < 0) return@LaunchedEffect
        gliding = true
        try {
            // The first time, the list may not be laid out yet: wait until it has a height.
            androidx.compose.runtime.snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
            // That height arrives while the list is being measured; scrolling from there throws
            // («measure during measure»), so the jump waits for the next frame.
            androidx.compose.runtime.withFrameNanos { }
            val info = list.layoutInfo
            val anchor = ((info.viewportEndOffset - info.viewportStartOffset) * 0.3f).toInt()
            val visible = info.visibleItemsInfo.firstOrNull { it.index == active }
            if (visible != null) list.animateScrollBy((visible.offset - anchor).toFloat(), androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 120f))
            else { list.scrollToItem(active); list.scrollBy(-anchor.toFloat()) }
        } finally { gliding = false }
    }
    val lineSize = if (big) (32 * scale).sp else 18.sp
    val lineHeight = if (big) (40 * scale).sp else 25.sp
    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.offset(x = (-8).dp)) {
                LyricsSourceButton(track, shown, onPick)
                PButton(
                    if (translated != null) t("Оригинал", "Original") else if (translating) t("Перевожу…", "Translating…") else t("Перевести", "Translate"),
                    {
                        if (translated != null) translated = null
                        else {
                            translating = true
                            scope.launch {
                                translated = runCatching { graph.translator.translate(p.lines.map { it.text }, if (ru) "ru" else "en").lines }.getOrNull()
                                translating = false
                            }
                        }
                    },
                    icon = Icons.Rounded.Translate, kind = Kind.GHOST, enabled = !translating,
                )
            }
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = 24.dp, bottom = 260.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
                    // The lines fade in at the top and out at the bottom instead of being cut off.
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    },
            ) {
                itemsIndexed(p.lines) { i, line ->
                    val isActive = i == active
                    val distance = if (active < 0) 3 else kotlin.math.abs(i - active)
                    val alpha by animateFloatAsState(
                        when { !p.isSynced -> 0.92f; isActive -> 1f; distance == 1 -> 0.42f; distance == 2 -> 0.3f; else -> 0.22f },
                        androidx.compose.animation.core.tween(500),
                    )
                    val grow by animateFloatAsState(if (isActive || !p.isSynced) 1f else 0.965f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 200f))
                    val hover = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val hovered by hover.collectIsHoveredAsState()
                    // Lines further from the sung one go a little out of focus (on the big player).
                    val soft by animateFloatAsState(if (!big || !p.isSynced || distance < 2) 0f else if (distance == 2) 1f else 2f, androidx.compose.animation.core.tween(500))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg))
                            .background(if (hovered && p.isSynced) pal.text.copy(alpha = 0.05f) else Color.Transparent)
                            .hoverable(hover)
                            .clickable(enabled = p.isSynced) { follow = true; graph.player.seek(line.timeMs) }
                            .graphicsLayer { this.alpha = alpha; scaleX = grow; scaleY = grow; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                            .then(if (soft > 0.05f) Modifier.blur(soft.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier)
                            .padding(horizontal = 10.dp, vertical = if (big) 9.dp else 6.dp),
                    ) {
                        val style = Type.lyric.copy(fontSize = lineSize, lineHeight = lineHeight)
                        val end = p.lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 5000)
                        when {
                            line.text.isBlank() -> PauseDots(isActive, if (big) 10.dp else 7.dp, pal.text)
                            isActive && karaoke -> SungLine(line, end, pos, style, pal.text)
                            else -> Text(line.text, style = style, color = pal.text)
                        }
                        translated?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text }?.let {
                            Text(it, color = pal.text.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = if (big) (19 * scale).sp else 13.sp, lineHeight = if (big) (25 * scale).sp else 18.sp), modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        if (p.isSynced && !follow) {
            androidx.compose.material3.Surface(
                onClick = { follow = true }, shape = RoundedCornerShape(50), color = pal.paper3, shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            ) {
                Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerticalAlignCenter, null, tint = pal.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("К текущей строке", "Back to the line"), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * The line being sung, lit up to where the singing is: word by word with word timings, otherwise
 * evenly over the time a line like this takes (and never slower than until the next line).
 */
@Composable
private fun SungLine(line: dev.xvin.palimpsest.core.lyrics.LrcLine, endMs: Long, posMs: Long, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val text = line.text
    val sung = if (line.words != null) {
        val w = line.words!!
        val prog = line.wordProgress(posMs, endMs)
        var chars = 0f
        w.forEachIndexed { k, word -> chars += word.text.length * prog[k] }
        (chars / text.length.coerceAtLeast(1)).coerceIn(0f, 1f)
    } else {
        val span = minOf(endMs - line.timeMs, text.length * 70L + 600).coerceAtLeast(300)
        ((posMs - line.timeMs).toFloat() / span).coerceIn(0f, 1f)
    }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    Box {
        Text(text, style = style, color = color.copy(alpha = 0.45f), onTextLayout = { layout = it })
        Text(
            text, style = style, color = color,
            modifier = Modifier.drawWithContent {
                val l = layout ?: return@drawWithContent drawContent()
                val upTo = (sung * text.length).toInt().coerceIn(0, text.length)
                val path = androidx.compose.ui.graphics.Path()
                for (n in 0 until l.lineCount) {
                    val startChar = l.getLineStart(n)
                    val endChar = l.getLineEnd(n)
                    val top = l.getLineTop(n)
                    val bottom = l.getLineBottom(n)
                    when {
                        upTo >= endChar -> path.addRect(androidx.compose.ui.geometry.Rect(0f, top, this.size.width, bottom))
                        upTo > startChar -> path.addRect(androidx.compose.ui.geometry.Rect(0f, top, l.getHorizontalPosition(upTo, true), bottom))
                    }
                }
                clipPath(path) { this@drawWithContent.drawContent() }
            },
        )
    }
}

/** A pause in the singing: three dots that breathe while it lasts. */
@Composable
private fun PauseDots(active: Boolean, dot: androidx.compose.ui.unit.Dp, color: Color) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition()
    Row(horizontalArrangement = Arrangement.spacedBy(dot * 0.8f), modifier = Modifier.padding(vertical = dot)) {
        repeat(3) { k ->
            val a by pulse.animateFloat(
                0.3f, 1f,
                androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700, delayMillis = k * 180), androidx.compose.animation.core.RepeatMode.Reverse),
            )
            Box(Modifier.size(dot).graphicsLayer { alpha = if (active) a else 0.5f; val sc = if (active) 0.8f + 0.2f * a else 0.8f; scaleX = sc; scaleY = sc }.clip(CircleShape).background(color))
        }
    }
}

/**
 * Where the music is, every frame: the player reports it five times a second, and between reports
 * the clock carries it on, so the lyrics move smoothly.
 */
@Composable
fun rememberSmoothPosition(): androidx.compose.runtime.State<Long> {
    val graph = LocalGraph.current
    val st by graph.player.state.collectAsState()
    val pos = remember { androidx.compose.runtime.mutableLongStateOf(st.positionMs) }
    LaunchedEffect(st.positionMs, st.playing) {
        // Small differences are the report lagging behind the clock: keep going rather than step back.
        val base = if (kotlin.math.abs(st.positionMs - pos.longValue) < 250) maxOf(pos.longValue, st.positionMs) else st.positionMs
        pos.longValue = base
        if (!st.playing) return@LaunchedEffect
        val start = System.nanoTime()
        while (true) androidx.compose.runtime.withFrameNanos { pos.longValue = base + (it - start).coerceAtLeast(0) / 1_000_000 }
    }
    return pos
}

/** «tag» → «из файла»: a lyrics variant's source as people say it. */
fun lyricsSourceName(source: String): String = when (source) {
    LyricsService.SAVED -> t("сохранённый", "saved")
    LyricsService.TAG -> t("из тега файла", "from the file’s tag")
    LyricsService.LRC -> t("файл .lrc", ".lrc file")
    "Yandex Music" -> t("Яндекс Музыка", "Yandex Music")
    else -> source
}

/**
 * «Source: LRCLIB ▾» — every variant found for the track (saved, in the file, LRCLIB, NetEase,
 * Genius, Yandex), timed or not, with its first line; the picked one is shown and saved.
 */
@Composable
private fun LyricsSourceButton(track: Track, shown: Lyrics?, onPick: (Lyrics) -> Unit) {
    val graph = LocalGraph.current
    val pal = LocalPal.current
    var open by remember { mutableStateOf(false) }
    Box {
        PButton(
            shown?.let { lyricsSourceName(it.source).replaceFirstChar(Char::uppercase) } ?: t("Источник", "Source"), { open = true },
            icon = Icons.AutoMirrored.Rounded.Notes, kind = Kind.GHOST, trailingIcon = Icons.Rounded.ExpandMore,
        )
        if (open) {
            val variants by produceState<List<Lyrics>?>(null, track.id) { value = runCatching { graph.lyrics.variants(track) }.getOrDefault(emptyList()) }
            androidx.compose.material3.DropdownMenu(
                true, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
                shape = RoundedCornerShape(Radius.lg), containerColor = pal.paper2, shadowElevation = 18.dp, border = androidx.compose.foundation.BorderStroke(1.dp, pal.line),
            ) {
                val list = variants
                when {
                    list == null -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spinner(size = 16.dp); Spacer(Modifier.width(10.dp)); Text(t("Ищу во всех источниках…", "Looking everywhere…"), style = MaterialTheme.typography.bodyMedium, color = pal.muted)
                    }
                    list.isEmpty() -> Text(t("Нигде нет", "Nowhere to be found"), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = pal.muted)
                    else -> list.forEach { l ->
                        val text = l.synced ?: l.plain.orEmpty()
                        val first = Lrc.parse(text).lines.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
                        val same = shown != null && (shown.synced ?: shown.plain).orEmpty().trim() == text.trim()
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Column {
                                    Text(lyricsSourceName(l.source).replaceFirstChar(Char::uppercase) + " · " + (if (l.synced != null) t("по времени", "timed") else t("без времени", "untimed")), style = Type.rowTitle)
                                    Text(first, color = pal.muted, style = Type.rowSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            onClick = { open = false; graph.lyrics.save(track, l); onPick(l) },
                            trailingIcon = if (same) { { Icon(Icons.Rounded.Check, null, tint = pal.text, modifier = Modifier.size(18.dp)) } } else null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The full-window player, laid out for the window it's in: wide — cover and lyrics side by side,
 * narrow or tall — one above the other; with lyrics off, just a big cover. Text scales with width.
 * Palimpsest: blurred cover behind; Lane: the cover itself, edge to edge, melting into its colour.
 */
@Composable
fun NowPlayingView() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val pal = LocalPal.current
    val st by graph.player.state.collectAsState()
    val t = st.current ?: return
    val model by produceState<Any?>(t.coverUrl, t.id) { value = graph.covers.model(t) }
    val style = LocalStyle.current
    val lane = style == DesktopStyle.LANE
    val tint = LocalTint.current
    val deep = androidx.compose.ui.graphics.lerp(Color.Black, tint, 0.5f)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(pal.paper)) {
        val w = maxWidth
        val h = maxHeight
        val wide = w > h * 1.15f && w >= 820.dp
        val scale = (w.value / 1400f).coerceIn(0.7f, 1.3f)
        val titleStyle = MaterialTheme.typography.displayLarge.copy(fontSize = (40 * scale).coerceAtLeast(26f).sp, lineHeight = (46 * scale).coerceAtLeast(31f).sp)
        // Backdrop.
        if (lane) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(deep, pal.paper))))
        } else if (style == DesktopStyle.COVER) {
            // «Обложка»: a glow of the cover's colour from the upper left, falling to the page.
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(
                // Darkened a little: white titles and lyrics have to read over a pale cover too.
                0f to (if (pal.light) androidx.compose.ui.graphics.lerp(tint, Color.White, 0.55f) else androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.22f)),
                0.45f to androidx.compose.ui.graphics.lerp(tint, pal.paper, 0.55f), 1f to pal.paper,
                center = androidx.compose.ui.geometry.Offset(w.value * 0.3f * 1.5f, h.value * 0.25f * 1.5f), radius = maxOf(w.value, h.value) * 1.6f,
            )))
        } else if (style == DesktopStyle.CONSOLE) {
            // «Пульт»: the plain panel; the cover is an exhibit, not a backdrop.
        } else {
            if (model != null) AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(64.dp).graphicsLayer { alpha = 0.5f })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(pal.paper.copy(alpha = 0.4f), pal.paper))))
        }
        @Composable
        fun Titles(color: Color = pal.text) {
            Text(t.title, style = titleStyle, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Each artist and the album are links to their pages.
            val nav = LocalNav.current
            // Links that look like the rest of the line (no underline, no link blue); pressing dims them.
            val plain = androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = 0.7f), textDecoration = androidx.compose.ui.text.style.TextDecoration.None), pressedStyle = androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = 0.4f)))
            val credits = androidx.compose.ui.text.buildAnnotatedString {
                fun link(label: String, open: () -> Unit) = withLink(androidx.compose.ui.text.LinkAnnotation.Clickable(label, plain) { open() }) { append(label) }
                val names = t.artists.ifEmpty { listOf(t.artist) }
                if (names.joinToString(", ") != t.artist) link(t.artist) { nav.go(Screen.Artist(names.first())) }
                else names.forEachIndexed { i, a -> if (i > 0) append(", "); link(a) { nav.go(Screen.Artist(a)) } }
                t.album?.takeIf { it != t.title }?.let { a ->
                    append(" · ")
                    link(a) { nav.go(Screen.Album(a, t.albumArtist ?: t.artist, t.remoteAlbumId?.takeIf { t.remoteId != null }, t.service)) }
                }
                t.year?.takeIf { style == DesktopStyle.CONSOLE }?.let { append(" · $it") }
            }
            Text(
                credits, color = color.copy(alpha = 0.7f),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
            // «Пульт»: the facts of the file under the title, lossless in cyan.
            if (style == DesktopStyle.CONSOLE) {
                val cyan = if (pal.light) Color(0xFF00788A) else Color(0xFF59D6E6)
                val lossless = t.codec?.lowercase()?.let { c -> listOf("flac", "alac", "wav", "aiff", "ape", "wv").any { c.contains(it) } } == true
                val chips = listOfNotNull(t.codec?.uppercase()?.let { it to lossless }, t.bitrateKbps?.let { t("$it кбит/с", "$it kbps") to false }, (if (t.path == null) t.service.name.lowercase().replaceFirstChar { it.uppercase() } else null)?.let { it to false })
                if (chips.isNotEmpty()) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { (text, hi) ->
                        Text(text, Modifier.border(1.dp, if (hi) cyan.copy(alpha = 0.5f) else pal.line, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, color = if (hi) cyan else pal.muted)
                    }
                }
            }
        }
        val spectrumColor = if (style == DesktopStyle.CONSOLE) LocalAccent.current.copy(alpha = 0.6f) else pal.text.copy(alpha = 0.32f)
        // Lyrics on and off cross-fade, and the cover flies between its two places (see CoverFlight).
        androidx.compose.animation.AnimatedContent(
            nav.bigLyrics,
            transitionSpec = { androidx.compose.animation.fadeIn(tween(300, delayMillis = 60)) togetherWith androidx.compose.animation.fadeOut(tween(220)) },
        ) { lyrics ->
        when {
            // Wide, Lane: the cover fills the left part edge to edge.
            wide && lane && lyrics -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxHeight().widthIn(max = w * 0.55f).aspectRatio(1f, matchHeightConstraintsFirst = true)) {
                    if (model != null) AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().coverSpot(big = true, corner = 0.dp, lyrics = lyrics))
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.55f to Color.Transparent, 1f to deep)))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
                    Column(Modifier.align(Alignment.BottomStart).padding(32.dp)) { Titles(Color.White) }
                }
                LyricsView(Modifier.weight(1f).fillMaxHeight().padding(40.dp), big = true, scale = scale)
            }
            wide && lyrics -> Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 48.dp, top = 64.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                CoverWithInfo(Modifier.weight(1f).fillMaxHeight(), w, centered = false, cover = { androidx.compose.animation.Crossfade(t.id to model, Modifier.coverSpot(big = true, corner = 18.dp, lyrics = lyrics), animationSpec = androidx.compose.animation.core.tween(450)) { (_, m) -> Artwork(m, t.album ?: t.title, Modifier.fillMaxSize(), 18.dp, artist = t.albumArtist ?: t.artist) } }) {
                    Titles()
                    Spacer(Modifier.height(16.dp))
                    Spectrum(Modifier.fillMaxWidth().height(44.dp), spectrumColor)
                }
                LyricsView(Modifier.weight(1.2f).fillMaxHeight(), big = true, scale = scale)
            }
            // Narrow or tall with lyrics: a compact header, the lyrics below it.
            lyrics -> Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp)) {
                Row(Modifier.padding(start = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(model, t.album ?: t.title, Modifier.size(minOf(w * 0.22f, 120.dp)).coverSpot(big = true, corner = 12.dp, lyrics = lyrics), 12.dp, artist = t.albumArtist ?: t.artist)
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Titles()
                        if (!lane) { Spacer(Modifier.height(10.dp)); Spectrum(Modifier.widthIn(max = 360.dp).fillMaxWidth().height(28.dp), spectrumColor) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                LyricsView(Modifier.weight(1f).fillMaxWidth(), big = true, scale = scale)
            }
            // Lyrics off: the cover as big as the window allows.
            else -> CoverWithInfo(Modifier.fillMaxSize().padding(32.dp), minOf(w * 0.8f, h * 0.68f), centered = true, cover = { androidx.compose.animation.Crossfade(t.id to model, Modifier.coverSpot(big = true, corner = if (lane) 6.dp else 18.dp, lyrics = lyrics), animationSpec = androidx.compose.animation.core.tween(450)) { (_, m) -> Artwork(m, t.album ?: t.title, Modifier.fillMaxSize(), if (lane) 6.dp else 18.dp, artist = t.albumArtist ?: t.artist) } }) {
                Titles()
                if (!lane) { Spacer(Modifier.height(12.dp)); Spectrum(Modifier.fillMaxWidth().height(40.dp), spectrumColor) }
            }
        }
        }
        // On a soft disc, so they read over any cover.
        val onArt = if (lane || !pal.light) Color.White else pal.text
        @Composable
        fun Corner(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, align: Alignment, insetEnd: Dp = 0.dp, onClick: () -> Unit) {
            Box(Modifier.align(align).padding(end = insetEnd).padding(12.dp).clip(CircleShape).background(if (lane || !pal.light) Color.Black.copy(alpha = 0.28f) else pal.paper.copy(alpha = 0.6f))) {
                PIconButton(icon, description, onClick, size = 36.dp, iconSize = 22.dp, tint = onArt)
            }
        }
        Corner(Icons.Rounded.MoreHoriz, t("Действия", "Actions"), Alignment.TopEnd) { nav.openMenu(graph.library.get(t.id) ?: t) }
        graph.library.get(t.id)?.let { track ->
            Corner(Icons.Rounded.Movie, t("Клип к треку", "Companion clip"), Alignment.TopEnd, insetEnd = 48.dp) {
                nav.dialog = TrackDialog.Companion(track)
            }
        }
        Corner(Icons.Rounded.KeyboardArrowDown, t("Свернуть", "Collapse"), Alignment.TopStart) { nav.nowPlaying = false }
    }
}

/**
 * A square cover with the titles and spectrum under it, all as wide as the cover. The cover gives way
 * (down from [maxSide]) so the part below always fits — otherwise a tall cover squeezed the spectrum flat.
 */
@Composable
private fun CoverWithInfo(modifier: Modifier, maxSide: Dp, centered: Boolean, cover: @Composable () -> Unit, info: @Composable ColumnScope.() -> Unit) {
    SubcomposeLayout(modifier) { c ->
        val gap = 20.dp.roundToPx()
        var side = minOf(c.maxWidth, maxSide.roundToPx())
        var below = subcompose(0) { Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start, content = info) }
            .single().measure(Constraints.fixedWidth(side))
        // A narrower column may wrap the title onto another line, so measure again at the new width.
        for (pass in 1..2) {
            val fits = (c.maxHeight - gap - below.height).coerceAtLeast(0)
            if (side <= fits) break
            side = fits
            below = subcompose(pass) { Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start, content = info) }
                .single().measure(Constraints.fixedWidth(side))
        }
        side = minOf(side, (c.maxHeight - gap - below.height).coerceAtLeast(0))
        val art = subcompose("cover", cover).single().measure(Constraints.fixed(side, side))
        val width = c.maxWidth
        val x = if (centered) (width - maxOf(side, below.width)) / 2 else 0
        val y = (c.maxHeight - side - gap - below.height).coerceAtLeast(0) / 2
        layout(width, c.maxHeight) {
            art.place(x, y)
            below.place(x, y + side + gap)
        }
    }
}

/** The spectrum of what's playing, straight from the shared analyser. */
@Composable
fun Spectrum(modifier: Modifier, color: Color = LocalAccent.current) {
    val levels by rememberLevels()
    androidx.compose.foundation.Canvas(modifier) {
        val n = levels.size
        val slot = size.width / n
        levels.forEachIndexed { i, v ->
            val h = (v.coerceIn(0f, 1f) * size.height).coerceAtLeast(2f)
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(i * slot + slot * 0.15f, size.height - h), androidx.compose.ui.geometry.Size(slot * 0.7f, h), androidx.compose.ui.geometry.CornerRadius(slot * 0.35f))
        }
    }
}
