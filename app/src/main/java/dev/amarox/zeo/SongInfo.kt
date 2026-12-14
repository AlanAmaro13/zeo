package dev.amarox.zeo

import android.content.Context
import androidx.media3.common.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

/** A Wikipedia page summary. */
data class Wiki(val title: String, val extract: String, val url: String)

/** What the internet knows about a song: Wikipedia pages for the song and its artist, MusicBrainz release facts. */
data class SongInfo(val song: Wiki?, val artist: Wiki?, val released: String?, val tags: List<String>) {
    val isEmpty get() = song == null && artist == null && released == null && tags.isEmpty()
}

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

private fun Wiki.json() = JSONObject().put("title", title).put("extract", extract).put("url", url)
private fun JSONObject.wiki() = Wiki(getString("title"), getString("extract"), getString("url"))

private fun SongInfo.json() = JSONObject()
    .put("song", song?.json()).put("artist", artist?.json()).put("released", released).put("tags", JSONArray(tags))

private fun JSONObject.info() = SongInfo(
    optJSONObject("song")?.wiki(), optJSONObject("artist")?.wiki(),
    optString("released").takeIf { it.isNotEmpty() && it != "null" },
    optJSONArray("tags")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
)

/**
 * Info about [item], in Spanish Wikipedia when the app runs in Spanish, else English. Cached in filesDir/info (misses too).
 * Blocking: call off the main thread. Throws IOException only when every source failed (offline); nothing is cached then.
 */
fun loadSongInfo(context: Context, item: MediaItem): SongInfo {
    val lang = if (Locale.getDefault().language == "es") "es" else "en"
    val file = File(context.filesDir, "info/v2-${item.mediaId.hashCode()}-$lang.json")
    if (file.exists()) runCatching { return JSONObject(file.readText()).info() }
    val md = item.mediaMetadata
    val title = md.title?.toString() ?: return SongInfo(null, null, null, emptyList())
    val artist = md.artist?.toString()
    // Each source on its own: one being down (MusicBrainz often answers 503 when busy) still shows the others.
    var failed: IOException? = null
    fun <T> tryGet(block: () -> T?): T? = try { block() } catch (e: IOException) { failed = e; null }
    val mb = tryGet { musicBrainz(title, artist, md.albumTitle?.toString()) }
    val info = SongInfo(
        song = tryGet { wikiSearch(lang, "$title ${artist.orEmpty()} song") { it.contains(title, ignoreCase = true) } },
        artist = artist?.let { a -> tryGet { wikiSearch(lang, "$a music") { it.contains(a, ignoreCase = true) } } },
        released = mb?.first,
        tags = mb?.second.orEmpty(),
    )
    failed?.let { if (info.isEmpty) throw it else return info } // partial: shown, not cached, so the rest is retried next time
    file.parentFile?.mkdirs()
    file.writeText(info.json().toString())
    return info
}

/**
 * First Wikipedia search hit whose title passes [accept], as a summary.
 * shortcut: trusts the top search hit, so an artist sharing a name with something more famous can get the wrong page; add a "this isn't it" button if users hit it.
 */
private fun wikiSearch(lang: String, query: String, accept: (String) -> Boolean): Wiki? {
    val (code, body) = get("https://$lang.wikipedia.org/w/rest.php/v1/search/page?limit=3&q=" + enc(query))
    if (code != 200) throw IOException("wikipedia $code")
    val pages = JSONObject(body).getJSONArray("pages")
    val key = (0 until pages.length()).map { pages.getJSONObject(it) }.firstOrNull { accept(it.optString("title")) }?.optString("key") ?: return null
    val (c2, sum) = get("https://$lang.wikipedia.org/api/rest_v1/page/summary/" + enc(key).replace("+", "%20"))
    if (c2 != 200) return null
    val s = JSONObject(sum)
    if (s.optString("type") == "disambiguation") return null
    val extract = s.optString("extract").takeIf { it.isNotBlank() } ?: return null
    val url = s.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page") ?: "https://$lang.wikipedia.org/wiki/$key"
    return Wiki(s.optString("title", key), extract, url)
}

/**
 * Release date and genres from MusicBrainz. Its search ranks live, karaoke and remix versions as high as the
 * original, so: search within the song's album when known, keep only plain studio recordings (no disambiguation),
 * take the earliest date (the original release) and the most-voted tags across them.
 */
private fun musicBrainz(title: String, artist: String?, album: String?): Pair<String?, List<String>>? {
    fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    fun search(withAlbum: Boolean): List<JSONObject> {
        val q = "recording:" + quote(title) + (artist?.let { " AND artist:" + quote(it) } ?: "") + (if (withAlbum) " AND release:" + quote(album!!) else "")
        val url = "https://musicbrainz.org/ws/2/recording?fmt=json&limit=25&query=" + enc(q)
        // MusicBrainz allows ~1 request/s and often answers 503 when busy: up to 3 tries, 1.5 s apart
        var r = get(url)
        repeat(2) { if (r.first == 503) { Thread.sleep(1_500); r = get(url) } }
        val (code, body) = r
        if (code != 200) throw IOException("musicbrainz $code")
        val recs = JSONObject(body).optJSONArray("recordings") ?: return emptyList()
        return (0 until recs.length()).map { recs.getJSONObject(it) }
            .filter { it.optInt("score") >= 60 && it.optString("disambiguation").isEmpty() }
    }
    val found = (if (album != null) search(true) else emptyList()).ifEmpty { search(false) }
    if (found.isEmpty()) return null
    val date = found.mapNotNull { it.optString("first-release-date").takeIf(String::isNotEmpty) }.minOrNull()
    val votes = HashMap<String, Int>()
    found.forEach { r -> r.optJSONArray("tags")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { t -> votes.merge(t.getString("name"), t.optInt("count", 1), Int::plus) } } }
    return date to votes.entries.sortedByDescending { it.value }.map { it.key }.take(4)
}
