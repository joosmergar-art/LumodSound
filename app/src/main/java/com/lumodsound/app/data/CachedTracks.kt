package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.content.Context
import org.json.JSONObject

/**
 * Datos de las canciones que pasan por la caché de audio (título, artista, portada...). La caché solo guarda bytes
 * con el id de la canción como clave, así que sin esto la sección Caché de la Biblioteca no sabría qué canción es cada una.
 */
object CachedTracks {
    private const val PREFS = "cached_tracks"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Anota la canción (solo la primera vez). Las del teléfono y los álbumes no pasan por la caché. */
    fun remember(context: Context, track: Track) {
        if (track.isLocal || track.isCollection) return
        val p = prefs(context)
        if (p.contains(track.id)) return
        val json = JSONObject()
            .put("title", track.title)
            .put("artist", track.artist)
            .put("artwork", track.artworkUrl ?: "")
            .put("duration", track.durationSec)
            .put("url", track.url)
            .put("video", track.isVideo)
        p.edit().putString(track.id, json.toString()).apply()
    }

    fun get(context: Context, id: String): Track? {
        val raw = prefs(context).getString(id, null) ?: return null
        return try {
            val o = JSONObject(raw)
            Track(
                id = id,
                title = o.optString("title"),
                artist = o.optString("artist"),
                artworkUrl = o.optString("artwork").ifBlank { null },
                durationSec = o.optLong("duration"),
                url = o.optString("url"),
                isVideo = o.optBoolean("video")
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Canción guardada en la caché antes de que se anotaran sus datos: se puede reproducir, pero sin título. */
    fun placeholder(id: String): Track = Track(
        id = id,
        title = tr("Sin título", "Untitled"),
        artist = "",
        artworkUrl = null,
        durationSec = 0,
        url = if (id.startsWith("http")) id else "https://music.youtube.com/watch?v=$id"
    )

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
