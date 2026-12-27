package com.lumodsound.app.ui.player

import android.content.Context
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.lumodsound.app.data.Track

/**
 * Deja en caché (memoria y disco) las imágenes que usa el reproductor grande para [track]: la portada grande,
 * la pequeña, la del fondo difuminado y la que se usa para sacar el color. Así, al abrir el reproductor o
 * cambiar de canción no hay unos segundos de pantalla vacía esperando la red.
 */
fun prefetchArtwork(context: Context, track: Track) {
    val loader = context.imageLoader
    loader.enqueue(softBlurRequest(context, track.artwork(200), 7))
    loader.enqueue(
        ImageRequest.Builder(context)
            .data(track.artwork(200))
            .size(128)
            .allowHardware(false)
            .build()
    )
    track.artwork(1080)?.let { loader.enqueue(ImageRequest.Builder(context).data(it).build()) }
    track.artworkUrl?.let { loader.enqueue(ImageRequest.Builder(context).data(it).build()) }
}

/**
 * Primera versión de la portada de [track] que ya está en la memoria de Coil (la del mini reproductor o la de las
 * listas, de mayor a menor tamaño). Se usa de imagen provisional al abrir el reproductor grande: aparece en el
 * primer fotograma, sin esperar a la red ni a que se decodifique la grande, y después se funde con la nítida.
 */
fun cachedStandIn(context: Context, track: Track): MemoryCache.Key? {
    val memory = context.imageLoader.memoryCache ?: return null
    return listOfNotNull(
        track.artwork(1080), track.artwork(800), track.artwork(400), track.artwork(200), track.artworkUrl
    ).map { MemoryCache.Key(it) }.firstOrNull { memory[it] != null }
}
