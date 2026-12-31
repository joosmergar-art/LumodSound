package com.lumodsound.app.ui.home

import com.lumodsound.app.tr
import com.lumodsound.app.ui.components.VideoRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.HomeSection
import com.lumodsound.app.data.SectionStyle
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.Artwork
import com.lumodsound.app.ui.components.EqualizerBars
import com.lumodsound.app.ui.components.TrackMenuButton
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed

@Composable
fun HomeScreen(
    sections: List<HomeSection>,
    loading: Boolean,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    title: String = tr("Inicio", "Home"),
    onProfile: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 16.dp
        )
    ) {
        item { HomeHeader(title, onProfile) }

        when {
            loading -> item { HomeSkeleton() }
            sections.isEmpty() -> item { EmptyState(onRetry) }
            else -> itemsIndexed(sections, key = { _, s -> s.title }) { i, section ->
                SectionBlock(
                    section = section,
                    currentId = currentId,
                    isPlaying = isPlaying,
                    onPlay = onPlay,
                    modifier = Modifier.fadeSlideIn(delayMs = i * 90)
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(title: String, onProfile: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Box(Modifier.size(44.dp).pressClickable(onProfile), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.AccountCircle,
                contentDescription = tr("Perfil y configuración", "Profile and settings"),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
internal fun SectionBlock(
    section: HomeSection,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        SectionTitle(section.title, section.subtitle)
        when (section.style) {
            SectionStyle.POSTER -> PosterRow(section, currentId, isPlaying, onPlay)
            SectionStyle.SQUARE -> SquareRow(section, currentId, isPlaying, onPlay)
            SectionStyle.LIST -> ListRow(section, currentId, isPlaying, onPlay)
            // Videos musicales recomendados: miniaturas 16:9; al tocar se abre el vídeo oficial
            SectionStyle.VIDEO -> {
                val vids = section.tracks.take(12)
                VideoRow(vids, onWatch = { onPlay(it, vids) })
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, kicker: String?) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp)) {
        if (kicker != null) {
            Text(
                kicker,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// ---------- Tarjetas grandes tipo póster ----------

@Composable
private fun PosterRow(
    section: HomeSection,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit
) {
    val tracks = section.tracks.take(10)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(tracks, key = { it.id }) { track ->
            PosterCard(
                track = track,
                playing = track.id == currentId && isPlaying,
                onClick = { onPlay(track, tracks) }
            )
        }
    }
}

@Composable
private fun PosterCard(track: Track, playing: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .pressClickable(onClick)
            .width(290.dp)
            .height(360.dp)
            .clip(RoundedCornerShape(16.dp))
    ) {
        Artwork(track.artwork(800), Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.82f)
                    )
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 16.dp, end = 70.dp)
        ) {
            Text(
                track.title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artist,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        PlayBubble(
            playing = playing,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
        )
    }
}

@Composable
private fun PlayBubble(playing: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        if (playing) {
            EqualizerBars(true, AccentRed, Modifier.size(16.dp))
        } else {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = tr("Reproducir", "Play"),
                tint = Color.Black,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

// ---------- Cuadrados de álbum ----------

@Composable
private fun SquareRow(
    section: HomeSection,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit
) {
    val tracks = section.tracks.take(12)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(tracks, key = { it.id }) { track ->
            val current = track.id == currentId
            Column(
                Modifier
                    .pressClickable { onPlay(track, tracks) }
                    .width(160.dp)
            ) {
                Box {
                    Artwork(
                        track.artwork(400),
                        Modifier.size(160.dp),
                        RoundedCornerShape(12.dp)
                    )
                    PlayingBadge(
                        visible = current,
                        playing = isPlaying,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    track.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Burbuja con ecualizador; va en su propia función para evitar la ambigüedad de receptores. */
@Composable
private fun PlayingBadge(visible: Boolean, playing: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.6f),
        exit = fadeOut() + scaleOut(targetScale = 0.6f)
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            EqualizerBars(playing, Color.White, Modifier.size(14.dp))
        }
    }
}

// ---------- Listas por páginas (se desliza con imán) ----------

@Composable
private fun ListRow(
    section: HomeSection,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Track, List<Track>) -> Unit
) {
    val tracks = section.tracks.take(12)
    val pages = tracks.chunked(4)
    val state = rememberLazyListState()
    val pageWidth = LocalConfiguration.current.screenWidthDp.dp - 52.dp

    LazyRow(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(pages.size) { p ->
            Column(Modifier.width(pageWidth)) {
                pages[p].forEachIndexed { i, track ->
                    TrackRow(
                        track = track,
                        current = track.id == currentId,
                        isPlaying = isPlaying,
                        onClick = { onPlay(track, tracks) }
                    )
                    if (i < pages[p].lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 64.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, current: Boolean, isPlaying: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(onClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(track.artwork(200), Modifier.size(52.dp), RoundedCornerShape(7.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (current) AccentRed else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artist,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (current) {
            EqualizerBars(isPlaying, AccentRed, Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        TrackMenuButton(track)
    }
}

// ---------- Estados de carga y error ----------

@Composable
private fun HomeSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        0.3f, 0.75f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    val color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Column(Modifier.padding(top = 26.dp)) {
        Box(
            Modifier
                .padding(horizontal = 20.dp)
                .width(180.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(color)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(2) {
                Box(
                    Modifier
                        .width(290.dp)
                        .height(360.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(color)
                )
            }
        }
        Spacer(Modifier.height(30.dp))
        Box(
            Modifier
                .padding(horizontal = 20.dp)
                .width(140.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(color)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(2) {
                Box(
                    Modifier
                        .size(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 120.dp, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(tr("No se pudo cargar la música", "Couldn't load music"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Revisa tu conexión e inténtalo otra vez.", "Check your connection and try again."),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
        ) { Text(tr("Reintentar", "Retry")) }
    }
}
