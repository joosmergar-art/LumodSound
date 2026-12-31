package com.lumodsound.app.data

import com.lumodsound.app.AppLanguage
import com.lumodsound.app.tr
import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Marcas de versiones que no son la canción original (remix, karaoke, en vivo, covers, promos...). */
private val BAD_TITLE = Regex(
    """\b(remix|rmx|mashup|karaoke|nightcore|sped up|slowed|reverb|8d audio|bass boosted|type beat|""" +
        """official video|video oficial|lyric video|lyrics video|trailer|commercial|comercial|teaser|""" +
        """reaction|tutorial|full album|unplugged|en vivo)\b""" +
        """|\blive (at|from|in|on|session|version|performance)\b""" +
        """|[(\[][^)\]]*\b(live|cover|tribute|instrumental|soundtrack|ost)\b""",
    RegexOption.IGNORE_CASE
)

private fun badTags(text: String): Set<String> =
    BAD_TITLE.findAll(text).map { it.value.lowercase() }.toSet()

/** Un título pasa si no trae marcas de versión, o si la canción de origen ya las traía. */
private fun allowedByTitle(title: String, seedTitle: String?): Boolean {
    val tags = badTags(title)
    if (tags.isEmpty()) return true
    val seedTags = seedTitle?.let { badTags(it) }.orEmpty()
    return seedTags.containsAll(tags)
}

/** Para comparar nombres de artista sin importar mayúsculas, acentos sueltos o signos. */
private fun String.normalizeName(): String =
    lowercase()
        .replace(Regex("""\s*-\s*topic$"""), "")
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()

@androidx.annotation.OptIn(UnstableApi::class)
object MusicRepository {

    private val initialized = AtomicBoolean(false)
    private val service get() = ServiceList.YouTube

    fun init() {
        if (!initialized.compareAndSet(false, true)) return
        val locale = AppLanguage.locale
        val country = locale.country.ifBlank { "US" }
        NewPipe.init(
            NewPipeDownloader.instance,
            Localization.fromLocale(locale),
            ContentCountry(country)
        )
    }

    /** NewPipe fija el idioma al arrancar: hay que avisarle cuando se cambia en Configuración. */
    fun updateLanguage() {
        val locale = AppLanguage.locale
        NewPipe.setupLocalization(
            Localization.fromLocale(locale),
            ContentCountry(locale.country.ifBlank { "US" })
        )
    }

    /** Busca canciones en YouTube Music. */
    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        SearchInfo.getInfo(service, handler)
            .relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toTrack() }
            .distinctBy { it.id }
    }

    /** Sugerencias de autocompletado mientras se escribe. Si falla la red no hay sugerencias (sin error). */
    suspend fun searchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val locale = AppLanguage.locale
        runCatching {
            YtMusicApi.searchSuggestions(query, locale.language.ifBlank { "es" }, locale.country.ifBlank { "US" })
        }.getOrDefault(emptyList())
    }

    /**
     * Búsqueda completa (mejor resultado, canciones, álbumes y artistas) con la API de YouTube Music. Si esa falla se
     * recurre a la búsqueda de canciones de NewPipe; si tampoco responde, lanza la excepción para mostrar el error.
     */
    suspend fun search(query: String): SearchPage = withContext(Dispatchers.IO) {
        val locale = AppLanguage.locale
        val hits = runCatching {
            YtMusicApi.search(query, locale.language.ifBlank { "es" }, locale.country.ifBlank { "US" })
        }.getOrNull()
        var songs = hits?.songs.orEmpty().map { it.toTrack() }
        val albums = hits?.albums.orEmpty().map { it.toCollectionTrack() }
        val artists = hits?.artists.orEmpty()
        if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
            songs = searchSongs(query)
        }
        SearchPage(
            topTrack = hits?.topSong?.toTrack() ?: hits?.topAlbum?.toCollectionTrack(),
            topArtist = hits?.topArtist,
            songs = songs,
            albums = albums,
            artists = artists
        )
    }

    /**
     * Inicio real de YouTube Music: los mismos estantes que arma YouTube (Selecciones rápidas, Escuchar de nuevo,
     * Éxitos, etc.), con varias páginas de continuación. Se va avisando en [onProgress] a medida que llegan.
     * Si YouTube no responde con el cliente web se prueba el de Android, y como último recurso se arma con búsquedas.
     */
    suspend fun loadHome(onProgress: (List<HomeSection>) -> Unit = {}): List<HomeSection> =
        withContext(Dispatchers.IO) {
            val locale = AppLanguage.locale
            val hl = locale.language.ifBlank { "es" }
            val gl = locale.country.ifBlank { "US" }
            var sections = runCatching {
                YtMusicApi.home(hl, gl, onProgress = { onProgress(it.toSections()) }).toSections()
            }.getOrDefault(emptyList())
            if (sections.isEmpty()) {
                sections = runCatching {
                    YtMusicApi.home(hl, gl, android = true, onProgress = { onProgress(it.toSections()) }).toSections()
                }.getOrDefault(emptyList())
            }
            if (sections.isNotEmpty()) sections else loadHomeBySearch()
        }

    /** Estantes de YouTube -> secciones de la app: filas de canciones en lista, la primera en póster y el resto cuadradas. */
    private fun List<YtMusicApi.FeedShelf>.toSections(): List<HomeSection> {
        var posterUsed = false
        return mapNotNull { shelf ->
            // Canciones sueltas y álbumes/listas (estos últimos se marcan para cargarse al tocarlos)
            val tracks = shelf.songs.map { it.toTrack() } + shelf.albums.map { it.toCollectionTrack() }
            if (tracks.size < 2) return@mapNotNull null
            val style = when {
                shelf.videos -> SectionStyle.VIDEO
                shelf.compact -> SectionStyle.LIST
                !posterUsed -> {
                    posterUsed = true
                    SectionStyle.POSTER
                }
                else -> SectionStyle.SQUARE
            }
            HomeSection(shelf.title, shelf.strapline, style, tracks)
        }
    }

    /**
     * Pantalla Novedades: lanzamientos nuevos, canciones del momento y éxitos de YouTube Music. El primer estante de álbumes
     * va en póster grande (como lo destacado de la pestaña Novedades), los de canciones en filas
     * ("Últimas canciones") y el resto en cuadrados. Se va avisando en [onProgress].
     */
    suspend fun loadNews(onProgress: (List<HomeSection>) -> Unit = {}): List<HomeSection> =
        withContext(Dispatchers.IO) {
            val locale = AppLanguage.locale
            val hl = locale.language.ifBlank { "es" }
            val gl = locale.country.ifBlank { "US" }
            runCatching {
                YtMusicApi.news(hl, gl) { onProgress(newsSections(it)) }.let { newsSections(it) }
            }.getOrDefault(emptyList())
        }

    private fun newsSections(shelves: List<YtMusicApi.FeedShelf>): List<HomeSection> {
        var posterUsed = false
        return shelves.mapNotNull { shelf ->
            val tracks = shelf.songs.map { it.toTrack() } + shelf.albums.map { it.toCollectionTrack() }
            if (tracks.size < 2) return@mapNotNull null
            val style = when {
                shelf.videos -> SectionStyle.VIDEO
                shelf.albums.isEmpty() && shelf.songs.size >= 4 -> SectionStyle.LIST
                !posterUsed -> {
                    posterUsed = true
                    SectionStyle.POSTER
                }
                else -> SectionStyle.SQUARE
            }
            HomeSection(shelf.title, shelf.strapline, style, tracks)
        }.take(8)
    }

    /** Categorías de Explorar (estados de ánimo y géneros). Vacía si falla la red. */
    suspend fun exploreCategories(): List<YtMusicApi.ExploreCategory> = withContext(Dispatchers.IO) {
        val locale = AppLanguage.locale
        runCatching {
            YtMusicApi.exploreCategories(locale.language.ifBlank { "es" }, locale.country.ifBlank { "US" })
        }.getOrDefault(emptyList())
    }

    /** Estantes (listas, álbumes, canciones) de una categoría de Explorar. Vacía si falla la red. */
    suspend fun categoryFeed(cat: YtMusicApi.ExploreCategory): List<YtMusicApi.FeedShelf> = withContext(Dispatchers.IO) {
        val locale = AppLanguage.locale
        runCatching {
            YtMusicApi.categoryFeed(cat, locale.language.ifBlank { "es" }, locale.country.ifBlank { "US" })
        }.getOrDefault(emptyList())
    }

    /** Estantes de una categoría -> secciones de la app: filas de canciones en lista y el resto cuadradas. */
    fun categorySections(shelves: List<YtMusicApi.FeedShelf>): List<HomeSection> =
        shelves.mapNotNull { shelf ->
            val tracks = shelf.songs.map { it.toTrack() } + shelf.albums.map { it.toCollectionTrack() }
            if (tracks.isEmpty()) return@mapNotNull null
            HomeSection(
                shelf.title,
                shelf.strapline,
                when {
                    shelf.videos -> SectionStyle.VIDEO
                    shelf.compact -> SectionStyle.LIST
                    else -> SectionStyle.SQUARE
                },
                tracks
            )
        }

    /** Primera portada de una categoría, para su tarjeta. */
    fun categoryThumb(shelves: List<YtMusicApi.FeedShelf>): String? =
        shelves.firstNotNullOfOrNull { s ->
            s.albums.firstNotNullOfOrNull { it.thumb } ?: s.songs.firstNotNullOfOrNull { it.thumb }
        }

    private fun SongUi.toTrack() = Track(
        id = url,
        title = title,
        artist = artist,
        artworkUrl = thumb,
        durationSec = durationSec,
        url = url,
        isVideo = isVideo
    )

    private fun AlbumUi.toCollectionTrack() = Track(
        id = url,
        title = name,
        artist = subtitle?.let { sub ->
            // "Álbum • Artista • 2024": se quita el tipo y el año para dejar el artista
            sub.split("•").map { it.trim() }.filter { it.isNotBlank() && !it.all { c -> c.isDigit() } }
                .let { parts -> if (parts.size > 1) parts.drop(1).joinToString(", ") else parts.firstOrNull() }
        }?.takeIf { it.isNotBlank() } ?: artist.ifBlank { "YouTube Music" },
        artworkUrl = thumb,
        durationSec = 0,
        url = url,
        isCollection = true
    )

    // ---------- Artista (la misma lógica que LumodSound: búsqueda de artistas + browse de YouTube Music) ----------

    /** Busca al artista por nombre (filtro "Artistas" de YouTube Music) y elige el que mejor coincide. */
    suspend fun searchArtist(name: String): ArtistUi? = withContext(Dispatchers.IO) {
        val handler = service.searchQHFactory.fromQuery(
            name,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS),
            ""
        )
        val found = SearchInfo.getInfo(service, handler)
            .relatedItems
            .filterIsInstance<ChannelInfoItem>()
            .map { c ->
                ArtistUi(
                    browseId = c.url.substringAfter("/channel/", "").substringBefore('?').substringBefore('/'),
                    name = c.name ?: "",
                    thumb = c.thumbnails.maxByOrNull { t -> t.height }?.url,
                    subscribers = c.subscriberCount
                )
            }
            .filter { it.browseId.isNotBlank() && it.name.isNotBlank() }
        val full = name.normalizeName()
        // "Bad Bunny, Grupo Frontera" / "A & B": el primero suele ser el artista principal
        val first = name.split(Regex(""",|&| x | feat\.? | ft\.? """, RegexOption.IGNORE_CASE)).first().normalizeName()
        found.firstOrNull { it.name.normalizeName() == full }
            ?: found.firstOrNull { it.name.normalizeName() == first }
            ?: found.firstOrNull()
    }

    /**
     * Página del artista con los datos reales de YouTube Music: foto grande, canciones top (y la lista completa),
     * álbumes y sencillos con su discografía completa, y la descripción para "Acerca de".
     */
    suspend fun artistPage(name: String): ArtistPage = coroutineScope {
        val artist = searchArtist(name) ?: error(tr("Artista no encontrado", "Artist not found"))
        val root = withContext(Dispatchers.IO) { YtMusicApi.browse(artist.browseId) }
        val parsed = YtMusicApi.parseArtist(root, artist.name)
        if (parsed.topSongs.isEmpty() && parsed.albums.isEmpty() && parsed.singles.isEmpty()) {
            error(tr("Página de artista vacía", "Empty artist page"))
        }

        // Lista completa de canciones y discografía completa, en paralelo; si algo falla se usa lo corto
        val songsD = async(Dispatchers.IO) {
            runCatching { parsed.songsBrowseId?.let { YtMusicApi.parsePageSongs(YtMusicApi.browse(it)) } }.getOrNull()
        }
        val albumsD = async(Dispatchers.IO) {
            runCatching { YtMusicApi.fullReleases(parsed.albumsMore, artist.name, parsed.albums) }.getOrDefault(parsed.albums)
        }
        val singlesD = async(Dispatchers.IO) {
            runCatching { YtMusicApi.fullReleases(parsed.singlesMore, artist.name, parsed.singles) }.getOrDefault(parsed.singles)
        }

        val full = songsD.await().orEmpty()
        val byUrl = full.associateBy { it.url }
        // Las top van primero (orden real), con duración si la lista completa la trae
        val popular = (parsed.topSongs.map { byUrl[it.url] ?: it } + full)
            .distinctBy { it.url }
            .take(20)
            .map { it.toTrack() }

        ArtistPage(
            artist = artist,
            hero = parsed.hero ?: artist.thumb,
            description = parsed.description,
            subscribers = if (parsed.subscribers >= 0) parsed.subscribers else artist.subscribers,
            popular = popular,
            albums = albumsD.await().map { it.toCollectionTrack() },
            singles = singlesD.await().map { it.toCollectionTrack() },
            videos = parsed.videos.map { it.toTrack() }
        )
    }

    /** Álbum al que pertenece una canción (lo dice su cola en YouTube Music), listo para abrir su pantalla; null si no tiene. */
    suspend fun albumOf(track: Track): Track? = withContext(Dispatchers.IO) {
        val videoId = track.url.substringAfter("v=", "").substringBefore('&')
        if (videoId.isBlank()) return@withContext null
        val ref = YtMusicApi.parseAlbumRef(YtMusicApi.next(videoId)) ?: return@withContext null
        val id = YtMusicApi.YTM_ALBUM + ref.browseId
        Track(
            id = id,
            title = ref.name,
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            durationSec = 0,
            url = id,
            isCollection = true
        )
    }

    /** Canciones de un álbum o lista del Inicio, en el orden de YouTube Music. */
    suspend fun loadCollection(collection: Track): List<Track> = withContext(Dispatchers.IO) {
        val ref = collection.url
        val browseId = when {
            ref.startsWith(YtMusicApi.YTM_ALBUM) -> ref.removePrefix(YtMusicApi.YTM_ALBUM)
            ref.startsWith(YtMusicApi.YTM_PLAYLIST) -> "VL" + ref.removePrefix(YtMusicApi.YTM_PLAYLIST)
            ref.contains("list=") -> "VL" + ref.substringAfter("list=").substringBefore("&")
            else -> return@withContext emptyList()
        }
        YtMusicApi.parsePageSongs(YtMusicApi.browse(browseId)).map { it.toTrack() }
    }

    // ---------- Radio (reproducción automática): la misma que usa LumodSound ----------

    /**
     * Sesión de radio como la de Metrolist: se pide la radio de una canción y cada página nueva continúa la
     * anterior (continuación) o sigue el "automix" de YouTube, sin filtros agresivos.
     */
    class RadioSession(
        var videoId: String,
        var playlistId: String = "RDAMVM$videoId",
        var params: String? = "wAEB",
        var continuation: String? = null,
        var exhausted: Boolean = false
    )

    /** Siguiente página de la sesión. Vacía si ya no hay más (y la sesión queda agotada). */
    suspend fun radioMore(session: RadioSession): List<Track> = withContext(Dispatchers.IO) {
        if (session.exhausted) return@withContext emptyList()
        val root = YtMusicApi.radio(
            session.videoId, session.continuation, session.playlistId, session.params
        )
        val items = YtMusicApi.parseRadio(root)

        session.continuation = YtMusicApi.radioContinuation(root)
        if (session.continuation == null) {
            val auto = YtMusicApi.radioAutomix(root)
            if (auto != null && auto.playlistId != session.playlistId) {
                session.videoId = auto.videoId ?: session.videoId
                session.playlistId = auto.playlistId
                session.params = auto.params
            } else {
                session.exhausted = true
            }
        }
        items
            .filter { it.durationSec == 0L || it.durationSec in 30..1200 }
            .map { it.toTrack() }
    }

    /**
     * Canciones parecidas a una (respaldo de la radio): usa la radio de YouTube Music y se queda solo con canciones,
     * sin remixes, en vivo, covers, karaokes ni subidas de usuarios.
     * [seedTitle]: si la canción de origen ya es, por ejemplo, un remix, no se descartan los remixes.
     */
    suspend fun related(videoUrl: String, seedTitle: String? = null): List<Track> = withContext(Dispatchers.IO) {
        try {
            musicRadio(videoUrl, seedTitle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun musicRadio(videoUrl: String, seedTitle: String?): List<Track> {
        val vid = videoUrl.substringAfter("v=", "").substringBefore('&')
        if (vid.isBlank()) return emptyList()

        // Varias páginas de la radio (como Metrolist): la primera trae ~25, las continuaciones el resto
        val all = ArrayList<YtMusicApi.RadioItem>()
        var root = YtMusicApi.radio(vid)
        all += YtMusicApi.parseRadio(root)
        var token = YtMusicApi.radioContinuation(root)
        var pages = 0
        while (token != null && all.size < 150 && pages++ < 4) {
            root = try {
                YtMusicApi.radio(vid, token)
            } catch (e: Exception) {
                break
            }
            all += YtMusicApi.parseRadio(root)
            token = YtMusicApi.radioContinuation(root)
        }
        val usable = all.filter {
            it.videoId != vid && it.durationSec in 60..720 && allowedByTitle(it.title, seedTitle)
        }
        // Primero las pistas de audio oficiales; los videos musicales oficiales solo si faltan canciones
        val tracks = usable.filter { it.musicVideoType == "MUSIC_VIDEO_TYPE_ATV" }
        val pool = if (tracks.size >= 6) tracks
        else tracks + usable.filter {
            it.musicVideoType == "MUSIC_VIDEO_TYPE_OMV" || it.musicVideoType.isEmpty()
        }

        val perArtist = HashMap<String, Int>()
        val seenSongs = HashSet<String>()
        return pool
            .filter { seenSongs.add((it.title + "|" + it.artist).normalizeName()) }
            .filter { perArtist.merge(it.artist.normalizeName(), 1, Int::plus)!! <= 3 } // variedad
            .take(80)
            .map { it.toTrack() }
    }

    private fun YtMusicApi.RadioItem.toTrack() = Track(
        id = "https://www.youtube.com/watch?v=$videoId",
        title = title,
        artist = artist.ifBlank { tr("Artista desconocido", "Unknown artist") },
        artworkUrl = thumb,
        durationSec = durationSec,
        url = "https://www.youtube.com/watch?v=$videoId"
    )

    /** Plan B si YouTube no devuelve el Inicio: secciones armadas con búsquedas. */
    private suspend fun loadHomeBySearch(): List<HomeSection> = coroutineScope {
        val defs = listOf(
            Triple(tr("Éxitos del momento", "Current hits"), tr("SELECCIÓN PARA TI", "PICKS FOR YOU") to SectionStyle.POSTER, "top hits 2026"),
            Triple(tr("Para empezar el día", "Start your day"), tr("NUEVO", "NEW") to SectionStyle.LIST, "canciones nuevas esta semana"),
            Triple(tr("Reggaetón", "Reggaeton"), null to SectionStyle.SQUARE, "reggaeton hits"),
            Triple(tr("Pop en español", "Spanish pop"), null to SectionStyle.SQUARE, "pop en español éxitos"),
            Triple(tr("Relájate", "Relax"), "CHILL" to SectionStyle.SQUARE, "chill vibes songs"),
            Triple(tr("Rock clásico", "Classic rock"), null to SectionStyle.SQUARE, "classic rock hits")
        )
        defs.map { (title, meta, query) ->
            async {
                val tracks = runCatching { searchSongs(query) }.getOrDefault(emptyList())
                HomeSection(title, meta.first, meta.second, tracks)
            }
        }.awaitAll().filter { it.tracks.isNotEmpty() }
    }

    /** Audio ya resuelto de una canción: la URL real de YouTube (caduca) y el formato con el que se guarda en caché. */
    class ResolvedAudio(val url: String, val itag: Int, val resolvedAt: Long)

    private val resolved = ConcurrentHashMap<String, ResolvedAudio>()
    private const val RESOLVE_TTL_MS = 5 * 60 * 60 * 1000L // las URLs de YouTube duran unas 6 horas
    private const val PREFETCH_BYTES = 1_000_000L // ~1 MB: casi un minuto de audio

    fun forgetResolvedAudio() = resolved.clear()

    /** Obtiene la URL directa del mejor audio; si ya se resolvió hace poco (por la precarga) responde al instante. */
    suspend fun resolveAudio(context: Context, track: Track): ResolvedAudio = withContext(Dispatchers.IO) {
        CachedTracks.remember(context, track)
        resolved[track.id]
            ?.takeIf { System.currentTimeMillis() - it.resolvedAt < RESOLVE_TTL_MS }
            ?.let { return@withContext it }
        val info = StreamInfo.getInfo(service, track.url)
        val streams = info.audioStreams.filter { it.isUrl }
        // Si ya hay bytes guardados con un formato (itag), se sigue con ese mismo: cambiar de formato obligaba a tirar
        // lo descargado y volver a bajar la canción entera
        val stored = AudioCache.formatOf(context, track.id)
        val light = if (DataSaver.enabled) {
            streams.filter { it.averageBitrate > 0 }
                .minByOrNull { kotlin.math.abs(it.averageBitrate - DataSaver.TARGET_KBPS) }
        } else null
        val best = streams.firstOrNull { it.itag == stored }
            ?: light
            ?: streams
                .filter { it.format == MediaFormat.M4A }
                .maxByOrNull { it.averageBitrate }
            ?: streams.maxByOrNull { it.averageBitrate }
            ?: error(tr("Sin streams de audio", "No audio streams"))
        AudioCache.checkFormat(context, track.id, best.itag)
        ResolvedAudio(best.content, best.itag, System.currentTimeMillis()).also { resolved[track.id] = it }
    }

    /** Vídeo listo para reproducir: sola pista (muxed) o vídeo + audio por separado para fusionarlos (más calidad). */
    class ResolvedVideo(
        val videoUrl: String,
        val audioUrl: String?,
        val height: Int,
        val title: String,
        /** Pista de vídeo pequeña (~240p) para el fondo desenfocado del canvas. */
        val lowUrl: String? = null
    )

    /**
     * Vídeo oficial de una canción con NewPipeExtractor: primero el que YouTube Music enlaza como su vídeo (contraparte),
     * si no hay, el primer resultado de la búsqueda de vídeos musicales. Con las pistas de vídeo y de audio de ese vídeo
     * elige la mayor resolución; por encima de la mejor pista muxed (360p/720p) fusiona vídeo y audio sueltos.
     */
    suspend fun resolveOfficialVideo(track: Track, forCanvas: Boolean = false): ResolvedVideo = withContext(Dispatchers.IO) {
        val id = track.url.substringAfter("v=", "").substringBefore('&')
        val official: String = (if (id.isNotBlank()) runCatching { YtMusicApi.officialVideoId(id) }.getOrNull() else null)
            ?: id.takeIf { it.isNotBlank() && track.isVideo }
            ?: searchOfficialVideoId(track)
            ?: error(tr("Sin vídeo oficial", "No official video"))

        val info = StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$official")
        val maxHeight = if (DataSaver.enabled) 360 else 1080
        val muxed = info.videoStreams.filter { it.isUrl && !it.isVideoOnly && it.height <= maxHeight }
            .maxByOrNull { it.height }
        val audios = info.audioStreams.filter { it.isUrl }
        val audio = audios.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: audios.maxByOrNull { it.averageBitrate }
        val videoOnly = info.videoOnlyStreams
            .filter { it.isUrl && it.format == MediaFormat.MPEG_4 && it.height <= maxHeight }
            .maxByOrNull { it.height }

        if (forCanvas) {
            // Canvas: va sin sonido, así que solo la pista de vídeo y como mucho 720p (menos datos y batería)
            val light = info.videoOnlyStreams
                .filter { it.isUrl && it.format == MediaFormat.MPEG_4 && it.height <= minOf(maxHeight, 720) }
                .maxByOrNull { it.height }
            // Fondo desenfocado: la pista más cercana a 240p (entre 144p y 360p), de muy pocos datos
            val low = info.videoOnlyStreams
                .filter { it.isUrl && it.format == MediaFormat.MPEG_4 && it.height in 144..360 }
                .minByOrNull { kotlin.math.abs(it.height - 240) }
                ?.content
            if (light != null) return@withContext ResolvedVideo(light.content, audio?.content, light.height, info.name, low)
            val lightMuxed = info.videoStreams.filter { it.isUrl && !it.isVideoOnly && it.height <= minOf(maxHeight, 720) }.maxByOrNull { it.height }
                ?: muxed
            if (lightMuxed != null) return@withContext ResolvedVideo(lightMuxed.content, audio?.content, lightMuxed.height, info.name, low)
            error(tr("Sin pistas de vídeo", "No video tracks"))
        }
        when {
            videoOnly != null && audio != null && (muxed == null || videoOnly.height > muxed.height) ->
                ResolvedVideo(videoOnly.content, audio.content, videoOnly.height, info.name)
            muxed != null -> ResolvedVideo(muxed.content, null, muxed.height, info.name)
            else -> error(tr("Sin pistas de vídeo", "No video tracks"))
        }
    }

    private fun searchOfficialVideoId(track: Track): String? = runCatching {
        val handler = service.searchQHFactory.fromQuery(
            "${track.title} ${track.artist}",
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS),
            ""
        )
        SearchInfo.getInfo(service, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .firstOrNull()?.url
            ?.substringAfter("v=", "")?.substringBefore('&')
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /**
     * Precarga el inicio (~1 MB) de una canción en la caché de disco, para que al llegar su turno suene de inmediato.
     * También deja resuelta su URL. Bloquea el hilo de IO mientras descarga.
     */
    suspend fun prefetchAudio(context: Context, track: Track) = withContext(Dispatchers.IO) {
        val cache = AudioCache.get(context)
        if (AudioCache.isComplete(context, track.id) || cache.isCached(track.id, 0, PREFETCH_BYTES)) return@withContext
        val audio = resolveAudio(context, track)
        val spec = DataSpec.Builder()
            .setUri(Uri.parse(audio.url))
            .setKey(track.id)
            .setPosition(0)
            .setLength(PREFETCH_BYTES)
            .build()
        CacheWriter(AudioCache.dataSourceFactory(context).createDataSource(), spec, null, null).cache()
    }

    private fun StreamInfoItem.toTrack() = Track(
        id = url,
        title = name,
        artist = uploaderName?.removeSuffix(" - Topic") ?: tr("Artista desconocido", "Unknown artist"),
        artworkUrl = thumbnails.maxByOrNull { it.height }?.url,
        durationSec = duration,
        url = url
    )
}
