package com.lumodsound.app.ui.player

import com.lumodsound.app.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.lumodsound.app.QueueState
import com.lumodsound.app.RepeatMode
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.Artwork
import kotlin.math.roundToInt

private val RowHeight = 64.dp
private val RemoveRed = Color(0xFFFF3B30)

private class QueueItem(val key: String, val abs: Int, val track: Track)

private fun List<Track>.toItems(prefix: String, offset: Int): List<QueueItem> {
    val seen = HashMap<String, Int>()
    return mapIndexed { i, t ->
        val n = seen.getOrDefault(t.id, 0)
        seen[t.id] = n + 1
        QueueItem("$prefix${t.id}#$n", offset + i, t)
    }
}

/**
 * Cola:
 * - Botones superiores (Aleatorio, Repetir, Autoplay) con esquinas de 10dp, blanco al 12% inactivos
 *   y blanco sólido con icono oscuro activos.
 * - Líneas divisoras ultradelgadas (0.5dp, blanco al 10%) alineadas debajo del texto del título.
 */
@Composable
fun QueuePanel(
    current: Track,
    artistColor: Color,
    liked: Boolean,
    queue: QueueState,
    autoplayTracks: List<Track>,
    shuffle: Boolean,
    repeat: RepeatMode,
    autoplay: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onAutoplay: () -> Unit,
    onLike: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onPlayAutoplay: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showArtwork: Boolean = true
) {
    val firstAbs = (queue.index + 1).coerceAtLeast(0)
    val lastAbs = queue.tracks.size - 1
    val upcoming = remember(queue) { queue.tracks.drop(firstAbs).toItems("q:", firstAbs) }
    val suggestions = remember(autoplayTracks) { autoplayTracks.toItems("a:", 0) }

    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }

    Column(modifier) {
        // Canción actual
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showArtwork) {
                Artwork(current.artwork(200), Modifier.size(56.dp), RoundedCornerShape(8.dp))
            } else {
                Spacer(Modifier.size(56.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    current.title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    current.artist,
                    color = artistColor,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier.size(38.dp).clickable(onClick = onLike),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (liked) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = if (liked) tr("Quitar de favoritos", "Remove from favorites") else tr("Añadir a favoritos", "Add to favorites"),
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .size(32.dp)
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

        // Botones de modo: esquinas 10dp, blanco 12% inactivo, blanco sólido con icono oscuro activo
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModePill(
                active = shuffle,
                icon = Icons.Filled.Shuffle,
                description = if (shuffle) tr("Aleatorio activado", "Shuffle on") else tr("Aleatorio desactivado", "Shuffle off"),
                onClick = onShuffle,
                modifier = Modifier.weight(1f)
            )
            ModePill(
                active = repeat != RepeatMode.OFF,
                icon = if (repeat == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                description = when (repeat) {
                    RepeatMode.OFF -> tr("Repetir desactivado", "Repeat off")
                    RepeatMode.ALL -> tr("Repetir toda la cola", "Repeat queue")
                    RepeatMode.ONE -> tr("Repetir esta canción", "Repeat this song")
                },
                onClick = onRepeat,
                modifier = Modifier.weight(1f)
            )
            ModePill(
                active = autoplay,
                icon = Icons.Filled.AllInclusive,
                description = if (autoplay) tr("Reproducción automática activada", "Autoplay on") else tr("Reproducción automática desactivada", "Autoplay off"),
                onClick = onAutoplay,
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item(key = "hdr-up") { SectionTitle(tr("Continuar reproduciendo", "Continue playing"), null) }
            if (upcoming.isEmpty()) {
                item(key = "empty") {
                    Text(
                        tr("No hay más canciones en la cola", "No more songs in the queue"),
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
            }
            itemsIndexed(upcoming, key = { _, item -> item.key }) { index, item ->
                val dragging = dragKey == item.key
                QueueRow(
                    track = item.track,
                    dragging = dragging,
                    dragOffset = if (dragging) dragOffset else 0f,
                    editable = true,
                    showDivider = index < upcoming.lastIndex,
                    onClick = { onPlayAt(item.abs) },
                    onRemove = { onRemove(item.abs) },
                    onHandleDragStart = {
                        dragKey = item.key
                        dragOffset = 0f
                    },
                    onHandleDrag = { dy ->
                        dragOffset += dy
                        val steps = (dragOffset / rowPx).roundToInt()
                        if (steps != 0) {
                            val target = (item.abs + steps).coerceIn(firstAbs, lastAbs)
                            val moved = target - item.abs
                            if (moved != 0) onMove(item.abs, target)
                            dragOffset -= (if (moved != 0) moved else steps) * rowPx
                        }
                    },
                    onHandleDragEnd = {
                        dragKey = null
                        dragOffset = 0f
                    },
                    modifier = if (dragging) Modifier else Modifier.animateRow(this)
                )
            }
            if (autoplay) {
                item(key = "hdr-auto") {
                    SectionTitle(
                        tr("Reproducción automática", "Autoplay"),
                        if (suggestions.isEmpty()) tr("Buscando música parecida…", "Finding similar music…")
                        else tr("Seguirá con música parecida cuando termine la cola", "Similar music will keep playing when the queue ends")
                    )
                }
                itemsIndexed(suggestions, key = { _, item -> item.key }) { index, item ->
                    QueueRow(
                        track = item.track,
                        dragging = false,
                        dragOffset = 0f,
                        editable = false,
                        showDivider = index < suggestions.lastIndex,
                        onClick = { onPlayAutoplay(item.abs) },
                        onRemove = {},
                        onHandleDragStart = {},
                        onHandleDrag = {},
                        onHandleDragEnd = {},
                        modifier = Modifier.animateRow(this)
                    )
                }
            }
            item(key = "end-space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun Modifier.animateRow(scope: androidx.compose.foundation.lazy.LazyItemScope): Modifier =
    with(scope) { this@animateRow.animateItem() }

@Composable
private fun SectionTitle(title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.25).sp
        )
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.60f), fontSize = 13.sp)
        }
    }
}

@Composable
private fun ModePill(
    active: Boolean,
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (active) Color(0xFF141416) else Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun QueueRow(
    track: Track,
    dragging: Boolean,
    dragOffset: Float,
    editable: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onHandleDragStart: () -> Unit,
    onHandleDrag: (Float) -> Unit,
    onHandleDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var swipe by remember { mutableFloatStateOf(0f) }
    var swiping by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(
        targetValue = if (swiping) swipe else 0f,
        animationSpec = if (swiping) snap() else spring(),
        label = "swipe"
    )
    val latestRemove by rememberUpdatedState(onRemove)
    val latestStart by rememberUpdatedState(onHandleDragStart)
    val latestDrag by rememberUpdatedState(onHandleDrag)
    val latestEnd by rememberUpdatedState(onHandleDragEnd)

    Box(
        modifier
            .fillMaxWidth()
            .height(RowHeight)
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = dragOffset }
            .then(if (dragging) Modifier.shadow(12.dp, RoundedCornerShape(10.dp)) else Modifier)
            .background(if (dragging) Color(0xFF3A3A3C) else Color.Transparent)
    ) {
        if (editable && shown < 0f) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(with(density) { (-shown).toDp() })
                    .fillMaxHeight()
                    .background(RemoveRed),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    tr("Quitar", "Remove"),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(end = 20.dp)
                )
            }
        }
        Row(
            Modifier
                .matchParentSize()
                .offset { IntOffset(shown.roundToInt(), 0) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(editable) {
                        if (!editable) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { swiping = true },
                            onDragEnd = {
                                val remove = swipe < -size.width * 0.35f
                                swiping = false
                                swipe = 0f
                                if (remove) latestRemove()
                            },
                            onDragCancel = {
                                swiping = false
                                swipe = 0f
                            },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                swipe = (swipe + amount).coerceIn(-size.width.toFloat(), 0f)
                            }
                        )
                    }
                    .clickable(onClick = onClick)
                    .padding(start = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(track.artwork(200), Modifier.size(48.dp), RoundedCornerShape(6.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(
                        track.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        track.artist,
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (editable) {
                Box(
                    Modifier
                        .size(width = 56.dp, height = RowHeight)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { latestStart() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    latestDrag(amount.y)
                                },
                                onDragEnd = { latestEnd() },
                                onDragCancel = { latestEnd() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Menu,
                        contentDescription = tr("Reordenar", "Reorder"),
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Spacer(Modifier.width(24.dp))
            }
        }

        // Línea divisora ultradelgada (0.5dp, blanco al 10%) empezando debajo del texto del título (24 + 48 + 14 = 86dp)
        if (showDivider && !dragging) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 86.dp, end = 24.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.10f)
            )
        }
    }
}
