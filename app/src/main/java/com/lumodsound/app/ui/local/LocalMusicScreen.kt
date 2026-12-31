package com.lumodsound.app.ui.local

import com.lumodsound.app.tr
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumodsound.app.data.LocalMusic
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
 * Música del teléfono con el mismo aspecto que la pantalla de álbum: de portada grande va la carátula de la primera
 * canción (sobre su propio fondo desenfocado), botones de cristal Reproducir y Aleatorio y, en la lista, cada canción
 * con su propia carátula. Pide el permiso de audio la primera vez.
 */
@Composable
fun LocalMusicScreen(
    currentId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(LocalMusic.hasPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    var songs by remember { mutableStateOf<List<Track>?>(null) }
    LaunchedEffect(granted) {
        if (granted) songs = LocalMusic.load(context)
    }

    val tracks = songs.orEmpty()
    // Portada: la carátula de la primera canción
    val cover = tracks.firstOrNull()?.artwork(800)

    val heroPos = remember { mutableStateOf(Offset.Zero) }
    val heroSize = remember { mutableStateOf(IntSize.Zero) }
    val backdrop = remember(cover) { HeroBackdrop(cover, heroPos, heroSize) }

    CompositionLocalProvider(LocalHeroBackdrop provides backdrop) {
        LazyColumn(
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)
        ) {
            item(key = "hero") {
                Header(
                    cover = cover,
                    tracks = tracks,
                    onBack = onBack,
                    onPlay = onPlay,
                    onPositioned = { pos, size ->
                        heroPos.value = pos
                        heroSize.value = size
                    }
                )
            }

            when {
                !granted -> item(key = "permission") {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (denied) tr("Sin permiso no puedo leer la música del teléfono. Puedes dárselo en los ajustes de la app.", "Without permission I can't read the music on your phone. You can grant it in the app's system settings.")
                            else tr("Para mostrar la música de tu teléfono necesito acceso a tus archivos de audio.", "To show the music on your phone I need access to your audio files."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { launcher.launch(LocalMusic.permission()) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentRed, contentColor = Color.White)
                        ) { Text(tr("Permitir acceso", "Allow access")) }
                    }
                }

                songs == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentRed)
                    }
                }

                tracks.isEmpty() -> item(key = "empty") {
                    Text(
                        tr("No encontré música en este teléfono.", "No music found on this phone."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                }

                else -> {
                    itemsIndexed(tracks, key = { _, t -> t.id }) { i, track ->
                        TrackLine(
                            track = track,
                            current = track.id == currentId,
                            isPlaying = isPlaying,
                            showDivider = i < tracks.lastIndex,
                            // Solo los primeros entran escalonados; el resto aparece al hacer scroll sin retraso
                            modifier = if (i < 12) Modifier.fadeSlideIn(delayMs = 120 + i * 40) else Modifier
                        ) { onPlay(track, tracks) }
                    }
                    item(key = "footer") {
                        val minutes = tracks.sumOf { it.durationSec } / 60
                        Text(
                            tr("${tracks.size} canciones", "${tracks.size} songs") + if (minutes > 0) " · $minutes min" else "",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    cover: String?,
    tracks: List<Track>,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onPositioned: (Offset, IntSize) -> Unit
) {
    val bg = MaterialTheme.colorScheme.background

    // La portada entra con un rebote suave
    val pop = remember { Animatable(0.82f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 180f)) }

    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onPositioned(it.positionInRoot(), it.size) }
    ) {
        // Fondo: la propia portada, muy desenfocada, que se funde con el fondo de la pantalla
        Box(Modifier.matchParentSize().clipToBounds()) {
            if (cover != null) {
                val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = if (canBlur) 0.9f else 0.4f,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (canBlur) Modifier.blur(48.dp, BlurredEdgeTreatment.Unbounded) else Modifier)
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.7f to bg.copy(alpha = 0.6f), 1f to bg))
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 64.dp, bottom = 20.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(260.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = ((pop.value - 0.82f) / 0.18f).coerceIn(0f, 1f) }
                    .shadow(24.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
            ) {
                Artwork(cover, Modifier.fillMaxSize(), RoundedCornerShape(14.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text(
                tr("Música local", "Local music"),
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fadeSlideIn(delayMs = 80)
            )
            Text(
                tr("En este teléfono", "On this phone"),
                fontSize = 20.sp,
                color = AccentRed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fadeSlideIn(delayMs = 130)
            )
            if (tracks.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fadeSlideIn(delayMs = 190),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPillButton(
                        icon = Icons.Rounded.PlayArrow,
                        label = tr("Reproducir", "Play"),
                        onClick = { onPlay(tracks.first(), tracks) }
                    )
                    Spacer(Modifier.width(12.dp))
                    GlassCircleButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = tr("Aleatorio", "Shuffle"),
                        size = 48.dp,
                        onClick = {
                            val mixed = tracks.shuffled()
                            onPlay(mixed.first(), mixed)
                        }
                    )
                }
            }
        }

        GlassCircleButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = tr("Atrás", "Back"),
            modifier = Modifier.statusBarsPadding().padding(12.dp),
            size = 42.dp,
            onClick = onBack
        )
    }
}

/** Fila de canción: en vez del número, su propia carátula (con las barras de ecualizador encima si es la que suena). */
@Composable
private fun TrackLine(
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
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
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
                    ) {
                        EqualizerBars(isPlaying, Color.White, Modifier.size(18.dp))
                    }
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
            if (track.durationSec > 0) {
                Text(
                    "%d:%02d".format(track.durationSec / 60, track.durationSec % 60),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
