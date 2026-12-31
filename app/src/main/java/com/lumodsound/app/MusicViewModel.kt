package com.lumodsound.app

import com.lumodsound.app.data.SearchPage
import com.lumodsound.app.data.SearchHistory
import com.lumodsound.app.data.isLocal
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaSession
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.lumodsound.app.data.DiscordPresence
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lumodsound.app.data.ArtistPage
import com.lumodsound.app.data.AuthStore
import com.lumodsound.app.data.CanvasCache
import com.lumodsound.app.data.SpotifyService
import com.lumodsound.app.data.SpotifyStore
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.CachedTracks
import com.lumodsound.app.data.Downloads
import com.lumodsound.app.data.DataSaver
import com.lumodsound.app.data.HomeSection
import com.lumodsound.app.data.LibraryStore
import com.lumodsound.app.data.LyricsRepository
import com.lumodsound.app.data.YtMusicApi
import com.lumodsound.app.data.LyricsState
import com.lumodsound.app.data.MusicRepository
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.player.prefetchArtwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pantalla Novedades: estantes de lanzamientos, canciones del momento y éxitos. */
data class NewsState(
    val sections: List<HomeSection> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false
)

/** Pantalla Buscar: rejilla "Explorar todo" con las categorías de YouTube Music y la página de la categoría abierta. */
data class ExploreState(
    val categories: List<YtMusicApi.ExploreCategory> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    /** Portada de cada categoría (params -> url), se va rellenando según se ven en pantalla. */
    val thumbs: Map<String, String> = emptyMap(),
    val selected: YtMusicApi.ExploreCategory? = null,
    val sections: List<HomeSection> = emptyList(),
    val sectionsLoading: Boolean = false,
    val sectionsFailed: Boolean = false
)

/** Vídeo oficial pedido como canvas del reproductor grande para una canción (cargando o ya resuelto). */
data class VideoCanvasState(val trackId: String, val video: MusicRepository.ResolvedVideo? = null)

/** Búsqueda de la pestaña Buscar: lo que se escribe, las sugerencias, la consulta enviada y sus resultados. */
data class SearchState(
    val query: String = "",
    /** El campo de búsqueda tiene el foco: se muestran recientes o sugerencias en vez de los resultados. */
    val focused: Boolean = false,
    val suggestions: List<String> = emptyList(),
    /** Consulta que se envió (null = no hay resultados que mostrar, se ve "Explorar todo"). */
    val submitted: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val page: SearchPage? = null,
    val recents: List<String> = emptyList()
)

/** Modo de repetición del reproductor: apagado, toda la cola o solo la canción actual. */
/** Pantalla del artista abierta desde los tres puntitos de una canción. Al cerrarla se conservan los datos para la animación de salida. */
data class ArtistState(
    val visible: Boolean = false,
    val name: String = "",
    val loading: Boolean = false,
    val failed: Boolean = false,
    val page: ArtistPage? = null
)

/** Pantalla de álbum / sencillo / lista abierta. Igual que el artista, conserva los datos mientras se anima la salida. */
data class AlbumState(
    val visible: Boolean = false,
    val album: Track? = null,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false
)

enum class RepeatMode { OFF, ALL, ONE }

/** Cola de reproducción tal como la ve la pantalla: todas las canciones y cuál suena ahora. */
data class QueueState(val tracks: List<Track> = emptyList(), val index: Int = -1)

@androidx.annotation.OptIn(UnstableApi::class)
class MusicViewModel(app: Application) : AndroidViewModel(app) {

    private val _sections = MutableStateFlow<List<HomeSection>>(emptyList())
    val sections: StateFlow<List<HomeSection>> = _sections.asStateFlow()

    // Sesión de Google (cookies de YouTube Music). Se carga antes que nada para que el primer Inicio ya sea de la cuenta.
    private val auth = AuthStore(app).also { YtMusicApi.cookie = it.cookie() }
    private val _loggedIn = MutableStateFlow(auth.cookie() != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _current = MutableStateFlow<Track?>(null)
    val current: StateFlow<Track?> = _current.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    // Biblioteca: lo agregado a Favoritos, lo más reciente primero (se guarda en preferencias)
    private val _library = MutableStateFlow(LibraryStore.loadItems(getApplication()))
    val library: StateFlow<List<Track>> = _library.asStateFlow()

    private val _liked = MutableStateFlow<Set<String>>(_library.value.map { it.id }.toSet())
    val liked: StateFlow<Set<String>> = _liked.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _queueState = MutableStateFlow(QueueState())
    val queueState: StateFlow<QueueState> = _queueState.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeat = MutableStateFlow(RepeatMode.OFF)
    val repeat: StateFlow<RepeatMode> = _repeat.asStateFlow()

    /** Reproducción automática: al acabar la cola sigue con la radio de YouTube Music (como la radio infinita de LumodSound). */
    private val _autoplay = MutableStateFlow(true)
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _autoplayTracks = MutableStateFlow<List<Track>>(emptyList())
    val autoplayTracks: StateFlow<List<Track>> = _autoplayTracks.asStateFlow()

    // ---------- Novedades ----------

    private val _news = MutableStateFlow(NewsState())
    val news: StateFlow<NewsState> = _news.asStateFlow()

    fun loadNews(force: Boolean = false) {
        val s = _news.value
        if (s.loading || (!force && s.sections.isNotEmpty())) return
        _news.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            val sections = try {
                MusicRepository.loadNews { partial ->
                    if (partial.isNotEmpty()) _news.update { it.copy(sections = partial, loading = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _news.update { it.copy(sections = sections.ifEmpty { it.sections }, loading = false, failed = sections.isEmpty() && it.sections.isEmpty()) }
        }
    }

    // ---------- Explorar (estados de ánimo y géneros de YouTube Music), igual que en LumodSound: vive en Buscar ----------

    private val _explore = MutableStateFlow(ExploreState())
    val explore: StateFlow<ExploreState> = _explore.asStateFlow()

    private val categoryCache = HashMap<String, List<YtMusicApi.FeedShelf>>()
    private val thumbTried = HashSet<String>()
    private val categorySem = Semaphore(3)
    private var categoryJob: Job? = null

    fun loadExplore(force: Boolean = false) {
        val s = _explore.value
        if (s.loading || (!force && s.categories.isNotEmpty())) return
        _explore.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            val cats = try {
                MusicRepository.exploreCategories()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _explore.update { it.copy(categories = cats, loading = false, failed = cats.isEmpty()) }
        }
    }

    /** Se pide cuando una tarjeta se ve en pantalla: baja la categoría (3 a la vez) y usa su primera portada. */
    fun ensureCategoryThumb(cat: YtMusicApi.ExploreCategory) {
        if (!thumbTried.add(cat.params)) return
        viewModelScope.launch {
            categorySem.withPermit {
                val shelves = categoryCache[cat.params] ?: try {
                    MusicRepository.categoryFeed(cat).also { if (it.isNotEmpty()) categoryCache[cat.params] = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
                val url = MusicRepository.categoryThumb(shelves)
                if (url != null) _explore.update { it.copy(thumbs = it.thumbs + (cat.params to url)) }
            }
        }
    }

    fun openCategory(cat: YtMusicApi.ExploreCategory) {
        categoryJob?.cancel()
        val cached = categoryCache[cat.params]
        if (cached != null) {
            _explore.update {
                it.copy(
                    selected = cat,
                    sections = MusicRepository.categorySections(cached),
                    sectionsLoading = false,
                    sectionsFailed = false
                )
            }
            return
        }
        _explore.update { it.copy(selected = cat, sections = emptyList(), sectionsLoading = true, sectionsFailed = false) }
        categoryJob = viewModelScope.launch {
            val shelves = try {
                MusicRepository.categoryFeed(cat)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (shelves.isNotEmpty()) categoryCache[cat.params] = shelves
            val sections = MusicRepository.categorySections(shelves)
            _explore.update {
                if (it.selected?.params != cat.params) it
                else it.copy(sections = sections, sectionsLoading = false, sectionsFailed = sections.isEmpty())
            }
        }
    }

    fun closeCategory() {
        categoryJob?.cancel()
        _explore.update { it.copy(selected = null, sections = emptyList(), sectionsLoading = false, sectionsFailed = false) }
    }

    // ---------- Vídeo oficial como canvas (desde los tres puntitos del reproductor grande) ----------

    private val _videoCanvas = MutableStateFlow<VideoCanvasState?>(null)
    val videoCanvas: StateFlow<VideoCanvasState?> = _videoCanvas.asStateFlow()
    private var videoCanvasJob: Job? = null

    /** "Ver video" / "Quitar video": pone el vídeo oficial de la canción como canvas (sin sonido, sincronizado con la música) o lo quita. */
    // Opción: con el vídeo puesto, oír el audio del vídeo en vez del de la canción (el canvas de Spotify no cuenta)
    private val videoPrefs = app.getSharedPreferences("video", android.content.Context.MODE_PRIVATE)
    private val _videoAudio = MutableStateFlow(videoPrefs.getBoolean("video_audio", false))
    val videoAudio: StateFlow<Boolean> = _videoAudio.asStateFlow()
    /** Id de la canción que ahora mismo suena con el audio de su vídeo. */
    private var videoAudioId: String? = null

    fun toggleVideoAudio() {
        _videoAudio.value = !_videoAudio.value
        videoPrefs.edit().putBoolean("video_audio", _videoAudio.value).apply()
        applyVideoAudio()
    }

    private fun videoAudioUrl(track: Track): String? =
        _videoCanvas.value?.takeIf { _videoAudio.value && it.trackId == track.id }?.video?.audioUrl

    /** Cambia entre el audio del vídeo y el de la canción sin perder el punto en que iba. */
    private fun applyVideoAudio() {
        val cur = _current.value ?: return
        val wanted = videoAudioUrl(cur) != null
        if (wanted == (videoAudioId == cur.id)) return
        load(cur, player.currentPosition, player.playWhenReady)
    }

    fun toggleVideoCanvas(track: Track) {
        if (_videoCanvas.value?.trackId == track.id) {
            videoCanvasJob?.cancel()
            _videoCanvas.value = null
            applyVideoAudio()
            return
        }
        val ctx = getApplication<Application>()
        videoCanvasJob?.cancel()
        _videoCanvas.value = VideoCanvasState(track.id)
        applyVideoAudio()
        android.widget.Toast.makeText(ctx, tr("Buscando el vídeo oficial…", "Looking for the official video…"), android.widget.Toast.LENGTH_SHORT).show()
        videoCanvasJob = viewModelScope.launch {
            val video = try {
                MusicRepository.resolveOfficialVideo(track, forCanvas = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (_videoCanvas.value?.trackId != track.id) return@launch
            if (video == null) {
                _videoCanvas.value = null
                android.widget.Toast.makeText(ctx, tr("No hay vídeo oficial para esta canción", "There's no official video for this song"), android.widget.Toast.LENGTH_SHORT).show()
            } else {
                _videoCanvas.value = VideoCanvasState(track.id, video)
                applyVideoAudio()
            }
        }
    }

    // ---------- Vídeo oficial: la música se pausa mientras se ve y se reanuda al cerrarlo ----------

    private var resumeAfterVideo = false

    fun pauseForVideo() {
        resumeAfterVideo = player.isPlaying
        player.pause()
    }

    fun resumeAfterVideo() {
        if (resumeAfterVideo) player.play()
        resumeAfterVideo = false
    }

    // ---------- Búsqueda con autocompletado ----------

    private val _search = MutableStateFlow(SearchState(recents = SearchHistory.load(getApplication())))
    val search: StateFlow<SearchState> = _search.asStateFlow()

    private var suggestJob: Job? = null
    private var searchJob: Job? = null

    fun setSearchFocus(focused: Boolean) {
        _search.update { it.copy(focused = focused) }
    }

    /** Cada letra pide sugerencias (con una pausa breve para no saturar la red mientras se escribe). */
    fun onSearchQuery(text: String) {
        suggestJob?.cancel()
        _search.update { it.copy(query = text, suggestions = if (text.isBlank()) emptyList() else it.suggestions) }
        if (text.isBlank()) return
        suggestJob = viewModelScope.launch {
            delay(180)
            val found = MusicRepository.searchSuggestions(text.trim())
            _search.update { if (it.query != text) it else it.copy(suggestions = found) }
        }
    }

    fun submitSearch(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        suggestJob?.cancel()
        searchJob?.cancel()
        val recents = SearchHistory.add(getApplication(), q)
        _search.update {
            it.copy(
                query = q, focused = false, suggestions = emptyList(), submitted = q,
                loading = true, failed = false, page = null, recents = recents
            )
        }
        searchJob = viewModelScope.launch {
            val page = try {
                MusicRepository.search(q)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _search.update {
                if (it.submitted != q) it else it.copy(page = page, loading = false, failed = page == null)
            }
        }
    }

    /** "Cancelar": vuelve a "Explorar todo". */
    fun clearSearch() {
        suggestJob?.cancel()
        searchJob?.cancel()
        _search.update {
            it.copy(
                query = "", focused = false, suggestions = emptyList(), submitted = null,
                loading = false, failed = false, page = null
            )
        }
    }

    fun removeRecentSearch(query: String) {
        _search.update { it.copy(recents = SearchHistory.remove(getApplication(), query)) }
    }

    fun clearRecentSearches() {
        SearchHistory.clear(getApplication())
        _search.update { it.copy(recents = emptyList()) }
    }

    // ---------- Artista ----------

    private val _artist = MutableStateFlow(ArtistState())
    val artist: StateFlow<ArtistState> = _artist.asStateFlow()

    private val artistCache = HashMap<String, ArtistPage>()
    private var artistJob: Job? = null

    /** Abre la pantalla del artista (por nombre): busca su canal en YouTube Music y baja su página. */
    fun openArtist(name: String) {
        val key = name.trim()
        if (key.isBlank()) return
        artistJob?.cancel()
        val cached = artistCache[key]
        if (cached != null) {
            _artist.value = ArtistState(visible = true, name = key, page = cached)
            return
        }
        _artist.value = ArtistState(visible = true, name = key, loading = true)
        artistJob = viewModelScope.launch {
            val page = try {
                MusicRepository.artistPage(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (page != null) artistCache[key] = page
            _artist.update {
                if (it.name != key) it else it.copy(page = page, loading = false, failed = page == null)
            }
        }
    }

    fun retryArtist() = openArtist(_artist.value.name)

    // ---------- Álbum ----------

    private val _album = MutableStateFlow(AlbumState())
    val album: StateFlow<AlbumState> = _album.asStateFlow()

    private val albumCache = HashMap<String, List<Track>>()
    private var albumJob: Job? = null

    /** Abre la pantalla del álbum (o sencillo, o lista del Inicio) y baja sus canciones, en el orden de YouTube Music. */
    fun openAlbum(collection: Track) {
        albumJob?.cancel()
        val cached = albumCache[collection.id]
        if (cached != null) {
            _album.value = AlbumState(visible = true, album = collection, tracks = cached)
            return
        }
        _album.value = AlbumState(visible = true, album = collection, loading = true)
        albumJob = viewModelScope.launch {
            val songs = try {
                MusicRepository.loadCollection(collection)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (songs.isNotEmpty()) albumCache[collection.id] = songs
            _album.update {
                if (it.album?.id != collection.id) it
                else it.copy(tracks = songs, loading = false, failed = songs.isEmpty())
            }
        }
    }

    /** Abre el álbum al que pertenece una canción (desde el menú de los tres puntitos). */
    fun openAlbumOf(track: Track) {
        viewModelScope.launch {
            val album = try {
                MusicRepository.albumOf(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (album != null) openAlbum(album) else _error.value = tr("No se encontró el álbum de esta canción", "Couldn't find this song's album")
        }
    }

    fun retryAlbum() { _album.value.album?.let { openAlbum(it) } }

    fun closeAlbum() {
        albumJob?.cancel()
        _album.update { it.copy(visible = false, loading = false) }
    }

    // ---------- Acciones del menú de una canción ----------

    /** Pone la canción justo después de la que suena (si no suena nada, la reproduce). */
    fun playNext(track: Track) = insertInQueue(track, next = true)

    /** Pone la canción al final de la cola. */
    fun addToQueue(track: Track) = insertInQueue(track, next = false)

    private fun insertInQueue(track: Track, next: Boolean) {
        if (track.isCollection) return
        if (queue.isEmpty() || index !in queue.indices) {
            play(track)
            return
        }
        val at = if (next) index + 1 else queue.size
        queue = queue.toMutableList().also { it.add(at, track) }
        unshuffled = unshuffled + track
        publishQueue()
        _error.value = if (next) tr("Se reproducirá a continuación", "Will play next") else tr("Agregada a la cola", "Added to queue")
    }

    fun closeArtist() {
        artistJob?.cancel()
        _artist.update { it.copy(visible = false, loading = false) }
    }

    /** Letra de la canción actual (BetterLyrics por sílabas, LRCLIB como respaldo). */
    private val _lyrics = MutableStateFlow<LyricsState>(LyricsState.Loading)
    val lyrics: StateFlow<LyricsState> = _lyrics.asStateFlow()
    private var lyricsJob: Job? = null
    private var lyricsFor: String? = null

    /** Pide la letra de la canción (una sola vez por canción; el reproductor grande la llama al abrirse o al cambiar de canción). */
    fun loadLyrics(track: Track, force: Boolean = false) {
        // Si se conecta o se apaga Spotify, o cambian los proveedores de letras (Ajustes → Letras), la letra se vuelve a buscar
        val key = track.id + "|" + LyricsRepository.configKey(getApplication())
        if (!force && lyricsFor == key) return
        lyricsFor = key
        lyricsJob?.cancel()
        _lyrics.value = LyricsState.Loading
        lyricsJob = viewModelScope.launch {
            val result = try {
                LyricsRepository.load(getApplication(), track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LyricsState.Error
            }
            _lyrics.value = result
        }
    }

    // ---------- Canvas de Spotify (video corto en bucle que reemplaza la carátula) ----------

    private val spotifyStore = SpotifyStore.get(app)
    private val _canvas = MutableStateFlow<String?>(null)
    val canvas: StateFlow<String?> = _canvas.asStateFlow()
    private val canvasMemory = HashMap<String, String?>()
    private var canvasKey: String? = null
    private var canvasJob: Job? = null

    /** Busca el Canvas de la canción (si hay sesión de Spotify y está activado). Se llama al abrir el reproductor y al cambiar de canción. */
    fun loadCanvas(track: Track) {
        val ctx = getApplication<Application>()
        val sp = spotifyStore.settings.value
        val enabled = sp.connected && sp.canvas && !DataSaver.enabled
        val key = "${track.id}|$enabled"
        if (key == canvasKey) return
        canvasKey = key
        canvasJob?.cancel()
        if (!enabled) {
            _canvas.value = null
            return
        }
        if (canvasMemory.containsKey(track.id)) {
            _canvas.value = canvasMemory[track.id]
            return
        }
        _canvas.value = null
        canvasJob = viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { CanvasCache.getSaved(ctx, track.url) }
            if (saved != null && saved.fresh) {
                canvasMemory[track.id] = saved.url
                _canvas.value = saved.url
                return@launch
            }
            val fetched = try {
                SpotifyService.get(ctx).canvas(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            // Si Spotify no respondió y había una dirección guardada que aún sirve, se usa esa
            val url = fetched ?: saved?.takeIf { it.usable }?.url
            withContext(Dispatchers.IO) {
                if (fetched != null) CanvasCache.saveUrl(ctx, track.url, fetched)
                else if (saved != null && !saved.usable) CanvasCache.forgetUrl(ctx, track.url)
            }
            canvasMemory[track.id] = url
            if (canvasKey == key) _canvas.value = url
        }
    }

    fun retryLyrics() {
        _current.value?.let { loadLyrics(it, force = true) }
    }

    private var queue: List<Track> = emptyList()
    private var index = -1
    private var unshuffled: List<Track> = emptyList()
    private var autoplayJob: Job? = null
    private var loadJob: Job? = null
    private var collectionJob: Job? = null
    private var prefetchJob: Job? = null

    // Reproducción automática (radio), igual que en LumodSound: cada tanda continúa la anterior en vez de buscar otra vez
    private var radioSession: MusicRepository.RadioSession? = null
    private var radioGen = 0
    private var radioSeed: Track? = null // la canción que se tocó: de ella sale la primera radio
    private val recent = ArrayDeque<String>() // últimas canciones sonadas, para no repetirlas en la radio
    private val prefetched = HashSet<String>()

    /** Id de la canción que suena desde la copia completa en disco (si falla, se vuelve a pedir por internet). */
    private var offlineId: String? = null

    /** Canciones seguidas que han fallado: evita recorrer toda la cola cuando no hay internet. */
    private var failures = 0

    // Mantiene la CPU despierta mientras se busca la siguiente canción (ahí el reproductor aún no suena)
    private val loadLock = (app.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager)
        .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "lumodsound:carga")
        .apply { setReferenceCounted(false) }

    private fun setLoading(on: Boolean) {
        PlaybackBridge.loading = on
        if (on) loadLock.acquire(60_000L) else if (loadLock.isHeld) loadLock.release()
    }

    private fun skipAfterError(message: String) {
        failures++
        val hasNext = index + 1 < queue.size ||
            (_repeat.value == RepeatMode.ALL && queue.size > 1) ||
            (_autoplay.value && _autoplayTracks.value.isNotEmpty())
        if (failures <= 5 && hasNext) {
            advance(auto = false)
        } else {
            setLoading(false)
            _buffering.value = false
            _error.value = message
        }
    }

    private val player: ExoPlayer = ExoPlayer.Builder(app)
        // Todo lo que suena pasa por una caché de disco (ver AudioCache): al volver a una canción o saltar a la
        // siguiente ya precargada el audio arranca al instante
        .setMediaSourceFactory(DefaultMediaSourceFactory(AudioCache.dataSourceFactory(app)))
        // Música: pide el foco de audio (se pausa con una llamada), se calla al desconectar los auriculares y
        // mantiene la CPU y el wifi despiertos con la pantalla apagada
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val crossfader = Crossfader(app, player, viewModelScope, ::crossfadeCandidate) { advance(auto = true) }

    private val _crossfadeSeconds = MutableStateFlow(app.getSharedPreferences("crossfade", android.content.Context.MODE_PRIVATE).getInt("seconds", 6))
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    /** Desactivado → 3 → 6 → 9 → 12 segundos. */
    fun cycleCrossfade() {
        val next = if (_crossfadeSeconds.value >= 12) 0 else _crossfadeSeconds.value + 3
        _crossfadeSeconds.value = next
        crossfader.seconds = next
        if (next == 0) crossfader.cancel()
    }

    private fun crossfadeCandidate(): Track? {
        val cur = _current.value ?: return null
        val hasNext = index + 1 < queue.size ||
            (_repeat.value == RepeatMode.ALL && queue.size > 1) ||
            (_autoplay.value && _autoplayTracks.value.isNotEmpty())
        return cur.takeIf { hasNext && _repeat.value != RepeatMode.ONE && videoAudioId != cur.id }
    }

    // Sesión multimedia: notificación con portada y controles, pantalla de bloqueo y auriculares (la publica PlaybackService)
    private val session: MediaSession = MediaSession.Builder(
        app,
        QueueForwardingPlayer(player, onNext = { next() }, onPrevious = { previous() })
    )
        .setId("lumodsound")
        .also { builder ->
            app.packageManager.getLaunchIntentForPackage(app.packageName)?.let { launch ->
                builder.setSessionActivity(
                    PendingIntent.getActivity(app, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            }
        }
        .build()
        .also { PlaybackBridge.session = it }

    private fun metadataOf(t: Track): MediaMetadata = MediaMetadata.Builder()
        .setTitle(t.title)
        .setArtist(t.artist)
        .setArtworkUri(t.artwork(600)?.let { runCatching { Uri.parse(it) }.getOrNull() })
        .build()

    /** El servicio en primer plano arranca al sonar por primera vez (la app está a la vista, así que Android lo permite). */
    private fun startPlaybackService() {
        val app = getApplication<Application>()
        runCatching { app.startService(Intent(app, PlaybackService::class.java)) }
    }

    // Presencia en Discord ("Escuchando ..."): sigue al reproductor y a la canción actual
    private val discord = DiscordPresence(app)

    init {
        MusicRepository.init()
        discord.attach(player, _current)

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                if (isPlaying) startPlaybackService()
            }

            override fun onPlaybackStateChanged(state: Int) {
                _buffering.value = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    failures = 0
                    setLoading(false)
                    _durationMs.value = player.duration.coerceAtLeast(0L)
                    schedulePrefetch()
                }
                if (state == Player.STATE_ENDED) advance(auto = true)
            }

            override fun onPlayerError(error: PlaybackException) {
                val cur = _current.value
                if (cur != null && videoAudioId == cur.id) {
                    // Falló el audio del vídeo: se quita el vídeo y vuelve el de la canción
                    val at = player.currentPosition
                    _videoCanvas.value = null
                    load(cur, at)
                    return
                }
                if (cur != null && offlineId == cur.id) {
                    // La copia guardada falló (borrada o dañada): se descarta y se pide la canción por internet
                    offlineId = null
                    AudioCache.remove(getApplication(), cur.id)
                    loadJob?.cancel()
                    loadJob = viewModelScope.launch { playOnline(cur) }
                    return
                }
                skipAfterError(tr("No se pudo reproducir esta canción", "Couldn't play this song"))
            }
        })

        viewModelScope.launch {
            while (isActive) {
                if (!PlaybackBridge.loading) _positionMs.value = player.currentPosition
                delay(250)
            }
        }

        loadHome()
    }

    /** Llega la cookie del inicio de sesión: se guarda y Inicio y Novedades se vuelven a pedir ya como tu cuenta. */
    fun onLoginSuccess(cookie: String) {
        auth.save(cookie)
        YtMusicApi.cookie = cookie
        _loggedIn.value = true
        reloadForAccount()
    }

    fun logout() {
        auth.clear()
        YtMusicApi.cookie = null
        _loggedIn.value = false
        // Sin esto el siguiente inicio de sesión reutilizaría la cuenta anterior
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.CookieManager.getInstance().flush()
        android.webkit.WebStorage.getInstance().deleteAllData()
        reloadForAccount()
    }

    /** Cambia el idioma y vuelve a pedir lo que YouTube Music entrega traducido. */
    fun setLanguage(mode: LanguageMode) {
        if (mode == AppLanguage.mode) return
        val wasEnglish = AppLanguage.isEnglish
        AppLanguage.set(getApplication(), mode)
        if (wasEnglish == AppLanguage.isEnglish) return
        MusicRepository.updateLanguage()
        categoryCache.clear()
        thumbTried.clear()
        _explore.value = ExploreState()
        reloadForAccount()
    }

    private fun reloadForAccount() {
        _news.value = NewsState()
        loadHome()
        loadNews(force = true)
    }

    fun loadHome() {
        viewModelScope.launch {
            _loading.value = true
            // Los estantes se van mostrando a medida que YouTube los entrega (no hay que esperar a todos)
            val result = runCatching {
                MusicRepository.loadHome { partial ->
                    if (partial.isNotEmpty()) {
                        _sections.value = partial
                        _loading.value = false
                    }
                }
            }.getOrDefault(emptyList())
            _sections.value = result
            _loading.value = false
        }
    }

    fun play(track: Track, within: List<Track> = listOf(track)) {
        collectionJob?.cancel()
        cancelRadio()
        if (track.isCollection) {
            playCollection(track)
            return
        }
        // La cola son las mismas canciones de la lista de donde se tocó (la pantalla principal), no una cola nueva
        setQueue(within, within.indexOfFirst { it.id == track.id }.coerceAtLeast(0))
        radioSeed = queue[index]
        load(queue[index])
    }

    /** Olvida la radio en curso (otra cola, otra canción de origen): se empieza una nueva cuando haga falta. */
    private fun cancelRadio() {
        autoplayJob?.cancel()
        radioGen++
        radioSession = null
        radioSeed = null
        _autoplayTracks.value = emptyList()
    }

    /**
     * Fija la cola (sin álbumes ni listas, que no se pueden reproducir directamente). Con el aleatorio activado
     * la canción elegida va primero y el resto se mezcla.
     */
    private fun setQueue(tracks: List<Track>, start: Int) {
        val chosen = tracks.getOrNull(start)
        val songs = tracks.filter { !it.isCollection }.ifEmpty { listOfNotNull(chosen) }
        val from = songs.indexOfFirst { it.id == chosen?.id }.coerceAtLeast(0)
        unshuffled = songs
        if (_shuffle.value && songs.size > 1) {
            queue = listOf(songs[from]) + songs.filterIndexed { i, _ -> i != from }.shuffled()
            index = 0
        } else {
            queue = songs
            index = from
        }
        publishQueue()
    }

    private fun publishQueue() {
        _queueState.value = QueueState(queue, index)
    }

    /** Álbum o lista del Inicio: se piden sus canciones y se empieza por la primera. */
    private fun playCollection(collection: Track) {
        _buffering.value = true
        collectionJob = viewModelScope.launch {
            val songs = runCatching { MusicRepository.loadCollection(collection) }.getOrDefault(emptyList())
            if (songs.isEmpty()) {
                _buffering.value = false
                _error.value = tr("No se pudo abrir ${collection.title}", "Couldn't open ${collection.title}")
                return@launch
            }
            setQueue(songs, 0)
            radioSeed = queue[index]
            load(queue[index])
        }
    }

    fun togglePlay() {
        when {
            player.isPlaying -> player.pause()
            player.playbackState == Player.STATE_IDLE -> _current.value?.let { load(it) }
            else -> player.play()
        }
    }

    fun next() = advance(auto = false)

    /**
     * Pasa a la siguiente canción. [auto] = true cuando la anterior terminó sola. Al llegar al final de la cola:
     * con "repetir todo" vuelve al principio; si no, sigue con la reproducción automática y, si no hay, se detiene.
     */
    private fun advance(auto: Boolean) {
        if (queue.isEmpty()) return
        if (auto && _repeat.value == RepeatMode.ONE) {
            player.seekTo(0)
            player.play()
            return
        }
        val suggestions = _autoplayTracks.value
        when {
            index + 1 < queue.size -> {
                index++
                publishQueue()
                load(queue[index])
            }
            _repeat.value == RepeatMode.ALL -> {
                index = 0
                publishQueue()
                load(queue[0])
            }
            _autoplay.value && suggestions.isNotEmpty() -> {
                // Como LumodSound: la radio se agrega al final de la misma cola, no arma otra
                _autoplayTracks.value = emptyList()
                queue = queue + suggestions
                unshuffled = unshuffled + suggestions
                index++
                publishQueue()
                load(queue[index])
            }
            auto -> {
                player.pause()
                player.seekTo(0)
            }
        }
    }

    fun previous() {
        if (queue.isEmpty() || player.currentPosition > 3000 || (index <= 0 && _repeat.value != RepeatMode.ALL)) {
            player.seekTo(0)
        } else {
            index = (index - 1 + queue.size) % queue.size
            publishQueue()
            load(queue[index])
        }
    }

    // --- Cola : saltar a una canción, reordenar, quitar, aleatorio, repetir y reproducción automática

    fun playQueueAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        publishQueue()
        load(queue[i])
    }

    fun playAutoplayAt(i: Int) {
        val list = _autoplayTracks.value
        if (i !in list.indices) return
        _autoplayTracks.value = emptyList()
        val start = queue.size
        queue = queue + list
        unshuffled = unshuffled + list
        index = start + i
        publishQueue()
        load(queue[index])
    }

    fun moveInQueue(from: Int, to: Int) {
        if (from == to || from !in queue.indices || to !in queue.indices) return
        val m = queue.toMutableList()
        m.add(to, m.removeAt(from))
        queue = m
        index = when {
            from == index -> to
            from < index && to >= index -> index - 1
            from > index && to <= index -> index + 1
            else -> index
        }
        publishQueue()
    }

    fun removeFromQueue(i: Int) {
        if (i !in queue.indices || i == index) return
        queue = queue.toMutableList().also { it.removeAt(i) }
        if (i < index) index--
        publishQueue()
    }

    fun toggleShuffle() {
        val on = !_shuffle.value
        _shuffle.value = on
        if (queue.size > 1 && index in queue.indices) {
            val current = queue[index]
            if (on) {
                unshuffled = queue
                queue = listOf(current) + queue.filterIndexed { i, _ -> i != index }.shuffled()
                index = 0
            } else {
                val original = unshuffled.takeIf { list -> list.any { it.id == current.id } } ?: queue
                queue = original
                index = original.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
            }
            publishQueue()
        }
    }

    fun cycleRepeat() {
        _repeat.value = when (_repeat.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    fun toggleAutoplay() {
        val on = !_autoplay.value
        _autoplay.value = on
        if (on) refillAutoplay() else _autoplayTracks.value = emptyList()
    }

    /**
     * Busca canciones para la reproducción automática igual que la radio infinita de LumodSound, sin repetir lo que ya
     * está en la cola ni lo último que sonó: 1) sigue la radio en curso (cada página continúa la anterior), 2) radio
     * nueva desde la canción tocada, la última de la cola, la actual o la primera, 3) canciones parecidas filtradas y
     * 4) más canciones del mismo artista. Una sola búsqueda a la vez.
     */
    private fun refillAutoplay() {
        if (!_autoplay.value || _autoplayTracks.value.isNotEmpty() || autoplayJob?.isActive == true) return
        if (queue.isEmpty()) return
        // La radio sale de YouTube Music: con música del teléfono no hay a qué recurrir
        if (queue.any { it.isLocal }) return
        val gen = radioGen
        val queueSongs = queue
        val seedList = listOfNotNull(
            radioSeed.takeIf { radioSession == null },
            queueSongs.lastOrNull(),
            _current.value,
            queueSongs.firstOrNull()
        ).filter { !it.isCollection }.distinctBy { it.id }
        if (seedList.isEmpty()) return

        autoplayJob = viewModelScope.launch {
            val seen = HashSet<String>()
            seen.addAll(queueSongs.map { it.id })
            seen.addAll(seedList.map { it.id })
            seen.addAll(recent)

            var found: List<Track> = emptyList()
            var used: MusicRepository.RadioSession? = null

            // Pide páginas de una sesión hasta juntar ~30 canciones nuevas (máx. 4 páginas)
            suspend fun pull(session: MusicRepository.RadioSession): List<Track> {
                val out = ArrayList<Track>()
                var pages = 0
                while (out.size < 30 && pages++ < 4 && !session.exhausted) {
                    val batch = try {
                        MusicRepository.radioMore(session)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        break
                    }
                    out += batch.filter { seen.add(it.id) }
                }
                return out
            }

            // 1) Seguir la radio en curso
            radioSession?.takeIf { !it.exhausted }?.let { s ->
                found = pull(s)
                if (found.isNotEmpty()) used = s
            }
            // 2) Radio nueva desde la canción de origen
            if (found.isEmpty()) {
                for (seed in seedList) {
                    val vid = seed.url.substringAfter("v=", "").substringBefore('&')
                    if (vid.isBlank()) continue
                    val s = MusicRepository.RadioSession(vid)
                    found = pull(s)
                    if (found.isNotEmpty()) {
                        used = s
                        break
                    }
                }
            }
            // 3) Respaldo: canciones parecidas con filtros
            if (found.isEmpty()) {
                for (seed in seedList) {
                    found = MusicRepository.related(seed.url, seed.title).filter { seen.add(it.id) }
                    if (found.isNotEmpty()) break
                }
            }
            // 4) Último recurso: más canciones del mismo artista
            if (found.isEmpty()) {
                val artist = seedList.firstOrNull()?.artist.orEmpty()
                if (artist.isNotBlank() && artist !in listOf("Artista desconocido", "Unknown artist")) {
                    val byArtist = try {
                        MusicRepository.searchSongs(artist)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList()
                    }
                    found = byArtist.filter { seen.add(it.id) && !it.isCollection }
                }
            }

            if (gen != radioGen || !_autoplay.value) return@launch // cambió la cola mientras buscábamos
            radioSession = used
            if (used != null) radioSeed = null
            val inQueue = queue.map { it.id }.toSet()
            _autoplayTracks.value = found.filter { it.id !in inQueue }.take(50)
        }
    }

    /** Qué sonará después de la actual (según repetir y reproducción automática), o null si nada. */
    private fun peekNext(): Track? = when {
        index + 1 < queue.size -> queue[index + 1]
        _repeat.value == RepeatMode.ALL -> queue.firstOrNull()
        _autoplay.value -> _autoplayTracks.value.firstOrNull()
        else -> null
    }

    fun seekTo(ms: Long) {
        crossfader.cancel()
        player.seekTo(ms)
        _positionMs.value = ms
    }

    fun toggleLike(track: Track) {
        val adding = track.id !in _liked.value
        _liked.value = if (adding) _liked.value + track.id else _liked.value - track.id
        _library.value = if (adding) listOf(track) + _library.value.filterNot { it.id == track.id }
        else _library.value.filterNot { it.id == track.id }
        LibraryStore.saveItems(getApplication(), _library.value)
    }

    fun clearError() {
        _error.value = null
    }

    private fun load(track: Track, startMs: Long = 0L, play: Boolean = true) {
        // El vídeo canvas es de una canción concreta: al cambiar de canción se quita
        if (_videoCanvas.value?.trackId != track.id) {
            videoCanvasJob?.cancel()
            _videoCanvas.value = null
        }
        _current.value = track
        Downloads.playingId = track.id
        recent.addLast(track.id)
        while (recent.size > 15) recent.removeFirst()
        _positionMs.value = startMs
        _durationMs.value = track.durationSec * 1000
        _buffering.value = true
        loadJob?.cancel()
        prefetchJob?.cancel()
        setLoading(true)
        crossfader.onLoad(startMs)
        // La anterior se calla ya: antes seguía sonando mientras se buscaba la nueva y se oía repetido ese segundo
        player.pause()
        // Portadas de esta canción y de las vecinas ya en caché: abrir el reproductor no deja la pantalla vacía
        val app = getApplication<Application>()
        prefetchArtwork(app, track)
        peekNext()?.let { prefetchArtwork(app, it) }
        queue.getOrNull(index - 1)?.let { prefetchArtwork(app, it) }
        refillAutoplay()
        videoAudioId = null
        loadJob = viewModelScope.launch {
            val videoUrl = videoAudioUrl(track)
            if (videoUrl != null) {
                offlineId = null
                videoAudioId = track.id
                player.setMediaSource(AudioCache.videoMediaSource(app, videoUrl, null, metadataOf(track)), startMs)
                player.prepare()
                player.playWhenReady = play
                return@launch
            }
            if (track.isLocal) {
                // Canción del teléfono: se lee directo del archivo
                player.setMediaSource(AudioCache.localMediaSource(app, track.url, metadataOf(track)))
                player.seekTo(startMs)
                player.prepare()
                player.playWhenReady = play
                return@launch
            }
            // Canción entera en disco (descarga o caché): suena directo, sin pedir su dirección a YouTube
            val downloaded = Downloads.isComplete(app, track.id)
            if (downloaded || AudioCache.isComplete(app, track.id)) {
                if (!downloaded) CachedTracks.remember(app, track)
                offlineId = track.id
                player.setMediaItem(
                    MediaItem.Builder().setUri(AudioCache.offlineUri(track.id)).setCustomCacheKey(track.id)
                        .setMediaMetadata(metadataOf(track)).build()
                )
                player.seekTo(startMs)
                player.prepare()
                player.playWhenReady = play
                return@launch
            }
            offlineId = null
            playOnline(track, startMs, play)
        }
    }

    /** Pide la dirección de la canción a YouTube y la reproduce; lo que ya esté en caché se aprovecha y se completa el resto. */
    private suspend fun playOnline(track: Track, startMs: Long = 0L, play: Boolean = true) {
        val app = getApplication<Application>()
        runCatching { MusicRepository.resolveAudio(app, track) }
            .onSuccess { audio ->
                // La clave de caché es el id de la canción (la URL real caduca y cambia)
                player.setMediaItem(
                    MediaItem.Builder().setUri(audio.url).setCustomCacheKey(track.id)
                        .setMediaMetadata(metadataOf(track)).build()
                )
                player.seekTo(startMs)
                player.prepare()
                player.playWhenReady = play
            }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                skipAfterError(tr("No se pudo cargar la canción", "Couldn't load the song"))
            }
    }

    /**
     * Precarga el inicio (~1 MB, casi un minuto de audio) de la siguiente canción de la cola, una vez por canción.
     * Igual que en LumodSound, para no competir con la que suena ni gastar datos de más espera a que:
     *  - la actual lleve al menos [MIN_LISTEN_MS] sonando (si la saltas enseguida no se descarga nada), y
     *  - la actual tenga [MIN_CUSHION_MS] de colchón de audio (o ya esté completa en el buffer).
     * Si la red va lenta y el colchón no llega, se precarga igual cuando faltan [FORCE_BEFORE_END_MS] para que
     * termine, así el cambio sigue siendo fluido.
     */
    private fun schedulePrefetch() {
        prefetchJob?.cancel()
        if (DataSaver.enabled) return
        val current = _current.value ?: return
        val next = peekNext() ?: return
        if (next.isLocal || next.id == current.id || next.id in prefetched) return
        prefetchJob = viewModelScope.launch {
            while (isActive) {
                delay(RECHECK_MS)
                if (!player.isPlaying) continue
                val duration = player.duration.takeIf { it > 0 }
                val position = player.currentPosition
                val cushion = player.totalBufferedDuration >= MIN_CUSHION_MS ||
                    (duration != null && player.bufferedPosition >= duration - 1_000)
                val nearEnd = duration != null && duration - position <= FORCE_BEFORE_END_MS
                if (position >= MIN_LISTEN_MS && (cushion || nearEnd)) break
            }
            if (DataSaver.enabled || _current.value?.id != current.id || !prefetched.add(next.id)) return@launch
            runCatching { MusicRepository.prefetchAudio(getApplication(), next) }
                .onFailure { prefetched.remove(next.id) } // se reintenta en el próximo evento
        }
    }

    private companion object {
        const val MIN_LISTEN_MS = 10_000L        // tiempo mínimo sonando antes de precargar la siguiente
        const val MIN_CUSHION_MS = 15_000L       // colchón de audio de la actual antes de precargar
        const val FORCE_BEFORE_END_MS = 30_000L  // si la red es lenta, precarga igual al faltar esto
        const val RECHECK_MS = 1_000L            // cada cuánto se revisa mientras se espera
    }

    override fun onCleared() {
        discord.release()
        PlaybackBridge.session = null
        session.release()
        val app = getApplication<Application>()
        runCatching { app.stopService(Intent(app, PlaybackService::class.java)) }
        crossfader.release()
        player.release()
    }
}
