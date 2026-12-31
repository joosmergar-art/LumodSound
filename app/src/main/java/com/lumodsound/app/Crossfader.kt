package com.lumodsound.app

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.Track
import com.lumodsound.app.data.isLocal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Crossfade entre canciones. Un segundo reproductor (la "cola") toca los últimos segundos de la que termina mientras
 * el principal ya empieza la siguiente. La cola se prepara antes, en pausa y en el punto exacto del relevo, y el
 * principal se calla en el mismo instante: así no se oye dos veces el mismo trozo.
 */
class Crossfader(
    private val context: Context,
    private val main: Player,
    scope: CoroutineScope,
    /** La canción actual si al terminar se puede fundir con otra; si no, null. */
    private val candidate: () -> Track?,
    private val advance: () -> Unit
) {
    private val prefs = context.getSharedPreferences("crossfade", Context.MODE_PRIVATE)
    var seconds: Int
        get() = prefs.getInt("seconds", 6)
        set(value) = prefs.edit().putInt("seconds", value).apply()

    private val tail = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(AudioCache.dataSourceFactory(context)))
        // Sin pedir el foco de audio: si lo pidiera, pausaría al reproductor principal
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            false
        )
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private var preparedId: String? = null
    private var tailStart = 0L
    private var tailLength = 1L
    private var fading = false
    private var crossing = false
    private var fadeInFrom = 0L
    private var fadeInMs = 400L

    init {
        scope.launch {
            while (isActive) {
                delay(tick())
            }
        }
    }

    /** Se llama al cargar cualquier canción. Solo el relevo del propio crossfade conserva la cola sonando. */
    fun onLoad(startMs: Long) {
        if (!crossing) cancel()
        fadeInFrom = startMs
        fadeInMs = if (crossing) tailLength else 400L
        main.volume = 0f
    }

    /** Pausa, salto o cambio a mano: la cola se calla al momento. */
    fun cancel() {
        fading = false
        if (preparedId != null) {
            preparedId = null
            tail.stop()
            tail.clearMediaItems()
        }
    }

    fun release() = tail.release()

    /** Hace un paso y devuelve cuánto esperar hasta el siguiente. */
    private fun tick(): Long {
        if (PlaybackBridge.loading) {
            if (fading) fadeOut()
            return 30
        }
        val position = main.currentPosition
        var t = if (fadeInMs <= 0L) 1f else ((position - fadeInFrom).toFloat() / fadeInMs).coerceIn(0f, 1f)
        // Terminado el fundido (o si se retrocedió antes de donde empezó) el volumen ya no depende de la posición
        if (t >= 1f || position < fadeInFrom - 1_000) {
            t = 1f
            fadeInMs = 0L
        }
        main.volume = sin(t * PI / 2).toFloat()
        if (fading) {
            if (!main.playWhenReady) cancel() else fadeOut()
            return 30
        }
        val track = candidate()
        val duration = main.duration
        val length = seconds * 1000L
        if (track == null || length == 0L || duration < length * 3 || !main.isPlaying) {
            if (preparedId != null && (track == null || track.id != preparedId)) cancel()
            return if (t < 1f) 30 else 200
        }
        val start = duration - length
        val left = start - position
        if (preparedId != null && (preparedId != track.id || tailStart != start || left > 8_000)) cancel()
        if (preparedId == null && left in 0..6_000) prepare(track, start, length)
        if (preparedId == track.id && left <= 25 && left > -700 && tail.playbackState == Player.STATE_READY) {
            fading = true
            tail.volume = 1f
            tail.play()
            crossing = true
            advance()
            crossing = false
            return 30
        }
        return if (t < 1f || left < 400) 20 else 200
    }

    private fun prepare(track: Track, start: Long, length: Long) {
        val item: MediaItem = main.currentMediaItem ?: return
        preparedId = track.id
        tailStart = start
        tailLength = length
        if (track.isLocal) tail.setMediaSource(AudioCache.localMediaSource(context, track.url, item.mediaMetadata))
        else tail.setMediaItem(item)
        tail.seekTo(start)
        tail.playWhenReady = false
        tail.prepare()
    }

    private fun fadeOut() {
        val t = ((tail.currentPosition - tailStart).toFloat() / tailLength).coerceIn(0f, 1f)
        tail.volume = cos(t * PI / 2).toFloat()
        if (t >= 1f || tail.playbackState == Player.STATE_ENDED || tail.playerError != null) cancel()
    }
}
