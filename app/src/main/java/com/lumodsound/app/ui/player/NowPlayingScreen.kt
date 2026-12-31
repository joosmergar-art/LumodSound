package com.lumodsound.app.ui.player

import com.lumodsound.app.tr
import com.lumodsound.app.ui.components.blurBehindSheet
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.lumodsound.app.QueueState
import com.lumodsound.app.RepeatMode
import com.lumodsound.app.data.LyricsState
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.LocalTrackActions
import com.lumodsound.app.ui.components.TrackActions
import com.lumodsound.app.ui.components.TrackMenuButton
import com.lumodsound.app.ui.components.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

private data class ArtPaletteColors(
    val primary: Color = Color(0xFF2C2C30),
    val secondary: Color = Color(0xFF1A1A1E),
    val deep: Color = Color(0xFF101012)
)

private fun tuneAmbientColor(color: Color, maxSat: Float, minLight: Float, maxLight: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtMost(maxSat)
    hsl[2] = hsl[2].coerceIn(minLight, maxLight)
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Globo de letra con comillas (hueco), como el icono de letras del reproductor. */
private val QuoteBubble: ImageVector by lazy {
    ImageVector.Builder(
        name = "QuoteBubble",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M4,3H20A2,2 0 0 1 22,5V15A2,2 0 0 1 20,17H12L7,21V17H4A2,2 0 0 1 2,15V5A2,2 0 0 1 4,3Z " +
                "M7,7.5H10V10.5L8.6,12.5H7.4L8.4,10.5H7Z " +
                "M12.5,7.5H15.5V10.5L14.1,12.5H12.9L13.9,10.5H12.5Z"
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black)
    ).build()
}

/** Pantalla con triángulo debajo (como el icono de AirPlay): enviar a una TV. */
private val TvCastIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TvCast",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M6,3H18A3,3 0 0 1 21,6V14A3,3 0 0 1 18,17H17L15.4,15H18A1,1 0 0 0 19,14V6A1,1 0 0 0 18,5H6A1,1 0 0 0 5,6V14A1,1 0 0 0 6,15H8.6L7,17H6A3,3 0 0 1 3,14V6A3,3 0 0 1 6,3Z " +
                "M12,13L17.5,20.5H6.5Z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

/** Lista con triángulo de reproducir: "Cola de reproducción". */
private val QueueIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Queue",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes("M3,6H15V8H3Z M3,10H15V12H3Z M3,14H11V16H3Z M17,10V20L22,15Z"),
        fill = SolidColor(Color.Black)
    ).build()
}

/**
 * Reproductor grande:
 * - Carátula cuadrada (1:1) centrada con esquinas redondeadas (14dp) y sombra suave difuminada debajo.
 * - Fondo dinámico ambiental fluido (mesh gradient / blur intenso) con velo oscuro para contraste óptimo.
 * - Barras de progreso y volumen de 4dp en reposo que se engrosan suavemente a 8dp al tocar o arrastrar.
 * - Tipografía limpia SemiBold en blanco puro para título y blanco al 65% para artista con amplio aire visual.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    track: Track,
    isPlaying: Boolean,
    buffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    liked: Boolean,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onLike: () -> Unit,
    queue: QueueState,
    autoplayTracks: List<Track>,
    shuffle: Boolean,
    repeat: RepeatMode,
    autoplay: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onAutoplay: () -> Unit,
    onPlayQueueAt: (Int) -> Unit,
    onPlayAutoplayAt: (Int) -> Unit,
    onMoveQueue: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    lyrics: LyricsState,
    onLoadLyrics: (Track) -> Unit,
    onRetryLyrics: () -> Unit,
    canvasUrl: String? = null,
    modifier: Modifier = Modifier,
    progress: () -> Float = { 1f },
    miniArt: Rect? = null,
    handleModifier: Modifier = Modifier,
    /** true = portada completa; false = reproductor por defecto. */
    fullCover: Boolean = false,
    /** Desenfoque progresivo del vídeo bajo los controles (shader AGSL, solo Android 13+). */
    videoBlur: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val paletteColors = rememberArtPalette(track.artwork(200))

    val animPrimary by animateColorAsState(paletteColors.primary, tween(850), label = "meshPrimary")
    val animSecondary by animateColorAsState(paletteColors.secondary, tween(850), label = "meshSecondary")
    val animDeep by animateColorAsState(paletteColors.deep, tween(850), label = "meshDeep")

    // Portada completa: el artista va en blanco para que no se pierda sobre la portada
    val artistColor = if (fullCover) Color.White else Color.White.copy(alpha = 0.65f)

    val latestNext by rememberUpdatedState(onNext)
    val latestPrev by rememberUpdatedState(onPrevious)

    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    // Eligiendo líneas para la tarjeta de letra: los botones no se esconden
    var lyricsSelecting by remember { mutableStateOf(false) }
    var translateTo by remember { mutableStateOf(com.lumodsound.app.data.LyricsTranslator.savedLanguage(context)) }
    var languageSheet by remember { mutableStateOf(false) }
    val translationAbove by com.lumodsound.app.data.LyricsTranslator.aboveTitle(context)
    val previewLanguage = if (translationAbove) translateTo else null
    // Cola y letra comparten el mismo hueco: la portada se encoge a la cabecera y el título de abajo se esconde
    val panelOpen = showQueue || showLyrics
    var bottomHeightPx by remember { mutableIntStateOf(0) }
    BackHandler(enabled = panelOpen) {
        showQueue = false
        showLyrics = false
    }
    // La letra se pide al abrir el reproductor y al cambiar de canción: la necesita la línea sobre el título y la pantalla de letras
    LaunchedEffect(track.id) { onLoadLyrics(track) }

    // Letra a pantalla completa: tras unos segundos sin tocar, los botones se esconden y quedan portada, título, artista y letra
    var lastTouchAt by remember { mutableLongStateOf(0L) }
    var controlsHidden by remember { mutableStateOf(false) }
    val lyricsReady = showLyrics && (lyrics is LyricsState.Synced || lyrics is LyricsState.Plain) && !lyricsSelecting
    LaunchedEffect(lyricsReady, lastTouchAt) {
        controlsHidden = false
        if (!lyricsReady) return@LaunchedEffect
        delay(4000)
        controlsHidden = true
    }
    val hideF by animateFloatAsState(
        targetValue = if (controlsHidden) 1f else 0f,
        animationSpec = tween(500),
        label = "lyricsFullScreen"
    )

    val queueP by animateFloatAsState(
        targetValue = if (panelOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "queueP"
    )

    // Escala sutil de la carátula al pausar/reproducir (estilo iOS)
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying || fullCover) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "playArtScale"
    )

    val statusTopPx = WindowInsets.statusBars.getTop(density)

    val duration = if (durationMs > 0) durationMs else track.durationSec * 1000
    var dragging by remember { mutableStateOf<Float?>(null) }

    // Canvas a pantalla completa: con el video listo y sonando, tras unos segundos sin tocar la carátula crece hasta
    // ocupar toda la pantalla y los controles se esconden. Cualquier toque los devuelve.
    var canvasReady by remember(canvasUrl) { mutableStateOf(false) }
    var immersive by remember(canvasUrl) { mutableStateOf(false) }
    LaunchedEffect(canvasReady, isPlaying, panelOpen, lastTouchAt, dragging) {
        immersive = false
        if (canvasReady && isPlaying && !panelOpen && dragging == null) {
            delay(4000)
            immersive = true
        }
    }
    val immersiveF by animateFloatAsState(
        targetValue = if (immersive) 1f else 0f,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "canvasImmersive"
    )
    // Con el vídeo listo, el marco se estira un poco hacia abajo y el vídeo sigue, desenfocado, bajo los controles
    val officialCanvas = LocalOfficialCanvas.current
    val stretchF by animateFloatAsState(
        targetValue = if (canvasReady) 1f else 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "canvasStretch"
    )

    val fraction = if (duration > 0) (positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shownFraction = dragging ?: fraction
    val shownPos = (shownFraction * duration).toLong()
    val remaining = (duration - shownPos).coerceAtLeast(0L)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        // Cálculo de geometría de la carátula cuadrada 1:1 centrada con amplio aire visual
        val horizontalMarginPx = with(density) { 32.dp.toPx() }
        val topAreaStartPx = statusTopPx + with(density) { 46.dp.toPx() }
        val bottomReservedPx = if (bottomHeightPx > 0) {
            bottomHeightPx.toFloat() + with(density) { 24.dp.toPx() }
        } else {
            heightPx * 0.42f
        }
        val availableArtHeightPx = (heightPx - topAreaStartPx - bottomReservedPx).coerceAtLeast(160f)
        val squareSidePxDefault = min(widthPx - horizontalMarginPx * 2f, availableArtHeightPx)
        // Portada completa: cuadrada, de borde a borde y pegada arriba; se funde hacia abajo con el fondo
        val squareSidePx = if (fullCover) widthPx else squareSidePxDefault
        val squareLeftPx = if (fullCover) 0f else (widthPx - squareSidePx) / 2f
        // Más abajo que el centro exacto: antes la portada se veía pegada arriba, lejos del título
        // Portada completa: un poco más alta que ancha (la imagen se recorta por los lados, no se deforma)
        val coverHeightBase = if (fullCover) widthPx * 1.18f else squareSidePx
        val coverHeightPx = coverHeightBase * (1f + 0.14f * stretchF)
        val squareTopPx = if (fullCover) 0f else topAreaStartPx + ((availableArtHeightPx - squareSidePx) * 0.62f).coerceAtLeast(0f)

        // Hoja principal del reproductor
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = (1f - progress().coerceIn(0f, 1f)) * heightPx }
                .then(modifier)
                .background(Color(0xFF0E0E10))
                .pointerInput(Unit) {
                    // Cualquier toque (sin consumirlo) devuelve los botones y reinicia la cuenta atrás
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.changes.any { it.pressed }) {
                                val now = System.currentTimeMillis()
                                if (now - lastTouchAt > 400) lastTouchAt = now
                            }
                        }
                    }
                }
        ) {
            // 1) FONDO DINÁMICO AMBIENTAL: Capa base con blur intenso de la carátula
            val backdropRequest = remember(track.artworkUrl) { softBlurRequest(context, track.artwork(200), 10) }
            var lastBackdrop by remember { mutableStateOf<Painter?>(null) }
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = lastBackdrop,
                onSuccess = { lastBackdrop = it.painter },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (fullCover) 1f else 0.55f }
            )

            if (!fullCover) {
                // 2) MESH GRADIENT FLUIDO con colores dominantes extraídos de la carátula
                Box(
                    Modifier
                        .fillMaxSize()
                        .blur(64.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(animPrimary.copy(alpha = 0.85f), Color.Transparent),
                                center = Offset(widthPx * 0.22f, heightPx * 0.24f),
                                radius = widthPx * 0.95f
                            )
                        )
                        .background(
                            Brush.radialGradient(
                                colors = listOf(animSecondary.copy(alpha = 0.78f), Color.Transparent),
                                center = Offset(widthPx * 0.82f, heightPx * 0.52f),
                                radius = widthPx * 1.05f
                            )
                        )
                        .background(
                            Brush.verticalGradient(
                                0.0f to animPrimary.copy(alpha = 0.35f),
                                0.55f to animDeep.copy(alpha = 0.75f),
                                1.0f to animDeep.copy(alpha = 0.96f)
                            )
                        )
                )
            }

            // 1b) PORTADA BAJO LOS CONTROLES (Portada completa): se ve como el vídeo, nítida arriba y difuminándose hacia los
            // controles, pero con un desenfoque algo mayor (40 dp en vez de 26). La imagen se repite en espejo bajo la
            // portada, así la continuación empalma sin corte. Con el desenfoque apagado, o sin Android 13, queda el fondo
            // difuminado de arriba, como antes. Cuando el vídeo ya pinta, esta capa se desvanece y deja de dibujarse.
            val coverBlurOn = fullCover && videoBlur && supportsProgressiveBlur
            val coverUnderAlpha by animateFloatAsState(
                targetValue = if (canvasReady || panelOpen) 0f else 1f,
                animationSpec = tween(500),
                label = "coverUnder"
            )
            if (coverBlurOn && coverUnderAlpha > 0.01f) {
                val coverHdp = with(density) { coverHeightPx.toDp() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = coverUnderAlpha }
                        .progressiveBlur(
                            enabled = true,
                            startPx = coverHeightPx * 0.55f,
                            endPx = coverHeightPx,
                            radiusPx = with(density) { 40.dp.toPx() },
                            amount = { 1f - immersiveF }
                        )
                ) {
                    HiResArtwork(track, Modifier.fillMaxWidth().height(coverHdp))
                    HiResArtwork(
                        track,
                        Modifier
                            .offset(y = coverHdp)
                            .fillMaxWidth()
                            .height(coverHdp)
                            .graphicsLayer { scaleY = -1f }
                    )
                }
            }

            // 2b) VÍDEO ÚNICO: un solo reproductor y una sola vista, a pantalla completa por debajo de los controles.
            // Ya no hay un segundo vídeo desenfocado: la capa oscura de abajo (3) es la que hace legibles los controles.
            if (canvasUrl != null) {
                val videoAlpha by animateFloatAsState(
                    // Con la cola o la letra abiertas el vídeo no se ve (ni se decodifica): el fondo es la portada difuminada
                    targetValue = if (canvasReady && !panelOpen) 1f else 0f,
                    animationSpec = tween(500),
                    label = "canvasFade"
                )
                CanvasVideo(
                    url = canvasUrl,
                    playing = isPlaying && !panelOpen,
                    onReady = { canvasReady = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha }
                        // Un solo vídeo: nítido arriba y, por debajo, una copia reducida y desenfocada que se funde con él
                        .progressiveBlur(
                            enabled = videoBlur,
                            startPx = (squareTopPx + coverHeightPx) * 0.55f,
                            endPx = squareTopPx + coverHeightPx,
                            radiusPx = with(density) { 26.dp.toPx() },
                            // A pantalla completa (modo inmersivo, sin controles) el desenfoque se apaga y deja de costar
                            amount = { 1f - immersiveF }
                        )
                )
                DisposableEffect(canvasUrl) { onDispose { canvasReady = false } }
            }

            // 3) CAPA OSCURA SUTIL para garantizar contraste nítido del texto blanco
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (fullCover) {
                            // La portada sigue hasta abajo, desenfocada; solo se oscurece poco a poco para leer los controles
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.05f),
                                0.45f to Color.Black.copy(alpha = 0.22f),
                                1.0f to Color.Black.copy(alpha = 0.58f)
                            )
                        } else {
                            SolidColor(Color.Black.copy(alpha = 0.34f))
                        }
                    )
            )

            // Gesto horizontal sobre la zona de la carátula para cambiar de canción
            if (!panelOpen) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(with(density) { (squareTopPx + coverHeightPx + 16f).toDp() })
                        .pointerInput(Unit) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onDragEnd = {
                                    val w = size.width.toFloat()
                                    when {
                                        total < -w * 0.22f -> latestNext()
                                        total > w * 0.22f -> latestPrev()
                                    }
                                },
                                onDragCancel = { total = 0f },
                                onHorizontalDrag = { change, amount ->
                                    change.consume()
                                    total += amount
                                }
                            )
                        }
                )
            }

            // Cola de reproducción ("Continuar reproduciendo")
            AnimatedVisibility(
                visible = showQueue,
                enter = fadeIn(tween(260, delayMillis = 120)),
                exit = fadeOut(tween(160))
            ) {
                QueuePanel(
                    current = track,
                    artistColor = artistColor,
                    liked = liked,
                    queue = queue,
                    autoplayTracks = autoplayTracks,
                    shuffle = shuffle,
                    repeat = repeat,
                    autoplay = autoplay,
                    onShuffle = onShuffle,
                    onRepeat = onRepeat,
                    onAutoplay = onAutoplay,
                    onLike = onLike,
                    onPlayAt = onPlayQueueAt,
                    onPlayAutoplay = onPlayAutoplayAt,
                    onMove = onMoveQueue,
                    onRemove = onRemoveFromQueue,
                    showArtwork = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 40.dp)
                        .padding(bottom = with(density) { bottomHeightPx.toDp() })
                )
            }

            // Letra 
            AnimatedVisibility(
                visible = showLyrics,
                enter = fadeIn(tween(260, delayMillis = 120)),
                exit = fadeOut(tween(160))
            ) {
                LyricsPanel(
                    current = track,
                    lyrics = lyrics,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    onSeek = onSeek,
                    onRetry = onRetryLyrics,
                    fullScreen = hideF,
                    onSelectingChange = { lyricsSelecting = it },
                    translateTo = translateTo,
                    onPickLanguage = { languageSheet = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .blurBehindSheet(languageSheet)
                        .statusBarsPadding()
                        .padding(top = 40.dp)
                        // Con los botones escondidos la letra ocupa hasta abajo
                        .padding(bottom = with(density) { (bottomHeightPx * (1f - hideF)).toDp() })
                )
            }

            // 4) BLOQUE INFERIOR: Jerarquía tipográfica, barras 4dp->8dp, controles y barra inferior
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val h = maxOf(hideF, immersiveF)
                        alpha = 1f - h
                        translationY = h * 48.dp.toPx()
                    }
                    .blockTouches(controlsHidden || immersive)
                    .onGloballyPositioned { bottomHeightPx = it.size.height }
                    .navigationBarsPadding()
                    .padding(horizontal = 32.dp)
                    .padding(bottom = 22.dp)
            ) {
                AnimatedVisibility(
                    visible = !panelOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        // Línea de la letra que suena, sílaba a sílaba: una sola línea (si es larga se desplaza siguiendo la sílaba) con espacio fijo para que la portada no cambie de tamaño
                        LyricPreviewLine(
                            lyrics = lyrics,
                            positionMs = positionMs,
                            isPlaying = isPlaying,
                            modifier = Modifier.fillMaxWidth().height(22.dp),
                            translateTo = previewLanguage
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                androidx.compose.runtime.key(track.id) {
                                    Text(
                                        track.title,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.3).sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip,
                                        modifier = Modifier.basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1500,
                                            velocity = 40.dp
                                        )
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    track.artist,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = (-0.2).sp,
                                    color = artistColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PressableIcon(
                                onClick = onLike,
                                label = if (liked) tr("Quitar de favoritos", "Remove from favorites") else tr("Añadir a favoritos", "Add to favorites"),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    if (liked) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = if (liked) tr("Quitar de favoritos", "Remove from favorites") else tr("Añadir a favoritos", "Add to favorites"),
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            // La misma hoja de las tarjetas de la pantalla principal, sin las acciones de cola;
                            // ir al artista o al álbum cierra antes el reproductor para que se vea la pantalla
                            val baseActions = LocalTrackActions.current
                            val playerActions = remember(baseActions, onClose) {
                                TrackActions(
                                    openArtist = { name -> onClose(); baseActions.openArtist(name) },
                                    openAlbum = { t -> onClose(); baseActions.openAlbum(t) },
                                    toggleLike = baseActions.toggleLike,
                                    liked = baseActions.liked,
                                    // Desde aquí el vídeo oficial se pone como canvas (sin sonido, sincronizado con la música)
                                    openVideo = baseActions.toggleVideoCanvas,
                                    videoCanvasId = baseActions.videoCanvasId,
                                    videoAudio = baseActions.videoAudio,
                                    toggleVideoAudio = baseActions.toggleVideoAudio
                                )
                            }
                            CompositionLocalProvider(LocalTrackActions provides playerActions) {
                                TrackMenuButton(
                                    track = track,
                                    showQueueActions = false,
                                    showVideoAction = true,
                                    triggerSize = 32.dp,
                                    trigger = {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Filled.MoreHoriz,
                                                contentDescription = tr("Más opciones", "More options"),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                    }
                }

                // Barra de progreso gruesa y redondeada: 7dp en reposo, 11dp al tocar o arrastrar, sin thumb
                LumodSlider(
                    restHeight = 7.dp,
                    touchHeight = 11.dp,
                    fraction = shownFraction,
                    enabled = duration > 0 && !buffering,
                    onChange = { dragging = it },
                    onFinished = {
                        dragging?.let { onSeek((it * duration).toLong()) }
                        dragging = null
                    }
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LumodTimeLabel(formatTime(shownPos))
                    LumodTimeLabel("-" + formatTime(remaining))
                }

                Spacer(Modifier.height(28.dp))

                // Controles principales de reproducción
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PressableIcon(onClick = onPrevious, label = tr("Anterior", "Previous"), modifier = Modifier.size(64.dp)) {
                        Icon(
                            Icons.Filled.FastRewind,
                            contentDescription = tr("Anterior", "Previous"),
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                    PressableIcon(
                        onClick = onToggle,
                        enabled = !buffering,
                        label = if (isPlaying) tr("Pausar", "Pause") else tr("Reproducir", "Play"),
                        modifier = Modifier.size(78.dp)
                    ) {
                        if (buffering) {
                            CircularProgressIndicator(Modifier.size(34.dp), strokeWidth = 3.dp, color = Color.White)
                        } else {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) tr("Pausar", "Pause") else tr("Reproducir", "Play"),
                                tint = Color.White,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                    PressableIcon(onClick = onNext, label = tr("Siguiente", "Next"), modifier = Modifier.size(64.dp)) {
                        Icon(
                            Icons.Filled.FastForward,
                            contentDescription = tr("Siguiente", "Next"),
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Barra de volumen: 4dp en reposo, 8dp al tocar o arrastrar
                LumodVolumeBar()

                Spacer(Modifier.height(22.dp))

                // Fila inferior: Letra, conectar a una TV y Cola
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassToggleButton(
                        selected = showLyrics,
                        label = tr("Letra", "Lyrics"),
                        icon = QuoteBubble,
                        onClick = {
                            showLyrics = !showLyrics
                            if (showLyrics) showQueue = false
                        }
                    )
                    GlassToggleButton(
                        selected = false,
                        label = tr("Conectar a una TV", "Connect to a TV"),
                        icon = TvCastIcon,
                        onClick = { openCastSettings(context) }
                    )
                    GlassToggleButton(
                        selected = showQueue,
                        label = tr("Cola", "Queue"),
                        icon = QueueIcon,
                        onClick = {
                            showQueue = !showQueue
                            if (showQueue) showLyrics = false
                        }
                    )
                }
            }
        }

        // Carátula cuadrada (1:1) centrada con esquinas redondeadas de 14dp y sombra suave difuminada debajo
        FlyingCover(
            track = track,
            progress = progress,
            queueProgress = { queueP },
            playScale = { playScale },
            miniArt = miniArt,
            heightPx = heightPx,
            squareLeftPx = squareLeftPx,
            squareTopPx = squareTopPx,
            squareSidePx = squareSidePx,
            coverHeightPx = coverHeightPx,
            statusTopPx = statusTopPx,
            shadowColor = animPrimary,
            canvasActive = canvasReady && !panelOpen,
            fullCover = fullCover,
            widthPx = widthPx,
            immersive = { immersiveF }
        )

        // Título y artista sobre un velo suave cuando el video ocupa toda la pantalla
        if (immersiveF > 0.01f) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = immersiveF * progress().coerceIn(0f, 1f) }
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .navigationBarsPadding()
                    .padding(start = 28.dp, end = 28.dp, top = 56.dp, bottom = 28.dp)
            ) {
                // La línea de la letra baja junto con el título y el artista
                LyricPreviewLine(
                    lyrics = lyrics,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxWidth().height(26.dp),
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    translateTo = previewLanguage
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    track.title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    fontSize = 17.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Asa superior estilo iOS sheet
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    translationY = (1f - progress().coerceIn(0f, 1f)) * heightPx
                    alpha = 1f - immersiveF
                }
                .statusBarsPadding()
                .fillMaxWidth()
                .height(40.dp)
                .then(handleModifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = tr("Cerrar", "Close"),
                    role = Role.Button,
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(width = 36.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.38f))
            )
        }

        LanguageSheet(
            visible = languageSheet,
            selected = translateTo,
            onSelect = {
                translateTo = it
                com.lumodsound.app.data.LyricsTranslator.saveLanguage(context, it)
                languageSheet = false
            },
            onDismiss = { languageSheet = false }
        )
    }
}

/** Abre los ajustes del sistema para enviar la pantalla/audio a una TV (Chromecast, Smart TV…). */
private fun openCastSettings(context: Context) {
    val intents = listOf(
        android.content.Intent("android.settings.CAST_SETTINGS"),
        android.content.Intent(Settings.ACTION_WIRELESS_SETTINGS)
    )
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
}

/**
 * Botón de la fila inferior, solo el icono (sin fondo): blanco tenue en reposo y blanco pleno con un puntito debajo
 * cuando está activo. Rebota al pulsarlo y el color cambia con una animación suave.
 */
@Composable
private fun GlassToggleButton(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassBtnScale"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(220),
        label = "glassBtnTint"
    )
    val dot by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(220),
        label = "glassBtnDot"
    )
    Box(
        Modifier
            .size(54.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(4.dp)
                .graphicsLayer {
                    alpha = dot
                    scaleX = dot
                    scaleY = dot
                }
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

private class CoverFrame(val x: Float, val y: Float, val w: Int, val h: Int)

/**
 * Portada cuadrada (1:1) centrada con esquinas redondeadas (14dp) y sombra suave difuminada debajo.
 * Mantiene la transición fluida desde el mini-reproductor hasta el reproductor y hacia la cola.
 */
@Composable
private fun FlyingCover(
    track: Track,
    progress: () -> Float,
    queueProgress: () -> Float,
    playScale: () -> Float,
    miniArt: Rect?,
    heightPx: Float,
    squareLeftPx: Float,
    squareTopPx: Float,
    squareSidePx: Float,
    coverHeightPx: Float,
    statusTopPx: Int,
    shadowColor: Color,
    /** El vídeo ya pinta: el marco crece y su borde de abajo se difumina con el fondo, también sin "Portada completa". */
    canvasActive: Boolean,
    fullCover: Boolean,
    widthPx: Float,
    immersive: () -> Float
) {
    val density = LocalDensity.current
    val miniSize = with(density) { 42.dp.toPx() }
    val mini = miniArt ?: Rect(
        with(density) { 16.dp.toPx() },
        heightPx - with(density) { 140.dp.toPx() },
        with(density) { 16.dp.toPx() } + miniSize,
        heightPx - with(density) { 140.dp.toPx() } + miniSize
    )
    val smallSize = with(density) { 56.dp.toPx() }
    val smallX = with(density) { 24.dp.toPx() }
    val smallY = statusTopPx + with(density) { 48.dp.toPx() }

    val miniCornerPx = with(density) { 7.dp.toPx() }
    val mainCornerPx = if (fullCover) 0f else with(density) { 14.dp.toPx() }
    val queueCornerPx = with(density) { 8.dp.toPx() }

    val frame = {
        val p = progress().coerceIn(0f, 1f)
        val q = queueProgress().coerceIn(0f, 1f)
        val im = immersive().coerceIn(0f, 1f) * p // al cerrar el reproductor la carátula vuelve al mini aunque estuviera a pantalla completa
        CoverFrame(
            x = lerp(lerp(mini.left, lerp(squareLeftPx, smallX, q), p), 0f, im),
            y = lerp(lerp(mini.top, lerp(squareTopPx, smallY, q), p), 0f, im),
            w = lerp(lerp(mini.width, lerp(squareSidePx, smallSize, q), p), widthPx, im).roundToInt().coerceAtLeast(1),
            h = lerp(lerp(mini.height, lerp(coverHeightPx, smallSize, q), p), heightPx, im).roundToInt().coerceAtLeast(1)
        )
    }

    val pVal = progress().coerceIn(0f, 1f)
    val qVal = queueProgress().coerceIn(0f, 1f)
    val imVal = immersive().coerceIn(0f, 1f) * pVal
    val activeWeight = pVal * (1f - qVal) * (1f - imVal)
    val currentCorner = lerp(lerp(miniCornerPx, lerp(mainCornerPx, queueCornerPx, qVal), pVal), 0f, imVal)
    val currentShape = RoundedCornerShape(CornerSize(currentCorner))
    val currentScale = lerp(1f, playScale(), activeWeight)

    Box(
        Modifier
            .offset { frame().let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .layout { measurable, _ ->
                val f = frame()
                val placeable = measurable.measure(Constraints.fixed(f.w, f.h))
                layout(f.w, f.h) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                scaleX = currentScale
                scaleY = currentScale
            }
            .shadow(
                elevation = (if (fullCover || canvasActive) 0f else 26f * activeWeight).dp,
                shape = currentShape,
                ambientColor = Color.Black.copy(alpha = 0.72f),
                spotColor = shadowColor.copy(alpha = 0.55f)
            )
            .clip(currentShape)
            .then(
                if (!fullCover && !canvasActive) Modifier else Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // Máscara: la carátula se desvanece hacia abajo y deja ver el fondo desenfocado
                        val s = activeWeight
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black,
                                lerp(1f, 0.55f, s) to Color.Black,
                                lerp(1f, 0.80f, s) to Color.Black.copy(alpha = lerp(1f, 0.45f, s)),
                                1f to Color.Black.copy(alpha = 1f - s)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
    ) {
        // El vídeo ya no se pinta aquí (iría en un segundo reproductor): vive una sola vez en el fondo y la carátula
        // se desvanece para dejarlo ver cuando ya pinta cuadros.
        val artAlpha by animateFloatAsState(
            targetValue = if (canvasActive) 0f else 1f,
            animationSpec = tween(600),
            label = "artFade"
        )
        HiResArtwork(track, Modifier.fillMaxSize().graphicsLayer { alpha = artAlpha })
    }
}

@Composable
private fun HiResArtwork(track: Track, modifier: Modifier) {
    val context = LocalContext.current
    val thumb = track.artworkUrl
    val hi = track.artwork(1080)
    val standIn = remember(track.id) { cachedStandIn(context, track) }
    val thumbRequest = remember(thumb, standIn) {
        ImageRequest.Builder(context).data(thumb).size(Size.ORIGINAL).placeholderMemoryCacheKey(standIn).build()
    }
    val hiRequest = remember(hi) {
        ImageRequest.Builder(context).data(hi).size(Size.ORIGINAL).crossfade(300).build()
    }
    Box(modifier.background(Color(0xFF2C2C2E))) {
        if (thumb != null) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (hi != null && hi != thumb) {
            AsyncImage(
                model = hiRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PressableIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun LumodTimeLabel(text: String) {
    Text(
        text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = Color.White.copy(alpha = 0.85f),
        style = TextStyle(fontFeatureSettings = "tnum")
    )
}

/**
 * Barra de progreso y volumen:
 * - 4dp de alto en reposo sin thumb visible.
 * - Se engrosa suavemente a 8dp con animación fluida solo cuando el usuario la toca o arrastra.
 * - Blanco translúcido para el fondo y blanco puro para el progreso.
 */
@Composable
private fun LumodSlider(
    fraction: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    restHeight: Dp = 4.dp,
    touchHeight: Dp = 8.dp
) {
    var touching by remember { mutableStateOf(false) }
    val barHeight by animateDpAsState(
        targetValue = if (touching) touchHeight else restHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "sliderHeight"
    )
    val latestChange by rememberUpdatedState(onChange)
    val latestFinished by rememberUpdatedState(onFinished)

    Box(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = { offset ->
                        touching = true
                        latestChange((offset.x / size.width).coerceIn(0f, 1f))
                        tryAwaitRelease()
                        touching = false
                        latestFinished()
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        touching = true
                        latestChange((offset.x / size.width).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        touching = false
                        latestFinished()
                    },
                    onDragCancel = {
                        touching = false
                        latestFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestChange((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val a = if (enabled) 1f else 0.45f
        // Fondo blanco translúcido
        Box(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = (if (restHeight > 4.dp) 0.32f else 0.22f) * a))
        )
        // Progreso en blanco puro
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(barHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = (if (touching) 1.0f else 0.90f) * a))
        )
    }
}

@Composable
private fun LumodVolumeBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var level by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
    var changing by remember { mutableStateOf(false) }

    DisposableEffect(audio) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!changing) level = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.VolumeMute,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp)
        )
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            LumodSlider(
                fraction = level,
                enabled = true,
                onChange = { f ->
                    changing = true
                    level = f
                    try {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (f * max).roundToInt(), 0)
                    } catch (_: SecurityException) {
                    }
                },
                onFinished = { changing = false }
            )
        }
        Icon(
            Icons.Filled.VolumeUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp)
        )
    }
}

/** Extrae la paleta de colores dominantes de la carátula para alimentar el fondo ambiental fluido. */
@Composable
private fun rememberArtPalette(url: String?): ArtPaletteColors {
    val context = LocalContext.current
    var paletteColors by remember { mutableStateOf(ArtPaletteColors()) }
    LaunchedEffect(url) {
        val data = url ?: return@LaunchedEffect
        try {
            val request = ImageRequest.Builder(context)
                .data(data)
                .size(128)
                .allowHardware(false)
                .build()
            val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                ?: return@LaunchedEffect
            val bitmap = drawable.toBitmap()
            val extracted = withContext(Dispatchers.Default) {
                val p = Palette.from(bitmap).generate()
                val rawPrimary = p.getVibrantColor(p.getDominantColor(0xFF2C2C30.toInt()))
                val rawSecondary = p.getMutedColor(p.getDarkVibrantColor(rawPrimary))
                val rawDeep = p.getDarkMutedColor(rawSecondary)
                ArtPaletteColors(
                    primary = tuneAmbientColor(Color(rawPrimary), maxSat = 0.58f, minLight = 0.24f, maxLight = 0.42f),
                    secondary = tuneAmbientColor(Color(rawSecondary), maxSat = 0.50f, minLight = 0.18f, maxLight = 0.34f),
                    deep = tuneAmbientColor(Color(rawDeep), maxSat = 0.42f, minLight = 0.10f, maxLight = 0.20f)
                )
            }
            paletteColors = extracted
        } catch (_: Exception) {
        }
    }
    return paletteColors
}

/** Con los botones escondidos, se tragan los toques para que no se pulse nada invisible por error. */
private fun Modifier.blockTouches(enabled: Boolean): Modifier =
    if (!enabled) this else this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.forEach { it.consume() }
            }
        }
    }
