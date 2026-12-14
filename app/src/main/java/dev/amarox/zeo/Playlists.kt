package dev.amarox.zeo

import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Same shape as AmaroX Music's playlists; [tracks] are MediaStore ids (Library.kt mediaId). */
data class Playlist(val id: String, val name: String, val favorites: Boolean, val tracks: List<String>)

/**
 * Favorites and playlists in filesDir/playlists.json (AtomicFile: a crash mid-write keeps the old file).
 * shortcut: a song that leaves MediaStore (deleted and copied back) drops out of its playlists; match by title/artist if users hit it.
 */
class Playlists(dir: File) {
    private val file = AtomicFile(File(dir, "playlists.json"))
    var all by mutableStateOf(load())
        private set

    val favorites get() = all.firstOrNull { it.favorites }
    val lists get() = all.filterNot { it.favorites }

    private fun load(): List<Playlist> = runCatching {
        val a = JSONArray(String(file.readFully()))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val t = o.getJSONArray("tracks")
            Playlist(o.getString("id"), o.getString("name"), o.optBoolean("favorites"), List(t.length()) { t.getString(it) })
        }
    }.getOrDefault(emptyList())

    private fun save(next: List<Playlist>) {
        all = next
        val json = JSONArray(next.map {
            JSONObject().put("id", it.id).put("name", it.name).put("favorites", it.favorites).put("tracks", JSONArray(it.tracks))
        }).toString()
        val out = file.startWrite()
        try {
            out.write(json.toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    private fun replace(pl: Playlist) = save(all.map { if (it.id == pl.id) pl else it })

    fun isFav(id: String) = favorites?.tracks?.contains(id) == true

    /** Newest favorite first, like the viewer. */
    fun toggleFav(id: String, name: String) {
        val f = favorites ?: return save(all + Playlist(UUID.randomUUID().toString(), name, true, listOf(id)))
        replace(f.copy(tracks = if (id in f.tracks) f.tracks - id else listOf(id) + f.tracks))
    }

    fun create(name: String, first: String? = null) =
        save((all + Playlist(UUID.randomUUID().toString(), name, false, listOfNotNull(first))).sortedBy { it.name.lowercase() })

    fun add(pl: Playlist, id: String) { if (id !in pl.tracks) replace(pl.copy(tracks = pl.tracks + id)) }
    fun remove(pl: Playlist, id: String) = replace(pl.copy(tracks = pl.tracks - id))
    fun rename(pl: Playlist, name: String) = replace(pl.copy(name = name))
    fun delete(pl: Playlist) = save(all.filterNot { it.id == pl.id })
    /** A song deleted from the device leaves every playlist and Favorites. */
    fun forget(id: String) { if (all.any { id in it.tracks }) save(all.map { it.copy(tracks = it.tracks - id) }) }
}
