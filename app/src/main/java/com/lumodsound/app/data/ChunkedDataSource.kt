package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener

/**
 * Lee un archivo remoto por trozos (peticiones con rango de [chunkSize] bytes) en vez de pedirlo entero.
 * YouTube frena las descargas largas de una sola petición (tras la ráfaga inicial llega a la velocidad justa para
 * reproducir, y el vídeo se congela en los primeros segundos); cada trozo nuevo vuelve a empezar con ráfaga, así el
 * búfer se llena rápido. Es lo mismo que hace yt-dlp con --http-chunk-size.
 */
@UnstableApi
class ChunkedDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long = 4L * 1024 * 1024
) : DataSource {

    private var spec: DataSpec? = null
    private var position = 0L
    private var chunkEnd = 0L
    /** Fin absoluto (exclusivo) del archivo o del tramo pedido; Long.MAX_VALUE mientras no se sepa. */
    private var limit = Long.MAX_VALUE

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        limit = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.position + dataSpec.length else Long.MAX_VALUE
        openChunk()
        return when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            limit != Long.MAX_VALUE -> limit - dataSpec.position
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    private fun openChunk() {
        val s = spec ?: return
        val len = minOf(chunkSize, if (limit == Long.MAX_VALUE) chunkSize else limit - position)
        upstream.open(s.buildUpon().setPosition(position).setLength(len).build())
        chunkEnd = position + len
        // El tamaño total del archivo viene en "Content-Range: bytes 0-4194303/12345678"
        if (limit == Long.MAX_VALUE) {
            val range = upstream.responseHeaders.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value?.firstOrNull()
            val total = range?.substringAfterLast('/')?.trim()?.toLongOrNull()
            if (total != null && total > 0) {
                limit = total
                chunkEnd = minOf(chunkEnd, limit)
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (position >= limit) return C.RESULT_END_OF_INPUT
        if (position >= chunkEnd) {
            upstream.close()
            try {
                openChunk()
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                // 416: ya no queda archivo por pedir
                if (e.responseCode == 416) return C.RESULT_END_OF_INPUT
                throw e
            }
        }
        val max = minOf(length.toLong(), chunkEnd - position).toInt()
        val n = upstream.read(buffer, offset, max)
        if (n == C.RESULT_END_OF_INPUT) {
            // Cortado a mitad: sin este error la canción quedaría marcada como completa estando incompleta
            if (limit != Long.MAX_VALUE) throw java.io.IOException(tr("La descarga se cortó", "The download was interrupted"))
            return C.RESULT_END_OF_INPUT
        }
        position += n
        return n
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        try {
            upstream.close()
        } finally {
            spec = null
        }
    }
}
