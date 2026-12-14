package dev.amarox.zeo

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import kotlin.random.Random

/** Copy of [list] in random order with [first] moved to the front (the song you just picked keeps playing). Port of AmaroX Music lib/queue.js. */
fun <T> shuffled(list: List<T>, first: T?, rand: Random = Random.Default): List<T> {
    val rest = list.filter { it != first }.shuffled(rand)
    return if (first != null && first in list) listOf(first) + rest else rest
}

private const val QUEUED = "zeo.queued"

/** Songs added with "Play next" / "Add to queue" carry this flag; the flagged run right after the current song is "Up next". */
val MediaItem.isQueued get() = mediaMetadata.extras?.getBoolean(QUEUED) == true

private fun MediaItem.asQueued() = buildUpon()
    .setMediaMetadata(mediaMetadata.buildUpon().setExtras(Bundle().apply { putBoolean(QUEUED, true) }).build())
    .build()

/**
 * The viewer's queue rules on top of Media3's single playlist: the playlist is kept in play order
 * (Zeo shuffles it itself; Media3's shuffle mode stays off) so "Up next" and "Then" read straight from it.
 */
object Playback {
    /** The list the current song was started from, in its original order (to undo shuffle). */
    var context by mutableStateOf<List<MediaItem>>(emptyList())
    var shuffle by mutableStateOf(false)
    /** mediaId to lyrics found in that file's own tags, set by the service when the song starts. */
    var embeddedLyrics by mutableStateOf<Pair<String, String?>?>(null)

    fun queuedCount(p: Player): Int {
        var i = p.currentMediaItemIndex + 1
        while (i < p.mediaItemCount && p.getMediaItemAt(i).isQueued) i++
        return i - p.currentMediaItemIndex - 1
    }

    /** Play [item] and continue with the rest of [ctx] (the view it was picked from); [shuf] sets shuffle at the same time. */
    fun playFrom(p: Player, item: MediaItem, ctx: List<MediaItem>, shuf: Boolean = shuffle) {
        shuffle = shuf
        context = ctx
        val list = if (shuf) shuffled(ctx, item) else ctx
        p.setMediaItems(list, list.indexOf(item).coerceAtLeast(0), 0)
        p.prepare()
        p.play()
    }

    fun playNext(p: Player, item: MediaItem) =
        if (p.mediaItemCount == 0) playFrom(p, item, listOf(item)) else p.addMediaItem(p.currentMediaItemIndex + 1, item.asQueued())

    fun addToQueue(p: Player, item: MediaItem) =
        if (p.mediaItemCount == 0) playFrom(p, item, listOf(item))
        else p.addMediaItem(p.currentMediaItemIndex + 1 + queuedCount(p), item.asQueued())

    fun removeQueued(p: Player, i: Int) = p.removeMediaItem(p.currentMediaItemIndex + 1 + i)

    /** Reorders everything after the queued songs: shuffled, or back to the original order after the current song. */
    fun toggleShuffle(p: Player) {
        val current = p.currentMediaItem ?: return
        shuffle = !shuffle
        val rest = if (shuffle) shuffled(context.filter { it.mediaId != current.mediaId }, null)
        else context.drop(context.indexOfFirst { it.mediaId == current.mediaId } + 1)
        p.replaceMediaItems(p.currentMediaItemIndex + 1 + queuedCount(p), p.mediaItemCount, rest)
    }

    /** Jumps to playlist position [index] (a "Then" song); queued songs stay up next, right after it. */
    fun jump(p: Player, index: Int) {
        val k = queuedCount(p)
        val base = p.currentMediaItemIndex + 1
        if (k > 0) p.moveMediaItems(base, base + k, index - k + 1)
        p.seekTo(index - k, 0)
    }

    fun cycleRepeat(p: Player) {
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // ---- resume: the viewer's "viewer-player" localStorage, as SharedPreferences ----

    private fun prefs(c: Context) = c.getSharedPreferences("playback", Context.MODE_PRIVATE)

    /** Cheap: called every few seconds while playing. */
    fun savePosition(c: Context, p: Player) = prefs(c).edit {
        putInt("index", p.currentMediaItemIndex).putLong("position", p.currentPosition)
    }

    /** The whole session: called when the playlist, shuffle or repeat changes. */
    fun save(c: Context, p: Player) = prefs(c).edit {
        putString("items", (0 until p.mediaItemCount).joinToString("\n") { p.getMediaItemAt(it).let { m -> m.mediaId + if (m.isQueued) "\tq" else "" } })
        putString("context", context.joinToString("\n") { it.mediaId })
        putBoolean("shuffle", shuffle)
        putInt("repeat", p.repeatMode)
        putInt("index", p.currentMediaItemIndex)
        putLong("position", p.currentPosition)
    }

    @OptIn(UnstableApi::class) // MediaItemsWithStartPosition
    /** Last session, minus songs that are gone from the device. Null if there is none (or no permission yet). Reads MediaStore: call off the main thread. */
    fun restore(c: Context): Pair<MediaSession.MediaItemsWithStartPosition, Int>? {
        val s = prefs(c)
        val saved = s.getString("items", null)?.lines()?.filter { it.isNotEmpty() } ?: return null
        val songs = runCatching { loadSongs(c) }.getOrNull()?.associateBy { it.mediaId } ?: return null
        val index = s.getInt("index", 0)
        val items = ArrayList<MediaItem>()
        var start = 0
        saved.forEachIndexed { i, line ->
            val song = songs[line.substringBefore('\t')] ?: return@forEachIndexed
            if (i == index) start = items.size
            items += if (line.endsWith("\tq")) song.asQueued() else song
        }
        if (items.isEmpty()) return null
        context = s.getString("context", "")!!.lines().mapNotNull { songs[it] }
        shuffle = s.getBoolean("shuffle", false)
        val position = if (items.getOrNull(start)?.mediaId == saved.getOrNull(index)?.substringBefore('\t')) s.getLong("position", 0) else 0
        return MediaSession.MediaItemsWithStartPosition(items, start, position) to s.getInt("repeat", Player.REPEAT_MODE_OFF)
    }
}
