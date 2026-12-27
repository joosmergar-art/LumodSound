package com.lumodsound.app.ui.components

import androidx.compose.material3.MaterialTheme
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp


/**
 * Desenfoca lo que hay debajo mientras una hoja está abierta (Android 12+). Se aplica al contenido de la pantalla
 * que abre la hoja; la hoja y su velo van aparte, con [GlassSheet].
 */
@Composable
fun Modifier.blurBehindSheet(sheetOpen: Boolean, radius: Dp = 18.dp): Modifier {
    val r by animateDpAsState(if (sheetOpen) radius else 0.dp, tween(280), label = "sheetBlur")
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && r > 0.dp) this.blur(r) else this
}

/**
 * Hoja de cristal que sube desde abajo: velo oscuro que aparece con fundido, tarjeta ahumada con borde fino y asa.
 * Tocar el velo o el gesto de atrás la cierra. Combínala con [blurBehindSheet] en el contenido de fondo para que
 * lo de atrás quede desenfocado.
 */
@Composable
fun GlassSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(380)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(200))
        ) {
            val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            val extras = LocalLumodSoundExtras.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(extras.sheetTint)
                    .border(0.6.dp, extras.hairline, shape)
                    // Que un toque dentro de la hoja no llegue al velo
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                )
                content()
            }
        }
    }
}
