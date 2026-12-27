package com.lumodsound.app.ui.player

import android.content.Context
import android.graphics.Bitmap
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation

/**
 * Desenfoque que se calcula UNA sola vez sobre la portada diminuta (64 px) al cargarla, en lugar de aplicar un
 * RenderEffect de pantalla completa que la GPU rehace en cada fotograma. Es una aproximación de gaussiana con
 * 3 pasadas de desenfoque de caja y bordes replicados; funciona igual en cualquier versión de Android.
 */
class SoftBlurTransformation(private val radius: Int = 7) : Transformation {
    override val cacheKey: String = "softblur-$radius-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        val src = if (input.config == Bitmap.Config.HARDWARE) input.copy(Bitmap.Config.ARGB_8888, false) else input
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(3) {
            boxPass(px, tmp, w, h, radius, horizontal = true)
            boxPass(tmp, px, w, h, radius, horizontal = false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }
}

private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val len = if (horizontal) w else h
    val lines = if (horizontal) h else w
    val div = 2 * r + 1
    for (line in 0 until lines) {
        var a = 0
        var rr = 0
        var g = 0
        var b = 0
        for (i in -r..r) {
            val k = i.coerceIn(0, len - 1)
            val p = src[if (horizontal) line * w + k else k * w + line]
            a += p ushr 24
            rr += (p shr 16) and 255
            g += (p shr 8) and 255
            b += p and 255
        }
        for (i in 0 until len) {
            dst[if (horizontal) line * w + i else i * w + line] =
                ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
            val addK = (i + r + 1).coerceAtMost(len - 1)
            val remK = (i - r).coerceAtLeast(0)
            val add = src[if (horizontal) line * w + addK else addK * w + line]
            val rem = src[if (horizontal) line * w + remK else remK * w + line]
            a += (add ushr 24) - (rem ushr 24)
            rr += ((add shr 16) and 255) - ((rem shr 16) and 255)
            g += ((add shr 8) and 255) - ((rem shr 8) and 255)
            b += (add and 255) - (rem and 255)
        }
    }
}

/** Petición de la portada ya desenfocada para el fondo (64 px, sin bitmap de hardware porque se transforma). */
fun softBlurRequest(context: Context, data: Any?, radius: Int = 7): ImageRequest =
    ImageRequest.Builder(context)
        .data(data)
        .size(64)
        .allowHardware(false)
        .transformations(SoftBlurTransformation(radius))
        .crossfade(400)
        .build()
