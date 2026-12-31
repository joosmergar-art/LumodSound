package com.lumodsound.app.ui.artist

import com.lumodsound.app.AppLanguage
import com.lumodsound.app.tr
import com.lumodsound.app.ui.components.VideoRow
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumodsound.app.ArtistState
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.Artwork
import com.lumodsound.app.ui.components.EqualizerBars
import com.lumodsound.app.ui.components.GlassCircleButton
import com.lumodsound.app.ui.components.GlassPillButton
import com.lumodsound.app.ui.components.HeroBackdrop
import com.lumodsound.app.ui.components.LocalHeroBackdrop
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed

/**
 * Pantalla del artista: foto grande arriba con el nombre y los botones de cristal
 * (Reproducir / Aleatorio), canciones populares, álbumes, sencillos y EP, y "Acerca de" con la foto del artista
 * por detrás del texto (como en LumodSound). Los datos son los de la página real del artista en YouTube Music.
 */
@Composable
fun ArtistScreen(
    state: ArtistState,
    currentId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onOpenAlbum: (Track) -> Unit,
    onWatchVideo: (Track) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val page = state.page
    val heroUrl = (page?.hero ?: page?.artist?.thumb)?.hiRes()

    val heroPos = remember { mutableStateOf(Offset.Zero) }
    val heroSize = remember { mutableStateOf(IntSize.Zero) }
    val backdrop = remember(heroUrl) { HeroBackdrop(heroUrl, heroPos, heroSize) }

    var showAllSongs by remember(state.name) { mutableStateOf(false) }

    CompositionLocalProvider(LocalHeroBackdrop provides backdrop) {
        LazyColumn(
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)
        ) {
            item(key = "hero") {
                Hero(
                    state = state,
                    heroUrl = heroUrl,
                    onBack = onBack,
                    onPlay = onPlay,
                    onPositioned = { pos, size ->
                        heroPos.value = pos
                        heroSize.value = size
                    }
                )
            }

            when {
                state.failed -> item(key = "failed") {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            tr("No se pudo cargar este artista.", "Couldn't load this artist."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
                        ) { Text(tr("Reintentar", "Retry")) }
                    }
                }

                page == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentRed)
                    }
                }

                else -> {
                    if (page.popular.isNotEmpty()) {
                        item(key = "popular-title") {
                            SectionTitle(tr("Canciones populares", "Top songs"), Modifier.fadeSlideIn(delayMs = 120))
                        }
                        val shown = if (showAllSongs) page.popular else page.popular.take(5)
                        items(shown.size, key = { "p-" + shown[it].id }) { i ->
                            val track = shown[i]
                            SongRow(
                                index = i + 1,
                                track = track,
                                current = track.id == currentId,
                                isPlaying = isPlaying,
                                showDivider = i < shown.lastIndex,
                                modifier = Modifier.fadeSlideIn(delayMs = 160 + i * 50)
                            ) { onPlay(track, page.popular) }
                        }
                        if (page.popular.size > 5) {
                            item(key = "popular-more") {
                                Text(
                                    if (showAllSongs) tr("Ver menos", "Show less") else tr("Ver más", "Show more"),
                                    color = AccentRed,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                        .pressClickable { showAllSongs = !showAllSongs }
                                        .padding(vertical = 8.dp)
                                )
                            }
                        }
                    }

                    if (page.albums.isNotEmpty()) {
                        item(key = "albums") {
                            Shelf(tr("Álbumes", "Albums"), page.albums, tr("Álbum", "Album"), 160.dp, onOpenAlbum, Modifier.fadeSlideIn(delayMs = 260))
                        }
                    }
                    if (page.singles.isNotEmpty()) {
                        item(key = "singles") {
                            Shelf(tr("Sencillos y EP", "Singles & EPs"), page.singles, tr("Sencillo", "Single"), 140.dp, onOpenAlbum, Modifier.fadeSlideIn(delayMs = 340))
                        }
                    }

                    if (page.videos.isNotEmpty()) {
                        item(key = "videos") {
                            Column(Modifier.fadeSlideIn(delayMs = 380)) {
                                SectionTitle(tr("Videos oficiales", "Official videos"))
                                VideoRow(page.videos, onWatchVideo, cardWidth = 250.dp)
                            }
                        }
                    }

                    if (!page.description.isNullOrBlank()) {
                        item(key = "about") {
                            About(page.description, heroUrl, Modifier.fadeSlideIn(delayMs = 420))
                        }
                    }
                }
            }
        }
    }
}

// ---------- Cabecera ----------

@Composable
private fun Hero(
    state: ArtistState,
    heroUrl: String?,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onPositioned: (Offset, IntSize) -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val page = state.page
    val popular = page?.popular.orEmpty()

    // La foto entra con un zoom suave, y el nombre y los botones suben escalonados
    val zoom = remember { Animatable(1.12f) }
    LaunchedEffect(Unit) { zoom.animateTo(1f, tween(900)) }

    Box(
        Modifier
            .fillMaxWidth()
            .height(460.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onGloballyPositioned { onPositioned(it.positionInRoot(), it.size) }
    ) {
        if (heroUrl != null) {
            AsyncImage(
                model = heroUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
            )
        }
        // Se funde con el fondo de la pantalla, y se oscurece un poco arriba para que se vea el botón de atrás
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.25f to Color.Transparent,
                        0.5f to Color.Transparent,
                        1f to bg
                    )
                )
        )

        GlassCircleButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = tr("Atrás", "Back"),
            modifier = Modifier.statusBarsPadding().padding(12.dp).fadeSlideIn(delayMs = 0),
            size = 42.dp,
            onClick = onBack
        )

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
        ) {
            Text(
                page?.artist?.name ?: state.name,
                fontSize = 42.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fadeSlideIn(delayMs = 80)
            )
            subscribersText(page?.subscribers ?: -1L)?.let {
                Text(
                    it,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fadeSlideIn(delayMs = 140)
                )
            }
            if (popular.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.popIn(delayMs = 200),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        label = tr("Reproducir", "Play"),
                        onClick = { onPlay(popular.first(), popular) }
                    )
                    Spacer(Modifier.width(12.dp))
                    GlassCircleButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = tr("Aleatorio", "Shuffle"),
                        size = 48.dp,
                        onClick = {
                            val mixed = popular.shuffled()
                            onPlay(mixed.first(), mixed)
                        }
                    )
                }
            }
        }
    }
}

/** Aparece con un pequeño rebote (de 0.7 a 1) y un fundido, después de [delayMs]. */
@Composable
private fun Modifier.popIn(delayMs: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delayMs.toLong())
        p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
    }
    return this.graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        val s = 0.7f + 0.3f * v
        scaleX = s
        scaleY = s
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
    }
}

// ---------- Secciones ----------

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun SongRow(
    index: Int,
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
                .padding(horizontal = 20.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "$index",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp)
            )
            Artwork(track.artwork(200), Modifier.size(52.dp), RoundedCornerShape(7.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                track.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (current) AccentRed else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (current) {
                Spacer(Modifier.width(8.dp))
                EqualizerBars(isPlaying, AccentRed, Modifier.size(16.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 80.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
        }
    }
}

@Composable
private fun Shelf(
    title: String,
    list: List<Track>,
    label: String,
    cardSize: Dp,
    onOpen: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        SectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(list, key = { it.id }) { album ->
                Column(
                    Modifier
                        .width(cardSize)
                        .pressClickable { onOpen(album) }
                ) {
                    Artwork(album.artwork(400), Modifier.size(cardSize), RoundedCornerShape(10.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        album.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        label,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * "Acerca de": tarjeta redondeada con la foto del artista por detrás del texto (igual que en LumodSound).
 * La foto se ve arriba y se oscurece hacia abajo para que el texto blanco se lea; al tocarla se despliega toda la descripción.
 */
@Composable
private fun About(description: String, image: String?, modifier: Modifier = Modifier) {
    var expanded by remember(description) { mutableStateOf(false) }
    Column(modifier) {
        SectionTitle(tr("Acerca de", "About"))
        Box(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pressClickable { expanded = !expanded }
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        ) {
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.matchParentSize()
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.15f to Color.Transparent,
                            0.75f to Color.Black.copy(alpha = 0.82f)
                        )
                    )
            )
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = 170.dp)) {
                Text(
                    description,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    color = Color.White,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------- Utilidades ----------

/** "45,3 M de suscriptores"; null si no se conoce. */
private fun subscribersText(n: Long): String? {
    fun fmt(v: Double) = String.format(AppLanguage.locale, "%.1f", v).replace(Regex("[.,]0$"), "")
    return when {
        n < 0 -> null
        n >= 1_000_000 -> tr("${fmt(n / 1_000_000.0)} M de suscriptores", "${fmt(n / 1_000_000.0)}M subscribers")
        n >= 1_000 -> tr("${fmt(n / 1_000.0)} k de suscriptores", "${fmt(n / 1_000.0)}K subscribers")
        else -> tr("$n suscriptores", "$n subscribers")
    }
}

/** Las fotos de Google/YouTube Music aceptan el tamaño en la URL (=w544-h544, =s544...): se pide una grande. */
private fun String.hiRes(px: Int = 1080): String {
    if (!contains("googleusercontent.com") && !contains("ggpht.com")) return this
    return this
        .replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")
        .replace(Regex("=s\\d+"), "=s$px")
}
