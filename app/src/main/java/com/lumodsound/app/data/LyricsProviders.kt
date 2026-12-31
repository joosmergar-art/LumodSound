package com.lumodsound.app.data

import android.text.Html
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Una canción devuelta por la búsqueda de un proveedor, para decidir si es la que suena. */
internal class LyricCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long = 0,
    val extra: String = ""
)

/** Minúsculas, sin acentos ni signos: "Beyoncé — Halo!" -> "beyonce halo". */
internal fun lyricsNorm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

/**
 * Título listo para buscar: quita lo que un catálogo no archiva (feat., with, "Official Video", "[Lyrics]", 4K...) y
 * deja intacto lo que nombra otra grabación ("Remix", "Live", "Acoustic", "Sped Up"...).
 */
internal fun String.forLyricsSearch(): String {
    val label = Regex("(?i)^(official\\s+(music\\s+)?video|official\\s+audio|official\\s+lyric\\s+video|lyric\\s+video|lyrics?|visuali[sz]er|audio|video|hd|hq|4k|m/?v)$")
    val credit = Regex("(?i)^(feat\\.?|ft\\.?|featuring|with)\\s+.+")
    var t = replace(Regex("[(\\[]([^)\\]]*)[)\\]]")) { m ->
        val inner = m.groupValues[1].trim()
        if (label.matches(inner) || credit.matches(inner)) "" else m.value
    }
    t = t.replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$"), "")
    return t.replace(Regex("\\s+"), " ").trim().ifEmpty { trim() }
}

/** Primer artista de "A, B & C" (los catálogos suelen archivar la canción solo bajo el principal). */
internal fun primaryArtist(artist: String): String =
    artist.split(Regex("(?i)\\s*(?:,|&|;|/|、|\\sx\\s|\\sfeat\\.?\\s|\\sft\\.?\\s|\\swith\\s)\\s*")).first().trim().ifEmpty { artist }

private val MARKERS = Regex(
    "(?i)\\b(live|remix|acoustic|instrumental|karaoke|a\\s+cappella|cappella|sped\\s+up|slowed|nightcore|demo)\\b"
)

/** Marcas que dicen que es otra grabación (en vivo, remix...). Un "Remastered" sigue siendo la misma. */
private fun versionMarkers(title: String): Set<String> =
    MARKERS.findAll(title).map { it.value.lowercase().replace(Regex("\\s+"), " ") }.toSet()

/** Título sin lo que va entre paréntesis o corchetes: "Tum Hi Ho (From "Aashiqui 2")" -> "tum hi ho". */
private fun baseTitle(title: String): String =
    lyricsNorm(title.replace(Regex("[(\\[][^)\\]]*[)\\]]"), " ").replace(Regex("(?i)\\s[-–]\\s.*remaster.*$"), ""))

private fun artistNames(artist: String): Set<String> =
    artist.split(Regex("(?i)\\s*(?:,|&|;|/|、|\\sx\\s|\\sfeat\\.?\\s|\\sft\\.?\\s|\\swith\\s|\\sand\\s)\\s*"))
        .map { lyricsNorm(it) }.filter { it.isNotEmpty() }.toSet()

/**
 * La mejor coincidencia, o null si ninguna es la misma grabación: mismo título (y mismas marcas de versión), algún
 * artista en común y, si se conoce, duración a menos de 4 s. Mejor no encontrar nada que poner la letra de otra canción.
 */
internal fun bestCandidate(
    candidates: List<LyricCandidate>,
    title: String,
    artist: String,
    durationMs: Long
): LyricCandidate? {
    val wantBase = baseTitle(title.forLyricsSearch())
    if (wantBase.isEmpty()) return null
    val wantMarkers = versionMarkers(title)
    val wantArtists = artistNames(artist)
    return candidates
        .filter { c ->
            baseTitle(c.title) == wantBase &&
                versionMarkers(c.title) == wantMarkers &&
                (wantArtists.isEmpty() || artistNames(c.artist).any { it in wantArtists }) &&
                (durationMs <= 0 || c.durationMs <= 0 || abs(c.durationMs - durationMs) <= 4_000)
        }
        .minByOrNull { if (durationMs > 0 && it.durationMs > 0) abs(it.durationMs - durationMs) else 0L }
}

/**
 * Los proveedores de letras (llamadas de red bloqueantes: llamar desde Dispatchers.IO). Todos devuelven null cuando
 * no encuentran la canción; solo lanzan excepción si la red falla del todo.
 */
internal object LyricsProviders {

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, userAgent: String = "LumodSound/1.0 (Android)"): String? {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return http.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    // ---- LRC.red: búsqueda por texto y letra por palabras en TTML, por ISRC ----------------------------------

    fun lrcRed(title: String, artist: String, durationMs: Long): LyricsState? {
        val body = get("https://lrc.red/search.json?q=" + enc("${title.forLyricsSearch()} $artist")) ?: return null
        val hits = JSONObject(body).optJSONArray("hits").objects().map {
            LyricCandidate(it.optString("isrc"), it.optString("title"), it.optString("artist"), (it.optDouble("duration", 0.0) * 1000).toLong())
        }
        val best = bestCandidate(hits, title, artist, durationMs) ?: return null
        // Solo un ISRC bien formado se convierte en ruta (nada de "../")
        val isrc = best.id.trim().uppercase().takeIf { Regex("^[A-Z0-9]{12}$").matches(it) } ?: return null
        return ttmlState(get("https://lrc.red/s/$isrc.ttml"))
    }

    // ---- BiniLyrics: búsqueda y enlace al TTML (a veces alojado en lrc.red) -----------------------------------

    fun bini(title: String, artist: String, durationMs: Long): LyricsState? {
        val url = "https://lyrics-api.binimum.org/?track=" + enc(title.forLyricsSearch()) +
            "&artist=" + enc(primaryArtist(artist)) + if (durationMs > 0) "&duration=${durationMs / 1000}" else ""
        val results = JSONObject(get(url) ?: return null).optJSONArray("results").objects()
            .filter { it.optString("timing_type") != "none" && it.optString("lyricsUrl").startsWith("https://") }
        val hits = results.map {
            LyricCandidate(it.optString("lyricsUrl"), it.optString("track_name"), it.optString("artist_name"), it.optLong("duration") * 1000)
        }
        val best = bestCandidate(hits, title, artist, durationMs) ?: return null
        return ttmlState(get(best.id))
    }

    // ---- Unison: letras de la comunidad (LRC, TTML o sin tiempos) ---------------------------------------------

    fun unison(title: String, artist: String): LyricsState? {
        val url = "https://unison.boidu.dev/lyrics?song=" + enc(title.forLyricsSearch()) + "&artist=" + enc(primaryArtist(artist))
        val json = JSONObject(get(url) ?: return null)
        if (!json.optBoolean("success")) return null
        val data = json.optJSONObject("data") ?: return null
        val lyrics = data.optString("lyrics").takeIf { it.isNotBlank() } ?: return null
        // Una entrada de otra canción no sirve aunque venga sincronizada
        val c = LyricCandidate("", data.optString("song"), data.optString("artist"))
        if (bestCandidate(listOf(c), title, artist, 0) == null) return null
        return when {
            data.optString("format") == "ttml" -> ttmlState(lyrics)
            data.optString("syncType") == "plain" -> plainState(lyrics.lines())
            else -> parseLrc(lyrics).takeIf { it.isNotEmpty() }?.let { LyricsState.Synced(it) }
        }
    }

    // ---- KuGou: búsqueda + descarga (base64) de la letra LRC ---------------------------------------------------

    fun kugou(title: String, artist: String, durationMs: Long): LyricsState? {
        val url = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&hash=" +
            "&keyword=" + enc("${primaryArtist(artist)} - ${title.forLyricsSearch()}") + "&duration=$durationMs"
        val found = JSONObject(get(url) ?: return null).optJSONArray("candidates").objects().map {
            val d = it.optLong("duration")
            LyricCandidate(it.optString("id"), it.optString("song"), it.optString("singer"), if (d in 1..9_999) d * 1000 else d, it.optString("accesskey"))
        }
        val best = bestCandidate(found, title, artist, durationMs) ?: return null
        val dl = get(
            "https://lyrics.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8" +
                "&id=" + enc(best.id) + "&accesskey=" + enc(best.extra)
        ) ?: return null
        val content = JSONObject(dl).optString("content").takeIf { it.isNotBlank() } ?: return null
        val text = String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8).removePrefix("\uFEFF")
        val clean = KuGou.stripCredits(text)
        if (KuGou.isInstrumentalNotice(clean)) return LyricsState.Instrumental
        return parseLrc(clean).takeIf { it.isNotEmpty() }?.let { LyricsState.Synced(it) }
    }

    // ---- Genius: letra sin tiempos, de la página de la canción -------------------------------------------------

    fun genius(title: String, artist: String): LyricsState? {
        val q = enc("${title.forLyricsSearch()} ${primaryArtist(artist)}")
        val json = JSONObject(get("https://genius.com/api/search/multi?per_page=5&q=$q", BROWSER_UA) ?: return null)
        val songs = json.optJSONObject("response")?.optJSONArray("sections").objects()
            .flatMap { s -> s.optJSONArray("hits").objects() }
            .filter { it.optString("type") == "song" }
            .mapNotNull { it.optJSONObject("result") }
            .map { LyricCandidate(it.optString("url"), it.optString("title"), it.optJSONObject("primary_artist")?.optString("name").orEmpty()) }
        val best = bestCandidate(songs, title, artist, 0) ?: return null
        if (!best.id.startsWith("https://genius.com/")) return null
        return parseGeniusHtml(get(best.id, BROWSER_UA) ?: return null)?.let { plainState(it) }
    }

    /** Une los bloques `data-lyrics-container`, quita cabeceras, "You might also like", "Embed" y los [Verso]. */
    internal fun parseGeniusHtml(html: String): List<String>? {
        val marker = "data-lyrics-container=\"true\""
        val sb = StringBuilder()
        var from = 0
        while (true) {
            val at = html.indexOf(marker, from)
            if (at < 0) break
            val open = html.indexOf('>', at)
            if (open < 0) break
            val end = matchingDivEnd(html, open + 1)
            sb.append(removeExcluded(html.substring(open + 1, end))).append('\n')
            from = end
        }
        if (sb.isBlank()) return null
        val text = Html.fromHtml(sb.toString().replace(Regex("(?i)<br\\s*/?>"), "\n"), Html.FROM_HTML_MODE_LEGACY).toString()
        val lines = ArrayList<String>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.matches(Regex("^\\[[^\\]]{2,}]$"))) continue // [Verse 1], [Chorus]...
            val cleaned = line.replace(Regex("^\\d*\\s*You might also like$"), "").replace(Regex("\\d*Embed$"), "").trim()
            if (cleaned.isEmpty() && (lines.isEmpty() || lines.last().isEmpty())) continue
            lines += cleaned
        }
        while (lines.isNotEmpty() && lines.last().isEmpty()) lines.removeAt(lines.lastIndex)
        return lines.takeIf { l -> l.count { it.isNotEmpty() } >= 2 }
    }

    /** Posición del `</div>` que cierra el bloque que empieza en [start] (cuenta los `<div>` anidados). */
    private fun matchingDivEnd(html: String, start: Int): Int {
        var depth = 1
        var i = start
        val tag = Regex("(?i)<(/?)div\\b")
        while (depth > 0) {
            val m = tag.find(html, i) ?: return html.length
            if (m.groupValues[1].isEmpty()) depth++ else depth--
            if (depth == 0) return m.range.first
            i = m.range.last + 1
        }
        return html.length
    }

    /** Quita los bloques `data-exclude-from-selection` (cabecera con contribuidores y biografía). */
    private fun removeExcluded(fragment: String): String {
        var s = fragment
        while (true) {
            val at = s.indexOf("data-exclude-from-selection")
            if (at < 0) return s
            val tagStart = s.lastIndexOf('<', at)
            val open = s.indexOf('>', at)
            if (tagStart < 0 || open < 0) return s
            val end = matchingDivEnd(s, open + 1)
            val closeEnd = s.indexOf('>', end).let { if (it < 0) s.length else it + 1 }
            s = s.substring(0, tagStart) + s.substring(closeEnd.coerceAtMost(s.length))
        }
    }

    // ---- YouTube Music: la letra de la pestaña "Lyrics" (InnerTube) ----------------------------------------------

    fun youtubeMusic(videoId: String): LyricsState? {
        if (videoId.isBlank()) return null
        val browseId = findBrowseId(YtMusicApi.next(videoId)) ?: return null
        val shelf = findKey(YtMusicApi.browse(browseId), "musicDescriptionShelfRenderer") ?: return null
        val runs = shelf.optJSONObject("description")?.optJSONArray("runs") ?: return null
        val text = (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
        return plainState(text.lines())
    }

    /** El id de la pestaña de letra empieza por "MPLY". */
    private fun findBrowseId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optString("browseId").takeIf { it.startsWith("MPLY") }?.let { return it }
                for (k in node.keys()) findBrowseId(node.opt(k))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findBrowseId(node.opt(i))?.let { return it }
        }
        return null
    }

    private fun findKey(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                for (k in node.keys()) findKey(node.opt(k), key)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findKey(node.opt(i), key)?.let { return it }
        }
        return null
    }

    // ---- Utilidades ------------------------------------------------------------------------------------------

    private fun ttmlState(ttml: String?): LyricsState? {
        if (ttml.isNullOrBlank()) return null
        val lines = parseTtml(ttml)
        return if (lines.isEmpty()) null else LyricsState.Synced(lines)
    }

    private fun plainState(lines: List<String>): LyricsState? {
        val clean = lines.map { it.trim() }
        return if (clean.count { it.isNotEmpty() } >= 2) LyricsState.Plain(clean) else null
    }
}

/** Limpieza de la letra de KuGou: quita la cabecera de etiquetas y los créditos que vienen como si se cantaran. */
internal object KuGou {
    private val creditLine = Regex(
        "(?i)^(lyrics?|lyricist|composed?|composer|music|arranged?|arranger|producer|words|作词|作曲|词|曲|编曲|制作人)\\s*(by)?\\s*[:：]"
    )
    private val headerTag = Regex("^\\[[A-Za-z]+:[^\\]]*]\\s*$")
    private val stamp = Regex("^\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?]")

    fun stripCredits(lrc: String): String {
        val lines = lrc.lines().filterNot { headerTag.matches(it.trim()) }
        // Solo se mira el principio: un "Music by..." cantado a media canción no es un crédito
        val stamped = lines.withIndex().filter { stamp.containsMatchIn(it.value) }.take(12)
        val lastCredit = stamped.lastOrNull { creditLine.containsMatchIn(it.value.replace(stamp, "").trim()) } ?: return lines.joinToString("\n")
        return lines.drop(lastCredit.index + 1).joinToString("\n")
    }

    /** "纯音乐，请欣赏": el aviso de que la canción no tiene letra. */
    fun isInstrumentalNotice(lrc: String): Boolean {
        val text = lrc.lines().map { it.replace(Regex("\\[[^\\]]*]"), "").trim() }.filter { it.isNotEmpty() }
        return text.size in 1..2 && text.all { it.contains("纯音乐") }
    }
}
