package com.lumodsound.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * De dónde salen las letras (igual que en BitChord): todos los proveedores activados se preguntan a la vez y se
 * toma el de más prioridad que conteste, sin que uno de menos prioridad le pase por delante solo por responder antes.
 * El orden, qué proveedores están activos y "priorizar sílabas" se cambian en Ajustes → Letras
 * ([LyricsSourceStore]). Las letras encontradas se guardan en disco.
 */
object LyricsRepository {

    private const val PER_SOURCE_MS = 12_000L

    private val betterLyrics = BetterLyricsClient()
    private val lrclib = LrcLibClient()
    private val lastWave = LrcLibClient("https://clashgram.org/api")
    private val memory = HashMap<String, LyricsState>()

    private class Outcome(val state: LyricsState?, val failed: Boolean)

    /** Todo lo que decide qué letra sale: si cambia, la letra se vuelve a buscar en vez de usar la guardada. */
    fun configKey(context: Context): String {
        val cfg = LyricsSourceStore.get(context).settings.value
        return cfg.fingerprint + if (usesSpotify(context)) "|sp" else ""
    }

    /** ¿Se consulta Spotify para las letras? Sesión iniciada y opción activada. */
    fun usesSpotify(context: Context): Boolean =
        SpotifyStore.get(context).settings.value.let { it.connected && it.lyrics }

    private fun keyOf(context: Context, track: Track) =
        "${track.id}|${track.title}|${track.artist}|${configKey(context)}"

    suspend fun load(context: Context, track: Track): LyricsState {
        val key = keyOf(context, track)
        memory[key]?.let { return it }
        val onDisk = withContext(Dispatchers.IO) { LyricsCache.get(context, key) }
        if (onDisk != null) {
            memory[key] = onDisk
            return onDisk
        }
        val result = fetch(context, track)
        if (result !is LyricsState.Error) memory[key] = result
        if (result is LyricsState.Synced || result is LyricsState.Plain || result is LyricsState.Instrumental) {
            withContext(Dispatchers.IO) { LyricsCache.put(context, key, result) }
        }
        return result
    }

    private suspend fun fetch(context: Context, track: Track): LyricsState = coroutineScope {
        val cfg = LyricsSourceStore.get(context).settings.value
        val useSpotify = usesSpotify(context)
        val order = cfg.order.filter { it in cfg.enabled && (it != LyricsSource.SPOTIFY || useSpotify) }
        if (order.isEmpty()) return@coroutineScope LyricsState.NotFound

        // Todos a la vez; luego se recorren en orden de prioridad esperando a cada uno
        val jobs: List<Deferred<Outcome>> = order.map { source ->
            async {
                try {
                    Outcome(withTimeoutOrNull(PER_SOURCE_MS) { query(source, context, track) }, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Outcome(null, true)
                }
            }
        }

        var lineFallback: LyricsState.Synced? = null
        var plain: LyricsState? = null
        var instrumental: LyricsState? = null
        var failed = false
        for (job in jobs) {
            val o = job.await()
            if (o.failed) failed = true
            when (val r = o.state) {
                is LyricsState.Synced -> {
                    val byWord = r.lines.any { it.words.isNotEmpty() }
                    if (!cfg.prioritizeSyllable || byWord) {
                        jobs.forEach { it.cancel() }
                        return@coroutineScope r
                    }
                    if (lineFallback == null) lineFallback = r
                }
                is LyricsState.Plain -> if (plain == null) plain = r
                is LyricsState.Instrumental -> instrumental = r
                else -> Unit
            }
        }
        lineFallback ?: plain ?: instrumental ?: if (failed) LyricsState.Error else LyricsState.NotFound
    }

    private suspend fun query(source: LyricsSource, context: Context, track: Track): LyricsState? {
        val artist = cleanArtist(track.artist)
        // forLyricsSearch conserva "(Live)", "(Remix)"...: así no se toma la letra de otra grabación
        val title = track.title.forLyricsSearch().let { t -> if (t.contains(" - ")) cleanTitle(t, artist) else t }
        val durationMs = track.durationSec * 1000
        val videoId = track.url.substringAfter("v=", "").substringBefore('&')
        return when (source) {
            LyricsSource.LRC_RED -> io { LyricsProviders.lrcRed(title, artist, durationMs) }
            LyricsSource.LRCLIB -> lrclib.fetch(track.title, track.artist, track.durationSec)
            LyricsSource.LASTWAVE -> lastWave.fetch(track.title, track.artist, track.durationSec)
            LyricsSource.BINI_LYRICS -> io { LyricsProviders.bini(title, artist, durationMs) }
            LyricsSource.BETTER_LYRICS -> {
                // La caché de BetterLyrics usa título + artista + álbum + duración: sin álbum casi siempre da 401
                val album = try {
                    withTimeoutOrNull(5_000) { albumOf(track) }.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ""
                }
                betterLyrics.fetch(track.title, track.artist, track.durationSec, album)
            }
            LyricsSource.SPOTIFY -> SpotifyService.get(context).lyrics(track)
            LyricsSource.UNISON -> io { LyricsProviders.unison(title, artist) }
            LyricsSource.KUGOU -> io { LyricsProviders.kugou(title, artist, durationMs) }
            LyricsSource.YOUTUBE_MUSIC -> if (track.isLocal || videoId.isBlank()) null else io { LyricsProviders.youtubeMusic(videoId) }
            LyricsSource.GENIUS -> io { LyricsProviders.genius(title, artist) }
        }
    }

    /** Llamada de red bloqueante: si se cancela la búsqueda (otra canción), se corta de verdad. */
    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO) { block() }

    /** Nombre del álbum de la canción según YouTube Music, o "" si no se sabe. */
    private suspend fun albumOf(track: Track): String = withContext(Dispatchers.IO) {
        val vid = track.url.substringAfter("v=", "").substringBefore('&').ifBlank { track.id }
        if (vid.isBlank()) return@withContext ""
        YtMusicApi.parseAlbumRef(YtMusicApi.next(vid))?.name.orEmpty()
    }
}
