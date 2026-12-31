package com.lumodsound.app.ui.video

import com.lumodsound.app.tr
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.MusicRepository
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.formatTime
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private sealed interface VideoLoad {
    object Loading : VideoLoad
    object Failed : VideoLoad
    class Ready(val video: MusicRepository.ResolvedVideo) : VideoLoad
}

/**
 * Reproductor del vídeo oficial de una canción. Saca el vídeo con NewPipeExtractor y lo reproduce con su propio
 * ExoPlayer (la música se pausa mientras tanto y la app la reanuda al cerrar). Fondo negro a pantalla completa,
 * controles que se ocultan solos (tocar para mostrarlos), barra de progreso arrastrable y botón de pantalla
 * completa (horizontal).
 */
@Composable
fun VideoPlayerScreen(track: Track, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity

    // Entrada y salida con fundido
    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown && !closing) 1f else 0f, tween(240), label = "videoAppear")
    LaunchedEffect(closing) {
        if (closing) {
            delay(240)
            onClose()
        }
    }

    var load by remember(track.id) { mutableStateOf<VideoLoad>(VideoLoad.Loading) }
    var attempt by remember(track.id) { mutableStateOf(0) }
    LaunchedEffect(track.id, attempt) {
        load = VideoLoad.Loading
        load = try {
            VideoLoad.Ready(MusicRepository.resolveOfficialVideo(track))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            VideoLoad.Failed
        }
    }

    val player = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(AudioCache.videoLoadControl())
            .build()
            .apply { playWhenReady = true }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var aspect by remember { mutableFloatStateOf(16f / 9f) }
    var playbackFailed by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0L)
            }
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.height > 0 && size.width > 0) aspect = size.width * size.pixelWidthHeightRatio / size.height
            }
            override fun onPlayerError(error: PlaybackException) { playbackFailed = true }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    val ready = load as? VideoLoad.Ready
    LaunchedEffect(ready) {
        if (ready != null) {
            playbackFailed = false
            player.setMediaSource(AudioCache.videoMediaSource(context, ready.video.videoUrl, ready.video.audioUrl))
            player.prepare()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
            delay(250)
        }
    }

    // Pantalla inmersiva (sin barras del sistema) mientras se ve el vídeo; al salir se restaura todo
    var fullscreen by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(fullscreen) {
        activity?.requestedOrientation =
            if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    // Controles: se ocultan solos a los 3 s si está sonando
    var controls by remember { mutableStateOf(true) }
    var touch by remember { mutableStateOf(0) }
    LaunchedEffect(controls, isPlaying, touch) {
        if (controls && isPlaying) {
            delay(3000)
            controls = false
        }
    }

    BackHandler { closing = true }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear }
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { controls = !controls } }
    ) {
        // Imagen del vídeo, centrada y con su proporción real
        if (ready != null && !playbackFailed) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(aspect.coerceIn(0.5f, 3f))) {
                AndroidView(
                    factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Cargando / error
        when {
            load is VideoLoad.Failed || playbackFailed -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    tr("No se pudo cargar el vídeo oficial de esta canción.", "Couldn't load this song's official video."),
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Row {
                    Button(
                        onClick = {
                            playbackFailed = false
                            attempt++
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
                    ) { Text(tr("Reintentar", "Retry")) }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { closing = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White)
                    ) { Text(tr("Cerrar", "Close")) }
                }
            }
            load is VideoLoad.Loading || buffering -> CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).size(40.dp)
            )
        }

        // Controles
        AnimatedVisibility(
            visible = controls,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                // Velos para que se lean los controles sobre cualquier imagen
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(140.dp)
                        .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent))
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(160.dp)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f)))
                )

                // Arriba: cerrar y título
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("Cerrar", "Close")) { closing = true }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track.artist.isNotBlank()) {
                            Text(
                                track.artist,
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Centro: reproducir / pausar
                if (ready != null && !playbackFailed) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .pressClickable {
                                touch++
                                if (player.isPlaying) player.pause() else player.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) tr("Pausar", "Pause") else tr("Reproducir", "Play"),
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // Abajo: progreso, tiempos y pantalla completa
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    SeekBar(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onSeek = {
                            touch++
                            player.seekTo(it)
                            positionMs = it
                        }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(positionMs), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        val q = ready?.video?.height
                        if (q != null && q > 0) {
                            Text("${q}p", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(formatTime(durationMs), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = tr("Pantalla completa", "Full screen"),
                            tint = Color.White,
                            modifier = Modifier
                                .size(36.dp)
                                .pressClickable { fullscreen = !fullscreen }
                                .padding(6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(0.6.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .pressClickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Barra de progreso fina que se puede tocar o arrastrar; al arrastrar crece un poco la bolita. */
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val thumb by animateFloatAsState(if (drag != null) 18f else 12f, tween(120), label = "thumb")
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0) onSeek((offset.x / size.width * durationMs).toLong().coerceIn(0L, durationMs))
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        drag?.let { if (durationMs > 0) onSeek((it * durationMs).toLong()) }
                        drag = null
                    },
                    onDragCancel = { drag = null },
                    onHorizontalDrag = { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
        Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape).background(Color.White))
        Box(
            Modifier
                .offset(x = maxWidth * fraction - (thumb / 2).dp)
                .size(thumb.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}
