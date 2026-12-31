package com.lumodsound.app.ui.library

import com.lumodsound.app.tr
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Storage
import kotlinx.coroutines.delay
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.blurBehindSheet
import com.lumodsound.app.ui.components.TrackSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.LibraryCategory
import com.lumodsound.app.data.LibraryEntry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.data.Downloads
import com.lumodsound.app.data.LibraryStore
import com.lumodsound.app.data.Track
import com.lumodsound.app.data.isAlbum
import com.lumodsound.app.ui.components.Artwork
import com.lumodsound.app.ui.components.TrackMenuButton
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed

private val ChevronGray = Color(0xFF5A5A5E)
private val SecondaryGray = Color(0xFF8E8E93)

private fun LibraryCategory.icon(): ImageVector = when (this) {
    LibraryCategory.Playlists -> Icons.AutoMirrored.Outlined.QueueMusic
    LibraryCategory.Artists -> Icons.Outlined.Mic
    LibraryCategory.Albums -> Icons.Outlined.Album
    LibraryCategory.Songs -> Icons.Outlined.MusicNote
    LibraryCategory.Local -> Icons.Outlined.PhoneAndroid
    LibraryCategory.Videos -> Icons.Outlined.Videocam
    LibraryCategory.Downloads -> Icons.Outlined.Download
    LibraryCategory.Cache -> Icons.Outlined.Storage
}

/**
 * Pestaña Biblioteca : título grande con "Editar", menú de categorías y, debajo, la cuadrícula
 * de lo agregado recientemente. Mantener pulsada una tarjeta abre el menú de acciones.
 */
@Composable
fun LibraryScreen(
    recent: List<Track>,
    onOpenCategory: (LibraryCategory) -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onTrackLongPress: (Track) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val entries = remember { mutableStateListOf<LibraryEntry>().apply { addAll(LibraryStore.loadEntries(context)) } }
    var editing by remember { mutableStateOf(false) }
    val shown = if (editing) entries.toList() else entries.filter { it.enabled }
    val gridRows = remember(recent) { recent.take(20).chunked(2) }

    fun persist() = LibraryStore.saveEntries(context, entries.toList())

    // Las entradas escalonadas suenan solo al abrir la pestaña, no cada vez que se vuelve a bajar la lista
    var introDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1000)
        introDone = true
    }

    LazyColumn(
        // Con el menú de acciones abierto, la Biblioteca se desenfoca detrás (como el resto de la app)
        modifier = Modifier.fillMaxSize().blurBehindSheet(TrackSheetState.open),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            // El mini reproductor ya está dentro de contentPadding; el resto es aire para que no tape lo último
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item(key = "header") {
            Row(
                Modifier.intro(introDone, 0).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Biblioteca", "Library"),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editing = !editing }
                ) {
                    Crossfade(targetState = editing, animationSpec = tween(180), label = "editButton") { isEditing ->
                        Text(
                            if (isEditing) "OK" else tr("Editar", "Edit"),
                            fontSize = 17.sp,
                            fontWeight = if (isEditing) FontWeight.SemiBold else FontWeight.Normal,
                            color = AccentRed,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        item(key = "top-gap") { Spacer(Modifier.height(8.dp)) }

        itemsIndexed(shown, key = { _, e -> e.category.name }) { index, entry ->
            CategoryRow(
                modifier = Modifier.animateItem().intro(introDone, 70 + index * 45),
                entry = entry,
                editing = editing,
                showSeparator = index < shown.lastIndex,
                canMoveUp = index > 0,
                canMoveDown = index < shown.lastIndex,
                onClick = { onOpenCategory(entry.category) },
                onToggle = {
                    val i = entries.indexOfFirst { it.category == entry.category }
                    if (i >= 0) {
                        entries[i] = entries[i].copy(enabled = !entries[i].enabled)
                        persist()
                    }
                },
                onUp = {
                    if (index > 0) {
                        val moved = entries.removeAt(index)
                        entries.add(index - 1, moved)
                        persist()
                    }
                },
                onDown = {
                    if (index < entries.lastIndex) {
                        val moved = entries.removeAt(index)
                        entries.add(index + 1, moved)
                        persist()
                    }
                }
            )
        }

        item(key = "recent-title") {
            Text(
                tr("Agregado recientemente", "Recently added"),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.intro(introDone, 330).padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp)
            )
        }

        if (recent.isEmpty()) {
            item(key = "recent-empty") {
                Text(
                    tr("Aún no has agregado nada. Usa “Agregar a Favoritos” en el menú de los tres puntitos de una canción y aparecerá aquí.", "You haven't added anything yet. Use “Add to Favorites” in a song's three-dot menu and it will appear here."),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = SecondaryGray,
                    modifier = Modifier.intro(introDone, 380).padding(horizontal = 16.dp)
                )
            }
        } else {
            itemsIndexed(gridRows, key = { _, row -> row.first().id }) { rowIndex, row ->
                Row(
                    Modifier
                        .animateItem()
                        .intro(introDone, 380 + rowIndex * 60)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    row.forEach { track ->
                        RecentCard(
                            track = track,
                            onClick = { onTrackClick(track, listOf(track)) },
                            onLongClick = { onTrackLongPress(track) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// ───────────────────────────── Menú de categorías ─────────────────────────────

@Composable
private fun CategoryRow(
    modifier: Modifier = Modifier,
    entry: LibraryEntry,
    editing: Boolean,
    showSeparator: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        if (pressed && !editing) ink.copy(alpha = 0.08f) else Color.Transparent,
        tween(120),
        label = "rowPress"
    )
    // El separador empieza justo donde empieza el texto (margen 16 + icono 24 + hueco 16), nunca bajo el icono
    val separatorStart by animateDpAsState(
        16.dp + 24.dp + 16.dp + if (editing) 36.dp else 0.dp,
        spring(0.8f, Spring.StiffnessMediumLow),
        label = "separatorStart"
    )
    val rowAlpha by animateFloatAsState(if (editing && !entry.enabled) 0.45f else 1f, tween(200), label = "rowAlpha")
    val pressScale by animateFloatAsState(
        if (pressed && !editing) 0.98f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "rowScale"
    )

    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .background(highlight)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .then(
                    if (editing) Modifier
                    else Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                )
                .padding(horizontal = 16.dp)
                .alpha(rowAlpha),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // El círculo de ocultar/mostrar se desliza al entrar y salir del modo editar
            AnimatedVisibility(
                visible = editing,
                enter = expandHorizontally(spring(0.8f, Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
                exit = shrinkHorizontally(tween(200)) + fadeOut(tween(140))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .then(
                            if (entry.enabled) Modifier.background(AccentRed)
                            else Modifier.border(1.5.dp, ink.copy(alpha = 0.3f), CircleShape)
                        )
                        .clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center
                ) {
                    if (entry.enabled) {
                        Icon(Icons.Rounded.Check, contentDescription = tr("Ocultar", "Hide"), tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                }
            }
            Icon(entry.category.icon(), contentDescription = null, tint = AccentRed, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Text(
                entry.category.label,
                fontSize = 19.sp,
                fontWeight = FontWeight.Normal,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Crossfade(targetState = editing, animationSpec = tween(200), label = "rowTrailing") { isEditing ->
                if (isEditing) {
                    Row {
                        MoveButton(Icons.Rounded.KeyboardArrowUp, tr("Subir", "Move up"), canMoveUp, onUp)
                        MoveButton(Icons.Rounded.KeyboardArrowDown, tr("Bajar", "Move down"), canMoveDown, onDown)
                    }
                } else {
                    Chevron()
                }
            }
        }
        if (showSeparator) {
            Box(
                Modifier
                    .padding(start = separatorStart)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(ink.copy(alpha = 0.12f))
            )
        }
    }
}

@Composable
private fun MoveButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.25f)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = SecondaryGray, modifier = Modifier.size(26.dp))
    }
}

/** Flecha hacia la derecha de 16 dp, dibujada con un trazo fino. */
@Composable
private fun Chevron() {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.3f, h * 0.08f)
            lineTo(w * 0.72f, h * 0.5f)
            lineTo(w * 0.3f, h * 0.92f)
        }
        drawPath(
            path,
            color = ChevronGray,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

// ───────────────────────────── Cuadrícula "Agregado recientemente" ─────────────────────────────

@Composable
private fun RecentCard(
    track: Track,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.tapAndHold(onClick, onLongClick)) {
        Artwork(
            url = track.artwork(500),
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(10.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            track.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            track.artist,
            fontSize = 13.sp,
            color = SecondaryGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Toque normal con rebote y pulsación larga con vibración suave. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.tapAndHold(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "cardPress"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            }
        )
}

// ───────────────────────────── Pantalla de una categoría ─────────────────────────────

/** Lista de lo guardado en una categoría (se abre desde el menú de la Biblioteca). */
@Composable
fun LibraryCategoryScreen(
    category: LibraryCategory,
    saved: List<Track>,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onArtist: (String) -> Unit,
    onLongPress: (Track) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val downloadStates by Downloads.states.collectAsStateWithLifecycle()
    val items = remember(category, saved, downloadStates) {
        when (category) {
            LibraryCategory.Songs -> saved.filter { !it.isCollection }
            LibraryCategory.Albums -> saved.filter { it.isAlbum() }
            LibraryCategory.Playlists -> saved.filter { it.isCollection && !it.isAlbum() }
            LibraryCategory.Artists -> saved.filter { it.artist.isNotBlank() }.distinctBy { it.artist }
            LibraryCategory.Downloads -> Downloads.completedTracks(context)
            LibraryCategory.Videos, LibraryCategory.Local, LibraryCategory.Cache -> emptyList()
        }
    }
    val ink = MaterialTheme.colorScheme.onBackground

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            Modifier.fillMaxSize().blurBehindSheet(TrackSheetState.open),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item(key = "header") {
                Column(Modifier.fadeSlideIn().fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp)) {
                    Box(Modifier.size(44.dp).pressClickable(onBack), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Atrás", "Back"), tint = AccentRed)
                    }
                    Text(
                        category.label,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
                    )
                }
            }
            if (items.isEmpty()) {
                item(key = "empty") {
                    Text(
                        when (category) {
                            LibraryCategory.Videos -> tr("Aún no hay videos musicales.", "No music videos yet.")
                            LibraryCategory.Downloads -> tr("Aún no hay descargas.", "No downloads yet.")
                            else -> tr("Todavía no hay nada aquí. Agrega música a Favoritos y aparecerá en esta lista.", "Nothing here yet. Add music to Favorites and it will appear in this list.")
                        },
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = SecondaryGray,
                        modifier = Modifier.fadeSlideIn(120).padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                itemsIndexed(items, key = { _, t -> t.id }) { index, track ->
                    val isArtist = category == LibraryCategory.Artists
                    Row(
                        Modifier
                            .animateItem()
                            // Solo los primeros elementos entran escalonados; el resto aparece al hacer scroll sin retraso
                            .then(if (index < 8) Modifier.fadeSlideIn(index * 40) else Modifier)
                            .fillMaxWidth()
                            .tapAndHold(
                                onClick = { if (isArtist) onArtist(track.artist) else onPlay(track, items) },
                                onLongClick = { if (!isArtist) onLongPress(track) }
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Artwork(
                            url = track.artwork(200),
                            modifier = Modifier.size(52.dp),
                            shape = if (isArtist) CircleShape else RoundedCornerShape(8.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isArtist) track.artist else track.title,
                                fontSize = 17.sp,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isArtist) {
                                Text(
                                    track.artist,
                                    fontSize = 14.sp,
                                    color = SecondaryGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isArtist) Chevron() else if (!track.isCollection) TrackMenuButton(track)
                    }
                }
            }
        }
    }
}

/** Entrada escalonada (aparece desde abajo con fundido) hasta que termina la intro de la pestaña. */
@Composable
private fun Modifier.intro(done: Boolean, delayMs: Int): Modifier = if (done) this else this.fadeSlideIn(delayMs)
