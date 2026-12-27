package com.lumodsound.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.data.SpotifyService
import com.lumodsound.app.data.SpotifyStore
import com.lumodsound.app.ui.theme.AccentRed
import kotlinx.coroutines.launch

/**
 * Ajustes de Spotify: inicio de sesión (cookie sp_dc), letras sincronizadas y Canvas. Misma lógica que en LumodSound,
 *.
 */
@Composable
fun SpotifySettingsScreen(
    coverUrl: String?,
    onLogin: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { SpotifyStore.get(context) }
    val service = remember { SpotifyService.get(context) }
    val s by store.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }

    SettingsScaffold(
        title = "Spotify",
        subtitle = "Letras sincronizadas y Canvas",
        coverUrl = coverUrl,
        onBack = onBack,
        bottomPadding = bottomPadding,
        modifier = modifier
    ) {
        if (!s.connected) {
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
                Text(
                    "Inicia sesión en Spotify para ver sus letras sincronizadas y el video Canvas de cada canción en el reproductor. Tu contraseña nunca la ve la app.",
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }
        }

        // Cuenta
        SettingsGroup(title = "Cuenta", delayMs = 60) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (s.connected) SpotifyGreen else Color(0xFF3A3A3C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = if (s.connected) Color.Black else Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Spotify", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                !s.connected -> "No conectado"
                                s.userName != null -> "Sesión iniciada como ${s.userName}"
                                else -> "Sesión sin verificar"
                            },
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (s.connected) {
                    if (s.userName == null) {
                        LumodButton(
                            text = if (testing) "Verificando…" else "Verificar sesión",
                            enabled = !testing
                        ) {
                            testing = true
                            store.setLastResult("Verificando la sesión…")
                            scope.launch {
                                val result = service.verifySession()
                                store.setLastResult(result)
                                testing = false
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    LumodButton(text = "Desconectar", kind = ButtonKind.Destructive) {
                        store.disconnect()
                        Toast.makeText(context, "Spotify desconectado", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    LumodButton(text = "Iniciar sesión en Spotify", onClick = onLogin)
                }
            }
        }

        // Alternativa: pegar la cookie a mano
        if (!s.connected) {
            var pasted by rememberSaveable { mutableStateOf("") }
            SettingsGroup(
                title = "O pega la cookie sp_dc",
                footer = "Si iniciar sesión no funciona, copia el valor de la cookie sp_dc de open.spotify.com desde un navegador y pégalo aquí.",
                delayMs = 120
            ) {
                Column(Modifier.padding(16.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                    ) {
                        if (pasted.isEmpty()) {
                            Text("sp_dc", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                        }
                        BasicTextField(
                            value = pasted,
                            onValueChange = { pasted = it },
                            singleLine = true,
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                            cursorBrush = SolidColor(AccentRed),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LumodButton(
                        text = "Guardar",
                        kind = ButtonKind.Tinted,
                        enabled = pasted.isNotBlank()
                    ) {
                        if (store.saveSpDc(pasted)) {
                            pasted = ""
                            store.setLastResult("Verificando la sesión…")
                            scope.launch {
                                val result = service.verifySession()
                                store.setLastResult(result)
                                Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(context, "No se pudo guardar la cookie", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        // Funciones
        SettingsGroup(title = "Funciones", delayMs = 180) {
            SettingsToggleRow(
                icon = Icons.Rounded.FormatQuote,
                tint = AccentRed,
                title = "Letras sincronizadas",
                checked = s.lyrics,
                enabled = s.connected,
                onChange = store::setLyrics
            )
            GroupDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.Videocam,
                tint = Color(0xFFBF5AF2),
                title = "Canvas en el reproductor",
                checked = s.canvas,
                enabled = s.connected,
                onChange = store::setCanvas
            )
        }

        if (s.connected) {
            SettingsGroup(title = "Estado", delayMs = 240) {
                Column(Modifier.padding(16.dp)) {
                    Text("Último resultado", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.lastResult ?: "Aún nada: se prueba al reproducir o con “Probar conexión”.",
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                    )
                    Spacer(Modifier.height(14.dp))
                    LumodButton(
                        text = if (testing) "Probando…" else "Probar conexión",
                        kind = ButtonKind.Tinted,
                        enabled = !testing
                    ) {
                        testing = true
                        store.setLastResult("Probando…")
                        scope.launch {
                            val result = service.diagnose()
                            store.setLastResult(result)
                            testing = false
                        }
                    }
                }
            }
        }
    }
}
