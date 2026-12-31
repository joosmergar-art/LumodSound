package com.lumodsound.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lumodsound.app.data.Track
import com.lumodsound.app.tr
import com.sun.jna.NativeLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File

/** Points vlcj to the VLC shipped with the app (falls back to an installed VLC). */
fun createVlc(): MediaPlayerFactory {
    System.getProperty("compose.application.resources.dir")?.let { resources ->
        val vlc = File(resources, "vlc")
        if (vlc.isDirectory) {
            NativeLibrary.addSearchPath(RuntimeUtil.getLibVlcCoreLibraryName(), vlc.absolutePath)
            NativeLibrary.addSearchPath(RuntimeUtil.getLibVlcLibraryName(), vlc.absolutePath)
        }
    }
    return MediaPlayerFactory("--no-video", "--quiet")
}

/** Queue and playback. All state is read and changed on the UI thread. */
class Player(private val scope: CoroutineScope) {

    val queue = mutableStateListOf<Track>()
    var index by mutableStateOf(-1)
        private set
    var playing by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var volume by mutableStateOf(80)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val current: Track? get() = queue.getOrNull(index)

    private var loadJob: Job? = null
    private var ready = false

    private val factory: MediaPlayerFactory? = try {
        createVlc()
    } catch (e: Throwable) {
        System.err.println("VLC: $e")
        null
    }
    private val media: MediaPlayer? = factory?.mediaPlayers()?.newMediaPlayer()

    init {
        // VLC calls these from its own thread, which must not call back into VLC
        media?.events()?.addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun finished(mediaPlayer: MediaPlayer) {
                scope.launch { if (index < queue.lastIndex) next() else stopAtStart() }
            }

            override fun error(mediaPlayer: MediaPlayer) {
                scope.launch {
                    playing = false
                    ready = false
                    error = tr("No se pudo reproducir esta canción", "Couldn't play this song")
                }
            }
        })
        scope.launch {
            while (true) {
                val m = media
                if (m != null && ready) {
                    positionMs = m.status().time().coerceAtLeast(0)
                    m.status().length().takeIf { it > 0 }?.let { durationMs = it }
                }
                delay(200)
            }
        }
    }

    fun play(tracks: List<Track>, start: Int) {
        queue.clear()
        queue.addAll(tracks)
        jump(start)
    }

    fun playNext(track: Track) {
        if (queue.isEmpty()) play(listOf(track), 0) else queue.add(index + 1, track)
    }

    fun addToQueue(track: Track) {
        if (queue.isEmpty()) play(listOf(track), 0) else queue.add(track)
    }

    fun remove(i: Int) {
        if (i == index || i !in queue.indices) return
        queue.removeAt(i)
        if (i < index) index--
    }

    fun jump(i: Int) {
        if (i !in queue.indices) return
        index = i
        val track = queue[i]
        loadJob?.cancel()
        ready = false
        playing = false
        positionMs = 0
        durationMs = track.durationSec * 1000
        error = null
        media?.controls()?.stop()
        if (media == null) {
            error = tr("No se encontró VLC, el motor de audio", "VLC, the audio engine, was not found")
            return
        }
        loading = true
        loadJob = scope.launch {
            try {
                val file = Catalog.audioFile(track)
                media.media().play(file.absolutePath)
                media.audio().setVolume(volume)
                ready = true
                playing = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                System.err.println("Playback: $e")
                error = tr("No se pudo cargar la canción", "Couldn't load the song")
            }
            loading = false
        }
    }

    fun toggle() {
        val m = media ?: return
        if (loading) return
        if (!ready) {
            jump(index)
            return
        }
        playing = !playing
        m.controls().setPause(!playing)
    }

    fun next() = jump(index + 1)

    fun previous() = if (positionMs > 3000 || index == 0) seek(0) else jump(index - 1)

    fun seek(ms: Long) {
        if (!ready) return
        positionMs = ms
        media?.controls()?.setTime(ms)
    }

    fun changeVolume(value: Int) {
        volume = value
        media?.audio()?.setVolume(value)
    }

    private fun stopAtStart() {
        ready = false
        playing = false
        positionMs = 0
    }

    fun release() {
        media?.release()
        factory?.release()
    }
}
