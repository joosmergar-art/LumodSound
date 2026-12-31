package com.lumodsound.app.data

import com.lumodsound.app.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Datos de una canción para la hoja "Información". Lo que no se encuentra queda en null. */
data class SongInfo(
    val title: String,
    val artist: String,
    val album: String?,
    val genre: String?,
    val year: String?,
    val durationSec: Long,
    /** Los siguientes salen de YouTube Music (InnerTube); si la canción no los tiene quedan vacíos. */
    val label: String? = null,
    val releaseDate: String? = null,
    val copyright: String? = null,
    val credits: List<Pair<String, String>> = emptyList(),
    /** Descripción del vídeo en YouTube (como la fuente "YouTube" del Acerca de de Mochy). */
    val description: String? = null,
    /** Texto "Acerca de" de la canción (Wikipedia) con la página de donde sale. */
    val about: String? = null,
    val aboutUrl: String? = null
)

/**
 * Información de una canción: el título, el artista y la duración vienen de la propia canción; el álbum, el año, el
 * sello, la fecha de lanzamiento, los créditos y la descripción se piden a YouTube Music con InnerTube (`next` y `player`). YouTube
 * Music no publica el género, así que ese (y lo que falte) se completa con la búsqueda de iTunes (Apple, sin clave).
 */
object SongInfoRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private val cache = HashMap<String, SongInfo>()

    // La ficha trae textos ya traducidos: se guarda una por idioma
    private fun cacheKey(track: Track) = "${AppLanguage.locale.language}:${track.id}"

    private class ITunesHit(val album: String?, val genre: String?, val year: String?, val durationSec: Long)

    /** Lo que ya se sabe sin red, para pintar la hoja al instante mientras llegan género, año y álbum. */
    fun basic(track: Track) = SongInfo(
        title = track.title,
        artist = track.artist,
        album = null,
        genre = null,
        year = null,
        durationSec = track.durationSec
    )

    suspend fun load(track: Track): SongInfo = withContext(Dispatchers.IO) {
        synchronized(cache) { cache[cacheKey(track)] }?.let { return@withContext it }
        val videoId = track.url.substringAfter("v=", "").substringBefore('&')
        // Canciones del teléfono o álbumes enteros no tienen ficha en YouTube Music
        val canYt = !track.isLocal && !track.isCollection && videoId.isNotBlank()
        val (apple, yt, wiki) = coroutineScope {
            val a = async { runCatching { itunes(track) }.getOrNull() }
            val w = async { if (track.isCollection) null else runCatching { wikipedia(track) }.getOrNull() }
            val n = async { if (canYt) runCatching { YtMusicApi.next(videoId) }.getOrNull() else null }
            val p = async { if (canYt) runCatching { YtMusicApi.player(videoId) }.getOrNull() else null }
            val nextRoot = n.await()
            val playerRoot = p.await()
            val meta = if (nextRoot != null || playerRoot != null) {
                runCatching { YtMusicApi.parseSongMeta(nextRoot, playerRoot) }.getOrNull()
            } else null
            Triple(a.await(), meta, w.await())
        }
        val releaseYear = yt?.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val info = SongInfo(
            title = track.title,
            artist = track.artist,
            album = yt?.album ?: apple?.album,
            genre = apple?.genre,
            year = releaseYear ?: yt?.year ?: apple?.year,
            durationSec = track.durationSec.takeIf { it > 0 } ?: yt?.durationSec?.takeIf { it > 0 } ?: apple?.durationSec ?: 0,
            label = yt?.label,
            releaseDate = yt?.releaseDate?.let { prettyDate(it) },
            copyright = yt?.copyright,
            credits = yt?.credits.orEmpty(),
            description = yt?.description,
            about = wiki?.first,
            aboutUrl = wiki?.second
        )
        synchronized(cache) { cache[cacheKey(track)] = info }
        info
    }

    /**
     * "Acerca de" la canción: el resumen de su artículo de Wikipedia (texto y enlace), como la fuente Wikipedia de
     * Mochy. Solo se acepta un artículo cuyo título contiene el de la canción y cuyo texto nombra al artista.
     */
    private fun wikipedia(track: Track): Pair<String, String>? {
        if (track.isLocal || track.title.isBlank()) return null
        val wantTitle = norm(track.title)
        val wantArtist = norm(track.artist.split(",", "&", " x ", " feat", " ft.").first())
        if (wantTitle.isEmpty()) return null
        val langs = listOf(AppLanguage.locale.language.takeIf { it.length == 2 } ?: "en", "en").distinct()
        for (lang in langs) {
            val search = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srlimit=5" +
                "&srsearch=" + URLEncoder.encode("${track.title} ${track.artist} song", "UTF-8")
            val hits = getJson(search)?.optJSONObject("query")?.optJSONArray("search") ?: continue
            for (i in 0 until hits.length()) {
                val pageTitle = hits.optJSONObject(i)?.optString("title").orEmpty()
                if (!norm(pageTitle).contains(wantTitle)) continue
                val summary = getJson(
                    "https://$lang.wikipedia.org/api/rest_v1/page/summary/" +
                        URLEncoder.encode(pageTitle.replace(' ', '_'), "UTF-8").replace("+", "%20")
                ) ?: continue
                if (summary.optString("type") == "disambiguation") continue
                val text = summary.optString("extract").trim()
                if (text.length < 60) continue
                if (wantArtist.isNotEmpty() && !norm(text).contains(wantArtist)) continue
                val page = summary.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")
                    ?.takeIf { it.isNotBlank() }
                    ?: "https://$lang.wikipedia.org/wiki/" + URLEncoder.encode(pageTitle.replace(' ', '_'), "UTF-8")
                return text to page
            }
        }
        return null
    }

    private fun getJson(url: String): JSONObject? = runCatching {
        client.newCall(
            Request.Builder().url(url).header("User-Agent", "LumodSound/1.0 (Android)").build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()?.let { JSONObject(it) }
        }
    }.getOrNull()

    /** "1960-01-01" → "1 de enero de 1960" (en el idioma del teléfono). */
    private fun prettyDate(iso: String): String = runCatching {
        java.time.LocalDate.parse(iso).format(
            java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG)
                .withLocale(AppLanguage.locale)
        )
    }.getOrDefault(iso)

    private fun norm(s: String): String =
        s.lowercase().replace(Regex("[(\\[].*?[)\\]]"), "").filter { it.isLetterOrDigit() }

    private fun itunes(track: Track): ITunesHit? {
        val term = "${track.title} ${track.artist}".trim()
        if (term.isBlank()) return null
        val country = AppLanguage.locale.country.ifBlank { "US" }
        val url = "https://itunes.apple.com/search?term=" + URLEncoder.encode(term, "UTF-8") +
            "&entity=song&limit=8&country=$country"
        val body = client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        } ?: return null
        val results = JSONObject(body).optJSONArray("results") ?: return null

        val wantTitle = norm(track.title)
        val wantArtist = norm(track.artist.split(",", "&", " x ", " feat", " ft.").first())
        for (i in 0 until results.length()) {
            val r = results.optJSONObject(i) ?: continue
            val title = norm(r.optString("trackName"))
            val artist = norm(r.optString("artistName"))
            val titleOk = title.isNotEmpty() && wantTitle.isNotEmpty() && (title.contains(wantTitle) || wantTitle.contains(title))
            val artistOk = wantArtist.isEmpty() || artist.contains(wantArtist) || wantArtist.contains(artist)
            // Solo se acepta una coincidencia clara: mejor sin dato que uno de otra canción
            if (!titleOk || !artistOk) continue
            return ITunesHit(
                album = r.optString("collectionName").ifBlank { null },
                genre = r.optString("primaryGenreName").ifBlank { null },
                year = r.optString("releaseDate").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) },
                durationSec = r.optLong("trackTimeMillis") / 1000
            )
        }
        return null
    }
}
