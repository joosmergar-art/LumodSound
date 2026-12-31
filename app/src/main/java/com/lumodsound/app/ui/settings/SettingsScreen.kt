package com.lumodsound.app.ui.settings

import androidx.compose.material.icons.rounded.Language
import com.lumodsound.app.LanguageMode
import com.lumodsound.app.AppLanguage
import com.lumodsound.app.tr
import com.lumodsound.app.ui.theme.isAppDark
import com.lumodsound.app.ui.theme.ThemeState
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DarkMode
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.CanvasCache
import com.lumodsound.app.data.PlayerStyleStore
import com.lumodsound.app.data.SpotifyStore
import com.lumodsound.app.ui.components.GlassSheet
import com.lumodsound.app.ui.components.blurBehindSheet
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Configuración (se abre desde el icono de perfil): tarjeta de la cuenta, servicios (Spotify), reproducción,
 * almacenamiento y acerca de. Todo.
 */
@Composable
fun SettingsScreen(
    coverUrl: String?,
    autoplay: Boolean,
    crossfadeSeconds: Int,
    onCrossfade: () -> Unit,
    onLanguage: (LanguageMode) -> Unit,
    onAutoplay: () -> Unit,
    onSpotify: () -> Unit,
    onDiscord: () -> Unit,
    onLyrics: () -> Unit,
    googleConnected: Boolean,
    onGoogleLogin: () -> Unit,
    onGoogleLogout: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spotify by SpotifyStore.get(context).settings.collectAsStateWithLifecycle()
    val discord by com.lumodsound.app.data.DiscordStore.get(context).settings.collectAsStateWithLifecycle()
    val lyricSources by com.lumodsound.app.data.LyricsSourceStore.get(context).settings.collectAsStateWithLifecycle()
    val playerStyleStore = remember { PlayerStyleStore.get(context) }
    val fullCover by playerStyleStore.fullCover.collectAsStateWithLifecycle()
    val videoBlur by playerStyleStore.videoBlur.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var refresh by remember { mutableIntStateOf(0) }
    val audioBytes by produceState(0L, refresh) {
        value = withContext(Dispatchers.IO) { runCatching { AudioCache.usedBytes(context) }.getOrDefault(0L) }
    }
    val canvasBytes by produceState(0L, refresh) {
        value = withContext(Dispatchers.IO) { runCatching { CanvasCache.usedBytes(context) }.getOrDefault(0L) }
    }
    var cacheMb by remember { mutableIntStateOf(AudioCache.maxMb(context)) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
    SettingsScaffold(
        title = tr("Configuración", "Settings"),
        subtitle = null,
        coverUrl = coverUrl,
        onBack = onBack,
        bottomPadding = bottomPadding,
        modifier = Modifier.blurBehindSheet(confirmClear || confirmLogout)
    ) {
        // Tarjeta de la cuenta
        ProfileCard(
            name = tr("Mi música", "My music"),
            detail = if (googleConnected) tr("Google conectado", "Google connected") else tr("Iniciar sesión con Google", "Sign in with Google"),
            onClick = { if (googleConnected) confirmLogout = true else onGoogleLogin() }
        )

        SettingsGroup(title = tr("Servicios", "Services"), delayMs = 60) {
            SettingsRow(
                icon = Icons.Rounded.AccountCircle,
                tint = Color(0xFF4285F4),
                title = tr("Cuenta de Google", "Google account"),
                value = if (googleConnected) tr("Conectada", "Connected") else tr("Iniciar sesión", "Sign in"),
                chevron = true,
                onClick = { if (googleConnected) confirmLogout = true else onGoogleLogin() }
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.MusicNote,
                tint = SpotifyGreen,
                title = "Spotify",
                value = when {
                    !spotify.connected -> tr("No conectado", "Not connected")
                    spotify.lyrics || spotify.canvas -> tr("Conectado", "Connected")
                    else -> tr("Desactivado", "Off")
                },
                chevron = true,
                onClick = onSpotify
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.SportsEsports,
                tint = DiscordBlurple,
                title = "Discord",
                value = when {
                    !discord.connected -> tr("No conectado", "Not connected")
                    discord.enabled -> discord.username ?: tr("Activado", "On")
                    else -> tr("Desactivado", "Off")
                },
                chevron = true,
                onClick = onDiscord
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.Subtitles,
                tint = Color(0xFFFF2D55),
                title = tr("Letras", "Lyrics"),
                value = tr("${lyricSources.enabled.size} proveedores", "${lyricSources.enabled.size} providers"),
                chevron = true,
                onClick = onLyrics
            )
        }

        SettingsGroup(title = tr("Apariencia", "Appearance"), delayMs = 90) {
            val dark = isAppDark()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, Color(0xFF5E5CE6))
                    Spacer(Modifier.width(14.dp))
                    Text(tr("Tema", "Theme"), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(12.dp))
                ThemeSegmented(selected = ThemeState.mode, onSelect = { ThemeState.set(context, it) })
            }
        }
        SettingsFootnote(tr("Sistema usa el modo claro u oscuro de tu teléfono.", "System follows your phone's light or dark mode."))

        SettingsGroup(title = tr("Idioma", "Language"), delayMs = 105) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.Language, Color(0xFF0A84FF))
                    Spacer(Modifier.width(14.dp))
                    Text(tr("Idioma de la app", "App language"), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(12.dp))
                LanguageSegmented(selected = AppLanguage.mode, onSelect = onLanguage)
            }
        }
        SettingsFootnote(tr(
            "Sistema usa español si tu teléfono está en español y, si no, inglés.",
            "System uses Spanish if your phone is in Spanish, and English otherwise."
        ))

        SettingsGroup(title = tr("Reproducción", "Playback"), delayMs = 120) {
            SettingsToggleRow(
                icon = Icons.Rounded.AllInclusive,
                tint = AccentRed,
                title = tr("Reproducción automática", "Autoplay"),
                checked = autoplay,
                onChange = { onAutoplay() }
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.MusicNote,
                tint = Color(0xFF5E5CE6),
                title = "Crossfade",
                value = if (crossfadeSeconds == 0) tr("Desactivado", "Off") else "$crossfadeSeconds s",
                onClick = onCrossfade
            )
        }
        SettingsFootnote(tr("Al terminar la cola sigue sonando música parecida.", "When the queue ends, similar music keeps playing."))

        SettingsGroup(title = tr("Datos móviles", "Mobile data"), delayMs = 135) {
            SettingsToggleRow(
                icon = Icons.Rounded.DataSaverOn,
                tint = Color(0xFF34C759),
                title = tr("Ahorro de datos", "Data saver"),
                checked = com.lumodsound.app.data.DataSaver.enabled,
                onChange = { com.lumodsound.app.data.DataSaver.set(context, it) }
            )
        }
        SettingsFootnote(tr("Audio de menor calidad (también al descargar), sin precargar la siguiente canción, sin Canvas y videos a 360p.", "Lower audio quality (including downloads), no preloading of the next song, no Canvas, and 360p videos."))

        SettingsGroup(title = tr("Reproductor", "Player"), delayMs = 150) {
            SettingsToggleRow(
                icon = Icons.Rounded.Image,
                tint = Color(0xFFFF9F0A),
                title = tr("Portada completa", "Full-screen cover"),
                checked = fullCover,
                onChange = { playerStyleStore.setFullCover(it) }
            )
            // Desenfoque con shader: solo existe en Android 13 o superior, en versiones anteriores ni se muestra
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                GroupDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.BlurOn,
                    tint = Color(0xFF5E5CE6),
                    title = tr("Desenfoque bajo los controles", "Blur under controls"),
                    checked = videoBlur,
                    onChange = { playerStyleStore.setVideoBlur(it) }
                )
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            SettingsFootnote(tr("La portada y el vídeo se difuminan poco a poco por debajo de los controles. Desactívalo si notas el móvil lento.", "The cover and video gradually blur beneath the controls. Turn it off if your phone feels slow."))
        }

        SettingsGroup(title = tr("Almacenamiento", "Storage"), delayMs = 180) {
            SettingsRow(
                icon = Icons.Rounded.Storage,
                tint = Color(0xFF0A84FF),
                title = tr("Audio en caché", "Cached audio"),
                value = formatBytes(audioBytes)
            )
            GroupDivider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Tamaño de la caché", "Cache size"), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(12.dp))
                CacheSizeSegmented(selected = cacheMb) { mb ->
                    cacheMb = mb
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { AudioCache.setMaxMb(context, mb) } }
                        refresh++
                    }
                }
            }
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.Videocam,
                tint = Color(0xFFBF5AF2),
                title = tr("Videos de Canvas", "Canvas videos"),
                value = formatBytes(canvasBytes)
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.Delete,
                tint = Color(0xFF636366),
                title = tr("Borrar cachés", "Clear caches"),
                destructive = true,
                onClick = { confirmClear = true }
            )
        }

        SettingsFootnote(tr("Al llegar al límite se borran las canciones más antiguas de la caché. Las descargas no cuentan.", "When the limit is reached, the oldest cached songs are deleted. Downloads don't count."))

        SettingsGroup(title = tr("Acerca de", "About"), delayMs = 240) {
            SettingsRow(
                icon = Icons.Rounded.Info,
                tint = Color(0xFF636366),
                title = tr("Versión", "Version"),
                value = versionName(context)
            )
            GroupDivider()
            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                tint = Color(0xFF34C759),
                title = tr("Buscar actualizaciones", "Check for updates"),
                chevron = true,
                onClick = { com.lumodsound.app.data.Updater.check(context, manual = true) }
            )
        }
    }

    GlassSheet(visible = confirmLogout, onDismiss = { confirmLogout = false }) {
        Spacer(Modifier.height(18.dp))
        Text(tr("¿Cerrar sesión de Google?", "Sign out of Google?"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Inicio y Novedades volverán a mostrarse sin tu cuenta de YouTube Music.", "Home and New will be shown without your YouTube Music account again."),
            fontSize = 15.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
        Spacer(Modifier.height(20.dp))
        LumodButton(text = tr("Cerrar sesión", "Sign out"), kind = ButtonKind.Destructive) {
            confirmLogout = false
            onGoogleLogout()
        }
        Spacer(Modifier.height(10.dp))
        LumodButton(text = tr("Cancelar", "Cancel"), kind = ButtonKind.Tinted) { confirmLogout = false }
    }

    // Hoja de cristal: lo de atrás se desenfoca y la hoja sube con resorte
    GlassSheet(visible = confirmClear, onDismiss = { confirmClear = false }) {
        Spacer(Modifier.height(18.dp))
        Text(tr("¿Borrar cachés?", "Clear caches?"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Se borrarán ${formatBytes(audioBytes + canvasBytes)} de audio y videos de la caché. Tu música no se pierde: se vuelve a cargar al escucharla.", "${formatBytes(audioBytes + canvasBytes)} of cached audio and videos will be deleted. You won't lose your music: it loads again when you play it."),
            fontSize = 15.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )
        Spacer(Modifier.height(20.dp))
        LumodButton(text = tr("Borrar cachés", "Clear caches"), kind = ButtonKind.Destructive) {
            confirmClear = false
            scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { AudioCache.clear(context) }
                    runCatching { CanvasCache.clear(context) }
                }
                refresh++
            }
        }
        Spacer(Modifier.height(10.dp))
        LumodButton(text = tr("Cancelar", "Cancel"), kind = ButtonKind.Tinted) { confirmClear = false }
    }
    }
}

/** Avatar con degradado rojo y el nombre de la cuenta; el avatar entra con un rebote. */
@Composable
private fun ProfileCard(name: String, detail: String, onClick: () -> Unit) {
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f)) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(GroupColor)
            .pressClickable(onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    alpha = ((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFFF5E73), AccentRed, Color(0xFFB1122A)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(detail, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SettingsFootnote(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp)
    )
}

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024 * 1024 -> "${(bytes / 1024).coerceAtLeast(0)} KB"
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}

private fun versionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
} catch (e: Exception) {
    "—"
}
