package com.lumodsound.app.ui.components

import com.lumodsound.app.tr
import com.lumodsound.app.data.isLocal
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.Downloads
import com.lumodsound.app.data.Track
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Downloading
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.ui.theme.AccentRed

/**
 * Lo lee cada pantalla de fondo (Biblioteca...) para desenfocarse mientras el menú de acciones está abierto,
 * igual que el resto de la app con sus hojas de cristal.
 */
object TrackSheetState {
    var open by mutableStateOf(false)
        internal set
}

/**
 * Menú contextual estilo "Action Sheet" de iOS: una tarjeta redondeada flotante con las acciones (cabecera con la
 * carátula arriba) y, separada, la pastilla "Cancelar". Sube desde abajo sobre un velo oscuro; tocar fuera o el
 * gesto de atrás la cierra. [track] en null = cerrada.
 */
@Composable
fun TrackActionSheet(
    track: Track?,
    inLibrary: Boolean,
    onDismiss: () -> Unit,
    onPrimary: (Track) -> Unit
) {
    // Se recuerda la última canción para que el contenido no desaparezca durante la animación de salida
    var last by remember { mutableStateOf(track) }
    LaunchedEffect(track) { if (track != null) last = track }
    val t = track ?: last

    val actions = LocalTrackActions.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val visible = track != null

    BackHandler(enabled = visible, onBack = onDismiss)
    DisposableEffect(visible) {
        TrackSheetState.open = visible
        onDispose { TrackSheetState.open = false }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(160))
        ) {
            if (t == null) return@AnimatedVisibility
            val close = onDismiss
            val extras = LocalLumodSoundExtras.current
            // Cristal translúcido: lo de atrás queda desenfocado (TrackSheetState) y se intuye a través de la hoja
            val sheetColor = extras.sheetTint
            val ink = MaterialTheme.colorScheme.onSurface
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp)
                    .padding(bottom = 10.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(sheetColor)
                        .border(0.6.dp, extras.hairline, RoundedCornerShape(16.dp))
                        // Que un toque dentro de la tarjeta no llegue al velo
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Artwork(t.artwork(200), Modifier.size(44.dp), RoundedCornerShape(7.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    SheetDivider()
                    SheetRow(Icons.Outlined.PlayArrow, if (t.isCollection) tr("Abrir", "Open") else tr("Reproducir", "Play")) { close(); onPrimary(t) }
                    if (!t.isCollection) {
                        SheetDivider()
                        SheetRow(Icons.Outlined.SkipNext, tr("Reproducir a continuación", "Play next")) { close(); actions.playNext(t) }
                        SheetDivider()
                        SheetRow(Icons.Outlined.Add, tr("Agregar a la cola", "Add to queue")) { close(); actions.addToQueue(t) }
                        if (!t.isLocal) {
                            SheetDivider()
                            SheetRow(Icons.Outlined.Album, tr("Ir al álbum", "Go to album")) { close(); actions.openAlbum(t) }
                        }
                    }
                    if (t.artist.isNotBlank() && !t.isLocal) {
                        SheetDivider()
                        SheetRow(Icons.Outlined.PersonOutline, tr("Ir al artista", "Go to artist")) { close(); actions.openArtist(t.artist) }
                    }
                    // Una canción del teléfono no tiene enlace que compartir
                    if (!t.isLocal) {
                        SheetDivider()
                        SheetRow(Icons.Outlined.ContentCopy, tr("Copiar enlace", "Copy link")) { close(); clipboard.setText(AnnotatedString(t.url)) }
                        SheetDivider()
                        SheetRow(Icons.Outlined.Share, tr("Compartir", "Share")) {
                            close()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${t.title} – ${t.artist}\n${t.url}")
                            }
                            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    if (!t.isLocal && !t.isCollection) {
                        val downloads by Downloads.states.collectAsStateWithLifecycle()
                        SheetDivider()
                        when (downloads[t.id]) {
                            Downloads.DONE -> SheetRow(Icons.Outlined.DownloadDone, tr("Quitar descarga", "Remove download")) {
                                close(); Downloads.remove(context, t.id)
                            }
                            Downloads.IN_PROGRESS -> SheetRow(Icons.Outlined.Downloading, tr("Cancelar descarga", "Cancel download")) {
                                close(); Downloads.remove(context, t.id)
                            }
                            else -> SheetRow(Icons.Outlined.Download, tr("Descargar", "Download")) {
                                close(); Downloads.download(context, t)
                            }
                        }
                    }
                    if (inLibrary) {
                        SheetDivider()
                        SheetRow(Icons.Outlined.BookmarkRemove, tr("Quitar de la biblioteca", "Remove from library"), destructive = true) {
                            close(); actions.toggleLike(t)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .pressClickable(onDismiss)
                        .clip(RoundedCornerShape(16.dp))
                        .background(sheetColor)
                        .border(0.6.dp, extras.hairline, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Cancelar", "Cancel"), color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun SheetDivider() {
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
}

@Composable
private fun SheetRow(icon: ImageVector, text: String, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) AccentRed else MaterialTheme.colorScheme.onSurface
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent,
        tween(120),
        label = "sheetRowPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(rowBg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
    }
}
