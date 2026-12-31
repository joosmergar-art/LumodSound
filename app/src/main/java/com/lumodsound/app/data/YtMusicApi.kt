package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Canción tal como la entrega YouTube Music en el Inicio (la app la convierte en Track). */
data class SongUi(
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumb: String?,
    /** Vídeo musical oficial (MUSIC_VIDEO_TYPE_OMV), no una canción de estudio. */
    val isVideo: Boolean = false
)

/** Álbum o lista del Inicio. */
data class AlbumUi(
    val url: String,
    val name: String,
    val artist: String,
    val artistUrl: String?,
    val thumb: String?,
    val trackCount: Int? = null,
    val subtitle: String? = null
)

/** Artista que sale en los resultados de búsqueda. */
data class ArtistHit(
    val name: String,
    val thumb: String?,
    val subtitle: String
)

/** Resultado de buscar en YouTube Music: el mejor resultado (una canción, un álbum o un artista) y las listas por tipo. */
class SearchHits(
    val topSong: SongUi?,
    val topAlbum: AlbumUi?,
    val topArtist: ArtistHit?,
    val songs: List<SongUi>,
    val albums: List<AlbumUi>,
    val artists: List<ArtistHit>
)

/**
 * Cliente mínimo de la API interna de YouTube Music (youtubei/v1/browse, cliente WEB_REMIX), el mismo que usa
 * LumodSound para traer el catálogo real: el Inicio (FEmusic_home) con sus estantes, páginas de continuación
 * y chips de ánimo. Sin cuenta iniciada depende de la región (gl) y del idioma (hl).
 */
object YtMusicApi {

    /** Álbum/lista del Inicio que NewPipe no puede abrir por URL: se cargan con la API de YouTube Music. */
    private const val TAG = "YTHome"

    const val YTM_ALBUM = "ytm-album:"
    const val YTM_PLAYLIST = "ytm-playlist:"

    private const val BASE = "https://music.youtube.com/youtubei/v1/"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val ANDROID_UA = "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 11) gzip"
    private const val ANDROID_KEY = "AIzaSyAOghZGza2MQSZkY_zfZ370N-PUdXEo8AI"

    private fun baseBody(hl: String = "en", gl: String = "US", android: Boolean = false): JSONObject {
        val clientCtx = JSONObject()
        if (android) {
            clientCtx.put("clientName", "ANDROID_MUSIC")
                .put("clientVersion", "7.27.52")
                .put("androidSdkVersion", 30)
                .put("osName", "Android")
                .put("osVersion", "11")
        } else {
            clientCtx.put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250310.01.00")
        }
        clientCtx.put("hl", hl).put("gl", gl)
        return JSONObject().put("context", JSONObject().put("client", clientCtx))
    }

    /** Cookies de la sesión de Google (null = sin iniciar sesión). Las pone el ViewModel. */
    @Volatile
    var cookie: String? = null

    private class HttpException(val code: Int) : IOException("YT Music HTTP $code")

    /** Cabecera Authorization que pide YouTube Music con una sesión: SAPISIDHASH <hora>_<sha1(hora SAPISID origen)>. */
    private fun authHeader(cookie: String, origin: String = "https://music.youtube.com"): String? {
        val values = cookie.split(";").mapNotNull { part ->
            val t = part.trim()
            val i = t.indexOf('=')
            if (i > 0) t.substring(0, i) to t.substring(i + 1) else null
        }.toMap()
        val sapisid = values["SAPISID"] ?: values["__Secure-3PAPISID"] ?: return null
        val ts = System.currentTimeMillis() / 1000
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$ts $sapisid $origin".toByteArray())
        return "SAPISIDHASH ${ts}_" + digest.joinToString("") { "%02x".format(it) }
    }

    /** Bloqueante: llamar desde Dispatchers.IO. Con sesión iniciada va autenticada; si YouTube la rechaza, reintenta sin ella. */
    private fun post(path: String, body: JSONObject, query: String = "", android: Boolean = false): JSONObject {
        val ck = cookie
        if (!android && ck != null) {
            try {
                return postOnce(path, body, query, false, ck)
            } catch (e: HttpException) {
                if (e.code != 401 && e.code != 403) throw e
                Log.w(TAG, "Sesión rechazada (HTTP ${e.code}); se reintenta sin sesión")
            }
        }
        return postOnce(path, body, query, android, null)
    }

    private fun postOnce(path: String, body: JSONObject, query: String, android: Boolean, ck: String?): JSONObject {
        val key = if (android) "&key=$ANDROID_KEY" else ""
        val builder = Request.Builder()
            .url("$BASE$path?prettyPrint=false$key$query")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
        if (android) {
            builder.header("User-Agent", ANDROID_UA)
        } else {
            builder.header("User-Agent", UA)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
            if (ck != null) {
                builder.header("Cookie", ck)
                    .header("X-Goog-AuthUser", "0")
                    .header("X-Origin", "https://music.youtube.com")
                authHeader(ck)?.let { builder.header("Authorization", it) }
            } else {
                builder.header("Cookie", "SOCS=CAI")
            }
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpException(resp.code)
            val text = resp.body?.string() ?: throw IOException("Respuesta vacía de YouTube Music")
            return JSONObject(text)
        }
    }

    /** Un estante del Inicio de YouTube Music: canciones y/o álbumes y listas. */
    class FeedShelf(
        val title: String,
        val songs: List<SongUi>,
        val albums: List<AlbumUi>,
        /** true si YouTube lo manda como filas de canciones (Selecciones rápidas): se muestra en columnas de 3. */
        val compact: Boolean = false,
        /** Nombre de la cuenta que YouTube pone sobre el título en estantes personalizados (p. ej. "Accesos directos"). */
        val strapline: String? = null,
        /** true si es el estante "Accesos directos" (Speed dial): se muestra en páginas de 3 x 3 portadas. */
        val speedDial: Boolean = false,
        /** true si es un estante de vídeos musicales ("Videos musicales"...): se muestra con miniaturas 16:9. */
        val videos: Boolean = false
    )

    class FeedChip(val label: String, val browseId: String, val params: String)

    private fun parseChips(root: JSONObject): List<FeedChip> {
        val found = ArrayList<JSONObject>()
        collect(root, "chipCloudChipRenderer", found)
        return found.mapNotNull { chip ->
            val e = chip.obj("navigationEndpoint", "browseEndpoint") ?: return@mapNotNull null
            val params = e.optString("params")
            val label = chip.obj("text").runsText().trim()
            if (params.isBlank() || label.isBlank()) return@mapNotNull null
            FeedChip(label, e.optString("browseId").ifBlank { "FEmusic_home" }, params)
        }.distinctBy { it.params }
    }

    /** Estantes que YouTube Music muestra al tocar un chip del Inicio. */
    fun chipFeed(chip: FeedChip, hl: String, gl: String, android: Boolean = false): List<FeedShelf> {
        val root = post(
            "browse",
            baseBody(hl, gl, android).put("browseId", chip.browseId).put("params", chip.params),
            android = android
        )
        return parseFeed(root).distinctBy { it.title }
    }

    /**
     * Inicio de YouTube Music (FEmusic_home): los estantes que arma el algoritmo de YouTube.
     * Sin cuenta iniciada no es personal: depende de la región ([gl]) y del idioma ([hl]).
     * [android] usa el cliente ANDROID_MUSIC en lugar de WEB_REMIX.
     */
    fun home(
        hl: String,
        gl: String,
        android: Boolean = false,
        /** Se llama con todos los estantes acumulados cada vez que llega una página nueva. */
        onProgress: (List<FeedShelf>) -> Unit = {},
        /** Se llama una vez con los chips del Inicio (Relajar, Energizar...), si YouTube los manda. */
        onChips: (List<FeedChip>) -> Unit = {}
    ): List<FeedShelf> {
        val out = ArrayList<FeedShelf>()
        val first = post("browse", baseBody(hl, gl, android).put("browseId", "FEmusic_home"), android = android)
        parseChips(first).takeIf { it.isNotEmpty() }?.let(onChips)
        out += parseFeed(first)
        if (out.isNotEmpty()) onProgress(out.distinctBy { it.title })
        Log.d(TAG, "página 1 (android=$android): ${out.size} estantes, token=${continuationToken(first)?.length}")

        // Siguientes páginas del Inicio
        var token = continuationToken(first)
        var pages = 1
        while (!token.isNullOrBlank() && pages < 6 && out.size < 20) {
            val next = fetchContinuation(token, hl, gl, android) ?: break
            val shelves = parseFeed(next)
            out += shelves
            onProgress(out.distinctBy { it.title })
            token = continuationToken(next)
            pages++
            Log.d(TAG, "página $pages: +${shelves.size} estantes, token=${token?.length}")
        }

        // Si aun así hay pocos, los estantes de cada chip de ánimo (Energizar, Relajar...) que YouTube ofrece
        if (out.size < 8) {
            val chips = ArrayList<JSONObject>()
            collect(first, "chipCloudChipRenderer", chips)
            Log.d(TAG, "chips encontrados: ${chips.size}")
            var used = 0
            for (chip in chips) {
                if (used >= 4) break
                val e = chip.obj("navigationEndpoint", "browseEndpoint") ?: continue
                val params = e.optString("params")
                if (params.isBlank()) continue
                val id = e.optString("browseId").ifBlank { "FEmusic_home" }
                try {
                    val root = post(
                        "browse",
                        baseBody(hl, gl, android).put("browseId", id).put("params", params),
                        android = android
                    )
                    val shelves = parseFeed(root)
                    Log.d(TAG, "chip '${chip.obj("text").runsText()}': ${shelves.size} estantes")
                    out += shelves
                    onProgress(out.distinctBy { it.title })
                    used++
                } catch (ex: IOException) {
                    Log.w(TAG, "chip falló: ${ex.message}")
                }
            }
        }
        return out.distinctBy { it.title }
    }

    private fun continuationToken(root: JSONObject): String? =
        findFirst(root, "nextContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }
            ?: findFirst(root, "continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }

    /**
     * Pide la siguiente página probando las formas que usan YouTube Music y ytmusicapi.
     * El token ya viene codificado por YouTube (termina en %3D...), no se vuelve a codificar.
     */
    private fun fetchContinuation(token: String, hl: String, gl: String, android: Boolean): JSONObject? {
        val attempts: List<() -> JSONObject> = listOf(
            {
                post(
                    "browse", baseBody(hl, gl, android).put("browseId", "FEmusic_home"),
                    query = "&ctoken=$token&continuation=$token", android = android
                )
            },
            {
                post(
                    "browse", baseBody(hl, gl, android),
                    query = "&ctoken=$token&continuation=$token&type=next", android = android
                )
            },
            { post("browse", baseBody(hl, gl, android).put("continuation", token), android = android) }
        )
        for ((i, attempt) in attempts.withIndex()) {
            try {
                val root = attempt()
                if (parseFeed(root).isNotEmpty()) return root
                Log.w(TAG, "continuación intento ${i + 1}: respuesta sin estantes")
            } catch (e: IOException) {
                Log.w(TAG, "continuación intento ${i + 1} falló: ${e.message}")
            }
        }
        return null
    }

    private fun parseFeed(root: JSONObject, includeGrids: Boolean = false): List<FeedShelf> {
        val carousels = ArrayList<JSONObject>()
        collect(root, "musicCarouselShelfRenderer", carousels)
        val blocks = ArrayList<Triple<String, org.json.JSONArray, String>>()
        for (car in carousels) {
            val title = car.obj("header", "musicCarouselShelfBasicHeaderRenderer", "title").runsText()
            if (title.isBlank()) continue
            val contents = car.optJSONArray("contents") ?: continue
            val strap = car.obj("header", "musicCarouselShelfBasicHeaderRenderer", "strapline").runsText().trim()
            blocks.add(Triple(title, contents, strap))
        }
        if (includeGrids) {
            // Las páginas de categoría (Estados de ánimo y géneros) también traen listas en cuadrículas
            val grids = ArrayList<JSONObject>()
            collect(root, "gridRenderer", grids)
            for (g in grids) {
                val title = g.obj("header", "gridHeaderRenderer", "title").runsText().ifBlank { tr("Listas", "Playlists") }
                val items = g.optJSONArray("items") ?: continue
                blocks.add(Triple(title, items, ""))
            }
        }
        val shelves = ArrayList<FeedShelf>()
        for ((title, contents, strap) in blocks) {

            val songs = ArrayList<SongUi>()
            val albums = ArrayList<AlbumUi>()
            var fromRows = false
            for (i in 0 until contents.length()) {
                val c = contents.optJSONObject(i) ?: continue
                c.optJSONObject("musicResponsiveListItemRenderer")?.let { row ->
                    val song = parseFeedSongRow(row)
                    if (song != null) {
                        songs.add(song)
                        fromRows = true
                    }
                }
                c.optJSONObject("musicTwoRowItemRenderer")?.let { t ->
                    val song = parseFeedTwoRowSong(t)
                    if (song != null) {
                        songs.add(song)
                    } else {
                        val album = parseFeedAlbum(t)
                        if (album != null) albums.add(album)
                    }
                }
            }
            val low = title.lowercase()
            val dial = low.contains("accesos directos") || low.contains("speed dial")
            val raw = songs.distinctBy { it.url }
            val a = albums.distinctBy { it.url }
            // Estante de vídeos musicales: casi todo son vídeos oficiales o el propio título lo dice
            val videoShelf = a.isEmpty() && !dial && raw.isNotEmpty() &&
                (raw.count { it.isVideo } * 10 >= raw.size * 6 || low.contains("video") || low.contains("vídeo"))
            val s = raw.map { it.copy(isVideo = videoShelf) }
            if (s.size + a.size >= 2) {
                shelves.add(
                    FeedShelf(
                        title, s, a,
                        compact = fromRows && a.isEmpty() && !videoShelf,
                        strapline = strap.ifBlank { null },
                        speedDial = dial,
                        videos = videoShelf
                    )
                )
            }
        }
        Log.d(TAG, "estantes del feed: " + shelves.joinToString(" | ") { it.title + if (it.speedDial) " [accesos directos]" else "" })
        return shelves
    }

    private val TYPE_WORDS = setOf(
        "song", "video", "canción", "cancion", "vídeo", "single", "sencillo",
        "album", "álbum", "ep", "playlist", "lista", "lista de reproducción"
    )

    /** Artistas de una línea de subtítulo: los textos que enlazan a un artista; si no, el primer texto útil. */
    private fun artistFromRuns(textObj: JSONObject?): String {
        val runs = textObj?.optJSONArray("runs") ?: return ""
        val names = ArrayList<String>()
        for (i in 0 until runs.length()) {
            val r = runs.optJSONObject(i) ?: continue
            val e = r.obj("navigationEndpoint", "browseEndpoint") ?: continue
            val type = findFirst(e, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
            if (type == "MUSIC_PAGE_TYPE_ARTIST" || type == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
                e.optString("browseId").startsWith("UC")
            ) names.add(r.optString("text"))
        }
        if (names.isNotEmpty()) return names.joinToString(", ")
        for (i in 0 until runs.length()) {
            val t = runs.optJSONObject(i)?.optString("text").orEmpty().trim()
            if (t.isNotEmpty() && t != "•" && t.lowercase() !in TYPE_WORDS && !t.any { it.isDigit() }) return t
        }
        return ""
    }

    private fun badMusicType(item: JSONObject): Boolean {
        val type = findFirst(item, "watchEndpointMusicConfig")?.optString("musicVideoType").orEmpty()
        return type == "MUSIC_VIDEO_TYPE_UGC" || type.contains("PODCAST")
    }

    private fun parseFeedSongRow(r: JSONObject): SongUi? {
        if (badMusicType(r)) return null
        val vid = (r.obj(
            "overlay", "musicItemThumbnailOverlayRenderer", "content",
            "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint"
        ) ?: findFirst(r, "watchEndpoint"))?.optString("videoId").orEmpty()
        val title = r.obj("flexColumns", 0, "musicResponsiveListItemFlexColumnRenderer", "text").runsText()
        if (vid.isBlank() || title.isBlank()) return null
        return SongUi(
            url = "https://www.youtube.com/watch?v=$vid",
            title = title,
            artist = artistFromRuns(r.obj("flexColumns", 1, "musicResponsiveListItemFlexColumnRenderer", "text"))
                .ifBlank { tr("Desconocido", "Unknown") },
            durationSec = 0,
            thumb = bestThumb(r.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails")),
            isVideo = isOfficialVideo(r)
        )
    }

    private fun parseFeedTwoRowSong(t: JSONObject): SongUi? {
        val vid = t.obj("navigationEndpoint", "watchEndpoint")?.optString("videoId").orEmpty()
        if (vid.isBlank() || badMusicType(t)) return null
        val title = t.obj("title").runsText()
        if (title.isBlank()) return null
        return SongUi(
            url = "https://www.youtube.com/watch?v=$vid",
            title = title,
            artist = artistFromRuns(t.obj("subtitle")).ifBlank { tr("Desconocido", "Unknown") },
            durationSec = 0,
            thumb = bestThumb(t.arr("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails")),
            isVideo = isOfficialVideo(t)
        )
    }

    private fun isOfficialVideo(item: JSONObject): Boolean =
        findFirst(item, "watchEndpointMusicConfig")?.optString("musicVideoType") == "MUSIC_VIDEO_TYPE_OMV"

    /**
     * Álbumes y listas de reproducción del Inicio (incluidas las listas de YouTube Music tipo RDCLAK...,
     * que NewPipe no abre): se muestran con la misma pantalla de álbum.
     */
    private fun parseFeedAlbum(t: JSONObject): AlbumUi? {
        val e = t.obj("navigationEndpoint", "browseEndpoint") ?: return null
        val browseId = e.optString("browseId")
        val type = findFirst(e, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()

        val eps = ArrayList<JSONObject>()
        collect(t, "watchPlaylistEndpoint", eps)
        collect(t, "watchEndpoint", eps)
        val ids = eps.map { it.optString("playlistId") }

        val url: String = when {
            type == "MUSIC_PAGE_TYPE_ALBUM" || browseId.startsWith("MPREb") -> {
                val olak = ids.firstOrNull { it.startsWith("OLAK5uy_") }
                if (olak != null) "https://www.youtube.com/playlist?list=$olak" else "$YTM_ALBUM$browseId"
            }
            browseId.startsWith("VLPL") || browseId.startsWith("VLOLAK5uy_") ->
                "https://www.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
            browseId.startsWith("VL") -> "$YTM_PLAYLIST${browseId.removePrefix("VL")}"
            else -> return null // artistas, géneros, etc.
        }

        val name = t.obj("title").runsText()
        if (name.isBlank()) return null
        return AlbumUi(
            url = url,
            name = name,
            artist = artistFromRuns(t.obj("subtitle")),
            artistUrl = null,
            thumb = bestThumb(t.arr("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails")),
            subtitle = t.obj("subtitle").runsText().ifBlank { null }
        )
    }

    /**
     * Id del vídeo oficial de una canción. En YouTube Music cada canción de estudio trae su "contraparte" de vídeo
     * (el conmutador Canción/Vídeo del reproductor); si el propio id ya es un vídeo musical, devuelve el mismo.
     * Null si no tiene. Bloqueante: llamar desde Dispatchers.IO.
     */
    fun officialVideoId(videoId: String): String? {
        val root = next(videoId)
        fun idOf(r: JSONObject?): String? = r?.obj("navigationEndpoint", "watchEndpoint")?.optString("videoId")?.takeIf { it.isNotBlank() }
        fun typeOf(r: JSONObject?): String = r?.let { findFirst(it, "watchEndpointMusicConfig") }?.optString("musicVideoType").orEmpty()

        val wrapper = findFirst(root, "playlistPanelVideoWrapperRenderer")
        if (wrapper != null) {
            val primary = wrapper.obj("primaryRenderer", "playlistPanelVideoRenderer")
            val counterpart = wrapper.arr("counterpart")?.optJSONObject(0)
                ?.obj("counterpartRenderer", "playlistPanelVideoRenderer")
            for (r in listOf(primary, counterpart)) {
                if (typeOf(r) == "MUSIC_VIDEO_TYPE_OMV") return idOf(r)
            }
            return null
        }
        // Sin conmutador: ¿el propio vídeo es un vídeo musical?
        val self = findFirst(root, "playlistPanelVideoRenderer")
        return if (idOf(self) == videoId && typeOf(self) == "MUSIC_VIDEO_TYPE_OMV") videoId else null
    }

    // ---------- Buscar ----------

    /** Sugerencias de autocompletado de la caja de búsqueda. Bloqueante: llamar desde Dispatchers.IO. */
    fun searchSuggestions(input: String, hl: String, gl: String): List<String> {
        val root = post("music/get_search_suggestions", baseBody(hl, gl).put("input", input))
        val rows = ArrayList<JSONObject>()
        collect(root, "searchSuggestionRenderer", rows)
        return rows.map { it.obj("suggestion").runsText().trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** Búsqueda completa: mejor resultado, canciones, álbumes y artistas. Bloqueante: llamar desde Dispatchers.IO. */
    fun search(query: String, hl: String, gl: String): SearchHits {
        val root = post("search", baseBody(hl, gl).put("query", query))

        // Mejor resultado: la tarjeta grande de arriba
        var topSong: SongUi? = null
        var topAlbum: AlbumUi? = null
        var topArtist: ArtistHit? = null
        findFirst(root, "musicCardShelfRenderer")?.let { card ->
            val title = card.obj("title").runsText()
            val subtitleObj = card.obj("subtitle")
            val thumb = bestThumb(card.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
            val nav = card.obj("title", "runs", 0, "navigationEndpoint")
            val vid = nav?.obj("watchEndpoint")?.optString("videoId").orEmpty()
            val browse = nav?.obj("browseEndpoint")
            if (title.isNotBlank()) {
                when {
                    vid.isNotBlank() -> topSong = SongUi(
                        url = "https://www.youtube.com/watch?v=$vid",
                        title = title,
                        artist = artistFromRuns(subtitleObj).ifBlank { tr("Desconocido", "Unknown") },
                        durationSec = durationFromRuns(subtitleObj),
                        thumb = thumb
                    )
                    browse != null -> {
                        val id = browse.optString("browseId")
                        val type = findFirst(browse, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
                        if (type == "MUSIC_PAGE_TYPE_ARTIST" || id.startsWith("UC")) {
                            topArtist = ArtistHit(title, thumb, subtitleObj.runsText())
                        } else if (type == "MUSIC_PAGE_TYPE_ALBUM" || id.startsWith("MPREb")) {
                            topAlbum = searchAlbum(card, id, title, thumb, subtitleObj)
                        }
                    }
                }
            }
        }

        // Filas de resultados (canciones, vídeos, álbumes, artistas...)
        val songs = ArrayList<SongUi>()
        val albums = ArrayList<AlbumUi>()
        val artists = ArrayList<ArtistHit>()
        val rows = ArrayList<JSONObject>()
        collect(root, "musicResponsiveListItemRenderer", rows)
        for (r in rows) {
            val title = r.obj("flexColumns", 0, "musicResponsiveListItemFlexColumnRenderer", "text").runsText()
            val sub = r.obj("flexColumns", 1, "musicResponsiveListItemFlexColumnRenderer", "text")
            val browse = r.obj("navigationEndpoint", "browseEndpoint")
            if (browse != null) {
                val id = browse.optString("browseId")
                val type = findFirst(browse, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
                val thumb = bestThumb(r.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
                if (title.isBlank()) continue
                if (type == "MUSIC_PAGE_TYPE_ARTIST" || id.startsWith("UC")) {
                    artists += ArtistHit(title, thumb, sub.runsText())
                } else if (type == "MUSIC_PAGE_TYPE_ALBUM" || id.startsWith("MPREb")) {
                    albums += searchAlbum(r, id, title, thumb, sub)
                }
            } else {
                parseFeedSongRow(r)?.let { songs += it.copy(durationSec = durationFromRuns(sub)) }
            }
        }
        return SearchHits(
            topSong = topSong,
            topAlbum = topAlbum,
            topArtist = topArtist,
            songs = songs.distinctBy { it.url },
            albums = albums.distinctBy { it.url },
            artists = artists.distinctBy { it.name }
        )
    }

    private fun searchAlbum(node: JSONObject, browseId: String, name: String, thumb: String?, subtitle: JSONObject?): AlbumUi {
        val eps = ArrayList<JSONObject>()
        collect(node, "watchPlaylistEndpoint", eps)
        collect(node, "watchEndpoint", eps)
        val olak = eps.map { it.optString("playlistId") }.firstOrNull { it.startsWith("OLAK5uy_") }
        return AlbumUi(
            url = if (olak != null) "https://www.youtube.com/playlist?list=$olak" else "$YTM_ALBUM$browseId",
            name = name,
            artist = artistFromRuns(subtitle),
            artistUrl = null,
            thumb = thumb,
            subtitle = subtitle.runsText().ifBlank { null }
        )
    }

    /** Duración ("3:25") que va al final de la línea de subtítulo de una canción. */
    private fun durationFromRuns(textObj: JSONObject?): Long {
        val runs = textObj?.optJSONArray("runs") ?: return 0
        for (i in runs.length() - 1 downTo 0) {
            val t = runs.optJSONObject(i)?.optString("text").orEmpty().trim()
            if (Regex("^\\d+:\\d{2}(:\\d{2})?$").matches(t)) return parseDuration(t)
        }
        return 0
    }

    /** Página de browse (álbum MPREb..., lista VL...). Bloqueante: llamar desde Dispatchers.IO. */
    fun browse(browseId: String, params: String? = null): JSONObject {
        val body = baseBody().put("browseId", browseId)
        if (params != null) body.put("params", params)
        return post("browse", body)
    }


    /**
     * Novedades de YouTube Music: lanzamientos nuevos (álbumes y sencillos), lo que está sonando (Explorar) y las listas
     * de éxitos. Cada fuente se pide por separado y, si una falla, las demás siguen. [onProgress] recibe lo acumulado.
     */
    fun news(hl: String, gl: String, onProgress: (List<FeedShelf>) -> Unit = {}): List<FeedShelf> {
        val out = ArrayList<FeedShelf>()
        val sources = listOf(
            "FEmusic_new_releases_albums" to tr("Nuevos lanzamientos", "New releases"),
            "FEmusic_explore" to null,
            "FEmusic_charts" to null
        )
        for ((browseId, gridTitle) in sources) {
            val shelves = try {
                parseFeed(post("browse", baseBody(hl, gl, false).put("browseId", browseId)), includeGrids = true)
            } catch (e: IOException) {
                Log.w(TAG, "novedades $browseId falló: ${e.message}")
                emptyList()
            }
            for (s in shelves) {
                // Las cuadrículas sin título (los lanzamientos) se llaman "Listas": se les pone un nombre claro
                val shelf = if (gridTitle != null && s.title == tr("Listas", "Playlists")) {
                    FeedShelf(gridTitle, s.songs, s.albums, s.compact, s.strapline, s.speedDial)
                } else s
                out += shelf
            }
            if (out.isNotEmpty()) onProgress(out.distinctBy { it.title })
        }
        return out.distinctBy { it.title }
    }

    /** Categoría de "Estados de ánimo y géneros" de YouTube Music (Los 70, Pop latino, Hip hop...). */
    class ExploreCategory(val title: String, val browseId: String, val params: String, val color: Long?)

    /** Todas las categorías de "Explorar" (estados de ánimo y géneros), con el color que les da YouTube. */
    fun exploreCategories(hl: String, gl: String): List<ExploreCategory> {
        val root = post("browse", baseBody(hl, gl, false).put("browseId", "FEmusic_moods_and_genres"))
        val buttons = ArrayList<JSONObject>()
        collect(root, "musicNavigationButtonRenderer", buttons)
        return buttons.mapNotNull { b ->
            val e = b.obj("clickCommand", "browseEndpoint") ?: return@mapNotNull null
            val params = e.optString("params")
            val title = b.obj("buttonText").runsText().trim()
            if (params.isBlank() || title.isBlank()) return@mapNotNull null
            val color = b.optJSONObject("solid")?.optLong("leftStripeColor", 0L)?.takeIf { it != 0L }
            ExploreCategory(title, e.optString("browseId").ifBlank { "FEmusic_moods_and_genres_category" }, params, color)
        }.distinctBy { it.params }
    }

    /** Listas y estantes de una categoría de Explorar. */
    fun categoryFeed(cat: ExploreCategory, hl: String, gl: String): List<FeedShelf> {
        val root = post(
            "browse",
            baseBody(hl, gl, false).put("browseId", cat.browseId).put("params", cat.params)
        )
        return parseFeed(root, includeGrids = true).distinctBy { it.title }
    }

    /** Datos de una canción (cola de "siguiente"): de aquí sale el álbum, que BetterLyrics necesita para acertar. */
    fun next(videoId: String): JSONObject =
        post("next", baseBody().put("videoId", videoId).put("isAudioOnly", true))

    class AlbumRef(val browseId: String, val name: String)

    /** Álbum (MPREb...) al que pertenece la canción, si la cola lo indica. */
    fun parseAlbumRef(nextRoot: JSONObject): AlbumRef? {
        val item = findFirst(nextRoot, "playlistPanelVideoRenderer") ?: return null
        val runs = item.obj("longBylineText")?.optJSONArray("runs") ?: return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val e = run.obj("navigationEndpoint", "browseEndpoint") ?: continue
            val id = e.optString("browseId")
            val type = findFirst(e, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
            val name = run.optString("text")
            if ((type == "MUSIC_PAGE_TYPE_ALBUM" || id.startsWith("MPREb")) && name.isNotBlank()) {
                return AlbumRef(id, name)
            }
        }
        return null
    }

    /** Datos extra de una canción de YouTube Music (InnerTube `next` + `player`). Lo que no vienen queda en null/vacío. */
    class SongMeta(
        val album: String?,
        val year: String?,
        val durationSec: Long,
        /** Sello discográfico (de "Provided to YouTube by ..." en la descripción de las canciones oficiales). */
        val label: String?,
        /** Fecha de lanzamiento tal cual viene (yyyy-MM-dd). */
        val releaseDate: String?,
        val copyright: String?,
        /** Créditos de la descripción (Compositor, Letrista, Productor...), con la etiqueta ya en español. */
        val credits: List<Pair<String, String>>,
        /** Descripción del vídeo en YouTube, sin la línea "Auto-generated by YouTube.". */
        val description: String? = null
    )

    /**
     * Respuesta de `player`: de ahí salen videoDetails (descripción, duración) y microformat. Se pide primero con el
     * cliente WEB_REMIX (el mismo que usa ytmusicapi en get_song) y, si no trae descripción, con ANDROID_MUSIC.
     */
    fun player(videoId: String): JSONObject {
        fun withDescription(r: JSONObject?) = r?.optJSONObject("videoDetails")?.optString("shortDescription").orEmpty().isNotBlank()
        val web = runCatching {
            post("player", baseBody().put("videoId", videoId).put("contentCheckOk", true).put("racyCheckOk", true))
        }.getOrNull()
        if (withDescription(web)) return web!!
        val android = runCatching {
            post(
                "player",
                baseBody(android = true).put("videoId", videoId).put("contentCheckOk", true).put("racyCheckOk", true),
                android = true
            )
        }.getOrNull()
        return android ?: web ?: throw IOException("player sin respuesta")
    }

    /** Junta lo que dicen `next` (álbum, año, duración) y `player` (descripción oficial) en un [SongMeta]. */
    fun parseSongMeta(nextRoot: JSONObject?, playerRoot: JSONObject?): SongMeta {
        var album: String? = null
        var year: String? = null
        var duration = 0L
        if (nextRoot != null) {
            album = parseAlbumRef(nextRoot)?.name
            val item = findFirst(nextRoot, "playlistPanelVideoRenderer")
            if (item != null) {
                val runs = item.obj("longBylineText")?.optJSONArray("runs")
                if (runs != null) {
                    for (i in 0 until runs.length()) {
                        val t = runs.optJSONObject(i)?.optString("text").orEmpty().trim()
                        if (t.length == 4 && t.all(Char::isDigit)) year = t
                    }
                }
                duration = parseDuration(item.obj("lengthText").runsText())
            }
        }
        val details = playerRoot?.optJSONObject("videoDetails")
        if (duration <= 0) duration = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L

        var label: String? = null
        var released: String? = null
        var copyright: String? = null
        val credits = ArrayList<Pair<String, String>>()
        val desc = details?.optString("shortDescription").orEmpty()
        val lines = desc.lines().map { it.trim() }
        val labelRx = Regex("^(?:provided to youtube by|proporcionado a youtube por)\\s+(.+)$", RegexOption.IGNORE_CASE)
        label = lines.firstNotNullOfOrNull { labelRx.find(it)?.groupValues?.get(1)?.trim() }?.takeIf { it.isNotBlank() }
        // Solo las canciones oficiales (autogeneradas) tienen una descripción fiable; en otros vídeos puede ser cualquier cosa
        if (label != null) {
            val releasedRx = Regex("(?:released on|fecha de lanzamiento|lanzado el)\\s*:\\s*(\\d{4}-\\d{2}-\\d{2})", RegexOption.IGNORE_CASE)
            released = releasedRx.find(desc)?.groupValues?.get(1)
            copyright = lines.firstOrNull { it.startsWith("℗") }?.takeIf { it.length > 1 }
                ?: lines.firstOrNull { it.startsWith("©") }?.takeIf { it.length > 1 }
            val skip = setOf("released on", "fecha de lanzamiento", "lanzado el", "auto-generated by youtube")
            val keyRx = Regex("^([\\p{L}][\\p{L} ]{2,25}):\\s*(.{1,120})$")
            for (line in lines) {
                val m = keyRx.find(line) ?: continue
                val key = m.groupValues[1].trim()
                val value = m.groupValues[2].trim()
                if (key.lowercase() in skip || value.contains("http") || credits.size >= 8) continue
                credits.add(creditLabel(key) to value)
            }
        }
        val description = lines
            .filterNot { it.equals("Auto-generated by YouTube.", true) || it.equals("Generado automáticamente por YouTube.", true) }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .take(1800)
            .takeIf { it.isNotBlank() }
        return SongMeta(album, year, duration, label, released, copyright, credits, description)
    }

    private fun creditLabel(key: String): String = when (key.lowercase()) {
        "composer" -> tr("Compositor", "Composer")
        "lyricist" -> tr("Letrista", "Lyricist")
        "producer" -> tr("Productor", "Producer")
        "arranger" -> tr("Arreglista", "Arranger")
        "writer", "songwriter", "author" -> tr("Autor", "Writer")
        "music publisher" -> tr("Editorial", "Publisher")
        "associated performer" -> tr("Intérprete asociado", "Associated performer")
        "performer" -> tr("Intérprete", "Performer")
        "vocals" -> tr("Voz", "Vocals")
        "mixer", "mixing engineer" -> tr("Mezcla", "Mixing")
        "mastering engineer" -> tr("Masterización", "Mastering")
        "recording engineer" -> tr("Grabación", "Recording")
        "engineer" -> tr("Ingeniero", "Engineer")
        else -> key
    }

    /** Canciones de una página de álbum o lista de YouTube Music (respuesta de browse MPREb... / VL...). */
    fun parsePageSongs(root: JSONObject): List<SongUi> {
        val header = findFirst(root, "musicResponsiveHeaderRenderer")
            ?: findFirst(root, "musicDetailHeaderRenderer")
            ?: findFirst(root, "musicEditablePlaylistDetailHeaderRenderer")
        val cover = header?.let { h ->
            bestThumb(findFirst(h, "musicThumbnailRenderer")?.arr("thumbnail", "thumbnails"))
        }
        val headArtist = artistFromRuns(header?.obj("straplineTextOne"))
            .ifBlank { artistFromRuns(header?.obj("subtitle")) }

        val shelf = findFirst(root, "musicPlaylistShelfRenderer") ?: findFirst(root, "musicShelfRenderer")
            ?: return emptyList()
        val rows = ArrayList<JSONObject>()
        collect(shelf, "musicResponsiveListItemRenderer", rows)

        val out = ArrayList<SongUi>()
        for (r in rows) {
            val vid = (r.obj(
                "overlay", "musicItemThumbnailOverlayRenderer", "content",
                "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint"
            ) ?: findFirst(r, "watchEndpoint"))?.optString("videoId").orEmpty()
            val title = r.obj("flexColumns", 0, "musicResponsiveListItemFlexColumnRenderer", "text").runsText()
            if (vid.isBlank() || title.isBlank()) continue
            out.add(
                SongUi(
                    url = "https://www.youtube.com/watch?v=$vid",
                    title = title,
                    artist = artistFromRuns(r.obj("flexColumns", 1, "musicResponsiveListItemFlexColumnRenderer", "text"))
                        .ifBlank { headArtist }.ifBlank { tr("Desconocido", "Unknown") },
                    durationSec = parseDuration(
                        r.obj("fixedColumns", 0, "musicResponsiveListItemFixedColumnRenderer", "text").runsText()
                    ),
                    thumb = bestThumb(r.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails")) ?: cover
                )
            )
        }
        return out.distinctBy { it.url }
    }


    // ---------- Radio (canciones parecidas) ----------

    /** Un elemento de la radio. musicVideoType: ATV = pista de audio oficial, OMV = video musical oficial, UGC = subido por usuarios. */
    class RadioItem(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationSec: Long,
        val thumb: String?,
        val musicVideoType: String
    )

    /** Radio automática de YouTube Music para un video (la misma que usa su app al "iniciar radio"). */
    fun radio(
        videoId: String,
        continuation: String? = null,
        playlistId: String = "RDAMVM$videoId",
        params: String? = "wAEB"
    ): JSONObject {
        val body = baseBody()
            .put("videoId", videoId)
            .put("playlistId", playlistId)
            .apply { if (params != null) put("params", params) }
            .put("isAudioOnly", true)
            .put("enablePersistentPlaylistPanel", true)
            .put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        if (continuation != null) body.put("continuation", continuation)
        return post("next", body)
    }

    /** Token para pedir la siguiente página de la radio (como hace Metrolist con `continuation`). */
    fun radioContinuation(root: JSONObject): String? {
        val panel = findFirst(root, "playlistPanelContinuation")
            ?: findFirst(root, "playlistPanelRenderer")
            ?: return null
        val data = findFirst(panel, "nextRadioContinuationData")
            ?: findFirst(panel, "nextContinuationData")
        return data?.optString("continuation")?.takeIf { it.isNotBlank() }
    }

    /** Destino del "automix": lo que YouTube sugiere seguir cuando la radio se acaba (como Metrolist). */
    class RadioAutomix(val videoId: String?, val playlistId: String, val params: String?)

    fun radioAutomix(root: JSONObject): RadioAutomix? {
        val node = findFirst(root, "automixPreviewVideoRenderer") ?: return null
        val ep = findFirst(node, "watchPlaylistEndpoint") ?: return null
        val pid = ep.optString("playlistId").takeIf { it.isNotBlank() } ?: return null
        return RadioAutomix(
            videoId = ep.optString("videoId").takeIf { it.isNotBlank() },
            playlistId = pid,
            params = ep.optString("params").takeIf { it.isNotBlank() }
        )
    }

    fun parseRadio(root: JSONObject): List<RadioItem> {
        val items = ArrayList<JSONObject>()
        collect(root, "playlistPanelVideoRenderer", items)
        val out = ArrayList<RadioItem>()
        for (it in items) {
            val vid = it.optString("videoId")
            val title = it.obj("title").runsText()
            if (vid.isBlank() || title.isBlank()) continue

            // longBylineText: "Artista(s) • Álbum • Año" -> solo lo anterior al primer separador
            val runs = it.obj("longBylineText")?.optJSONArray("runs")
            val artist = StringBuilder()
            if (runs != null) {
                for (i in 0 until runs.length()) {
                    val t = runs.optJSONObject(i)?.optString("text").orEmpty()
                    if (t.trim() == "•") break
                    artist.append(t)
                }
            }
            out.add(
                RadioItem(
                    videoId = vid,
                    title = title,
                    artist = artist.toString().trim(),
                    durationSec = parseDuration(it.obj("lengthText").runsText()),
                    thumb = bestThumb(it.arr("thumbnail", "thumbnails")),
                    musicVideoType = findFirst(it, "watchEndpointMusicConfig")
                        ?.optString("musicVideoType").orEmpty()
                )
            )
        }
        return out
    }

    // ---------- Artista (misma lógica que LumodSound) ----------

    fun parseArtist(root: JSONObject, artistName: String): ParsedArtist {
        val sections = root.arr(
            "contents", "singleColumnBrowseResultsRenderer", "tabs", 0, "tabRenderer",
            "content", "sectionListRenderer", "contents"
        ) ?: JSONArray()

        var topSongs: List<SongUi> = emptyList()
        var songsBrowseId: String? = null
        var albums: List<AlbumUi> = emptyList()
        var albumsMore: MoreRef? = null
        var singles: List<AlbumUi> = emptyList()
        var singlesMore: MoreRef? = null
        var videos: List<SongUi> = emptyList()

        for (i in 0 until sections.length()) {
            val sec = sections.optJSONObject(i) ?: continue

            val shelf = sec.optJSONObject("musicShelfRenderer")
            if (shelf != null) {
                if (topSongs.isEmpty()) {
                    topSongs = parseArtistSongShelf(shelf, artistName)
                    val bid = findFirst(shelf, "bottomEndpoint")
                        ?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                    if (bid.startsWith("VL")) songsBrowseId = bid
                }
                continue
            }

            val carousel = sec.optJSONObject("musicCarouselShelfRenderer") ?: continue
            val header = carousel.obj("header", "musicCarouselShelfBasicHeaderRenderer")
            val title = header?.obj("title").runsText().lowercase()
            val isSingles = title.contains("single")
            val isAlbums = !isSingles && title.contains("album")
            if (!isSingles && !isAlbums) {
                // Carrusel "Videos": los vídeos musicales oficiales del artista
                if (videos.isEmpty() && (title.contains("video") || title.contains("vídeo"))) {
                    val vItems = ArrayList<JSONObject>()
                    collect(carousel.optJSONArray("contents"), "musicTwoRowItemRenderer", vItems)
                    val parsed = vItems.mapNotNull { parseFeedTwoRowSong(it) }.distinctBy { it.url }
                    videos = parsed.filter { it.isVideo }.ifEmpty { parsed }.map {
                        it.copy(isVideo = true, artist = if (it.artist == tr("Desconocido", "Unknown")) artistName else it.artist)
                    }
                }
                continue // "te puede gustar", etc.
            }

            val items = ArrayList<JSONObject>()
            collect(carousel.optJSONArray("contents"), "musicTwoRowItemRenderer", items)
            val releases = items.mapNotNull { parseArtistRelease(it, artistName) }.distinctBy { it.url }

            val more = header?.obj("moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint")
                ?.let { e ->
                    val id = e.optString("browseId")
                    if (id.isBlank()) null else MoreRef(id, e.optString("params").ifBlank { null })
                }

            if (isSingles) {
                singles = releases; singlesMore = more
            } else {
                albums = releases; albumsMore = more
            }
        }

        // Suscriptores de la ficha de YouTube Music
        val subsText = findFirst(root, "subscribeButtonRenderer")?.let { b ->
            b.obj("subscriberCountText").runsText()
                .ifBlank { b.obj("longSubscriberCountText").runsText() }
        }.orEmpty()

        val immersive = findFirst(root, "musicImmersiveHeaderRenderer")
        val description = immersive?.obj("description").runsText().ifBlank { null }

        // Foto grande de la cabecera (inmersiva o visual, según el artista)
        val heroThumbs = immersive?.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails")
            ?: findFirst(root, "musicVisualHeaderRenderer")?.let { v ->
                v.arr("foregroundThumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails")
                    ?: v.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails")
            }
        val hero = bestThumb(heroThumbs, target = 800)

        return ParsedArtist(
            subscribers = if (subsText.isBlank()) -1L else parseCount(subsText),
            description = description,
            hero = hero,
            topSongs = topSongs,
            songsBrowseId = songsBrowseId,
            albums = albums,
            albumsMore = albumsMore,
            singles = singles,
            singlesMore = singlesMore,
            videos = videos
        )
    }

    /** Discografía completa ("ver todo" del carrusel); si no hay enlace o no mejora, deja la lista corta. */
    fun fullReleases(more: MoreRef?, artistName: String, fallback: List<AlbumUi>): List<AlbumUi> {
        if (more == null) return fallback
        val root = browse(more.browseId, more.params)
        val items = ArrayList<JSONObject>()
        collect(root, "musicTwoRowItemRenderer", items)
        val list = items.mapNotNull { parseArtistRelease(it, artistName) }.distinctBy { it.url }
        return if (list.size > fallback.size) list else fallback
    }

    private fun parseArtistSongShelf(shelf: JSONObject, artistName: String): List<SongUi> {
        val contents = shelf.optJSONArray("contents") ?: return emptyList()
        val out = ArrayList<SongUi>()
        for (i in 0 until contents.length()) {
            val r = contents.optJSONObject(i)?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
            val vid = (r.obj(
                "overlay", "musicItemThumbnailOverlayRenderer", "content",
                "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint"
            ) ?: findFirst(r, "watchEndpoint"))?.optString("videoId").orEmpty()
            if (vid.isBlank()) continue

            val title = r.obj("flexColumns", 0, "musicResponsiveListItemFlexColumnRenderer", "text").runsText()
            if (title.isBlank()) continue
            val by = artistFromRuns(r.obj("flexColumns", 1, "musicResponsiveListItemFlexColumnRenderer", "text"))

            out.add(
                SongUi(
                    url = "https://www.youtube.com/watch?v=$vid",
                    title = title,
                    artist = by.ifBlank { artistName },
                    durationSec = 0,
                    thumb = bestThumb(r.arr("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
                )
            )
        }
        return out
    }

    private fun parseArtistRelease(item: JSONObject, artistName: String): AlbumUi? {
        val type = findFirst(item, "browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
        if (type.isNotEmpty() && type != "MUSIC_PAGE_TYPE_ALBUM") return null

        // Ojo: el menú trae listas de "radio" (RDAMPL...). La lista del álbum es la OLAK5uy_...
        val endpoints = ArrayList<JSONObject>()
        collect(item, "watchPlaylistEndpoint", endpoints)
        val pid = endpoints.map { it.optString("playlistId") }.firstOrNull { it.startsWith("OLAK5uy_") }
            ?: return null

        val name = item.obj("title").runsText()
        if (name.isBlank()) return null

        return AlbumUi(
            url = "https://www.youtube.com/playlist?list=$pid",
            name = name,
            artist = artistName,
            artistUrl = null,
            thumb = bestThumb(item.arr("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
        )
    }

    /** "45.3M subscribers" -> 45_300_000; "1,234" -> 1234; "820K" -> 820_000. */
    internal fun parseCount(text: String): Long {
        val m = Regex("""([0-9][0-9.,]*)\s*([KMB])?""", RegexOption.IGNORE_CASE).find(text) ?: return -1L
        val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return -1L
        val mult = when (m.groupValues[2].uppercase()) {
            "K" -> 1_000.0
            "M" -> 1_000_000.0
            "B" -> 1_000_000_000.0
            else -> 1.0
        }
        return (value * mult).toLong()
    }

    /** "3:45" -> 225; "1:02:03" -> 3723; vacío -> 0. */
    private fun parseDuration(text: String): Long {
        if (text.isBlank()) return 0
        return text.trim().split(":").fold(0L) { acc, part -> acc * 60 + (part.toLongOrNull() ?: return 0) }
    }


    private fun bestThumb(arr: JSONArray?, target: Int = 400): String? {
        if (arr == null || arr.length() == 0) return null
        val list = (0 until arr.length())
            .mapNotNull { arr.optJSONObject(it) }
            .filter { it.optString("url").isNotBlank() }
        if (list.isEmpty()) return null
        val sorted = list.sortedBy { it.optInt("height") }
        return (sorted.firstOrNull { it.optInt("height") >= target } ?: sorted.last()).optString("url")
    }

    private fun JSONObject.at(vararg path: Any): Any? {
        var cur: Any? = this
        for (k in path) {
            cur = when (k) {
                is String -> (cur as? JSONObject)?.opt(k)
                is Int -> (cur as? JSONArray)?.opt(k)
                else -> null
            }
            if (cur == null) return null
        }
        return cur
    }

    private fun JSONObject.obj(vararg path: Any): JSONObject? = at(*path) as? JSONObject
    private fun JSONObject.arr(vararg path: Any): JSONArray? = at(*path) as? JSONArray

    private fun JSONObject?.runsText(): String {
        val runs = this?.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        return sb.toString()
    }

    /** Primer objeto que cuelga de la clave [key], buscando en profundidad. */
    private fun findFirst(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findFirst(node.opt(keys.next()), key)?.let { return it }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                findFirst(node.opt(i), key)?.let { return it }
            }
        }
        return null
    }

    /** Todos los objetos que cuelgan de la clave [key], en orden. */
    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k != key) collect(node.opt(k), key, out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }
}
