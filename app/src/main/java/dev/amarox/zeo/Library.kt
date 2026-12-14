package dev.amarox.zeo

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore.Audio.Media
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/** Every song Android has indexed (MP3, M4A/MP4 audio, FLAC, ...), sorted by title. */
// shortcut: reads the whole library at once, move to paging if 10k+ song libraries feel slow.
fun loadSongs(context: Context): List<MediaItem> {
    val albumArt = Uri.parse("content://media/external/audio/albumart")
    val projection = arrayOf(Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID, Media.DURATION)
    val cursor = context.contentResolver.query(
        Media.EXTERNAL_CONTENT_URI, projection, "${Media.IS_MUSIC} != 0", null, "${Media.TITLE} COLLATE NOCASE"
    ) ?: return emptyList()
    return cursor.use { c ->
        buildList {
            while (c.moveToNext()) {
                val uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                val (title, artist) = cleanTitle(c.getString(1).orEmpty(), c.getString(2)?.takeUnless { it == "<unknown>" })
                val metadata = MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(c.getString(3))
                    .setArtworkUri(ContentUris.withAppendedId(albumArt, c.getLong(4)))
                    .setDurationMs(c.getLong(5))
                    .build()
                add(
                    MediaItem.Builder()
                        .setMediaId(uri.toString())
                        .setUri(uri)
                        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                        .setMediaMetadata(metadata)
                        .build()
                )
            }
        }
    }
}

// "(Official Video)", "[Audio]", "(Lyric Video)", "(Video Oficial)", "(HD)"... at the end of a title: upload noise, not part of the name.
private val NOISE = Regex(
    """\s*[(\[]\s*(?:official|oficial|music|lyrics?|letra|audio|video|vídeo|visuali[sz]er|hd|hq|4k|clip|\s)+[)\]]\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Title and artist as a person would write them. Songs downloaded from video sites often carry the file name as the
 * title: "The Strokes - Dine N' Dash (Audio)" becomes "Dine N' Dash" by The Strokes. "(feat. X)", "(Live)", "(Remix)" stay.
 */
fun cleanTitle(title: String, artist: String?): Pair<String, String?> {
    var t = title.trim()
    while (true) t = NOISE.replace(t, "").takeIf { it != t && it.isNotBlank() } ?: break
    val dash = Regex("""\s+[-–—]\s+""").find(t)
    if (dash != null) {
        val left = t.substring(0, dash.range.first).trim()
        val right = t.substring(dash.range.last + 1).trim()
        if (right.isNotEmpty() && (artist == null || left.equals(artist, ignoreCase = true))) return right to (artist ?: left)
    }
    return t to artist
}

/** 0 -> "0:00", 65_000 -> "1:05", 3_725_000 -> "1:02:05". */
fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
