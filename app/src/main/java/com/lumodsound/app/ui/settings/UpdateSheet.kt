package com.lumodsound.app.ui.settings

import com.lumodsound.app.tr
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.Updater
import com.lumodsound.app.ui.components.GlassSheet
import com.lumodsound.app.ui.theme.AccentRed

/** Aviso de versión nueva: notas del Release, descarga e instalación. */
@Composable
fun UpdateSheet() {
    val context = LocalContext.current
    val update = Updater.update
    GlassSheet(visible = Updater.visible && update != null, onDismiss = { Updater.visible = false }) {
        val color = MaterialTheme.colorScheme.onSurface
        Spacer(Modifier.height(18.dp))
        Text(tr("Nueva versión ${update?.version.orEmpty()}", "New version ${update?.version.orEmpty()}"), color = color, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            Text(
                update?.notes?.ifBlank { null } ?: tr("Sin notas en esta versión.", "No notes for this version."),
                color = color.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 21.sp
            )
        }
        Spacer(Modifier.height(20.dp))
        val progress = Updater.progress
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, color = AccentRed, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(tr("Descargando ${(progress * 100).toInt()} %", "Downloading ${(progress * 100).toInt()}%"), color = color, fontSize = 14.sp)
        } else {
            val ready = Updater.apk != null
            LumodButton(text = if (ready) tr("Instalar", "Install") else tr("Actualizar", "Update"), kind = ButtonKind.Destructive) {
                if (ready) Updater.install(context) else Updater.download(context)
            }
        }
        Spacer(Modifier.height(10.dp))
        LumodButton(text = tr("Más tarde", "Later"), kind = ButtonKind.Tinted) { Updater.visible = false }
    }
}
