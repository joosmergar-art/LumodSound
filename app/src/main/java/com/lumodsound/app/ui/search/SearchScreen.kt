package com.lumodsound.app.ui.search

import com.lumodsound.app.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumodsound.app.ExploreState
import com.lumodsound.app.SearchState
import com.lumodsound.app.data.ArtistHit
import com.lumodsound.app.data.SearchPage
import com.lumodsound.app.data.Track
import com.lumodsound.app.data.YtMusicApi
import com.lumodsound.app.ui.components.Artwork
import com.lumodsound.app.ui.components.EqualizerBars
import com.lumodsound.app.ui.components.TrackMenuButton
import com.lumodsound.app.ui.components.blurBehindSheet
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.home.SectionBlock
import com.lumodsound.app.ui.theme.AccentRed
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import kotlin.math.abs

private enum class SearchMode { Explore, Category, Results }

/**
 * Pantalla Buscar: título grande que se pliega, campo de búsqueda redondeado con "Cancelar",
 * autocompletado en una hoja de cristal sobre el contenido desenfocado, y resultados con el mejor resultado,
 * canciones, artistas y álbumes que entran escalonados. Sin buscar, sigue "Explorar todo" con los estados de ánimo
 * y géneros de YouTube Music (al tocar una tarjeta se abre la página de la categoría).
 */
@Composable
fun SearchScreen(
    explore: ExploreState,
    search: SearchState,
    currentId: String?,
    isPlaying: Boolean,
    onLoad: (force: Boolean) -> Unit,
    onNeedThumb: (YtMusicApi.ExploreCategory) -> Unit,
    onCategoryClick: (YtMusicApi.ExploreCategory) -> Unit,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onArtist: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    /** false mientras el artista, el álbum o el reproductor están abiertos encima: el gesto de atrás es de ellos. */
    backEnabled: Boolean,
    contentPadding: PaddingValues
) {
    LaunchedEffect(Unit) { onLoad(false) }

    val focusManager = LocalFocusManager.current
    val selected = explore.selected
    val searching = search.focused || search.submitted != null

    // Atrás: primero se sale de la búsqueda (teclado y resultados) y después de la categoría abierta
    BackHandler(enabled = backEnabled && searching) {
        focusManager.clearFocus()
        onCancel()
    }
    BackHandler(enabled = backEnabled && selected != null && !searching) { onBack() }
    // Al enviar una búsqueda (o cancelar) el campo suelta el foco y baja el teclado
    LaunchedEffect(search.focused) { if (!search.focused) focusManager.clearFocus() }

    val top = contentPadding.calculateTopPadding()
    val bottom = contentPadding.calculateBottomPadding()
    val mode = when {
        search.submitted != null -> SearchMode.Results
        selected != null -> SearchMode.Category
        else -> SearchMode.Explore
    }

    Column(Modifier.fillMaxSize().padding(top = top)) {
        // Título grande: se pliega cuando se busca o se abre una categoría
        AnimatedVisibility(
            visible = !searching && selected == null,
            enter = expandVertically(tween(260)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(140))
        ) {
            Text(
                tr("Buscar", "Search"),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fadeSlideIn().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            )
        }

        if (selected == null || searching) {
            SearchField(
                query = search.query,
                searching = searching,
                onFocusChange = onFocusChange,
                onQueryChange = onQueryChange,
                onSubmit = onSubmit,
                onCancel = {
                    focusManager.clearFocus()
                    onCancel()
                },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (searching) 12.dp else 8.dp, bottom = 10.dp)
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            // Lo de atrás se desenfoca mientras se escribe, como en el resto de la app con sus hojas de cristal
            Crossfade(
                targetState = mode,
                animationSpec = tween(240),
                label = "searchMode",
                modifier = Modifier.fillMaxSize().blurBehindSheet(search.focused, 16.dp)
            ) { m ->
                when (m) {
                    SearchMode.Explore -> ExploreGrid(explore, onLoad, onNeedThumb, onCategoryClick, bottom)
                    SearchMode.Category -> if (selected != null) {
                        CategoryPage(
                            explore = explore,
                            selected = selected,
                            currentId = currentId,
                            isPlaying = isPlaying,
                            onBack = onBack,
                            onRetry = { onCategoryClick(selected) },
                            onPlay = onPlay,
                            bottom = bottom
                        )
                    }
                    SearchMode.Results -> Results(
                        search = search,
                        currentId = currentId,
                        isPlaying = isPlaying,
                        onPlay = onPlay,
                        onArtist = onArtist,
                        onRetry = { search.submitted?.let(onSubmit) },
                        bottom = bottom
                    )
                }
            }

            // Autocompletado / recientes: hoja de cristal translúcida sobre el contenido desenfocado
            // (con el nombre completo: dentro de este Box el AnimatedVisibility de ColumnScope no se puede usar)
            androidx.compose.animation.AnimatedVisibility(
                visible = search.focused,
                enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 14 },
                exit = fadeOut(tween(160))
            ) {
                SuggestionsPanel(
                    search = search,
                    onSubmit = onSubmit,
                    onQueryChange = onQueryChange,
                    onRemoveRecent = onRemoveRecent,
                    onClearRecents = onClearRecents,
                    bottom = bottom
                )
            }
        }
    }
}

// ---------- Campo de búsqueda ----------

@Composable
private fun SearchField(
    query: String,
    searching: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalLumodSoundExtras.current
    val ink = MaterialTheme.colorScheme.onSurface
    val focusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(12.dp)
    // El campo "respira" un poco al activarse
    val scale by animateFloatAsState(if (searching) 1f else 0.995f, tween(200), label = "fieldScale")

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(44.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(shape)
                .background(ink.copy(alpha = if (searching) 0.12f else 0.08f))
                .border(0.6.dp, extras.hairline, shape)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = ink.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        tr("Artistas, canciones, letras y más", "Artists, songs, lyrics and more"),
                        fontSize = 17.sp,
                        color = ink.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = ink, fontSize = 17.sp),
                    cursorBrush = SolidColor(AccentRed),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit(query) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChange(it.isFocused) }
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(140)) + expandHorizontally(tween(160)),
                exit = fadeOut(tween(100)) + shrinkHorizontally(tween(140))
            ) {
                Icon(
                    Icons.Rounded.Cancel,
                    contentDescription = tr("Borrar texto", "Clear text"),
                    tint = ink.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(32.dp)
                        .pressClickable {
                            onQueryChange("")
                            focusRequester.requestFocus()
                        }
                        .padding(6.dp)
                )
            }
        }
        // "Cancelar" aparece desde la derecha y el campo se encoge para dejarle sitio
        AnimatedVisibility(
            visible = searching,
            enter = fadeIn(tween(180)) + expandHorizontally(tween(240)),
            exit = fadeOut(tween(120)) + shrinkHorizontally(tween(200))
        ) {
            Text(
                tr("Cancelar", "Cancel"),
                fontSize = 17.sp,
                color = AccentRed,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .pressClickable(onCancel)
            )
        }
    }
}

// ---------- Autocompletado y recientes ----------

@Composable
private fun SuggestionsPanel(
    search: SearchState,
    onSubmit: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    bottom: Dp
) {
    val extras = LocalLumodSoundExtras.current
    val ink = MaterialTheme.colorScheme.onSurface
    val typed = search.query.trim()

    Box(
        Modifier
            .fillMaxSize()
            .background(extras.sheetTint)
    ) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottom + 16.dp)
        ) {
            if (typed.isEmpty()) {
                if (search.recents.isEmpty()) {
                    item(key = "hint") {
                        Text(
                            tr("Busca artistas, canciones, álbumes y más.", "Search for artists, songs, albums and more."),
                            color = ink.copy(alpha = 0.55f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fadeSlideIn().fillMaxWidth().padding(40.dp)
                        )
                    }
                } else {
                    item(key = "recents-header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("Recientes", "Recent"), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                tr("Borrar", "Clear"),
                                fontSize = 16.sp,
                                color = AccentRed,
                                modifier = Modifier.pressClickable(onClearRecents)
                            )
                        }
                    }
                    itemsIndexed(search.recents, key = { _, q -> "recent-$q" }) { i, q ->
                        SuggestionRow(
                            icon = Icons.Rounded.History,
                            label = AnnotatedString(q),
                            trailing = {
                                Icon(
                                    Icons.Rounded.Cancel,
                                    contentDescription = tr("Quitar", "Remove"),
                                    tint = ink.copy(alpha = 0.35f),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .pressClickable { onRemoveRecent(q) }
                                        .padding(8.dp)
                                )
                            },
                            onClick = { onSubmit(q) },
                            modifier = Modifier.animateItem().then(if (i < 8) Modifier.fadeSlideIn(i * 30) else Modifier)
                        )
                    }
                }
            } else {
                // Sin sugerencias de la red todavía (o sin conexión): al menos se ofrece buscar lo escrito
                val list = search.suggestions.ifEmpty { listOf(typed) }
                itemsIndexed(list, key = { _, s -> "suggest-$s" }) { i, s ->
                    SuggestionRow(
                        icon = Icons.Rounded.Search,
                        label = highlight(s, typed),
                        trailing = {
                            // Rellena el campo con la sugerencia sin buscar todavía, para seguir afinándola
                            Icon(
                                Icons.Rounded.NorthWest,
                                contentDescription = tr("Usar sugerencia", "Use suggestion"),
                                tint = ink.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .size(36.dp)
                                    .pressClickable { onQueryChange(s) }
                                    .padding(8.dp)
                            )
                        },
                        onClick = { onSubmit(s) },
                        modifier = Modifier.animateItem().then(if (i < 8) Modifier.fadeSlideIn(i * 25) else Modifier)
                    )
                }
            }
        }
    }
}

/** Lo ya escrito en peso normal y el resto de la sugerencia en negrita. */
private fun highlight(suggestion: String, typed: String): AnnotatedString = buildAnnotatedString {
    if (typed.isNotEmpty() && suggestion.lowercase().startsWith(typed.lowercase())) {
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(suggestion.substring(0, typed.length)) }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(suggestion.substring(typed.length)) }
    } else {
        append(suggestion)
    }
}

@Composable
private fun SuggestionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: AnnotatedString,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressClickable(onClick)
                .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = ink.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text(label, fontSize = 17.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            trailing()
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 54.dp, end = 20.dp),
            thickness = 0.5.dp,
            color = ink.copy(alpha = 0.10f)
        )
    }
}

// ---------- Resultados ----------

@Composable
private fun Results(
    search: SearchState,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit,
    onArtist: (String) -> Unit,
    onRetry: () -> Unit,
    bottom: Dp
) {
    val page = search.page
    when {
        search.loading -> Center { CircularProgressIndicator(color = AccentRed) }
        search.failed || page == null -> Center {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    tr("No se pudo buscar. Revisa tu conexión.", "Search failed. Check your connection."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRetry) { Text(tr("Reintentar", "Retry")) }
            }
        }
        page.isEmpty -> Center {
            Text(
                tr("Sin resultados para «${search.submitted.orEmpty()}».", "No results for “${search.submitted.orEmpty()}”."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fadeSlideIn().padding(32.dp)
            )
        }
        else -> ResultsList(page, currentId, isPlaying, onPlay, onArtist, bottom)
    }
}

@Composable
private fun ResultsList(
    page: SearchPage,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit,
    onArtist: (String) -> Unit,
    bottom: Dp
) {
    val songs = page.songs.take(8)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
        if (page.topTrack != null || page.topArtist != null) {
            item(key = "top") {
                Column(Modifier.fadeSlideIn(0)) {
                    SectionTitle(tr("Mejor resultado", "Top result"))
                    TopResult(
                        track = page.topTrack,
                        artist = page.topArtist,
                        onClick = {
                            page.topArtist?.let { onArtist(it.name) }
                                ?: page.topTrack?.let { t -> onPlay(t, if (t.isCollection) listOf(t) else listOf(t) + page.songs.filter { it.id != t.id }) }
                        }
                    )
                }
            }
        }
        if (songs.isNotEmpty()) {
            item(key = "songs-title") { SectionTitle(tr("Canciones", "Songs"), Modifier.fadeSlideIn(80)) }
            itemsIndexed(songs, key = { _, t -> "song-${t.id}" }) { i, t ->
                SongResultRow(
                    track = t,
                    current = t.id == currentId,
                    isPlaying = isPlaying,
                    showDivider = i < songs.lastIndex,
                    modifier = Modifier.fadeSlideIn(110 + i * 35)
                ) { onPlay(t, page.songs) }
            }
        }
        if (page.artists.isNotEmpty()) {
            item(key = "artists") {
                Column(Modifier.fadeSlideIn(160)) {
                    SectionTitle(tr("Artistas", "Artists"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(page.artists, key = { _, a -> "artist-${a.name}" }) { _, a ->
                            Column(
                                Modifier.width(96.dp).pressClickable { onArtist(a.name) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Artwork(a.thumb, Modifier.size(96.dp), CircleShape)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    a.name,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        if (page.albums.isNotEmpty()) {
            item(key = "albums") {
                Column(Modifier.fadeSlideIn(220)) {
                    SectionTitle(tr("Álbumes", "Albums"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(page.albums, key = { _, a -> "album-${a.id}" }) { _, a ->
                            Column(Modifier.width(140.dp).pressClickable { onPlay(a, listOf(a)) }) {
                                Artwork(a.artwork(400), Modifier.size(140.dp), RoundedCornerShape(10.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(a.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    a.artist,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp)
    )
}

/** Tarjeta del mejor resultado: portada grande (redonda si es un artista), nombre y tipo. */
@Composable
private fun TopResult(track: Track?, artist: ArtistHit?, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .pressClickable(onClick)
            .clip(shape)
            .background(ink.copy(alpha = 0.06f))
            .border(0.6.dp, LocalLumodSoundExtras.current.hairline, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (artist != null) {
            Artwork(artist.thumb, Modifier.size(84.dp), CircleShape)
        } else {
            Artwork(track?.artwork(300), Modifier.size(84.dp), RoundedCornerShape(12.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                artist?.name ?: track?.title.orEmpty(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val kind = when {
                artist != null -> tr("Artista", "Artist")
                track?.isCollection == true -> tr("Álbum", "Album")
                else -> tr("Canción", "Song")
            }
            val extra = track?.artist?.takeIf { it.isNotBlank() }
            Text(
                if (extra != null) "$kind · $extra" else kind,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SongResultRow(
    track: Track,
    current: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressClickable(onClick)
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Artwork(track.artwork(200), Modifier.fillMaxSize(), RoundedCornerShape(8.dp))
                if (current) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) { EqualizerBars(isPlaying, Color.White, Modifier.size(18.dp)) }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    fontSize = 16.sp,
                    color = if (current) AccentRed else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (track.artist.isNotBlank()) {
                    Text(
                        track.artist,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TrackMenuButton(track)
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 86.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
        }
    }
}

// ---------- Explorar todo y páginas de categoría ----------

@Composable
private fun ExploreGrid(
    explore: ExploreState,
    onLoad: (force: Boolean) -> Unit,
    onNeedThumb: (YtMusicApi.ExploreCategory) -> Unit,
    onCategoryClick: (YtMusicApi.ExploreCategory) -> Unit,
    bottom: Dp
) {
    when {
        explore.loading || (explore.categories.isEmpty() && !explore.failed) -> Center { CircularProgressIndicator() }

        explore.failed -> Center {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    tr("No se pudieron cargar las categorías.", "Couldn't load the categories."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = { onLoad(true) }) { Text(tr("Reintentar", "Retry")) }
            }
        }

        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottom + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    tr("Explorar todo", "Browse all"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fadeSlideIn(60)
                )
            }
            gridItemsIndexed(explore.categories, key = { _, c -> c.params }) { i, cat ->
                LaunchedEffect(cat.params) { onNeedThumb(cat) }
                // Las primeras tarjetas entran escalonadas
                CategoryCard(
                    cat,
                    explore.thumbs[cat.params],
                    modifier = if (i < 10) Modifier.fadeSlideIn(100 + i * 40) else Modifier
                ) { onCategoryClick(cat) }
            }
        }
    }
}

@Composable
private fun CategoryPage(
    explore: ExploreState,
    selected: YtMusicApi.ExploreCategory,
    currentId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    bottom: Dp
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .pressClickable(onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = tr("Atrás", "Back"),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.size(12.dp))
            Text(
                selected.title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        when {
            explore.sectionsLoading -> Center { CircularProgressIndicator() }
            explore.sectionsFailed -> Center {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(
                        tr("No se pudo cargar esta categoría.", "Couldn't load this category."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRetry) { Text(tr("Reintentar", "Retry")) }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
                itemsIndexed(explore.sections, key = { _, s -> s.title }) { i, section ->
                    SectionBlock(
                        section = section,
                        currentId = currentId,
                        isPlaying = isPlaying,
                        onPlay = onPlay
                    )
                }
            }
        }
    }
}

@Composable
private fun Center(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

private val FALLBACK_COLORS = listOf(
    Color(0xFF4E8C5A), Color(0xFFA04C9C), Color(0xFFB5481F),
    Color(0xFF3F6FA8), Color(0xFF8A6D1E), Color(0xFF2F8F8F)
)

private fun cardColor(cat: YtMusicApi.ExploreCategory): Color =
    cat.color?.let { Color(((it and 0xFFFFFFL) or 0xFF000000L).toInt()) }
        ?: FALLBACK_COLORS[abs(cat.title.hashCode()) % FALLBACK_COLORS.size]

/**
 * Tarjeta de categoría: rectángulo de color con el nombre arriba a la
 * izquierda en negrita y la portada ladeada asomando por la esquina de abajo a la derecha.
 */
@Composable
private fun CategoryCard(cat: YtMusicApi.ExploreCategory, thumb: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val base = cardColor(cat)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.55f)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.78f))))
            .pressClickable(onClick)
    ) {
        Text(
            cat.title,
            color = Color.White,
            fontSize = 17.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(0.72f)
                .padding(start = 12.dp, top = 12.dp)
        )
        if (thumb != null) {
            AsyncImage(
                model = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 12.dp)
                    .size(68.dp)
                    .graphicsLayer { rotationZ = 24f }
                    .shadow(6.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
            )
        }
    }
}
