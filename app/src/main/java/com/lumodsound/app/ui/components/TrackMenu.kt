package com.lumodsound.app.ui.components

import com.lumodsound.app.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VideocamOff
import com.lumodsound.app.data.isLocal
import androidx.compose.material.icons.outlined.OndemandVideo
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.lumodsound.app.data.Downloads
import com.lumodsound.app.data.Track
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Downloading
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Acciones que el menú de una canción puede hacer; las pone AppRoot (conectadas al ViewModel). */
class TrackActions(
    val openArtist: (String) -> Unit = {},
    val openAlbum: (Track) -> Unit = {},
    val playNext: (Track) -> Unit = {},
    val addToQueue: (Track) -> Unit = {},
    val toggleLike: (Track) -> Unit = {},
    val liked: Set<String> = emptySet(),
    /** Abre el vídeo oficial de la canción en el reproductor de vídeo (en el reproductor grande, lo pone/quita como canvas). */
    val openVideo: (Track) -> Unit = {},
    /** Pone o quita el vídeo oficial como canvas del reproductor grande. */
    val toggleVideoCanvas: (Track) -> Unit = {},
    /** Canción cuyo vídeo canvas está activo (para mostrar "Quitar video" en su menú). */
    val videoCanvasId: String? = null,
    val videoAudio: Boolean = false,
    val toggleVideoAudio: () -> Unit = {}
)

val LocalTrackActions = androidx.compose.runtime.compositionLocalOf { TrackActions() }

private val MenuShape = RoundedCornerShape(26.dp)

/** Coloca la hoja justo debajo de los puntitos, alineada a su borde derecho; si no cabe, la pone encima. */
private class MenuPositionProvider(private val gapPx: Int, private val marginPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(marginPx, maxX)
        val below = anchorBounds.bottom + gapPx
        val y = if (below + popupContentSize.height > windowSize.height - marginPx)
            anchorBounds.top - popupContentSize.height - gapPx
        else below
        return IntOffset(x, y.coerceAtLeast(marginPx))
    }
}

/**
 * Los tres puntitos de una canción. Al tocarlos se abre una hoja pequeña flotante junto a ellos (no es pantalla
 * completa): negra translúcida, esquinas muy redondeadas, sombra suave y filas con icono + texto, con una animación
 * de resorte que crece desde el botón. Trae las acciones de la canción (a continuación, cola, artista, enlace, compartir, favoritos).
 */
@Composable
fun TrackMenuButton(
    track: Track,
    modifier: Modifier = Modifier,
    /** false = sin "Reproducir a continuación" ni "Agregar a la cola" (por ejemplo, en el reproductor grande). */
    showQueueActions: Boolean = true,
    /** true = con "Ver video" (el reproductor grande): abre el vídeo oficial de la canción. */
    showVideoAction: Boolean = false,
    triggerSize: Dp = 40.dp,
    /** Aspecto propio de los tres puntitos; si es null se dibuja el icono gris de las listas. */
    trigger: (@Composable () -> Unit)? = null
) {
    // Estado de la animación: la ventana sigue viva mientras se reproduce la salida
    val visible = remember { MutableTransitionState(false) }
    // Hoja "Información" de la canción (género, año, álbum...)
    var infoOpen by remember { mutableStateOf(false) }
    val actions = LocalTrackActions.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isLiked = track.id in actions.liked
    val density = androidx.compose.ui.platform.LocalDensity.current
    val positioner = remember(density) {
        MenuPositionProvider(with(density) { 6.dp.roundToPx() }, with(density) { 12.dp.roundToPx() })
    }

    Box(modifier) {
        Box(
            Modifier
                .size(triggerSize)
                .pressClickable { visible.targetState = true },
            contentAlignment = Alignment.Center
        ) {
            if (trigger != null) {
                trigger()
            } else {
                Icon(
                    Icons.Rounded.MoreHoriz,
                    contentDescription = tr("Más", "More"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (visible.currentState || visible.targetState) {
            Popup(
                popupPositionProvider = positioner,
                onDismissRequest = { visible.targetState = false },
                properties = PopupProperties(focusable = true)
            ) {
                AnimatedVisibility(
                    visibleState = visible,
                    enter = fadeIn(tween(140)) + scaleIn(
                        initialScale = 0.4f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.6f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = tween(140)
                    )
                ) {
                    val extras = LocalLumodSoundExtras.current
                    // Margen interior para que la sombra no se corte con los bordes de la ventana
                    Box(Modifier.padding(16.dp)) {
                        Column(
                            Modifier
                                .shadow(
                                    22.dp, MenuShape,
                                    ambientColor = Color.Black.copy(alpha = if (extras.isDark) 1f else 0.35f),
                                    spotColor = Color.Black.copy(alpha = if (extras.isDark) 1f else 0.35f)
                                )
                                .clip(MenuShape)
                                .background(extras.menuTint)
                                .border(0.6.dp, extras.hairline, MenuShape)
                                .defaultMinSize(minWidth = 232.dp)
                                .padding(vertical = 4.dp)
                        ) {
                            val close = { visible.targetState = false }
                            if (showQueueActions) {
                                MenuRow(Icons.Outlined.SkipNext, tr("Reproducir a continuación", "Play next")) {
                                    close(); actions.playNext(track)
                                }
                                MenuRow(Icons.Outlined.Add, tr("Agregar a la cola", "Add to queue")) {
                                    close(); actions.addToQueue(track)
                                }
                                MenuDivider()
                            }
                            if (showVideoAction && !track.isLocal) {
                                val canvasOn = actions.videoCanvasId == track.id
                                MenuRow(
                                    if (canvasOn) Icons.Outlined.VideocamOff else Icons.Outlined.OndemandVideo,
                                    if (canvasOn) tr("Quitar video", "Remove video") else tr("Ver video", "Watch video")
                                ) {
                                    close(); actions.openVideo(track)
                                }
                                if (canvasOn) {
                                    MenuRow(
                                        if (actions.videoAudio) Icons.Outlined.MusicNote else Icons.Outlined.VolumeUp,
                                        if (actions.videoAudio) tr("Usar audio de la canción", "Use song audio") else tr("Usar audio del video", "Use video audio")
                                    ) {
                                        close(); actions.toggleVideoAudio()
                                    }
                                }
                            }
                            MenuRow(Icons.Outlined.PersonOutline, track.artist) {
                                close(); actions.openArtist(track.artist)
                            }
                            MenuRow(Icons.Outlined.Album, tr("Ir al álbum", "Go to album")) {
                                close(); actions.openAlbum(track)
                            }
                            MenuRow(Icons.Outlined.ContentCopy, tr("Copiar enlace", "Copy link")) {
                                close(); clipboard.setText(AnnotatedString(track.url))
                            }
                            MenuRow(Icons.Outlined.Share, tr("Compartir", "Share")) {
                                close()
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, "${track.title} – ${track.artist}\n${track.url}")
                                }
                                context.startActivity(
                                    android.content.Intent.createChooser(send, null)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            if (!track.isLocal && !track.isCollection) {
                                val downloads by Downloads.states.collectAsStateWithLifecycle()
                                when (downloads[track.id]) {
                                    Downloads.DONE -> MenuRow(Icons.Outlined.DownloadDone, tr("Quitar descarga", "Remove download")) {
                                        close(); Downloads.remove(context, track.id)
                                    }
                                    Downloads.IN_PROGRESS -> MenuRow(Icons.Outlined.Downloading, tr("Cancelar descarga", "Cancel download")) {
                                        close(); Downloads.remove(context, track.id)
                                    }
                                    else -> MenuRow(Icons.Outlined.Download, tr("Descargar", "Download")) {
                                        close(); Downloads.download(context, track)
                                    }
                                }
                            }
                            MenuRow(Icons.Outlined.Info, tr("Información", "Info")) {
                                close(); infoOpen = true
                            }
                            MenuDivider()
                            MenuRow(
                                if (isLiked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                if (isLiked) tr("Quitar de Favoritos", "Remove from Favorites") else tr("Agregar a Favoritos", "Add to Favorites")
                            ) { close(); actions.toggleLike(track) }
                        }
                    }
                }
            }
        }

        if (infoOpen) {
            TrackInfoDialog(track = track, onDismiss = { infoOpen = false })
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    )
}

@Composable
private fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .pressClickable(onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
