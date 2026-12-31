package com.lumodsound.app.ui.player

import com.lumodsound.app.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.data.LyricsTranslator
import com.lumodsound.app.ui.components.GlassSheet

@Composable
internal fun LanguageSheet(visible: Boolean, selected: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    GlassSheet(visible = visible, onDismiss = onDismiss) {
        val color = MaterialTheme.colorScheme.onSurface
        Text(tr("Traducir letra", "Translate lyrics"), color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 14.dp))
        Text(tr("Traducido por Google", "Translated by Google"), color = color.copy(alpha = 0.6f), fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp))
        val options = listOf<Pair<String?, String>>(null to tr("Sin traducción", "No translation")) + LyricsTranslator.languages
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(options) { (code, name) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(code) }.padding(vertical = 14.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(name, color = color, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    if (code == selected) Icon(Icons.Rounded.Check, contentDescription = tr("Seleccionado", "Selected"), tint = color)
                }
            }
        }
    }
}
