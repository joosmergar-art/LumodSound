package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Muestra en Discord lo que está sonando ("Escuchando LumodSound"). Misma lógica que en LumodSound: escucha al
 * reproductor y a la canción actual, y manda la presencia al gateway de Discord con el token de la cuenta.
 */
class DiscordPresence(private val context: Context) {

    private class Snapshot(
        val title: String,
        val artist: String,
        val album: String,
        val url: String,
        val thumb: String?,
        val playing: Boolean,
        val startMs: Long,
        val durationMs: Long
    )

    private val store = DiscordStore.get(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    private var player: Player? = null
    private var current: StateFlow<Track?>? = null
    @Volatile private var gateway: DiscordGateway? = null
    @Volatile private var gatewayToken: String? = null
    private var job: Job? = null
    private var failures = 0
    private val imageCache = HashMap<String, String>()
    private val albumCache = HashMap<String, String>()

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = schedule()
        override fun onIsPlayingChanged(isPlaying: Boolean) = schedule()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = schedule()
        override fun onPlaybackStateChanged(playbackState: Int) = schedule()
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) schedule()
        }
    }

    /** [currentTrack] es la canción que el ViewModel marca como actual (el reproductor no lleva sus datos). */
    fun attach(p: Player, currentTrack: StateFlow<Track?>) {
        player = p
        current = currentTrack
        p.addListener(listener)
        // Cualquier cambio en los ajustes (activar, cuenta, opciones) o de canción vuelve a sincronizar
        scope.launch { store.settings.collect { schedule() } }
        scope.launch { currentTrack.collect { schedule() } }
    }

    fun release() {
        player?.removeListener(listener)
        player = null
        scope.cancel()
        gateway?.close()
        gateway = null
    }

    /** Junta varios eventos seguidos (cambio de canción + buffering + play) en una sola actualización. */
    private fun schedule(delayMs: Long = 700) {
        job?.cancel()
        job = scope.launch {
            delay(delayMs)
            sync()
        }
    }

    private suspend fun sync() {
        val p = player ?: return
        val s = store.settings.value
        val track = current?.value
        val playing = p.playWhenReady &&
            (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)

        if (!s.enabled || !s.connected || s.appId.isBlank() || track == null || (!playing && s.hideWhenPaused)) {
            stop()
            return
        }

        val duration = if (p.duration > 0) p.duration else track.durationSec * 1000
        // El álbum solo se busca si la opción está activa; el resultado (incluso vacío) se recuerda por canción
        val album = if (!s.showAlbum) "" else albumCache.getOrPut(track.id) {
            runCatching { withTimeoutOrNull(4_000) { MusicRepository.albumOf(track)?.title } }.getOrNull().orEmpty()
        }
        val snap = Snapshot(
            title = track.title.ifBlank { tr("Sin título", "Untitled") },
            artist = track.artist,
            album = album,
            url = track.url,
            // Discord solo puede descargar portadas de internet, no las de archivos locales
            thumb = track.artwork(600)?.takeIf { it.startsWith("http") },
            playing = playing,
            startMs = System.currentTimeMillis() - p.currentPosition.coerceAtLeast(0),
            durationMs = duration
        )
        withContext(Dispatchers.IO) { push(s, snap) }
    }

    private suspend fun push(s: DiscordSettings, snap: Snapshot) = mutex.withLock {
        val token = DiscordAuth.validAccessToken(context)
        if (token == null) {
            closeLocked()
            return@withLock
        }
        val authorization = "Bearer $token"

        var gw = gateway
        if (gw == null || !gw.ready || gatewayToken != token) {
            closeLocked()
            gw = DiscordGateway(s.appId, scope, ::onGatewayClosed)
            gateway = gw
            gatewayToken = token
            if (!gw.connect(authorization)) {
                closeLocked()
                retryLater()
                return@withLock
            }
        }
        failures = 0

        // Primero se envía sin imagen para que aparezca ya; cuando Discord entrega la imagen, se reenvía
        val cached = snap.thumb?.let { imageCache[it] }
        gw.send(presenceJson(s, snap, cached))
        if (cached == null && snap.thumb != null) {
            val resolved = DiscordApi.externalAsset(authorization, s.appId, snap.thumb)
            if (resolved != null) {
                imageCache[snap.thumb] = resolved
                gw.send(presenceJson(s, snap, resolved))
            }
        }
    }

    private fun presenceJson(s: DiscordSettings, snap: Snapshot, image: String?): String {
        val link = snap.url.replace("://www.youtube.com", "://music.youtube.com")
        val withButton = s.showButton && link.startsWith("http") && link.contains("youtube.com")

        // Línea principal: canción o artista, según el ajuste "titleSource"
        val byArtist = s.titleSource == "artist" && snap.artist.isNotBlank()
        val main = if (byArtist) snap.artist else snap.title
        val sub = if (byArtist) snap.title else snap.artist

        // Nombre tras el verbo: texto fijo, canción o artista (si el artista está vacío, texto fijo)
        val named = when (s.nameSource) {
            "song" -> snap.title
            "artist" -> snap.artist.ifBlank { s.activityName }
            else -> s.activityName
        }
        val activity = JSONObject()
            .put("name", named.trim().ifBlank { "LumodSound" })
            .put("type", s.activityType) // verbo: 2 escuchando, 3 viendo, 0 jugando
            .put("details", main)
        if (sub.isNotBlank()) activity.put("state", sub)
        if (s.showProgress && snap.playing && snap.durationMs > 0) {
            activity.put("timestamps", JSONObject().put("start", snap.startMs).put("end", snap.startMs + snap.durationMs))
        }
        if (image != null) {
            // El texto de la imagen aparece al pasar el cursor: el álbum, y nada si se ocultó o no se encontró
            val assets = JSONObject().put("large_image", image)
            if (s.showAlbum && snap.album.isNotBlank()) assets.put("large_text", snap.album)
            activity.put("assets", assets)
        }
        if (withButton) {
            activity.put("buttons", JSONArray().put(tr("Escuchar en YouTube Music", "Listen on YouTube Music")))
            activity.put("metadata", JSONObject().put("button_urls", JSONArray().put(link)))
        }

        val d = JSONObject()
            .put("since", 0)
            .put("activities", JSONArray().put(activity))
            .put("status", s.status)
            .put("afk", false)
        return JSONObject().put("op", 3).put("d", d).toString()
    }

    /** La conexión se cayó sola: se renueva el token si hace falta y se reintenta con espera creciente. */
    private fun onGatewayClosed(code: Int, reason: String) {
        scope.launch {
            gateway = null
            gatewayToken = null
            if (code == 4004) store.markExpired() // token rechazado: se intentará renovar
            retryLater()
        }
    }

    private fun retryLater() {
        failures++
        if (failures > MAX_FAILURES) return
        schedule(delayMs = 5_000L * failures)
    }

    private suspend fun stop() = withContext(Dispatchers.IO) { mutex.withLock { closeLocked() } }

    private fun closeLocked() {
        gateway?.close() // cerrar la conexión borra la presencia en Discord
        gateway = null
        gatewayToken = null
    }

    private companion object {
        const val MAX_FAILURES = 5
    }
}
