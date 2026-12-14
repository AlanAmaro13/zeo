package dev.amarox.zeo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material3.Icon
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.amarox.zeo.LyricsData
import dev.amarox.zeo.Playback
import dev.amarox.zeo.Playlists
import dev.amarox.zeo.R
import dev.amarox.zeo.SongInfo
import dev.amarox.zeo.Stats
import dev.amarox.zeo.loadSongInfo
import androidx.compose.ui.platform.LocalUriHandler
import kotlin.math.roundToInt
import dev.amarox.zeo.formatTime
import dev.amarox.zeo.lineAt
import dev.amarox.zeo.loadLyrics
import dev.amarox.zeo.parseLrc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Compose-observable mirror of the player. [version] bumps when the playlist or the current song changes. */
class PlayerState(val player: Player) : Player.Listener {
    var isPlaying by mutableStateOf(player.isPlaying)
    var item by mutableStateOf(player.currentMediaItem)
    var duration by mutableLongStateOf(player.duration)
    var repeat by mutableIntStateOf(player.repeatMode)
    var version by mutableIntStateOf(0)

    override fun onEvents(player: Player, events: Player.Events) {
        isPlaying = player.isPlaying
        item = player.currentMediaItem
        duration = player.duration
        repeat = player.repeatMode
        if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) version++
    }
}

@Composable
fun rememberPlayerState(player: Player): PlayerState {
    val state = remember(player) { PlayerState(player) }
    DisposableEffect(player) {
        player.addListener(state)
        onDispose { player.removeListener(state) }
    }
    return state
}

@Composable
private fun rememberPosition(player: Player) = produceState(player.currentPosition, player) {
    while (true) {
        value = player.currentPosition
        delay(250)
    }
}

private val MediaItem?.titleText get() = this?.mediaMetadata?.title?.toString().orEmpty()

/** Bottom bar: progress line, song, play / pause, next (the viewer's `.v-mini`). */
@Composable
fun MiniPlayer(state: PlayerState, onOpen: () -> Unit) {
    val c = LocalInox.current
    val position by rememberPosition(state.player)
    val fraction = if (state.duration > 0) (position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f
    val openLabel = stringResource(R.string.open_player) + ": " + state.item.titleText
    Column(Modifier.background(c.raised).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.line)) {
            Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(c.steel))
        }
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(onClickLabel = openLabel, onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                Cover(state.item, Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { SongText(state.item, Type.title) }
            }
            PlayBtn(state.isPlaying, { if (state.isPlaying) state.player.pause() else state.player.play() }, 44.dp)
            IconBtn(R.drawable.ic_next, stringResource(R.string.next), { state.player.seekToNext() })
        }
    }
}

/** Title and artist; [full] wraps them instead of cutting them off with "…". */
@Composable
private fun SongText(item: MediaItem?, style: androidx.compose.ui.text.TextStyle, sub: String? = null, full: Boolean = false) {
    val c = LocalInox.current
    val lines = if (full) Int.MAX_VALUE else 1
    Text(item.titleText, color = c.text, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)
    Text(
        sub ?: item?.mediaMetadata?.artist?.toString() ?: stringResource(R.string.unknown_artist),
        color = c.muted, style = Type.sub, maxLines = lines, overflow = TextOverflow.Ellipsis,
    )
}

/** Full-screen player: cover or lyrics, heart, seek, shuffle / repeat, Up next and Then (the viewer's `.v-now`). */
@Composable
fun NowPlayingScreen(state: PlayerState, playlists: Playlists, onClose: () -> Unit) {
    val c = LocalInox.current
    val p = state.player
    val item = state.item ?: return
    val position by rememberPosition(p)
    var dragging by remember { mutableStateOf<Float?>(null) }
    var pane by rememberSaveable { mutableStateOf("cover") } // "cover" | "lyrics" | "info"
    val duration = state.duration.coerceAtLeast(0)
    val favName = stringResource(R.string.favorites_name)
    BackHandler(onBack = onClose)

    Column(
        Modifier.fillMaxSize().background(c.bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        val locale = LocalConfiguration.current.locales[0]
        val shareTitle = stringResource(R.string.share_story)
        val nowPlaying = stringResource(R.string.story_now_playing)
        Box(Modifier.fillMaxWidth()) {
            IconBtn(R.drawable.ic_chevron_down, stringResource(R.string.close), onClose, Modifier.align(Alignment.Center), size = 32.dp)
            IconBtn(R.drawable.ic_share, shareTitle, {
                val pos = p.currentPosition
                scope.launch {
                    val img = withContext(Dispatchers.Default) { Story.render(ctx, item, pos, duration, c, design, nowPlaying, locale) }
                    Story.share(ctx, img, shareTitle)
                }
            }, Modifier.align(Alignment.CenterEnd))
        }
        val art = Modifier.fillMaxWidth().aspectRatio(1f)
        when (pane) {
            "lyrics" -> LyricsView(item, position, { p.seekTo(it) }, art)
            "info" -> InfoView(item, art)
            else -> Cover(item, art)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SongText(item, Type.h2, listOfNotNull(item.mediaMetadata.artist, item.mediaMetadata.albumTitle).joinToString(" · ").ifEmpty { null }, full = true)
            }
            val fav = playlists.isFav(item.mediaId)
            IconBtn(if (fav) R.drawable.ic_heart else R.drawable.ic_heart_outline, stringResource(if (fav) R.string.unfav else R.string.fav),
                { playlists.toggleFav(item.mediaId, favName) }, on = fav)
            IconBtn(R.drawable.ic_lyrics, stringResource(R.string.lyrics), { pane = if (pane == "lyrics") "cover" else "lyrics" }, on = pane == "lyrics")
            IconBtn(R.drawable.ic_info, stringResource(R.string.info), { pane = if (pane == "info") "cover" else "info" }, on = pane == "info")
        }


        val fraction = dragging ?: if (duration > 0) position.toFloat() / duration else 0f
        val seekLabel = stringResource(R.string.seek)
        val shown = dragging?.let { (it * duration).toLong() } ?: position
        Column {
            Slider(
                fraction.coerceIn(0f, 1f), { dragging = it },
                Modifier.semantics { contentDescription = seekLabel; stateDescription = "${formatTime(shown)} / ${formatTime(duration)}" },
                enabled = duration > 0,
                onValueChangeFinished = { dragging?.let { p.seekTo((it * duration).toLong()) }; dragging = null },
                colors = SliderDefaults.colors(thumbColor = c.text, activeTrackColor = c.steel, inactiveTrackColor = c.line),
            )
            Row {
                Label(formatTime(shown))
                Spacer(Modifier.weight(1f))
                Label(formatTime(duration))
            }
        }

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle), { Playback.toggleShuffle(p) }, on = Playback.shuffle)
            IconBtn(R.drawable.ic_previous, stringResource(R.string.previous), { p.seekToPrevious() }, size = 32.dp)
            PlayBtn(state.isPlaying, { if (state.isPlaying) p.pause() else p.play() }, 72.dp)
            IconBtn(R.drawable.ic_next, stringResource(R.string.next), { p.seekToNext() }, size = 32.dp)
            val repeatLabel = stringResource(
                when (state.repeat) { Player.REPEAT_MODE_ALL -> R.string.repeat_all; Player.REPEAT_MODE_ONE -> R.string.repeat_one; else -> R.string.repeat_off }
            )
            Box {
                IconBtn(R.drawable.ic_repeat, repeatLabel, { Playback.cycleRepeat(p) }, on = state.repeat != Player.REPEAT_MODE_OFF)
                if (state.repeat == Player.REPEAT_MODE_ONE) Text("1", Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp), c.text, fontSize = 10.sp, style = Type.label)
            }
        }

        RatingSection(item.mediaId)

        // Read version so the lists follow playlist changes.
        state.version
        val cur = p.currentMediaItemIndex
        val k = Playback.queuedCount(p)
        if (k > 0) {
            Label(stringResource(R.string.up_next), Modifier.padding(top = 12.dp))
            val base = cur + 1
            ReorderList(k, { a, b -> p.moveMediaItem(base + a, base + b) }) { i, handle ->
                val x = p.getMediaItemAt(base + i)
                QueueRow(x) {
                    IconBtn(R.drawable.ic_close, stringResource(R.string.remove) + ": " + x.titleText, { Playback.removeQueued(p, i) })
                    DragHandle(handle)
                }
            }
        }
        val from = cur + 1 + k
        val then = minOf(p.mediaItemCount - from, 20).coerceAtLeast(0)
        if (then > 0) {
            Label(stringResource(R.string.then_list), Modifier.padding(top = 12.dp))
            ReorderList(then, { a, b -> p.moveMediaItem(from + a, from + b) }) { i, handle ->
                val x = p.getMediaItemAt(from + i)
                QueueRow(x, Modifier.clickable(role = Role.Button) { Playback.jump(p, from + i) }) { DragHandle(handle) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * The song's score, as its own section. Rated: a big "9/10" with ten small bars; tap Change to edit.
 * Not rated (or editing): a 0–10 slider, where 0 means not rated.
 */
@Composable
private fun RatingSection(id: String) {
    val c = LocalInox.current
    val ctx = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val rating = Stats.ratings[id]
    var editing by remember(id) { mutableStateOf(false) }
    var drag by remember(id) { mutableStateOf<Float?>(null) }
    val label = stringResource(R.string.rating)
    // Done sits in the header (always 48dp tall) so the buttons below never move when it appears
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(label, Modifier.weight(1f))
        if (rating != null && editing) Act(stringResource(R.string.done), { editing = false })
    }
    if (rating != null && !editing) Row(
        Modifier.fillMaxWidth().panel().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Stats.format(rating, locale), color = c.text, style = Type.display)
        Text("/10", Modifier.padding(start = 2.dp, top = 12.dp), c.muted, style = Type.h2)
        Spacer(Modifier.width(16.dp))
        // 10 rising bars; the one the rating ends in is filled part way (8.5 = 8 full bars and half of the 9th)
        Row(Modifier.weight(1f).height(20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            for (i in 1..10) Box(Modifier.weight(1f).fillMaxHeight(0.35f + i * 0.065f).background(c.line, BrandShape)) {
                val fill = (rating - (i - 1)).coerceIn(0f, 1f)
                if (fill > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(c.steel, BrandShape))
            }
        }
        Act(stringResource(R.string.change), { editing = true })
    } else {
        val value = drag ?: rating ?: 0f
        val step = 0.1f
        val nudge = { d: Float -> val v = Stats.round((value + d).coerceIn(0f, 10f)); Stats.rate(ctx, id, v); editing = true }
        Slider(
            value, { drag = Stats.round(it); editing = true },
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            valueRange = 0f..10f, steps = 99, // 0.1 apart
            onValueChangeFinished = { drag?.let { Stats.rate(ctx, id, it) }; drag = null },
            colors = SliderDefaults.colors(
                thumbColor = c.text, activeTrackColor = c.steel, inactiveTrackColor = c.line,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
            ),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Act("−" + Stats.format(step, locale), { nudge(-step) }, outlined = true)
            Text(
                if (value == 0f) stringResource(R.string.unrated) else stringResource(R.string.rating_value, Stats.format(value, locale)),
                Modifier.weight(1f).padding(horizontal = 12.dp), c.text, style = Type.title, maxLines = 1, textAlign = TextAlign.Center,
            )
            Act("+" + Stats.format(step, locale), { nudge(step) }, outlined = true)
        }
    }
}

/** Song info in place of the cover: Wikipedia summaries plus MusicBrainz facts. Fetched only when opened. */
@Composable
private fun InfoView(item: MediaItem, modifier: Modifier) {
    val c = LocalInox.current
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val result by produceState<Result<SongInfo>?>(null, item.mediaId) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { loadSongInfo(ctx, item) } }
    }
    val info = result?.getOrNull()
    val message = when {
        result == null -> stringResource(R.string.info_loading)
        result!!.isFailure -> stringResource(R.string.info_offline)
        info!!.isEmpty -> stringResource(R.string.info_none)
        else -> null
    }
    Box(modifier.panel()) {
        if (message != null) Text(message, Modifier.align(Alignment.Center).padding(24.dp), c.muted, style = Type.body, textAlign = TextAlign.Center)
        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val facts = listOfNotNull(
                info!!.released?.let { stringResource(R.string.info_released, it) },
                info.tags.takeIf { it.isNotEmpty() }?.joinToString(", "),
            )
            if (facts.isNotEmpty()) Text(facts.joinToString(" · "), color = c.steel, style = Type.sub)
            for ((head, w) in listOf(R.string.info_song to info.song, R.string.info_artist to info.artist)) {
                if (w == null) continue
                Label(stringResource(head), Modifier.padding(top = 6.dp))
                Text(w.title, color = c.text, style = Type.title)
                Text(w.extract, color = c.muted, style = Type.body)
                Act(stringResource(R.string.read_more), { uri.openUri(w.url) })
            }
            Label(stringResource(R.string.info_source), Modifier.padding(top = 6.dp), color = c.muted)
        }
    }
}

/**
 * Rows reordered with a finger: press and hold a row, or drag its handle, and move it; the rows in between slide
 * aside. TalkBack gets "Move up" / "Move down" actions instead. [row] gets the handle's drag modifier.
 */
@Composable
private fun ReorderList(count: Int, onMove: (from: Int, to: Int) -> Unit, row: @Composable (i: Int, handle: Modifier) -> Unit) {
    val c = LocalInox.current
    val move by rememberUpdatedState(onMove)
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    var rowH by remember { mutableIntStateOf(1) }
    fun targetOf(i: Int) = (i + (dy / rowH).roundToInt()).coerceIn(0, count - 1)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    Column {
        for (i in 0 until count) key(i) {
            val d = dragging
            val shift = if (d == null || d == i) 0f else targetOf(d).let { t ->
                when (i) { in (d + 1)..t -> -rowH.toFloat(); in t until d -> rowH.toFloat(); else -> 0f }
            }
            val slide by animateFloatAsState(shift, label = "slide")
            val start: (Offset) -> Unit = { dragging = i; dy = 0f }
            val drag: (PointerInputChange, Offset) -> Unit = { ch, o -> ch.consume(); dy += o.y }
            val end: () -> Unit = { val t = targetOf(i); dragging = null; dy = 0f; if (t != i) move(i, t) }
            val cancel: () -> Unit = { dragging = null; dy = 0f }
            Box(
                Modifier.zIndex(if (d == i) 1f else 0f)
                    .onSizeChanged { rowH = it.height.coerceAtLeast(1) }
                    .graphicsLayer { translationY = if (d == i) dy else slide }
                    .then(if (d == i) Modifier.panel(color = c.raised) else Modifier)
                    .pointerInput(i, count) { detectDragGesturesAfterLongPress(start, end, cancel, drag) }
                    .semantics {
                        customActions = listOfNotNull(
                            if (i > 0) CustomAccessibilityAction(up) { move(i, i - 1); true } else null,
                            if (i < count - 1) CustomAccessibilityAction(down) { move(i, i + 1); true } else null,
                        )
                    },
            ) { row(i, Modifier.pointerInput(i, count) { detectDragGestures(start, end, cancel, drag) }) }
        }
    }
}

/** The ≡ grip: dragging it moves the row right away (no long press). */
@Composable
private fun DragHandle(modifier: Modifier) =
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_drag), null, Modifier.size(24.dp), tint = LocalInox.current.steel)
    }

@Composable
private fun QueueRow(x: MediaItem, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(x, Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { SongText(x, Type.title) }
        actions()
    }
}

/** Lyrics in place of the cover: synced lines follow playback (tap one to jump there), plain lyrics scroll. Fetched only when opened. */
@Composable
private fun LyricsView(item: MediaItem, positionMs: Long, onSeek: (Long) -> Unit, modifier: Modifier) {
    val c = LocalInox.current
    val ctx = LocalContext.current
    val embedded = Playback.embeddedLyrics?.takeIf { it.first == item.mediaId }?.second
    val result by produceState<Result<LyricsData>?>(null, item.mediaId, embedded) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { loadLyrics(ctx, item, embedded) } }
    }
    val data = result?.getOrNull()
    val lines = remember(data) { data?.synced?.let(::parseLrc).orEmpty() }
    BoxWithConstraints(modifier) {
        val message = when {
            result == null -> stringResource(R.string.lyrics_loading)
            result!!.isFailure -> stringResource(R.string.lyrics_offline)
            lines.isEmpty() && data?.plain == null -> stringResource(if (data?.instrumental == true) R.string.instrumental else R.string.no_lyrics)
            else -> null
        }
        when {
            message != null -> Text(message, Modifier.align(Alignment.Center), c.muted, style = Type.body, textAlign = TextAlign.Center)
            lines.isNotEmpty() -> {
                val at = lineAt(lines, positionMs / 1000.0)
                val list = rememberLazyListState()
                LaunchedEffect(at) { if (at >= 0) list.animateScrollToItem(at) }
                // half-height padding keeps the current line near the middle
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = maxHeight / 2 - 24.dp)) {
                    itemsIndexed(lines) { i, l ->
                        Text(
                            l.text.ifEmpty { "♪" },
                            Modifier.fillMaxWidth().clickable(role = Role.Button) { onSeek((l.t * 1000).toLong()) }.padding(vertical = 6.dp, horizontal = 4.dp),
                            if (i == at) c.text else c.muted, style = Type.lyric,
                        )
                    }
                }
            }
            else -> Text(data!!.plain!!, Modifier.fillMaxSize().verticalScroll(rememberScrollState()), c.text, style = Type.body)
        }
    }
}
