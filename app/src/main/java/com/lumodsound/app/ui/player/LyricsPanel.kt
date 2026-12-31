package com.lumodsound.app.ui.player

import com.lumodsound.app.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import com.lumodsound.app.R
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.LyricLine
import com.lumodsound.app.data.LyricsTranslator
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.rounded.Translate
import com.lumodsound.app.data.LyricWord
import com.lumodsound.app.data.LyricsState
import com.lumodsound.app.data.Track
import kotlinx.coroutines.delay

private val Muted = Color.White.copy(alpha = 0.65f)

// Inter en negrita, como en la captura: la versión Display para el texto grande (más apretada) y la normal para el pequeño
private val LyricFamily = FontFamily(Font(R.font.inter_display_bold, FontWeight.Bold))
private val LyricSmallFamily = FontFamily(Font(R.font.inter_bold, FontWeight.Bold))
private val LyricTracking = (-0.5).sp
// Sombra suave para que la línea sobre el título no se funda con las portadas claras
private val PreviewStyle = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 8f))

// Curvas suaves: arranque rápido y frenada larga
private val SoftScroll = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

// Tamaño de la letra sincronizada (pantalla de letras); la línea activa y las demás comparten tamaño
private val LyricFontSize = 36.sp
private val LyricLineHeight = 45.sp

/**
 * Pantalla de letras: cabecera con título y artista,
 * líneas grandes en negrita que se enfocan al sonar (las demás, más tenues y desenfocadas cuanto más lejos),
 * sílabas que se iluminan una a una cuando la letra viene sincronizada por palabra, y toque en una línea para saltar a ella.
 *
 * El hueco de 56 dp a la izquierda del título es donde aterriza la portada pequeña (la dibuja NowPlayingScreen).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsPanel(
    current: Track,
    lyrics: LyricsState,
    positionMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** 0..1: cuánto está en pantalla completa (botones escondidos); la letra se desvanece más abajo. */
    fullScreen: Float = 0f,
    artistColor: Color = Color.White.copy(alpha = 0.65f),
    /** Avisa cuando se entra o se sale del modo "compartir letra" (el reproductor mantiene los botones visibles). */
    onSelectingChange: (Boolean) -> Unit = {},
    /** Código del idioma de traducción; null = sin traducir. */
    translateTo: String? = null,
    onPickLanguage: () -> Unit = {}
) {
    val source = remember(lyrics) {
        when (lyrics) {
            is LyricsState.Synced -> lyrics.lines.map { it.text }
            is LyricsState.Plain -> lyrics.lines
            else -> emptyList()
        }
    }
    var translation by remember(source, translateTo) { mutableStateOf<List<String>?>(null) }
    val context = LocalContext.current
    LaunchedEffect(source, translateTo) {
        if (translateTo == null || source.isEmpty()) return@LaunchedEffect
        try {
            translation = LyricsTranslator.translate(source, translateTo)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, tr("No se pudo traducir la letra", "Couldn't translate the lyrics"), Toast.LENGTH_SHORT).show()
        }
    }

    // Posición suave: el reproductor informa 4 veces por segundo; entre medias se interpola para que las sílabas
    // se iluminen de forma continua. Solo la lee la línea activa, así que el resto de la pantalla no se redibuja.
    val smooth = rememberSmoothPosition(positionMs, isPlaying)

    // Modo "compartir letra": se tocan de 1 a 4 líneas y se convierten en una tarjeta de imagen
    val selected = remember { mutableStateListOf<Int>() }
    var selecting by remember { mutableStateOf(false) }
    var editorLines by remember { mutableStateOf<List<String>?>(null) }
    var limitHint by remember { mutableIntStateOf(0) }
    var showLimitHint by remember { mutableStateOf(false) }
    val shareable = lyrics is LyricsState.Synced || lyrics is LyricsState.Plain

    // Otra canción u otra letra: los índices elegidos ya no valen
    LaunchedEffect(current.id, lyrics) {
        selecting = false
        selected.clear()
        editorLines = null
    }
    LaunchedEffect(selecting) { onSelectingChange(selecting) }
    DisposableEffect(Unit) { onDispose { onSelectingChange(false) } }
    BackHandler(enabled = selecting) {
        selecting = false
        selected.clear()
    }
    LaunchedEffect(limitHint) {
        if (limitHint == 0) return@LaunchedEffect
        showLimitHint = true
        delay(1600)
        showLimitHint = false
    }

    val toggleLine: (Int) -> Unit = { i ->
        if (selected.contains(i)) {
            selected.remove(i)
        } else if (selected.size < MaxShareLines) {
            selected.add(i)
        } else {
            limitHint++
        }
    }
    // Pulsación larga: entra en el modo selección con esa línea ya marcada
    val startSelectionAt: (Int) -> Unit = { i ->
        if (!selecting) {
            selecting = true
            selected.clear()
            selected.add(i)
        } else {
            toggleLine(i)
        }
    }

    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(56.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    androidx.compose.runtime.key(current.id) {
                        Text(
                            current.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.basicMarquee(iterations = 1)
                        )
                    }
                    Text(
                        current.artist,
                        color = artistColor,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (shareable) {
                    IconButton(onClick = onPickLanguage) {
                        Icon(
                            Icons.Rounded.Translate,
                            contentDescription = tr("Traducir letra", "Translate lyrics"),
                            tint = if (translateTo != null) Color.White else Muted
                        )
                    }
                    IconButton(onClick = {
                        if (selecting) {
                            selecting = false
                            selected.clear()
                        } else {
                            selecting = true
                        }
                    }) {
                        Icon(
                            if (selecting) Icons.Rounded.Close else Icons.Outlined.Share,
                            contentDescription = if (selecting) tr("Cancelar selección", "Cancel selection") else tr("Compartir letra", "Share lyrics"),
                            tint = Color.White
                        )
                    }
                }
            }

            when (lyrics) {
                LyricsState.Loading -> CenterBox {
                    CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = Color.White)
                }
                is LyricsState.Synced -> SyncedLyrics(
                    lyrics.lines, smooth, onSeek, fullScreen,
                    selecting = selecting, selected = selected,
                    onToggle = toggleLine, onLongPress = startSelectionAt, translation = translation
                )
                is LyricsState.Plain -> PlainLyrics(
                    lyrics.lines, fullScreen,
                    selecting = selecting, selected = selected,
                    onToggle = toggleLine, onLongPress = startSelectionAt, translation = translation
                )
                LyricsState.Instrumental -> CenterMessage(tr("Instrumental ♪", "Instrumental ♪"), null)
                LyricsState.NotFound -> CenterMessage(tr("No hay letra para esta canción", "No lyrics for this song"), null)
                LyricsState.Error -> CenterMessage(tr("No se pudo cargar la letra", "Couldn't load the lyrics"), onRetry)
            }
        }

        // Botón flotante "Continuar (X/4)"
        if (selecting) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val pill = when {
                    showLimitHint -> tr("Máximo $MaxShareLines líneas", "Maximum $MaxShareLines lines")
                    selected.isEmpty() -> tr("Toca hasta $MaxShareLines líneas de la letra", "Tap up to $MaxShareLines lines of the lyrics")
                    else -> null
                }
                if (pill != null) {
                    Text(
                        pill,
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Button(
                    onClick = {
                        val picked = selected.sorted().mapNotNull { lyricLineText(lyrics, it) }
                        if (picked.isNotEmpty()) editorLines = picked
                    },
                    enabled = selected.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF121214),
                        disabledContainerColor = Color.White.copy(alpha = 0.25f),
                        disabledContentColor = Color.White.copy(alpha = 0.6f)
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)
                ) {
                    Text(tr("Continuar (${selected.size}/$MaxShareLines)", "Continue (${selected.size}/$MaxShareLines)"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        editorLines?.let { picked ->
            LyricShareDialog(track = current, lines = picked, onDismiss = { editorLines = null })
        }
    }
}

private fun lyricLineText(lyrics: LyricsState, index: Int): String? {
    val raw = when (lyrics) {
        is LyricsState.Synced -> lyrics.lines.getOrNull(index)?.text
        is LyricsState.Plain -> lyrics.lines.getOrNull(index)
        else -> null
    }
    return raw?.trim()?.takeIf { it.isNotEmpty() }
}

private class PosAnchor(var pos: Long, var atNanos: Long)

/**
 * Posición interpolada (ms), al ritmo de la pantalla, mientras suena. El reproductor informa unas 4 veces por
 * segundo; entre informes se avanza con el reloj de cuadros desde el último informe. Nunca retrocede por el
 * ruido entre informes (antes bajaba y subía en cada informe y las sílabas parpadeaban), y solo salta atrás si
 * de verdad se movió la canción hacia atrás.
 */
@Composable
internal fun rememberSmoothPosition(positionMs: Long, isPlaying: Boolean): State<Long> {
    val smooth = remember { mutableLongStateOf(positionMs) }
    val anchor = remember { PosAnchor(positionMs, System.nanoTime()) }
    SideEffect {
        if (anchor.pos != positionMs) {
            anchor.pos = positionMs
            anchor.atNanos = System.nanoTime()
        }
    }
    // En pausa (o al saltar con la canción parada) se muestra exactamente lo que informa el reproductor
    LaunchedEffect(positionMs, isPlaying) {
        if (!isPlaying) smooth.longValue = positionMs
    }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos { now ->
                val est = anchor.pos + ((now - anchor.atNanos) / 1_000_000L).coerceIn(0L, 600L)
                val cur = smooth.longValue
                smooth.longValue = when {
                    est >= cur -> est
                    cur - est > 400L -> est // se movió hacia atrás de verdad
                    else -> cur
                }
            }
        }
    }
    return smooth
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) { content() }
}

@Composable
private fun CenterMessage(text: String, onRetry: (() -> Unit)?) {
    CenterBox {
        Text(
            text,
            color = Muted,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.2f),
                    contentColor = Color.White
                )
            ) { Text(tr("Reintentar", "Retry")) }
        }
    }
}

/**
 * Letra sincronizada: todas las líneas del mismo tamaño y en negrita; la que suena en blanco pleno y las demás
 * más tenues y desenfocadas cuanto más lejos están (el desenfoque funciona en Android 12+).
 * El cambio de tamaño y de brillo se hace en la capa gráfica (sin volver a medir el texto): gasta poca batería.
 *
 * En modo selección (compartir letra) la letra deja de seguir a la canción: las líneas elegidas se ven con un fondo
 * translúcido redondeado y texto blanco pleno; las demás se atenúan.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    position: State<Long>,
    onSeek: (Long) -> Unit,
    fullScreen: Float,
    selecting: Boolean,
    selected: List<Int>,
    onToggle: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    translation: List<String>?
) {
    // La posición cambia varias veces por segundo, pero la línea activa solo cada pocos segundos
    val active by remember(lines) {
        derivedStateOf { lines.indexOfLast { it.timeMs <= position.value + 250 } }
    }
    val haptic = LocalHapticFeedback.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        val listState = rememberLazyListState()
        var userTouchedAt by remember { mutableLongStateOf(0L) }

        // Si el usuario desliza la letra, no se la quitamos de las manos durante unos segundos
        LaunchedEffect(listState) {
            listState.interactionSource.interactions.collect {
                if (it is DragInteraction) userTouchedAt = System.currentTimeMillis()
            }
        }
        // Dónde queda una línea cuando está "alineada" arriba; se aprende una vez para poder desplazar con una curva suave
        var restOffset by remember(lines) { mutableStateOf<Int?>(null) }
        LaunchedEffect(active, lines, selecting) {
            // Eligiendo líneas, la lista no se mueve sola
            if (selecting) return@LaunchedEffect
            if (System.currentTimeMillis() - userTouchedAt < 3500) return@LaunchedEffect
            val target = maxOf(active - 1, 0)
            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
            val rest = restOffset
            if (item != null && rest != null) {
                val delta = (item.offset - rest).toFloat()
                if (delta != 0f) listState.animateScrollBy(delta, tween(750, easing = SoftScroll))
            } else {
                listState.animateScrollToItem(target)
                withFrameNanos { }
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }?.let { restOffset = it.offset }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = h * 0.04f, bottom = h * 0.75f),
            modifier = Modifier
                .fillMaxSize()
                .fadeEdges(bottomFadeStart = 0.80f + 0.14f * fullScreen)
        ) {
            itemsIndexed(lines) { index, line ->
                val distance = kotlin.math.abs(index - active)
                val isSelected = selecting && index in selected
                val lineAlpha by animateFloatAsState(
                    when {
                        selecting -> if (isSelected) 1f else 0.35f
                        distance == 0 -> 1f
                        distance == 1 -> 0.55f
                        distance == 2 -> 0.42f
                        else -> 0.32f
                    },
                    tween(550, easing = FastOutSlowInEasing),
                    label = "lineAlpha"
                )
                val lineBlur by animateDpAsState(
                    when {
                        selecting -> 0.dp
                        distance == 0 -> 0.dp
                        distance == 1 -> 1.dp
                        distance == 2 -> 2.dp
                        else -> 3.dp
                    },
                    tween(550, easing = FastOutSlowInEasing),
                    label = "lineBlur"
                )
                val lineScale by animateFloatAsState(
                    if (selecting || distance == 0) 1f else 0.9f,
                    tween(550, easing = FastOutSlowInEasing),
                    label = "lineScale"
                )
                val selectionBg by animateColorAsState(
                    if (isSelected) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                    tween(200),
                    label = "selectionBg"
                )
                val blank = line.text.isBlank()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = lineAlpha
                            scaleX = lineScale
                            scaleY = lineScale
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .blur(lineBlur, BlurredEdgeTreatment.Unbounded)
                        .clip(RoundedCornerShape(16.dp))
                        .background(selectionBg)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (selecting) {
                                    if (!blank) onToggle(index)
                                } else {
                                    onSeek(line.timeMs)
                                }
                            },
                            onLongClick = {
                                if (!blank) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPress(index)
                                }
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (!selecting && distance == 0 && line.words.isNotEmpty()) {
                        WordSyncedText(line.words, position)
                    } else {
                        Text(
                            text = line.text.ifBlank { "♪" },
                            fontSize = LyricFontSize,
                            lineHeight = LyricLineHeight,
                            fontWeight = FontWeight.Bold,
                            fontFamily = LyricFamily,
                            letterSpacing = LyricTracking,
                            color = Color.White
                        )
                    }
                    val translated = translation?.getOrNull(index)
                    if (!translated.isNullOrBlank()) {
                        TranslatedLine(
                            translated, line, position,
                            animate = !selecting && distance == 0
                        )
                    }
                }
            }
        }
    }
}

/**
 * Traducción bajo cada línea. Si la letra viene por sílaba, se ilumina renglón a renglón al ritmo de lo cantado;
 * si solo viene por línea, se enciende entera cuando suena su línea.
 */
@Composable
private fun TranslatedLine(text: String, line: LyricLine, position: State<Long>, animate: Boolean) {
    val bySyllable = animate && line.words.isNotEmpty()
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        fontSize = 22.sp,
        lineHeight = 29.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = LyricFamily,
        color = Color.White.copy(alpha = if (bySyllable) 0.35f else 0.7f),
        onTextLayout = { layout = it },
        modifier = Modifier.padding(top = 6.dp).drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            if (!bySyllable) return@drawWithContent
            var left = sungFraction(line.words, position.value + 250L) *
                (0 until l.lineCount).sumOf { (l.getLineRight(it) - l.getLineLeft(it)).toDouble() }.toFloat()
            for (i in 0 until l.lineCount) {
                if (left <= 0f) break
                val width = l.getLineRight(i) - l.getLineLeft(i)
                clipRect(0f, l.getLineTop(i), l.getLineLeft(i) + minOf(left, width), l.getLineBottom(i)) {
                    drawText(l, color = Color.White.copy(alpha = 0.9f))
                }
                left -= width
            }
        }
    )
}

/** 0..1: qué parte de la línea original ya se ha cantado, contando letras y sílabas. */
private fun sungFraction(words: List<LyricWord>, pos: Long): Float {
    val total = words.sumOf { it.text.length }
    if (total == 0) return 0f
    var done = 0f
    for (w in words) {
        val f = ((pos - w.beginMs).toFloat() / (w.endMs - w.beginMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        done += w.text.length * f
    }
    return done / total
}

/** La traducción en lugar del original, repartida entre los tiempos de sus sílabas para que avance igual. */
private fun retime(line: LyricLine, translated: String): LyricLine {
    val total = line.words.sumOf { it.text.length }
    if (total == 0) return LyricLine(line.timeMs, translated)
    var sung = 0
    var from = 0
    val words = line.words.mapNotNull { w ->
        sung += w.text.length
        val to = (translated.length.toLong() * sung / total).toInt()
        val part = translated.substring(from, to)
        from = to
        if (part.isEmpty()) null else LyricWord(w.beginMs, w.endMs, part)
    }
    return LyricLine(line.timeMs, translated, words)
}

private class Head(val line: Int, val x: Float, val frac: Float)

/** Dónde empieza y acaba cada sílaba dentro del texto completo de la línea. */
private fun syllableRanges(words: List<LyricWord>): List<Pair<Int, Int>> {
    var o = 0
    return words.map { w ->
        val start = o
        o += w.text.length
        start to o
    }
}

/** Cabezal de lectura: en qué línea de texto y en qué x (píxeles) va lo que suena ahora. */
private fun headAt(l: TextLayoutResult, words: List<LyricWord>, ranges: List<Pair<Int, Int>>, pos: Long): Head? {
    val last = l.layoutInput.text.length - 1
    if (last < 0 || words.isEmpty()) return null
    val i = words.indexOfLast { it.beginMs <= pos }
    if (i < 0) return null
    val w = words[i]
    val frac = ((pos - w.beginMs).toFloat() / (w.endMs - w.beginMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    val (from, to) = ranges[i]
    val s = from.coerceIn(0, last)
    val e = (to - 1).coerceIn(0, last)
    val line = l.getLineForOffset(s)
    val left = l.getBoundingBox(s).left
    val right = if (l.getLineForOffset(e) == line) l.getBoundingBox(e).right else l.getLineRight(line)
    return Head(line, left + (right - left) * frac, frac)
}

/**
 * Dibuja el texto iluminado hasta el cabezal: las líneas de arriba, enteras; la línea del cabezal, con un borde
 * suave (degradado) que avanza dentro de la sílaba. Es dibujo puro: no vuelve a medir ni a componer el texto.
 */
private fun DrawScope.drawWipe(l: TextLayoutResult, head: Head, color: Color) {
    val top = l.getLineTop(head.line)
    val bottom = l.getLineBottom(head.line)
    if (head.line > 0) {
        clipRect(0f, 0f, size.width, top) { drawText(l, color = color) }
    }
    val lineLeft = l.getLineLeft(head.line)
    val lineRight = l.getLineRight(head.line)
    val width = lineRight - lineLeft
    if (width <= 0f) return
    // El borde suave se cierra según avanza la sílaba, para que no ilumine la siguiente antes de tiempo
    val feather = (bottom - top) * 0.55f * (1f - head.frac) + 1f
    val a = ((head.x - lineLeft) / width).coerceIn(0f, 1f)
    val b = ((head.x + feather - lineLeft) / width).coerceIn(a, 1f)
    clipRect(0f, top, size.width, bottom) {
        drawText(
            l,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to color,
                    a to color,
                    b to color.copy(alpha = 0f),
                    1f to color.copy(alpha = 0f)
                ),
                startX = lineLeft,
                endX = lineRight
            )
        )
    }
}

/**
 * Texto con sincronía por sílaba: el texto tenue se dibuja una sola vez y la parte ya cantada se pinta encima con
 * un barrido suave. La posición se lee solo al dibujar, así que el texto no se vuelve a componer ni a medir en
 * cada cuadro (antes se rehacía entero unas 20 veces por segundo y se notaba el parpadeo).
 */
@Composable
private fun SyllableText(
    words: List<LyricWord>,
    position: State<Long>,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    singleLine: Boolean = false,
    onLayout: (TextLayoutResult) -> Unit = {}
) {
    val text = remember(words) { buildAnnotatedString { for (w in words) append(w.text) } }
    val ranges = remember(words) { syllableRanges(words) }
    var layout by remember(words) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Bold,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        color = Color.White.copy(alpha = if (singleLine) 0.80f else 0.40f),
        style = if (singleLine) PreviewStyle else TextStyle.Default,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        softWrap = !singleLine,
        onTextLayout = {
            layout = it
            onLayout(it)
        },
        modifier = modifier.drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            val head = headAt(l, words, ranges, position.value + 250L) ?: return@drawWithContent
            drawWipe(l, head, Color.White)
        }
    )
}

@Composable
private fun WordSyncedText(words: List<LyricWord>, position: State<Long>) {
    SyllableText(
        words = words,
        position = position,
        fontSize = LyricFontSize,
        lineHeight = LyricLineHeight,
        fontFamily = LyricFamily,
        letterSpacing = LyricTracking
    )
}

/**
 * Línea de la letra que suena, sobre el título del reproductor grande. Una sola línea: si no cabe, se desplaza
 * siguiendo la sílaba que suena (se queda quieta al principio y empieza a moverse cuando lo cantado pasa del 60 % del
 * ancho). Con sincronía por sílaba ilumina cada sílaba; con sincronía por línea sigue el avance de la línea.
 * Sin letra sincronizada no muestra nada.
 */
@Composable
fun LyricPreviewLine(
    lyrics: LyricsState,
    positionMs: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp,
    lineHeight: TextUnit = 19.sp,
    translateTo: String? = null
) {
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        val lines = (lyrics as? LyricsState.Synced)?.lines ?: return@Box
        val translated by produceState<List<String>?>(null, lines, translateTo) {
            value = null
            if (translateTo != null) {
                value = try {
                    LyricsTranslator.translate(lines.map { it.text }, translateTo)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null // se deja la letra original
                }
            }
        }
        val smooth = rememberSmoothPosition(positionMs, isPlaying)
        val active by remember(lines) {
            derivedStateOf { lines.indexOfLast { it.timeMs <= smooth.value + 250 } }
        }
        val line = lines.getOrNull(active) ?: return@Box
        val display = translated?.getOrNull(active)?.takeIf { it.isNotBlank() }?.let { retime(line, it) } ?: line
        AnimatedContent(
            targetState = display,
            transitionSpec = { fadeIn(tween(420, delayMillis = 60)) togetherWith fadeOut(tween(260)) },
            label = "lyricPreview"
        ) { shown ->
            val next = lines.firstOrNull { it.timeMs > shown.timeMs }?.timeMs
            FollowingLine(shown, next, smooth, fontSize, lineHeight)
        }
    }
}

@Composable
private fun FollowingLine(
    line: LyricLine,
    nextTimeMs: Long?,
    position: State<Long>,
    fontSize: TextUnit,
    lineHeight: TextUnit
) {
    val scroll = rememberScrollState()
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    var viewportW by remember(line) { mutableIntStateOf(0) }
    val ranges = remember(line) { syllableRanges(line.words) }

    // Cabezal de lectura: la posición (en píxeles) de lo que se está cantando; la línea se desplaza para mantenerlo a la vista
    LaunchedEffect(line) {
        snapshotFlow { position.value + 250L }.collect { pos ->
            val l = layout ?: return@collect
            val head = if (line.words.isNotEmpty()) {
                headAt(l, line.words, ranges, pos)?.x ?: 0f
            } else {
                val end = nextTimeMs ?: (line.timeMs + 5_000L)
                val frac = ((pos - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                l.getLineRight(0) * frac
            }
            val target = (head - viewportW * 0.6f).coerceIn(0f, scroll.maxValue.toFloat())
            scroll.scrollTo(target.toInt())
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { viewportW = it.width }
            .clipToBounds()
    ) {
        if (line.words.isNotEmpty()) {
            SyllableText(
                words = line.words,
                position = position,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontFamily = LyricSmallFamily,
                singleLine = true,
                onLayout = { layout = it },
                modifier = Modifier.horizontalScroll(scroll, enabled = false)
            )
        } else {
            Text(
                text = line.text.ifBlank { "♪" },
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.Bold,
                fontFamily = LyricSmallFamily,
                color = Color.White,
                style = PreviewStyle,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { layout = it },
                modifier = Modifier.horizontalScroll(scroll, enabled = false)
            )
        }
    }
}

/** Letra sin tiempos (no hay versión sincronizada para esta canción). También se puede elegir para compartir. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlainLyrics(
    lines: List<String>,
    fullScreen: Float,
    selecting: Boolean,
    selected: List<Int>,
    onToggle: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    translation: List<String>?
) {
    val haptic = LocalHapticFeedback.current
    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
        modifier = Modifier
            .fillMaxSize()
            .fadeEdges(bottomFadeStart = 0.80f + 0.14f * fullScreen)
    ) {
        item {
            Text(
                tr("Letra sin sincronizar", "Unsynced lyrics"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Muted,
                modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
            )
        }
        itemsIndexed(lines) { index, line ->
            val isSelected = selecting && index in selected
            val itemAlpha by animateFloatAsState(
                if (selecting && !isSelected) 0.35f else 1f,
                tween(250),
                label = "plainAlpha"
            )
            val selectionBg by animateColorAsState(
                if (isSelected) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                tween(200),
                label = "plainSelectionBg"
            )
            val translated = translation?.getOrNull(index)
            Text(
                if (translated.isNullOrBlank()) line else "$line\n$translated",
                fontSize = 22.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = LyricFamily,
                letterSpacing = LyricTracking,
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = itemAlpha }
                    .clip(RoundedCornerShape(16.dp))
                    .background(selectionBg)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (selecting) onToggle(index) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress(index)
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

/** Desvanece arriba y abajo para que las líneas "entren y salgan" suavemente. */
private fun Modifier.fadeEdges(bottomFadeStart: Float = 0.80f): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.10f to Color.Black,
                    bottomFadeStart to Color.Black,
                    1f to Color.Transparent
                ),
                blendMode = BlendMode.DstIn
            )
        }
