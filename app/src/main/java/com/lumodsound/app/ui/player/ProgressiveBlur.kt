package com.lumodsound.app.ui.player

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.roundToInt

/** El desenfoque por capas (RenderEffect + mezcla) se pide desde Android 13, igual que el interruptor de Ajustes. */
val supportsProgressiveBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * Desenfoque del vídeo bajo los controles, barato, con la misma idea que Mochy:
 *  1. El vídeo se dibuja UNA vez a tamaño completo (nítido).
 *  2. La franja de abajo se vuelve a dibujar en una capa reducida a 1/k (1/4 con radios grandes): el desenfoque
 *     corre sobre 1/16 de los píxeles y, como es amplio, no se nota la pérdida de detalle.
 *  3. Esa capa se estira de nuevo y se funde con el vídeo nítido con una máscara en degradado, así que parece un
 *     desenfoque progresivo sin shaders por píxel.
 * El efecto se guarda (cache) y solo se rehace si cambian el tamaño o el radio. En modo inmersivo ([amount] = 0) no se
 * graba ni se dibuja nada: coste cero.
 *
 * Si [enabled] es false o el Android es anterior al 13, no hace nada (el vídeo se ve nítido).
 *
 * @param startPx donde empieza el desenfoque, en píxeles desde arriba de la vista
 * @param endPx donde ya es total
 * @param radiusPx radio máximo en píxeles de pantalla
 * @param amount 1 = con desenfoque, 0 = sin él (se anima al entrar al modo inmersivo)
 */
fun Modifier.progressiveBlur(
    enabled: Boolean,
    startPx: Float,
    endPx: Float,
    radiusPx: Float,
    amount: () -> Float
): Modifier {
    if (!enabled || !supportsProgressiveBlur) return this
    return composed {
        val content = rememberGraphicsLayer()
        val blurred = rememberGraphicsLayer()
        val cache = remember { BlurEffectCache() }
        drawWithContent {
            val a = amount().coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            val top = startPx.coerceIn(0f, h - 2f)
            if (a < 0.01f || w < 2f || h - top < 2f) {
                drawContent()
                return@drawWithContent
            }
            // El vídeo se dibuja una sola vez en una capa y de ahí salen la copia nítida y la desenfocada
            content.record { this@drawWithContent.drawContent() }
            drawLayer(content)

            val k = if (radiusPx >= 40f) 4 else 2
            val bandH = h - top
            val layerSize = IntSize(ceil(w / k).toInt().coerceAtLeast(1), ceil(bandH / k).toInt().coerceAtLeast(1))
            blurred.record(layerSize) {
                scale(1f / k, 1f / k, pivot = Offset.Zero) {
                    translate(0f, -top) { drawLayer(content) }
                }
            }
            val fade = ((endPx - top) / bandH).coerceIn(0.05f, 1f)
            blurred.renderEffect = cache.effect(layerSize, radiusPx / k, fade)
            blurred.clip = true
            blurred.alpha = a
            blurred.pivotOffset = Offset.Zero
            blurred.scaleX = k.toFloat()
            blurred.scaleY = k.toFloat()
            blurred.topLeft = IntOffset(0, top.roundToInt())
            drawLayer(blurred)
        }
    }
}

/** Guarda el último efecto construido mientras tamaño, radio y degradado no cambien. */
private class BlurEffectCache {
    private var size = IntSize.Zero
    private var radius = -1f
    private var fade = -1f
    private var cached: androidx.compose.ui.graphics.RenderEffect? = null

    fun effect(layerSize: IntSize, radius: Float, fade: Float): androidx.compose.ui.graphics.RenderEffect? {
        val c = cached
        if (c != null && layerSize == size && radius == this.radius && fade == this.fade) return c
        return try {
            build(layerSize, radius, fade).also {
                cached = it
                size = layerSize
                this.radius = radius
                this.fade = fade
            }
        } catch (e: Throwable) {
            null // si el dispositivo no puede, el vídeo se queda nítido
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun build(layerSize: IntSize, radius: Float, fade: Float): androidx.compose.ui.graphics.RenderEffect {
        val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        // Máscara en degradado (de transparente arriba a opaco abajo): el desenfoque aparece poco a poco
        val mask = LinearGradient(
            0f, 0f, 0f, layerSize.height.toFloat(),
            intArrayOf(0x00000000, 0xFF000000.toInt()),
            floatArrayOf(0f, fade),
            Shader.TileMode.CLAMP
        )
        return RenderEffect.createBlendModeEffect(blur, RenderEffect.createShaderEffect(mask), BlendMode.DST_IN)
            .asComposeRenderEffect()
    }
}
