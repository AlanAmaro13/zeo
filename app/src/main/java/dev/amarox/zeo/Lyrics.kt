package dev.amarox.zeo

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.roundToLong

data class LrcLine(val t: Double, val text: String)

/** Synced LRC text to lines sorted by time. A line may carry several stamps ("[00:12.00][01:30.00]chorus"); [ar:…] tags are skipped. Port of lib/lyrics.js. */
fun parseLrc(lrc: String): List<LrcLine> {
    val stamp = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")
    return lrc.lines().flatMap { line ->
        val stamps = stamp.findAll(line).toList()
        if (stamps.isEmpty()) return@flatMap emptyList()
        val text = line.substring(stamps.last().range.last + 1).trim()
        stamps.map { LrcLine(it.groupValues[1].toInt() * 60 + it.groupValues[2].toDouble(), text) }
    }.sortedBy { it.t }
}

/** Index of the line being sung at [time] seconds (-1 before the first one). */
fun lineAt(lines: List<LrcLine>, time: Double): Int {
    var i = -1
    while (i + 1 < lines.size && lines[i + 1].t <= time) i++
    return i
}

/** Like the viewer's lyrics JSON: synced LRC, plain text, or neither. */
data class LyricsData(val synced: String?, val plain: String?, val instrumental: Boolean) {
    fun toJson() = JSONObject().put("synced", synced).put("plain", plain).put("instrumental", instrumental).toString()
}

private fun lyricsFrom(text: String) = if (parseLrc(text).isNotEmpty()) LyricsData(text, null, false) else LyricsData(null, text, false)

private val NONE = LyricsData(null, null, false)

@OptIn(UnstableApi::class) // Media3 tag classes; pinned to the Media3 version in build.gradle.kts
/** Lyrics stored in the playing file's tags: FLAC LYRICS / UNSYNCEDLYRICS, MP3 USLT (or TXXX:LYRICS), M4A ©lyr. */
fun embeddedLyrics(tracks: Tracks): String? {
    for (group in tracks.groups) for (i in 0 until group.length) {
        val md = group.getTrackFormat(i).metadata ?: continue
        for (j in 0 until md.length()) {
            when (val e = md.get(j)) {
                is VorbisComment -> if (e.key.equals("LYRICS", true) || e.key.equals("UNSYNCEDLYRICS", true)) return e.value
                is TextInformationFrame -> // ©lyr in M4A; some taggers write TXXX:LYRICS
                    if (e.id == "USLT" || e.id == "TXXX" && e.description?.uppercase() in setOf("LYRICS", "UNSYNCEDLYRICS", "USLT")) return e.values.firstOrNull()
                is BinaryFrame -> if (e.id == "USLT") return parseUslt(e.data)
            }
        }
    }
    return null
}

/** ID3 USLT frame body: encoding byte, 3-byte language, a terminated descriptor, then the lyrics. */
fun parseUslt(d: ByteArray): String? {
    if (d.size < 5) return null
    val enc = d[0].toInt()
    val charset = when (enc) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }
    var i = 4
    if (enc == 1 || enc == 2) { while (i + 1 < d.size && (d[i].toInt() != 0 || d[i + 1].toInt() != 0)) i += 2; i += 2 }
    else { while (i < d.size && d[i].toInt() != 0) i++; i++ }
    if (i >= d.size) return null
    return String(d, i, d.size - i, charset).trim('\u0000', ' ', '\n').ifEmpty { null }
}

/**
 * Lyrics for [item]: the file's own tags ([embedded]) first, then LRCLIB, cached in filesDir/lyrics (misses too).
 * Blocking: call off the main thread. Throws IOException when LRCLIB can't be reached (not cached, retried next time).
 */
fun loadLyrics(context: Context, item: MediaItem, embedded: String?): LyricsData {
    if (!embedded.isNullOrBlank()) return lyricsFrom(embedded)
    val file = File(context.filesDir, "lyrics/${item.mediaId.hashCode()}.json")
    if (file.exists()) runCatching { return fromJson(JSONObject(file.readText())) }
    val md = item.mediaMetadata
    val title = md.title?.toString() ?: return NONE
    val artist = md.artist?.toString() ?: return NONE
    val found = findOnLrclib(title, artist, md.albumTitle?.toString(), md.durationMs?.let { it / 1000.0 })
    file.parentFile?.mkdirs()
    file.writeText(found.toJson())
    return found
}

private fun fromJson(o: JSONObject) =
    LyricsData(o.optString("synced").takeIf { it.isNotEmpty() && it != "null" }, o.optString("plain").takeIf { it.isNotEmpty() && it != "null" }, o.optBoolean("instrumental"))

private fun pick(h: JSONObject?) = if (h == null) NONE else fromJson(
    JSONObject().put("synced", h.optString("syncedLyrics")).put("plain", h.optString("plainLyrics")).put("instrumental", h.optBoolean("instrumental"))
)

/** Same rules as AmaroX Music lib/r2index.js: exact match (title, artist, album, duration), else the closest search hit within 5 s, synced first. */
private fun findOnLrclib(title: String, artist: String, album: String?, duration: Double?): LyricsData {
    fun q(vararg kv: Pair<String, String>) = kv.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
    if (album != null && duration != null) {
        val (code, body) = get("https://lrclib.net/api/get?" + q("track_name" to title, "artist_name" to artist, "album_name" to album, "duration" to duration.roundToLong().toString()))
        if (code == 200) return pick(JSONObject(body))
        if (code != 404) throw IOException("lrclib $code")
    }
    val (code, body) = get("https://lrclib.net/api/search?" + q("track_name" to title, "artist_name" to artist))
    if (code != 200) throw IOException("lrclib $code")
    val hits = JSONArray(body).let { a -> List(a.length()) { a.getJSONObject(it) } }
    val off = { h: JSONObject -> if (duration == null) 0.0 else abs(h.optDouble("duration", 1e9) - duration) }
    return pick(
        hits.filter { off(it) <= 5 }
            .sortedWith(compareBy<JSONObject> { it.optString("syncedLyrics").isEmpty() || it.isNull("syncedLyrics") }.thenBy(off))
            .firstOrNull()
    )
}

internal fun get(url: String): Pair<Int, String> {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 20_000
    c.setRequestProperty("User-Agent", "Zeo/0.3 (open source music player)") // LRCLIB, Wikipedia and MusicBrainz ask clients to identify themselves; kept generic
    return try {
        val code = c.responseCode
        code to (if (code == 200) c.inputStream.bufferedReader().readText() else "")
    } finally {
        c.disconnect()
    }
}
