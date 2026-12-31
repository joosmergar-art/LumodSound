package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Categorías del menú de la Biblioteca. */
enum class LibraryCategory(private val es: String, private val en: String) {
    Playlists("Playlists", "Playlists"),
    Artists("Artistas", "Artists"),
    Albums("Álbumes", "Albums"),
    Songs("Canciones", "Songs"),
    Local("Música local", "Local music"),
    Videos("Videos musicales", "Music videos"),
    Downloads("Descargas", "Downloads"),
    Cache("Caché", "Cache");

    val label: String get() = tr(es, en)
}

/** Una categoría con su estado en el menú: visible u oculta (el orden es el de la lista). */
data class LibraryEntry(val category: LibraryCategory, val enabled: Boolean = true)

/** Un álbum o lista agregado a la biblioteca (a diferencia de una canción suelta, se abre al tocarlo). */
fun Track.isAlbum(): Boolean =
    isCollection && (url.startsWith(YtMusicApi.YTM_ALBUM) || url.contains("list=OLAK5uy_"))

/**
 * Lo que el usuario agrega a su biblioteca (Favoritos), con lo más reciente primero, y la configuración del menú
 * (orden y categorías visibles). Todo se guarda en preferencias para que sobreviva al cerrar la app.
 */
object LibraryStore {
    private const val PREFS = "library"
    private const val KEY_ITEMS = "items"
    private const val KEY_ENTRIES = "entries"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadItems(context: Context): List<Track> {
        val raw = prefs(context).getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Track(
                    id = o.getString("id"),
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    artworkUrl = o.optString("artwork").ifBlank { null },
                    durationSec = o.optLong("duration"),
                    url = o.optString("url"),
                    isCollection = o.optBoolean("collection")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveItems(context: Context, items: List<Track>) {
        val arr = JSONArray()
        items.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("artwork", t.artworkUrl ?: "")
                    .put("duration", t.durationSec)
                    .put("url", t.url)
                    .put("collection", t.isCollection)
            )
        }
        prefs(context).edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    /** Orden y visibilidad de las categorías; las que falten (por una versión nueva) se añaden al final. */
    fun loadEntries(context: Context): List<LibraryEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null)
        val saved = raw?.split(",")?.mapNotNull { part ->
            val bits = part.split(":")
            val cat = LibraryCategory.values().firstOrNull { it.name == bits.getOrNull(0) } ?: return@mapNotNull null
            LibraryEntry(cat, bits.getOrNull(1) != "0")
        }.orEmpty().distinctBy { it.category }
        val missing = LibraryCategory.values().filter { c -> saved.none { it.category == c } }.map { LibraryEntry(it) }
        return saved + missing
    }

    fun saveEntries(context: Context, entries: List<LibraryEntry>) {
        val raw = entries.joinToString(",") { "${it.category.name}:${if (it.enabled) 1 else 0}" }
        prefs(context).edit().putString(KEY_ENTRIES, raw).apply()
    }
}
