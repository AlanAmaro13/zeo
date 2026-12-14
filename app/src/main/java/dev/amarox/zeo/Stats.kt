package dev.amarox.zeo

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.edit
import java.util.Locale
import kotlin.math.roundToInt

/** Play counts and 0.1–10 ratings per song (MediaStore id), shared by the service and the UI (same process). */
object Stats {
    val plays = mutableStateMapOf<String, Int>()
    val ratings = mutableStateMapOf<String, Float>()
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("stats", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        prefs(c).all.forEach { (k, v) ->
            // ratings were whole numbers (Int) before v0.5, decimals (Float) since
            if (k.startsWith("p:") && v is Int) plays[k.drop(2)] = v
            else if (k.startsWith("r:") && v is Number) ratings[k.drop(2)] = v.toFloat()
        }
    }

    fun played(c: Context, id: String) {
        load(c)
        val n = (plays[id] ?: 0) + 1
        plays[id] = n
        prefs(c).edit { putInt("p:$id", n) }
    }

    /** [value] 0.1–10, kept to one decimal; 0 or null means "not rated" and clears it. */
    fun rate(c: Context, id: String, value: Float?) {
        load(c)
        val v = value?.let(::round)?.coerceAtMost(10f)?.takeIf { it > 0f }
        if (v == null) ratings.remove(id) else ratings[id] = v
        prefs(c).edit { if (v == null) remove("r:$id") else putFloat("r:$id", v) }
    }

    /** To one decimal: 8.46 -> 8.5. */
    fun round(v: Float) = (v * 10).roundToInt() / 10f

    /** "9", "8.5" ("8,5" in Spanish): one decimal, only when there is one. */
    fun format(v: Float, locale: Locale): String = round(v).let { if (it % 1f == 0f) it.toInt().toString() else String.format(locale, "%.1f", it) }

    /** A listen counts once the song played this long: half of it, at most 30 s (a skip doesn't count). */
    fun threshold(durationMs: Long) = if (durationMs > 0) minOf(30_000L, durationMs / 2) else 30_000L
}
