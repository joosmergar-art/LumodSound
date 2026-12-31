package com.lumodsound.app.data

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.lumodsound.app.DownloadsService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Descargas de canciones: van a una caché propia que nunca se limpia sola; solo se borran cuando el usuario quita la
 * descarga. Las gestiona el DownloadManager de media3, con un servicio en primer plano que muestra el progreso.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object Downloads {

    const val NONE = 0
    const val IN_PROGRESS = 1
    const val DONE = 2

    private var cache: SimpleCache? = null
    private var manager: DownloadManager? = null
    private val io = Executors.newSingleThreadExecutor()

    private val _states = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Id de la canción -> [IN_PROGRESS] o [DONE] (las demás no aparecen). */
    val states: StateFlow<Map<String, Int>> = _states.asStateFlow()

    /** Canción que está sonando: su copia de la caché no se borra mientras se usa. */
    @Volatile var playingId: String? = null

    @Synchronized
    fun cache(context: Context): SimpleCache = cache ?: run {
        val app = context.applicationContext
        SimpleCache(File(app.filesDir, "downloads"), NoOpCacheEvictor(), AudioCache.databaseProvider(app))
            .also { cache = it }
    }

    /** Debe pedirse desde el hilo principal (así lo exige DownloadManager). */
    @Synchronized
    fun manager(context: Context): DownloadManager {
        manager?.let { return it }
        val app = context.applicationContext

        // Lo que ya está en la caché de reproducción se reutiliza; el resto se baja en bloques de 1 MB, porque YouTube
        // frena las peticiones largas (ver ChunkedDataSource)
        val upstream = ResolvingDataSource.Factory(
            CacheDataSource.Factory()
                .setCache(AudioCache.get(app))
                .setCacheWriteDataSinkFactory(null)
                .setUpstreamDataSourceFactory(
                    DataSource.Factory {
                        ChunkedDataSource(
                            DefaultHttpDataSource.Factory()
                                .setAllowCrossProtocolRedirects(true)
                                .createDataSource(),
                            chunkSize = 1L * 1024 * 1024
                        )
                    }
                ),
            ResolvingDataSource.Resolver { spec ->
                val id = spec.key
                val track = id?.let { get(app, it) }
                if (id == null || track == null || AudioCache.isComplete(app, id)) {
                    spec
                } else {
                    MusicRepository.init()
                    val audio = runBlocking { MusicRepository.resolveAudio(app, track) }
                    spec.buildUpon().setUri(Uri.parse(audio.url)).build()
                }
            }
        )

        val created = DownloadManager(
            app,
            AudioCache.databaseProvider(app),
            cache(app),
            upstream,
            Executors.newFixedThreadPool(3)
        )
        created.maxParallelDownloads = 3

        val initial = HashMap<String, Int>()
        created.downloadIndex.getDownloads().use { cursor ->
            while (cursor.moveToNext()) {
                val d = cursor.download
                toUi(d.state).takeIf { it != NONE }?.let { initial[d.request.id] = it }
            }
        }
        _states.value = initial

        created.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
                val id = download.request.id
                val ui = toUi(download.state)
                _states.update { if (ui == NONE) it - id else it + (id to ui) }
                // Ya está en la caché de descargas: se quita la copia temporal para no duplicar
                if (download.state == Download.STATE_COMPLETED && id != playingId) {
                    io.execute { AudioCache.remove(app, id) }
                }
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                val id = download.request.id
                _states.update { it - id }
                prefs(app).edit().remove(id).apply()
            }
        })
        // Retoma las descargas que quedaron pendientes la última vez
        created.resumeDownloads()
        manager = created
        return created
    }

    private fun toUi(state: Int): Int = when (state) {
        Download.STATE_COMPLETED -> DONE
        Download.STATE_QUEUED, Download.STATE_DOWNLOADING, Download.STATE_RESTARTING -> IN_PROGRESS
        else -> NONE
    }

    /** Pide la descarga de [track] (permanente hasta que se quite). */
    fun download(context: Context, track: Track) {
        if (track.isLocal || track.isCollection) return
        val app = context.applicationContext
        manager(app) // asegura que el gestor existe y escucha los cambios
        record(app, track)
        val request = DownloadRequest.Builder(track.id, Uri.parse(track.url))
            .setCustomCacheKey(track.id)
            .setData(track.title.toByteArray())
            .build()
        DownloadService.sendAddDownload(app, DownloadsService::class.java, request, false)

        // La portada también se guarda para verla sin internet
        track.artwork(600)?.let { art ->
            app.imageLoader.enqueue(
                ImageRequest.Builder(app)
                    .data(art)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            )
        }
    }

    /** Quita la descarga (o la cancela si está en curso) y libera su espacio. */
    fun remove(context: Context, id: String) {
        val app = context.applicationContext
        manager(app)
        DownloadService.sendRemoveDownload(app, DownloadsService::class.java, id, false)
    }

    /** true si la canción está descargada entera (suena sin internet). */
    fun isComplete(context: Context, id: String): Boolean {
        val c = cache(context)
        val len = ContentMetadata.getContentLength(c.getContentMetadata(id))
        return len > 0 && c.isCached(id, 0, len)
    }

    /** Canciones descargadas del todo, la más reciente primero. */
    fun completedTracks(context: Context): List<Track> {
        val done = _states.value
        return prefs(context).all.keys
            .filter { done[it] == DONE }
            .sortedByDescending { savedAt(context, it) }
            .mapNotNull { get(context, it) }
    }

    // Datos de cada canción descargada, aparte de los de la caché para que "Borrar cachés" no los toque
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("downloaded_tracks", Context.MODE_PRIVATE)

    private fun record(context: Context, track: Track) {
        val json = JSONObject()
            .put("title", track.title)
            .put("artist", track.artist)
            .put("artwork", track.artworkUrl ?: "")
            .put("duration", track.durationSec)
            .put("url", track.url)
            .put("at", System.currentTimeMillis())
        prefs(context).edit().putString(track.id, json.toString()).apply()
    }

    private fun json(context: Context, id: String): JSONObject? =
        prefs(context).getString(id, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun savedAt(context: Context, id: String): Long = json(context, id)?.optLong("at") ?: 0L

    private fun get(context: Context, id: String): Track? {
        val o = json(context, id) ?: return null
        return Track(
            id = id,
            title = o.optString("title"),
            artist = o.optString("artist"),
            artworkUrl = o.optString("artwork").ifBlank { null },
            durationSec = o.optLong("duration"),
            url = o.optString("url")
        )
    }
}
