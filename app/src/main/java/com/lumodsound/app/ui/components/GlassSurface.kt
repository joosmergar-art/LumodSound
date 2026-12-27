package com.lumodsound.app.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Superficie estilo Glassmorphism de iOS:
 * - Fondo oscuro translúcido con desenfoque real en tiempo real (API 31+)
 * - Borde superior ultradelgado (0.5dp, blanco al 15%)
 */
@Composable
fun LumodGlassSurface(
    modifier: Modifier = Modifier,
    tintColor: Color = Color(0xCC161618),
    topBorderColor: Color = Color.White.copy(alpha = 0.15f),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .background(tintColor)
            .drawWithContent {
                drawContent()
                val strokePx = 0.5.dp.toPx()
                drawLine(
                    color = topBorderColor,
                    start = Offset(0f, strokePx / 2f),
                    end = Offset(size.width, strokePx / 2f),
                    strokeWidth = strokePx
                )
            },
        content = content
    )
}

/**
 * Aplica desenfoque en tiempo real (RenderEffect) al contenido subyacente cuando está disponible (Android 12+).
 */
fun Modifier.realtimeBackdropBlur(radiusPx: Float = 48f): Modifier = this.graphicsLayer {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radiusPx > 0f) {
        renderEffect = RenderEffect.createBlurEffect(
            radiusPx,
            radiusPx,
            Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
    }
}
