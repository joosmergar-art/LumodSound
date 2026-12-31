package com.lumodsound.app.ui.player

import androidx.compose.foundation.layout.Box
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.blur
import androidx.compose.runtime.mutableIntStateOf
import android.os.Build
import android.graphics.Bitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.view.TextureView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.CanvasCache
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max

/**
 * El canvas es el vídeo oficial de la canción (pedido con "Watch video" en el reproductor grande) en vez del Canvas de
 * Spotify: no se repite en bucle sino que va sincronizado con la posición de la música.
 */
class OfficialCanvas(val lowUrl: String?, val positionMs: () -> Long)

val LocalOfficialCanvas = androidx.compose.runtime.compositionLocalOf<OfficialCanvas?> { null }

/**
 * Video del Canvas de Spotify: sin sonido, en bucle y recortado para llenar todo el espacio (como un
 * "centerCrop"). Va en su propio reproductor, aparte del de la música; se pausa cuando la música se pausa.
 * [onReady] avisa con true cuando se pinta el primer cuadro, o con false si el video falla.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun CanvasVideo(
    url: String,
    playing: Boolean,
    onReady: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestReady by rememberUpdatedState(onReady)
    var videoSize by remember(url) { mutableStateOf<VideoSize?>(null) }

    val official = LocalOfficialCanvas.current
    val latestOfficial by rememberUpdatedState(official)
    val player = remember(url) {
        if (official != null) {
            // Vídeo oficial: por trozos y sin guardarse en disco; arranca ya en el punto de la canción
            return@remember ExoPlayer.Builder(context)
                .setLoadControl(AudioCache.videoLoadControl())
                .build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_OFF
                    setMediaSource(AudioCache.videoMediaSource(context, url, null))
                    seekTo(official.positionMs())
                    prepare()
                }
        }
        // Los bytes del video se guardan en disco al verlo (ver CanvasCache): la próxima vez no gasta datos
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(CanvasCache.dataSourceFactory(context)))
            .build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(url))
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = latestReady(true)
            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }
            override fun onPlayerError(error: PlaybackException) = latestReady(false)
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    // Con la app en segundo plano o la pantalla apagada el video se detiene (antes seguía decodificando)
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
            else if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playing, resumed, player) { player.playWhenReady = playing && resumed }
    // Vídeo oficial: cada par de segundos se corrige si se desfasó de la música (por un salto, un búfer...)
    LaunchedEffect(player, official != null) {
        if (official == null) return@LaunchedEffect
        while (true) {
            delay(2000)
            val target = latestOfficial?.positionMs?.invoke() ?: continue
            if (player.playbackState == Player.STATE_READY && abs(player.currentPosition - target) > 1500) {
                player.seekTo(target)
            }
        }
    }

    BoxWithConstraints(modifier.clipToBounds()) {
        val vs = videoSize
        val rotated = vs != null && (vs.unappliedRotationDegrees == 90 || vs.unappliedRotationDegrees == 270)
        val vw = if (vs == null) 0 else if (rotated) vs.height else vs.width
        val vh = if (vs == null) 0 else if (rotated) vs.width else vs.height
        val sizeModifier = if (vw > 0 && vh > 0) {
            val scale = max(maxWidth.value / vw, maxHeight.value / vh)
            Modifier.requiredSize((vw * scale).dp, (vh * scale).dp)
        } else {
            Modifier.fillMaxSize()
        }
        // key: si cambia el vídeo (p. ej. había canvas de Spotify) se crea una vista nueva unida al reproductor nuevo
        key(player) {
            AndroidView(
                modifier = sizeModifier.align(Alignment.Center),
                factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                onRelease = { try { player.clearVideoTextureView(it) } catch (e: Exception) { /* el reproductor ya se liberó */ } }
            )
        }
    }
}
