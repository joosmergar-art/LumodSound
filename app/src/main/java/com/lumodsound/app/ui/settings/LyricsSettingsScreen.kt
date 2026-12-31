package com.lumodsound.app.ui.settings

import com.lumodsound.app.tr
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.data.LyricsSource
import com.lumodsound.app.data.LyricsSourceStore
import com.lumodsound.app.data.LyricsTranslator
import androidx.compose.material.icons.rounded.Translate
import com.lumodsound.app.data.SpotifyStore
import com.lumodsound.app.ui.theme.AccentRed

/**
 * Ajustes → Letras: qué proveedores de letras se consultan y en qué orden (como en BitChord). Se preguntan todos a la
 * vez y gana el de más arriba que encuentre la letra. La letra de cada canción se vuelve a buscar al abrir el
 * reproductor con la nueva configuración.
 */
@Composable
fun LyricsSettingsScreen(
    coverUrl: String?,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { LyricsSourceStore.get(context) }
    val s by store.settings.collectAsStateWithLifecycle()
    val spotify by SpotifyStore.get(context).settings.collectAsStateWithLifecycle()
    val spotifyReady = spotify.connected && spotify.lyrics

    SettingsScaffold(
        title = tr("Letras", "Lyrics"),
        subtitle = tr("Proveedores y prioridad", "Providers and priority"),
        coverUrl = coverUrl,
        onBack = onBack,
        bottomPadding = bottomPadding,
        modifier = modifier
    ) {
        SettingsGroup(
            title = tr("Proveedores", "Providers"),
            footer = tr("Se consultan todos a la vez. Si varios encuentran la letra, gana el que está más arriba. ", "All are queried at once. If several find the lyrics, the highest one wins. ") +
                tr("Usa las flechas para cambiar el orden y el interruptor para activar o apagar cada uno.", "Use the arrows to change the order and the switch to turn each one on or off."),
            delayMs = 40
        ) {
            s.order.forEachIndexed { i, source ->
                if (i > 0) GroupDivider(inset = false)
                val on = source in s.enabled
                val detail = if (source == LyricsSource.SPOTIFY && !spotifyReady) {
                    tr("Requiere iniciar sesión en Spotify y activar sus letras", "Requires signing in to Spotify and enabling its lyrics")
                } else {
                    source.detail
                }
                SourceRow(
                    label = source.label,
                    detail = detail,
                    checked = on,
                    canMoveUp = i > 0,
                    canMoveDown = i < s.order.lastIndex,
                    onUp = { store.move(source, -1) },
                    onDown = { store.move(source, 1) },
                    onToggle = { store.setEnabled(source, it) }
                )
            }
        }

        SettingsGroup(
            footer = tr("Si la letra que gana solo está sincronizada por líneas, se sigue buscando una por palabras en los ", "If the winning lyrics are only line-synced, the search continues for word-synced ones in the ") +
                tr("demás proveedores. Gasta un poco más de datos.", "other providers. Uses a bit more data."),
            delayMs = 80
        ) {
            SettingsToggleRow(
                icon = Icons.Rounded.Subtitles,
                tint = AccentRed,
                title = tr("Priorizar letra por sílabas", "Prefer syllable-synced lyrics"),
                checked = s.prioritizeSyllable,
                onChange = store::setPrioritizeSyllable
            )
        }

        SettingsGroup(
            footer = tr("Con un idioma de traducción elegido, la línea sobre el título muestra la traducción en vez del original.", "With a translation language selected, the line above the title shows the translation instead of the original."),
            delayMs = 100
        ) {
            SettingsToggleRow(
                icon = Icons.Rounded.Translate,
                tint = AccentRed,
                title = tr("Traducción sobre el título", "Translation above title"),
                checked = LyricsTranslator.aboveTitle(context).value,
                onChange = { LyricsTranslator.setAboveTitle(context, it) }
            )
        }

        SettingsGroup(delayMs = 120) {
            Box(Modifier.padding(16.dp)) {
                LumodButton(text = tr("Restablecer proveedores", "Reset providers"), kind = ButtonKind.Tinted) { store.reset() }
            }
        }
    }
}

/** Fila de un proveedor: nombre y descripción, flechas para subir o bajar y el interruptor. */
@Composable
private fun SourceRow(
    label: String,
    detail: String,
    checked: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).alpha(if (checked) 1f else 0.5f)) {
            Text(label, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(1.dp))
            Text(detail, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(6.dp))
        ArrowButton(up = true, enabled = canMoveUp, onClick = onUp)
        ArrowButton(up = false, enabled = canMoveDown, onClick = onDown)
        Spacer(Modifier.width(6.dp))
        LumodSwitch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun ArrowButton(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.25f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (up) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = if (up) tr("Subir", "Move up") else tr("Bajar", "Move down"),
            tint = AccentRed,
            modifier = Modifier.size(26.dp)
        )
    }
}
