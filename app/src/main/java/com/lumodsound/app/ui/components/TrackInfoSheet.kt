package com.lumodsound.app.ui.components

import com.lumodsound.app.tr
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.lumodsound.app.data.SongInfo
import com.lumodsound.app.data.SongInfoRepository
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.theme.AccentRed
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hoja "Información" de una canción: sube desde abajo con el fondo desenfocado, título
 * centrado con "Listo" en rojo, cabecera con la carátula y datos en una lista agrupada (etiqueta a la izquierda,
 * valor a la derecha). Debajo, accesos para buscar la canción en Musixmatch y en Genius.
 */
@Composable
fun TrackInfoDialog(track: Track, onDismiss: () -> Unit) {
    // Título, artista y duración se ven al instante; género, año y álbum llegan de la red (hasta entonces parpadean)
    val loaded by produceState<SongInfo?>(null, track.id) { value = SongInfoRepository.load(track) }
    val info = loaded ?: SongInfoRepository.basic(track)
    val loading = loaded == null

    var shown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { shown = true }
    val close: () -> Unit = {
        scope.launch {
            shown = false
            delay(240)
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // La ventana ocupa toda la pantalla, con un velo suave y lo de atrás desenfocado (Android 12+)
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let { w ->
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                w.setDimAmount(0.32f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    w.attributes = w.attributes.also { it.blurBehindRadius = 28 }
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(200))
            ) {
                InfoSheet(track = track, info = info, loading = loading, onDone = close)
            }
        }
    }
}

@Composable
private fun InfoSheet(track: Track, info: SongInfo, loading: Boolean, onDone: () -> Unit) {
    val extras = LocalLumodSoundExtras.current
    val ink = MaterialTheme.colorScheme.onSurface
    val context = LocalContext.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val query = "${track.title} ${track.artist}".trim()

    Column(
        Modifier
            .fillMaxWidth()
            // Tocar la hoja no la cierra (el toque de fuera sí)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .clip(shape)
            .background(extras.sheetTint)
            .border(0.6.dp, extras.hairline, shape)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 20.dp)
    ) {
        // Asa
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .width(38.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = 0.3f))
        )
        // Título y "Listo"
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp)) {
            Text(
                tr("Información", "Info"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                modifier = Modifier.align(Alignment.Center)
            )
            Text(
                tr("Listo", "Done"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = AccentRed,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .pressClickable(onDone)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // Cabecera: carátula, título y artista
        Row(
            Modifier.fadeSlideIn(40).fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(track.artwork(300), Modifier.size(72.dp), RoundedCornerShape(10.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    info.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (info.artist.isNotBlank()) {
                    Text(
                        info.artist,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Datos: lista agrupada
        Column(
            Modifier
                .fadeSlideIn(90)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(extras.group)
        ) {
            val unknown = if (loading) null else "—"
            InfoRow(tr("Género", "Genre"), info.genre ?: unknown, loading && info.genre == null)
            InfoDivider()
            InfoRow(tr("Artista", "Artist"), info.artist.ifBlank { "—" }, false)
            InfoDivider()
            InfoRow(tr("Álbum", "Album"), info.album ?: unknown, loading && info.album == null)
            InfoDivider()
            InfoRow(tr("Año", "Year"), info.year ?: unknown, loading && info.year == null)
            InfoDivider()
            InfoRow(tr("Duración", "Duration"), if (info.durationSec > 0) formatTime(info.durationSec * 1000) else "—", false)
            // Datos de YouTube Music (InnerTube): solo salen las filas que la canción tiene
            info.label?.let { InfoDivider(); InfoRow(tr("Sello", "Label"), it, false) }
            info.releaseDate?.let { InfoDivider(); InfoRow(tr("Lanzamiento", "Released"), it, false) }
            info.credits.forEach { (k, v) -> InfoDivider(); InfoRow(k, v, false) }
            info.copyright?.let { InfoDivider(); InfoRow(tr("Derechos", "Copyright"), it, false) }
        }

        // "Acerca de" (Wikipedia) y la descripción del vídeo de YouTube, igual que las fuentes de texto de Mochy
        if (info.about != null) {
            Spacer(Modifier.height(18.dp))
            TextCard(
                title = tr("Acerca de", "About"),
                text = info.about,
                footer = "Wikipedia",
                onFooter = info.aboutUrl?.let { url -> { openUrl(context, url) } },
                modifier = Modifier.fadeSlideIn(120)
            )
        }
        if (info.description != null) {
            Spacer(Modifier.height(18.dp))
            TextCard(
                title = tr("Descripción", "Description"),
                text = info.description,
                footer = "YouTube Music",
                onFooter = null,
                modifier = Modifier.fadeSlideIn(135)
            )
        }

        Spacer(Modifier.height(18.dp))

        // Buscar la canción en otros sitios
        Column(
            Modifier
                .fadeSlideIn(150)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(extras.group)
        ) {
            LinkRow(Icons.Outlined.Lyrics, Color(0xFFFF6050), tr("Buscar en Musixmatch", "Search on Musixmatch")) {
                openUrl(context, "https://www.musixmatch.com/search/" + Uri.encode(query))
            }
            InfoDivider(start = 62.dp)
            LinkRow(Icons.Outlined.Search, Color(0xFFE6C700), tr("Buscar en Genius", "Search on Genius")) {
                openUrl(context, "https://genius.com/search?q=" + Uri.encode(query))
            }
        }
    }
}

/** Tarjeta con un texto largo (recortado a unas líneas, con "Más/Menos") y su fuente debajo. */
@Composable
private fun TextCard(
    title: String,
    text: String,
    footer: String,
    onFooter: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var expanded by remember(text) { mutableStateOf(false) }
    val long = text.length > 220 || text.count { it == '\n' } > 4
    Column(modifier.fillMaxWidth()) {
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LocalLumodSoundExtras.current.group)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis
            )
            if (long) {
                Text(
                    if (expanded) tr("Menos", "Less") else tr("Más", "More"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentRed,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .pressClickable { expanded = !expanded }
                )
            }
            Text(
                footer,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .then(if (onFooter != null) Modifier.pressClickable(onFooter) else Modifier)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?, loading: Boolean) {
    // Mientras llega el dato, parpadea suavemente en vez de quedarse vacío
    val pulse = rememberInfiniteTransition(label = "infoPulse")
    val a by pulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "infoPulseAlpha"
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(16.dp))
        Text(
            value ?: "···",
            fontSize = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).then(if (loading) Modifier.alpha(a) else Modifier)
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, tint: Color, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(tint),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(
            Icons.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun InfoDivider(start: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start),
        thickness = 0.5.dp,
        color = LocalLumodSoundExtras.current.separator
    )
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
