package com.lumodsound.app.ui.settings

import com.lumodsound.app.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lumodsound.app.data.DiscordApi
import com.lumodsound.app.data.DiscordAuth
import com.lumodsound.app.data.DiscordSettings
import com.lumodsound.app.data.DiscordStore
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.theme.AccentRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val DiscordBlurple = Color(0xFF5865F2)
private val StatusOnline = Color(0xFF23A55A)
private val StatusIdle = Color(0xFFF0B232)
private val StatusDnd = Color(0xFFF23F43)

// Colores de Discord (modo oscuro): la vista previa siempre se ve como se verá allí, sea cual sea el tema de la app
private val DcPopout = Color(0xFF111214)
private val DcActivity = Color(0xFF1E1F22)
private val DcText = Color(0xFFF2F3F5)
private val DcMuted = Color(0xFFB5BAC1)
private val DcTrack = Color(0xFF4E5058)

/**
 * Ajustes de la presencia en Discord. Misma lógica y mismo ID de aplicación que en LumodSound, con el estilo de
 * listas agrupadas y una vista previa de cómo se verá en el perfil de Discord.
 */
@Composable
fun DiscordSettingsScreen(
    coverUrl: String?,
    track: Track?,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { DiscordStore.get(context) }
    val s by store.settings.collectAsStateWithLifecycle()

    // Si ya hay cuenta pero falta la foto o el nombre (versión anterior, o falló al conectar), se leen de Discord
    LaunchedEffect(s.connected) {
        if (s.connected && (s.avatarUrl == null || s.username == null || s.username == "Discord")) {
            withContext(Dispatchers.IO) {
                val token = DiscordAuth.validAccessToken(context)
                val profile = token?.let { DiscordApi.fetchProfile("Bearer $it") }
                if (profile != null) store.setProfile(profile)
            }
        }
    }

    SettingsScaffold(
        title = "Discord",
        subtitle = tr("Muestra lo que escuchas", "Show what you're listening to"),
        coverUrl = coverUrl,
        onBack = onBack,
        bottomPadding = bottomPadding,
        modifier = modifier
    ) {
        if (!s.noticeHidden) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(GroupColor)
                    .padding(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = AccentRed, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Se usa el inicio de sesión oficial de Discord (OAuth2): la app nunca ve tu contraseña y el acceso se guarda cifrado en este teléfono.", "Uses Discord's official sign-in (OAuth2): the app never sees your password, and access is stored encrypted on this phone."),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Ocultar", "Hide"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentRed,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { store.setNoticeHidden(true) }
                    )
                }
            }
        }

        // Cuenta: nombre y foto salen de Discord
        SettingsGroup(title = tr("Cuenta", "Account"), delayMs = 60) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DiscordAvatar(s, size = 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (s.connected) (s.username ?: "Discord") else "Discord",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (s.connected) StatusOnline else MaterialTheme.colorScheme.outline)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (s.connected) tr("Conectado", "Connected") else tr("No conectado", "Not connected"),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (s.connected) {
                    LumodButton(text = tr("Desconectar", "Disconnect"), kind = ButtonKind.Destructive) {
                        store.disconnect()
                        android.widget.Toast.makeText(context, tr("Discord desconectado", "Discord disconnected"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else {
                    LumodButton(text = tr("Conectar con Discord", "Connect with Discord")) { DiscordAuth.start(context, s.appId) }
                }
            }
        }

        // Vista previa de cómo se verá en Discord (cambia al tocar las opciones de abajo)
        SettingsGroup(
            title = tr("Vista previa", "Preview"),
            footer = tr("Así se verá tu perfil en Discord con lo que estás escuchando.", "This is how your Discord profile will look with what you're listening to."),
            delayMs = 100
        ) {
            Box(Modifier.padding(12.dp)) { DiscordPreview(s, track) }
        }

        SettingsGroup(
            title = tr("Presencia", "Presence"),
            footer = tr("El álbum es el texto que Discord muestra al pasar el cursor sobre la portada. Si lo ocultas, la portada va sin texto.", "The album is the text Discord shows when hovering over the cover. If you hide it, the cover has no text."),
            delayMs = 140
        ) {
            SettingsToggleRow(Icons.Rounded.Visibility, DiscordBlurple, tr("Mostrar en Discord", "Show on Discord"), s.enabled, s.connected, store::setEnabled)
            GroupDivider()
            SettingsToggleRow(Icons.Rounded.Timeline, Color(0xFF0A84FF), tr("Barra de progreso", "Progress bar"), s.showProgress, s.connected, store::setShowProgress)
            GroupDivider()
            SettingsToggleRow(Icons.Rounded.TouchApp, Color(0xFFFF9F0A), tr("Botón “Escuchar”", "“Listen” button"), s.showButton, s.connected, store::setShowButton)
            GroupDivider()
            SettingsToggleRow(Icons.Rounded.PauseCircle, Color(0xFF8E8E93), tr("Ocultar al pausar", "Hide when paused"), s.hideWhenPaused, s.connected, store::setHideWhenPaused)
            GroupDivider()
            SettingsToggleRow(Icons.Rounded.Album, AccentRed, tr("Mostrar álbum", "Show album"), s.showAlbum, s.connected, store::setShowAlbum)
        }

        SettingsGroup(title = tr("Título en Discord", "Title on Discord"), delayMs = 180) {
            ChoiceRow(Icons.Rounded.MusicNote, AccentRed, tr("Nombre de la canción", "Song name"), s.titleSource == "song", s.connected) { store.setTitleSource("song") }
            GroupDivider()
            ChoiceRow(Icons.Rounded.Person, Color(0xFF30B0C7), tr("Nombre del artista", "Artist name"), s.titleSource == "artist", s.connected) { store.setTitleSource("artist") }
        }

        SettingsGroup(title = tr("Texto de actividad", "Activity text"), delayMs = 220) {
            ChoiceRow(Icons.Rounded.Headphones, DiscordBlurple, tr("Escuchando", "Listening to"), s.activityType == 2, s.connected) { store.setActivityType(2) }
            GroupDivider()
            ChoiceRow(Icons.Rounded.Visibility, Color(0xFF0A84FF), tr("Viendo", "Watching"), s.activityType == 3, s.connected) { store.setActivityType(3) }
            GroupDivider()
            ChoiceRow(Icons.Rounded.SportsEsports, Color(0xFF34C759), tr("Jugando", "Playing"), s.activityType == 0, s.connected) { store.setActivityType(0) }
        }

        SettingsGroup(title = tr("Nombre tras el verbo", "Name after the verb"), delayMs = 260) {
            ChoiceRow(Icons.Rounded.Edit, Color(0xFF8E8E93), tr("Texto fijo", "Fixed text"), s.nameSource == "fixed", s.connected) { store.setNameSource("fixed") }
            GroupDivider()
            ChoiceRow(Icons.Rounded.MusicNote, AccentRed, tr("Nombre de la canción", "Song name"), s.nameSource == "song", s.connected) { store.setNameSource("song") }
            GroupDivider()
            ChoiceRow(Icons.Rounded.Person, Color(0xFF30B0C7), tr("Nombre del artista", "Artist name"), s.nameSource == "artist", s.connected) { store.setNameSource("artist") }
            if (s.nameSource == "fixed") {
                Box(
                    Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                        .alpha(if (s.connected) 1f else 0.4f)
                ) {
                    if (s.activityName.isEmpty()) {
                        Text(tr("Texto (p. ej. LumodSound)", "Text (e.g. LumodSound)"), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                    }
                    BasicTextField(
                        value = s.activityName,
                        onValueChange = store::setActivityName,
                        enabled = s.connected,
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(AccentRed),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        SettingsGroup(title = tr("Estado", "Status"), delayMs = 300) {
            StatusRow(tr("En línea", "Online"), StatusOnline, s.status == "online", s.connected) { store.setStatus("online") }
            GroupDivider()
            StatusRow(tr("Ausente", "Idle"), StatusIdle, s.status == "idle", s.connected) { store.setStatus("idle") }
            GroupDivider()
            StatusRow(tr("No molestar", "Do not disturb"), StatusDnd, s.status == "dnd", s.connected) { store.setStatus("dnd") }
        }
    }
}

/** Foto de perfil de Discord (o la inicial del nombre si aún no hay foto). */
@Composable
private fun DiscordAvatar(s: DiscordSettings, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (s.connected) DiscordBlurple else Color(0xFF3A3A3C)),
        contentAlignment = Alignment.Center
    ) {
        if (s.connected && s.avatarUrl != null) {
            AsyncImage(
                model = s.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else if (s.connected) {
            Text(
                (s.username ?: "D").take(1).uppercase(),
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(size * 0.55f))
        }
    }
}

/** Réplica del cuadro de actividad del perfil de Discord, con lo que sonaría según los ajustes actuales. */
@Composable
private fun DiscordPreview(s: DiscordSettings, track: Track?) {
    val title = track?.title?.ifBlank { null } ?: "Stand By Me"
    val artist = track?.artist ?: "Ben E. King"
    val cover = track?.artwork(300)?.takeIf { it.startsWith("http") }
    val durSec = track?.durationSec?.takeIf { it > 0 } ?: 174L
    val elapsed = (durSec * 0.36f).toLong()

    val byArtist = s.titleSource == "artist" && artist.isNotBlank()
    val main = if (byArtist) artist else title
    val sub = if (byArtist) title else artist
    val named = when (s.nameSource) {
        "song" -> title
        "artist" -> artist.ifBlank { s.activityName }
        else -> s.activityName
    }.trim().ifBlank { "LumodSound" }
    val verb = when (s.activityType) {
        3 -> tr("Viendo", "Watching")
        0 -> tr("Jugando a", "Playing")
        else -> tr("Escuchando", "Listening to")
    }
    val statusColor = when (s.status) {
        "idle" -> StatusIdle
        "dnd" -> StatusDnd
        else -> StatusOnline
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DcPopout)
            .padding(14.dp)
    ) {
        // Cabecera: foto con el punto de estado y nombre
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                DiscordAvatar(s, size = 44.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(DcPopout)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                if (s.connected) (s.username ?: "Discord") else tr("Tu nombre de Discord", "Your Discord name"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = DcText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(12.dp))

        // Cuadro de actividad
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DcActivity)
                .padding(12.dp)
        ) {
            Row {
                Text("$verb ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DcMuted)
                Text(
                    named,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = DcText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(DcTrack),
                    contentAlignment = Alignment.Center
                ) {
                    if (cover != null) {
                        AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp))
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DcMuted, modifier = Modifier.size(28.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(main, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DcText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub.isNotBlank()) {
                        Text(sub, fontSize = 13.sp, color = DcMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (s.showProgress) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(DcTrack)
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.36f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(DcText)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text(clock(elapsed), fontSize = 11.sp, color = DcMuted, modifier = Modifier.weight(1f))
                            Text(clock(durSec), fontSize = 11.sp, color = DcMuted)
                        }
                    }
                }
            }
            if (s.showButton) {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(DcTrack)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Escuchar en YouTube Music", "Listen on YouTube Music"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DcText)
                }
            }
        }
    }
}

private fun clock(sec: Long): String = "%d:%02d".format(sec / 60, sec % 60)

/** Fila de lista con una marca a la derecha en la opción elegida. */
@Composable
private fun ChoiceRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (enabled) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                else Modifier
            )
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun StatusRow(label: String, color: Color, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (enabled) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                else Modifier
            )
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentRed, modifier = Modifier.size(22.dp))
        }
    }
}
