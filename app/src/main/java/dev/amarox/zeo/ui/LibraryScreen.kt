package dev.amarox.zeo.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.runtime.derivedStateOf
import dev.amarox.zeo.Stats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import dev.amarox.zeo.Playback
import dev.amarox.zeo.Playlist
import dev.amarox.zeo.Playlists
import dev.amarox.zeo.R
import dev.amarox.zeo.formatTime
import java.text.Collator

enum class Tab(val label: Int) { SONGS(R.string.tab_songs), ARTISTS(R.string.tab_artists), ALBUMS(R.string.tab_albums), FAVORITES(R.string.tab_favorites), PLAYLISTS(R.string.tab_playlists) }
enum class Order(val label: Int) {
    AZ(R.string.order_az), ZA(R.string.order_za), ARTIST(R.string.order_artist), SHORT(R.string.order_short), LONG(R.string.order_long),
    MOST(R.string.order_most), LEAST(R.string.order_least), RATED(R.string.order_rated), RANDOM(R.string.order_random),
}

private val MediaItem.title get() = mediaMetadata.title?.toString().orEmpty()
private val MediaItem.artist get() = mediaMetadata.artist?.toString()
private val MediaItem.seconds get() = (mediaMetadata.durationMs ?: 0) / 1000

/** The viewer's main view: search, tabs, lists, artist / album / playlist pages. Tab, order and length survive restarts. */
@Composable
fun LibraryScreen(songs: List<MediaItem>?, state: PlayerState?, playlists: Playlists, ask: Ask, onSettings: () -> Unit, onDelete: (MediaItem) -> Unit, modifier: Modifier) {
    val c = LocalInox.current
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var tab by remember { mutableStateOf(Tab.entries.find { it.name == prefs.getString("tab", null) } ?: Tab.SONGS) }
    var order by remember { mutableStateOf(Order.entries.find { it.name == prefs.getString("order", null) } ?: Order.AZ) }
    var grid by remember { mutableStateOf(prefs.getBoolean("grid", false)) }
    LaunchedEffect(tab, order, grid) { prefs.edit { putString("tab", tab.name).putString("order", order.name).putBoolean("grid", grid) } }
    var query by rememberSaveable { mutableStateOf("") }
    var openKind by rememberSaveable { mutableStateOf<String?>(null) } // "artist" | "album" | "playlist"
    var openKey by rememberSaveable { mutableStateOf("") }
    var rank by remember { mutableStateOf(emptyMap<String, Double>()) }
    BackHandler(openKind != null) { openKind = null }

    val all = songs.orEmpty()
    val byId = remember(all) { all.associateBy { it.mediaId } }
    val collator = remember { Collator.getInstance().apply { strength = Collator.PRIMARY } }
    val unknown = stringResource(R.string.unknown)
    fun keyOf(x: MediaItem, kind: String) =
        (if (kind == "artist") x.mediaMetadata.artist else x.mediaMetadata.albumTitle)?.toString()?.takeIf { it.isNotBlank() } ?: unknown
    val q = query.trim().lowercase()
    fun hit(x: MediaItem) = q.isEmpty() || listOf(x.title, x.artist, x.mediaMetadata.albumTitle?.toString()).any { it?.lowercase()?.contains(q) == true }
    val byTitle = compareBy(collator) { x: MediaItem -> x.title }
    val sort = when (order) {
        Order.AZ -> byTitle
        Order.ZA -> byTitle.reversed()
        Order.ARTIST -> compareBy(collator) { x: MediaItem -> x.artist.orEmpty() }.then(byTitle)
        Order.SHORT -> compareBy { x: MediaItem -> x.seconds }
        Order.LONG -> compareByDescending { x: MediaItem -> x.seconds }
        Order.MOST -> compareByDescending { x: MediaItem -> Stats.plays[x.mediaId] ?: 0 }.then(byTitle)
        Order.LEAST -> compareBy { x: MediaItem -> Stats.plays[x.mediaId] ?: 0 }.then(byTitle)
        Order.RATED -> compareByDescending { x: MediaItem -> Stats.ratings[x.mediaId] ?: -1f }.then(byTitle)
        Order.RANDOM -> compareBy { x: MediaItem -> rank[x.mediaId] ?: 0.0 }
    }
    fun groups(kind: String) = all.groupBy { keyOf(it, kind) }
        .filter { (k, xs) -> q.isEmpty() || k.lowercase().contains(q) || xs.any(::hit) }
        .toSortedMap(collator).toList()

    val openPl = if (openKind == "playlist") playlists.lists.find { it.id == openKey } else null
    // Filtering and sorting run only when an input changes, not on every player tick (part of the scroll-lag fix).
    val items: List<MediaItem> by remember(all, q, order, rank, tab, openKind, openKey) {
        derivedStateOf {
            when {
                openKind == "playlist" -> playlists.lists.find { it.id == openKey }?.tracks?.mapNotNull(byId::get).orEmpty()
                openKind != null -> all.filter { keyOf(it, openKind!!) == openKey }
                    .sortedWith(compareBy(collator) { x: MediaItem -> x.mediaMetadata.albumTitle?.toString().orEmpty() }.then(byTitle))
                tab == Tab.SONGS -> all.filter(::hit).sortedWith(sort)
                tab == Tab.FAVORITES -> playlists.favorites?.tracks?.mapNotNull(byId::get)?.filter(::hit).orEmpty()
                else -> emptyList()
            }
        }
    }
    val showList = openKind != null || tab == Tab.SONGS || tab == Tab.FAVORITES
    val player = state?.player
    val favName = stringResource(R.string.favorites_name)
    val queuedMsg = stringResource(R.string.queued)
    val toast = { text: String -> Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show() }
    val namePrompt = stringResource(R.string.name_prompt)
    val addedFmt = stringResource(R.string.added)

    val rowActions = RowActions(
        isFav = playlists::isFav,
        onFav = { playlists.toggleFav(it.mediaId, favName) },
        onPlayNext = { player?.let { p -> Playback.playNext(p, it); toast(queuedMsg) } },
        onAddQueue = { player?.let { p -> Playback.addToQueue(p, it); toast(queuedMsg) } },
        lists = playlists.lists,
        onAddTo = { pl, x -> playlists.add(pl, x.mediaId); toast(addedFmt.format(pl.name)) },
        onNew = { x -> ask.prompt(namePrompt, "") { name -> playlists.create(name, x.mediaId); toast(addedFmt.format(name)) } },
        onRemove = openPl?.let { pl -> { x: MediaItem -> playlists.remove(pl, x.mediaId) } },
        onDelete = onDelete,
    )

    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SignedLogo()
            Spacer(Modifier.weight(1f))
            IconBtn(R.drawable.ic_tune, stringResource(R.string.settings), onSettings)
        }
        SearchField(query, { query = it; openKind = null }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tab.entries.forEach { t -> Chip(stringResource(t.label), tab == t && openKind == null) { tab = t; openKind = null } }
        }
        Spacer(Modifier.height(8.dp))

        when {
            songs == null -> Label(stringResource(R.string.loading), Modifier.padding(20.dp))
            all.isEmpty() -> EmptyState(Modifier.weight(1f))
            showList -> Box(Modifier.weight(1f)) {
              val gridState = rememberLazyGridState()
              // A–Z bar: songs tab in an alphabetical order (title or artist)
              val letterOf: ((MediaItem) -> String)? = when {
                  tab != Tab.SONGS || openKind != null || items.size < 12 -> null
                  order == Order.AZ || order == Order.ZA -> { x -> initial(x.title) }
                  order == Order.ARTIST -> { x -> initial(x.artist.orEmpty()) }
                  else -> null
              }
              val header = (if (openKind != null) 1 else 0) + 1 + (if (tab == Tab.SONGS && openKind == null) 1 else 0)
              LazyVerticalGrid(
                if (grid) GridCells.Adaptive(150.dp) else GridCells.Fixed(1), Modifier.fillMaxSize(), gridState,
                contentPadding = PaddingValues(bottom = 16.dp, end = if (letterOf != null) 16.dp else 0.dp),
              ) {
                val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                if (openKind != null) item(span = full) {
                    DetailHead(
                        title = openPl?.name ?: openKey, cover = items.firstOrNull().takeIf { openKind == "album" },
                        onBack = { openKind = null },
                        playlist = openPl, ask = ask, playlists = playlists, onDeleted = { openKind = null },
                    )
                }
                item(span = full) {
                    ListBar(items.size, grid, { grid = !grid },
                        onPlay = { player?.let { Playback.playFrom(it, items[0], items, Playback.shuffle) } },
                        onShuffle = { player?.let { Playback.playFrom(it, items.random(), items, true) } })
                }
                if (tab == Tab.SONGS && openKind == null) item(span = full) {
                    Select(stringResource(R.string.order), order, Order.entries, { it.label }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        if (it == Order.RANDOM) rank = all.associate { x -> x.mediaId to Math.random() }
                        order = it
                    }
                }
                if (items.isEmpty()) item(span = full) { Text(stringResource(R.string.none), Modifier.padding(20.dp), c.muted, style = Type.sub) }
                val onPlay = { x: MediaItem -> player?.let { Playback.playFrom(it, x, items) }; Unit }
                items(items, key = { it.mediaId }) { x ->
                    val current = state?.item?.mediaId == x.mediaId
                    if (grid) SongTile(x, current, state?.isPlaying == true, rowActions) { onPlay(x) }
                    else TrackRow(x, current, state?.isPlaying == true, rowActions) { onPlay(x) }
                }
              }
              if (letterOf != null) FastScroller(gridState, header, items.size) { letterOf(items[it]) }
            }
            tab == Tab.ARTISTS -> LazyColumn(Modifier.weight(1f)) {
                items(groups("artist"), key = { it.first }) { (name, xs) ->
                    GroupRow(name, xs) { openKind = "artist"; openKey = name }
                }
            }
            tab == Tab.ALBUMS -> LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(groups("album"), key = { it.first }) { (name, xs) ->
                    Column(Modifier.clickable(role = Role.Button) { openKind = "album"; openKey = name }) {
                        Cover(xs.first(), Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(6.dp))
                        Text(name, color = c.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(xs.mapNotNull { it.artist }.distinct().joinToString(", "), color = c.muted, style = Type.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            else -> LazyColumn(Modifier.weight(1f)) { // playlists
                item { Act("+ " + stringResource(R.string.new_playlist), { ask.prompt(namePrompt, "") { playlists.create(it) } }, Modifier.padding(16.dp), outlined = true) }
                val lists = playlists.lists.filter { q.isEmpty() || it.name.lowercase().contains(q) }
                if (lists.isEmpty()) item { Text(stringResource(R.string.no_playlists), Modifier.padding(horizontal = 20.dp), c.muted, style = Type.sub) }
                items(lists, key = { it.id }) { pl ->
                    GroupRow(pl.name, pl.tracks.mapNotNull(byId::get), count = pl.tracks.size) { openKind = "playlist"; openKey = pl.id }
                }
            }
        }
    }
}

class RowActions(
    val isFav: (String) -> Boolean, val onFav: (MediaItem) -> Unit, val onPlayNext: (MediaItem) -> Unit, val onAddQueue: (MediaItem) -> Unit,
    val lists: List<Playlist>, val onAddTo: (Playlist, MediaItem) -> Unit, val onNew: (MediaItem) -> Unit, val onRemove: ((MediaItem) -> Unit)?,
    val onDelete: (MediaItem) -> Unit,
)

/** "Artist · 3:20 · 8/10": the row's second line. */
@Composable
private fun subtitle(x: MediaItem): String {
    val rating = Stats.ratings[x.mediaId]?.let { stringResource(R.string.rating_value, Stats.format(it, LocalConfiguration.current.locales[0])) }
    return listOfNotNull(x.artist, formatTime(x.seconds * 1000), rating).joinToString(" · ")
}

/** Grid view of a song: cover, title, artist, and the same heart and menu as a row. */
@Composable
private fun SongTile(x: MediaItem, current: Boolean, playing: Boolean, a: RowActions, onPlay: () -> Unit) {
    val c = LocalInox.current
    Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Box(Modifier.clickable(onClickLabel = stringResource(R.string.play) + ": " + x.title, onClick = onPlay)) {
            Cover(x, Modifier.fillMaxWidth().aspectRatio(1f))
            if (current) Box(Modifier.align(Alignment.BottomStart).padding(8.dp).background(c.bg.copy(alpha = 0.8f), BrandShape).padding(4.dp)) { Equalizer(playing) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(x.title, color = if (current) c.steel else c.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle(x), color = c.muted, style = Type.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RowMenu(x, a)
        }
    }
}

/** Index letter of a name: accents dropped ("Árbol" -> "A"), anything but a letter -> "#". */
private fun initial(name: String): String {
    val ch = Normalizer.normalize(name.trim(), Normalizer.Form.NFD).firstOrNull { it.isLetterOrDigit() } ?: return "#"
    return if (ch.isLetter()) ch.uppercase() else "#"
}

/**
 * Thin bar on the right edge of an A–Z list: drag it to jump through the list; a bubble shows the letter you're at.
 * The list still scrolls normally, so this is a shortcut, not the only way through.
 */
@Composable
private fun FastScroller(state: LazyGridState, header: Int, count: Int, letterAt: (Int) -> String) {
    val c = LocalInox.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var dragY by remember { mutableStateOf<Float?>(null) }
    var height by remember { mutableIntStateOf(1) }
    val pos by remember(header, count) {
        derivedStateOf { (state.firstVisibleItemIndex - header).coerceIn(0, count - 1).toFloat() / (count - 1).coerceAtLeast(1) }
    }
    val fraction = dragY?.let { it / height } ?: pos
    val index = (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
    fun jump(y: Float) {
        val f = y.coerceIn(0f, height.toFloat())
        dragY = f
        scope.launch { state.scrollToItem(header + (f / height * (count - 1)).roundToInt()) }
    }
    val thumb = 44.dp
    val thumbY = with(density) { ((height - thumb.toPx()) * fraction).roundToInt() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxHeight().width(20.dp).onSizeChanged { height = it.height.coerceAtLeast(1) }
                .pointerInput(header, count) {
                    detectVerticalDragGestures(
                        onDragStart = { jump(it.y) }, onDragEnd = { dragY = null }, onDragCancel = { dragY = null },
                    ) { ch, _ -> ch.consume(); jump(ch.position.y) }
                },
        ) {
            Box(
                Modifier.align(Alignment.TopCenter).offset { IntOffset(0, thumbY) }
                    .width(if (dragY != null) 6.dp else 4.dp).height(thumb).background(if (dragY != null) c.text else c.steel, CircleShape),
            )
        }
        if (dragY != null) Box(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(-32.dp.roundToPx(), (thumbY - 6.dp.roundToPx()).coerceAtLeast(0)) }
                .size(56.dp).panel(color = c.raised, border = c.steel),
            contentAlignment = Alignment.Center,
        ) { Text(letterAt(index), color = c.text, style = Type.h2) }
    }
}

/** Tapping the Zeo mark signs it: "by AmaroX" slides out next to it for a few seconds. */
@Composable
private fun SignedLogo() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (shown) { delay(2500); shown = false } }
    Row(
        Modifier.clip(BrandShape).clickable(onClickLabel = "Zeo by AmaroX") { shown = true }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZeoWordmark(1f, Modifier.width(76.dp))
        AnimatedVisibility(shown, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.by))
                Spacer(Modifier.width(6.dp))
                Image(painterResource(R.drawable.amx_wordmark), "AmaroX", Modifier.height(14.dp))
            }
        }
    }
}

/** One song: tap to play (continuing with this list), heart, and a menu for queue / playlists. */
@Composable
private fun TrackRow(x: MediaItem, current: Boolean, playing: Boolean, a: RowActions, onPlay: () -> Unit) {
    val c = LocalInox.current
    val title = x.title
    val playLabel = stringResource(R.string.play) + ": " + title
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(onClickLabel = playLabel, onClick = onPlay).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(x, Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = if (current) c.steel else c.text, style = Type.title.copy(fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle(x), color = c.muted, style = Type.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current) Equalizer(playing)
            }
            val fav = a.isFav(x.mediaId)
            IconBtn(if (fav) R.drawable.ic_heart else R.drawable.ic_heart_outline, stringResource(if (fav) R.string.unfav else R.string.fav) + ": " + title, { a.onFav(x) }, on = fav, size = 20.dp)
            RowMenu(x, a)
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.line)
    }
}

/** The "⋮" menu of a song: queue, playlists (and in a tile, the heart too). */
@Composable
private fun RowMenu(x: MediaItem, a: RowActions) {
    val c = LocalInox.current
    var menu by remember { mutableStateOf(false) }
    Box {
        IconBtn(R.drawable.ic_more, stringResource(R.string.options) + ": " + x.title, { menu = true }, size = 20.dp)
        DropdownMenu(menu, { menu = false }, containerColor = c.raised) {
            MenuItem(stringResource(R.string.play_next)) { a.onPlayNext(x); menu = false }
            MenuItem(stringResource(R.string.add_queue)) { a.onAddQueue(x); menu = false }
            val fav = a.isFav(x.mediaId)
            MenuItem(stringResource(if (fav) R.string.unfav else R.string.fav)) { a.onFav(x); menu = false }
            Label(stringResource(R.string.add_to), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            a.lists.forEach { pl -> MenuItem(pl.name) { a.onAddTo(pl, x); menu = false } }
            MenuItem("+ " + stringResource(R.string.new_playlist)) { a.onNew(x); menu = false }
            a.onRemove?.let { MenuItem(stringResource(R.string.remove_from)) { it(x); menu = false } }
            HorizontalDivider(color = c.line)
            DropdownMenuItem({ Text(stringResource(R.string.delete_song), style = Type.sub, color = Danger) }, { a.onDelete(x); menu = false })
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) =
    DropdownMenuItem({ Text(text, style = Type.sub, color = LocalInox.current.text) }, onClick)

/** Count, list / grid switch, play all, shuffle all (the viewer's `.v-bar`). */
@Composable
private fun ListBar(count: Int, grid: Boolean, onGrid: () -> Unit, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(pluralStringResource(R.plurals.songs_count, count, count), Modifier.weight(1f))
        IconBtn(if (grid) R.drawable.ic_list else R.drawable.ic_grid, stringResource(if (grid) R.string.view_list else R.string.view_grid), onGrid)
        IconBtn(R.drawable.ic_play, stringResource(R.string.play_all), onPlay, enabled = count > 0)
        IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle_all), onShuffle, enabled = count > 0)
    }
}

@Composable
private fun DetailHead(title: String, cover: MediaItem?, onBack: () -> Unit, playlist: Playlist?, ask: Ask, playlists: Playlists, onDeleted: () -> Unit) {
    val c = LocalInox.current
    val namePrompt = stringResource(R.string.name_prompt)
    val confirm = stringResource(R.string.confirm_delete, playlist?.name.orEmpty())
    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_back, stringResource(R.string.back), onBack)
            if (cover != null) { Cover(cover, Modifier.size(64.dp)); Spacer(Modifier.width(12.dp)) }
            Text(title, color = c.text, style = Type.h2, modifier = Modifier.weight(1f))
        }
        if (playlist != null) Row(Modifier.padding(start = 40.dp)) {
            Act(stringResource(R.string.rename), { ask.prompt(namePrompt, playlist.name) { if (it != playlist.name) playlists.rename(playlist, it) } })
            Act(stringResource(R.string.delete_playlist), { ask.confirm(confirm) { onDeleted(); playlists.delete(playlist) } }, danger = true)
        }
    }
}

/** Artist or playlist row: cover of its first song, name, song count. */
@Composable
private fun GroupRow(name: String, xs: List<MediaItem>, count: Int = xs.size, onClick: () -> Unit) {
    val c = LocalInox.current
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(xs.firstOrNull(), Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(name, color = c.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pluralStringResource(R.plurals.songs_count, count, count), color = c.muted, style = Type.sub)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.line)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val c = LocalInox.current
    val label = stringResource(R.string.search)
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = label },
        singleLine = true, textStyle = Type.body.copy(color = c.text), cursorBrush = SolidColor(c.text),
        decorationBox = { inner ->
            Row(
                Modifier.height(48.dp).panel(pressed = true).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), tint = c.muted)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(label, color = c.muted, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                if (value.isNotEmpty()) IconBtn(R.drawable.ic_close, stringResource(R.string.cancel), { onChange("") }, size = 18.dp)
            }
        },
    )
}

/** Pill tab (the viewer's `.v-tab`). */
@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalInox.current
    Box(
        Modifier.height(44.dp).panel(CircleShape, if (selected) c.raised else c.surface, if (selected) c.steel else c.line, pressed = selected)
            .clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) c.text else c.muted, style = Type.sub) }
}

/** Labelled dropdown (the viewer's `<select>`). */
@Composable
private fun <T> Select(title: String, value: T, options: List<T>, label: (T) -> Int, modifier: Modifier, onSelect: (T) -> Unit) {
    val c = LocalInox.current
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Label(title, Modifier.padding(bottom = 6.dp))
        Box {
            Row(
                Modifier.fillMaxWidth().height(44.dp).panel().clip(BrandShape)
                    .clickable(role = Role.DropdownList) { open = true }.padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(label(value)), Modifier.weight(1f), c.text, style = Type.sub, maxLines = 1)
                Icon(painterResource(R.drawable.ic_chevron_down), null, Modifier.size(20.dp), tint = c.steel)
            }
            DropdownMenu(open, { open = false }, containerColor = c.raised) {
                options.forEach { o -> MenuItem(stringResource(label(o))) { onSelect(o); open = false } }
            }
        }
    }
}

/** Three bouncing steel bars on the song that is playing. */
@Composable
private fun Equalizer(playing: Boolean) {
    val steel = LocalInox.current.steel
    val t = rememberInfiniteTransition(label = "eq")
    val bars = List(3) { i -> t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420 + i * 130), RepeatMode.Reverse), label = "bar$i") }
    Canvas(Modifier.padding(horizontal = 8.dp).size(14.dp)) {
        val w = size.width / 5
        bars.forEachIndexed { i, bar ->
            val h = size.height * if (playing) bar.value else 0.3f
            drawRoundRect(steel, Offset(i * 2 * w, size.height - h), Size(w, h), CornerRadius(1f))
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier) {
    val c = LocalInox.current
    Column(modifier.fillMaxWidth().padding(40.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(stringResource(R.string.empty_title), color = c.text, style = Type.h2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.empty_body), color = c.muted, style = Type.body, textAlign = TextAlign.Center)
    }
}

/** In-app prompt / confirm (the viewer's `useAsk`). */
class Ask {
    class Req(val text: String, val value: String?, val done: (String) -> Unit)
    var req by mutableStateOf<Req?>(null)
    /** Text field; [done] gets the trimmed, non-empty answer. */
    fun prompt(text: String, value: String, done: (String) -> Unit) { req = Req(text, value, done) }
    fun confirm(text: String, done: () -> Unit) { req = Req(text, null) { done() } }
}

@Composable
fun AskDialog(ask: Ask) {
    val r = ask.req ?: return
    val c = LocalInox.current
    var text by remember(r) { mutableStateOf(r.value.orEmpty()) }
    val ok = r.value == null || text.isNotBlank()
    AlertDialog(
        onDismissRequest = { ask.req = null },
        containerColor = c.raised, shape = BrandShape,
        text = {
            Column {
                Text(r.text, color = c.text, style = Type.body)
                if (r.value != null) TextField(
                    text, { text = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true, textStyle = Type.body,
                    colors = TextFieldDefaults.colors(focusedContainerColor = c.surface, unfocusedContainerColor = c.surface, focusedIndicatorColor = c.steel, cursorColor = c.text),
                )
            }
        },
        confirmButton = { Act(stringResource(R.string.ok), { if (ok) { ask.req = null; r.done(text.trim()) } }, outlined = true) },
        dismissButton = { Act(stringResource(R.string.cancel), { ask.req = null }) },
    )
}
