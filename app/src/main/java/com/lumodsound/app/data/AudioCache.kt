package com.lumodsound.app.data

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.util.TreeSet

/**
 * Caché de audio en disco: guarda lo que escuchas y el inicio de la siguiente canción, así al saltar o volver a
 * una canción suena al instante. Vive en filesDir (no en cacheDir) para que el sistema no la borre al liberar espacio.
 * Debe haber una sola instancia por proceso. Cada canción se guarda con su id como clave (la URL real de YouTube caduca).
 */
@androidx.annotation.OptIn(UnstableApi::class)
object AudioCache {

    const val UNLIMITED = -1
    private const val DEFAULT_MB = 1024

    /** Tamaños que se pueden elegir en Configuración, en MB. */
    val SIZE_OPTIONS_MB = listOf(100, 1024, UNLIMITED)

    private var evictor: ResizableLruEvictor? = null

    private fun settings(context: Context) =
        context.applicationContext.getSharedPreferences("media_cache", Context.MODE_PRIVATE)

    private fun bytesFor(mb: Int): Long = if (mb == UNLIMITED) Long.MAX_VALUE else mb * 1024L * 1024L

    fun maxMb(context: Context): Int = settings(context).getInt("max_mb", DEFAULT_MB)

    /** Cambia el límite al momento; si ahora es menor, borra lo más antiguo hasta entrar. Fuera del hilo principal. */
    fun setMaxMb(context: Context, mb: Int) {
        settings(context).edit().putInt("max_mb", mb).apply()
        val c = get(context)
        val e = synchronized(this) { evictor } ?: return
        synchronized(c) {
            e.maxBytes = bytesFor(mb)
            e.trim(c)
        }
    }

    private var cache: SimpleCache? = null
    private var dbProvider: StandaloneDatabaseProvider? = null

    /** Base de datos que comparten la caché de audio y la del Canvas (una sola instancia por proceso). */
    @Synchronized
    fun databaseProvider(context: Context): StandaloneDatabaseProvider =
        dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }

    @Synchronized
    fun get(context: Context): SimpleCache = cache ?: run {
        val app = context.applicationContext
        val lru = ResizableLruEvictor(bytesFor(maxMb(app))).also { evictor = it }
        SimpleCache(File(app.filesDir, "media_cache"), lru, databaseProvider(app)).also { cache = it }
    }

    /** Archivo del teléfono (content:// o file://): se lee directo, sin copiarlo a la caché de audio. */
    fun localMediaSource(
        context: Context,
        uri: String,
        metadata: androidx.media3.common.MediaMetadata? = null
    ): androidx.media3.exoplayer.source.MediaSource =
        androidx.media3.exoplayer.source.ProgressiveMediaSource
            .Factory(androidx.media3.datasource.DefaultDataSource.Factory(context.applicationContext))
            .createMediaSource(
                androidx.media3.common.MediaItem.Builder().setUri(uri)
                    .apply { if (metadata != null) setMediaMetadata(metadata) }
                    .build()
            )

    /** Vídeo por red (sin caché): una sola pista o vídeo + audio fusionados. */
    fun videoMediaSource(
        context: Context,
        videoUrl: String,
        audioUrl: String?,
        metadata: androidx.media3.common.MediaMetadata? = null
    ): androidx.media3.exoplayer.source.MediaSource {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        // Por trozos: YouTube frena las descargas largas y el vídeo se congelaba al principio (ver ChunkedDataSource)
        val chunked = androidx.media3.datasource.DataSource.Factory { ChunkedDataSource(http.createDataSource()) }
        val factory = androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(chunked)
        val video = factory.createMediaSource(
            androidx.media3.common.MediaItem.Builder().setUri(videoUrl)
                .apply { if (metadata != null) setMediaMetadata(metadata) }.build()
        )
        return if (audioUrl == null) video
        else androidx.media3.exoplayer.source.MergingMediaSource(
            video,
            factory.createMediaSource(androidx.media3.common.MediaItem.fromUri(audioUrl))
        )
    }

    /**
     * Búfer para vídeo: empieza a reproducir con 3 s ya descargados (antes arrancaba con muy poco y se paraba) y
     * sigue llenando hasta 60 s por delante, priorizando el tiempo sobre el tamaño en bytes.
     */
    fun videoLoadControl(): androidx.media3.exoplayer.LoadControl =
        androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 3_000, 5_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

    /** Lee primero de las descargas (solo lectura), luego de la caché y, si falta, de la red (guardando lo que baja). */
    fun dataSourceFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(Downloads.cache(context))
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(playbackFactory(context))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private fun playbackFactory(context: Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(get(context))
            .setUpstreamDataSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setUserAgent(USER_AGENT)
                    .setAllowCrossProtocolRedirects(true)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Espacio que ocupa el audio guardado. */
    fun usedBytes(context: Context): Long = get(context).cacheSpace

    fun clear(context: Context) {
        val c = get(context)
        c.keys.toList().forEach {
            try {
                c.removeResource(it)
            } catch (e: Exception) {
                // un archivo en uso: se queda y el límite lo recogerá más adelante
            }
        }
        // El formato de las descargas se conserva: mezclar dos formatos dañaría el audio
        val edit = formats(context).edit()
        formats(context).all.keys.filterNot { isInDownloads(context, it) }.forEach { edit.remove(it) }
        edit.apply()
        CachedTracks.clear(context)
    }

    /** Una canción guardada en la caché: cuántos bytes hay en disco y cuántos tiene en total (-1 si aún no se sabe). */
    class Entry(val key: String, val cachedBytes: Long, val totalBytes: Long, val lastTouch: Long) {
        val complete: Boolean get() = totalBytes > 0 && cachedBytes >= totalBytes
        /** 0..1, o -1 si no se conoce el tamaño. */
        val fraction: Float get() = if (totalBytes > 0) (cachedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else -1f
    }

    /** Tamaño total de la canción [key] si ya se conoce (lo anota el reproductor al abrirla), o -1. */
    fun contentLength(context: Context, key: String): Long =
        ContentMetadata.getContentLength(get(context).getContentMetadata(key))

    /** Canción descargada entera: se conoce su tamaño y todos sus bytes están en disco (suena sin internet). */
    @Synchronized
    fun isComplete(context: Context, key: String): Boolean {
        val c = get(context)
        val len = ContentMetadata.getContentLength(c.getContentMetadata(key))
        return len > 0 && c.isCached(key, 0, len)
    }

    /** Todo lo que hay en la caché, lo último que sonó primero. */
    @Synchronized
    fun entries(context: Context): List<Entry> {
        val c = get(context)
        return c.keys.mapNotNull { key ->
            val spans = c.getCachedSpans(key)
            if (spans.isEmpty()) return@mapNotNull null
            Entry(
                key = key,
                cachedBytes = spans.sumOf { it.length },
                totalBytes = ContentMetadata.getContentLength(c.getContentMetadata(key)),
                lastTouch = spans.maxOf { it.lastTouchTimestamp }
            )
        }.sortedByDescending { it.lastTouch }
    }

    /** Quita una canción de la caché (y recuerda el formato con el que estaba guardada). */
    @Synchronized
    fun remove(context: Context, key: String) {
        try {
            get(context).removeResource(key)
        } catch (e: Exception) {
            // en uso: el límite de espacio la recogerá más adelante
        }
        if (!isInDownloads(context, key)) formats(context).edit().remove(key).apply()
    }

    private fun isInDownloads(context: Context, key: String): Boolean =
        Downloads.cache(context).getCachedSpans(key).isNotEmpty()

    /** Dirección de relleno para reproducir una canción ya completa en caché: no se abre nunca, todo sale del disco. */
    fun offlineUri(key: String): String =
        "https://offline.lumodsound.invalid/audio/" + android.net.Uri.encode(key)

    /** Formato (itag) con el que está guardada [key], o -1. */
    fun formatOf(context: Context, key: String): Int = formats(context).getInt(key, -1)

    private fun formats(context: Context) =
        context.applicationContext.getSharedPreferences("media_cache_formats", Context.MODE_PRIVATE)

    /**
     * Anota el formato (itag) con el que se guarda [key]. Si ya había bytes de otro formato se descartan:
     * mezclar dos formatos en un mismo archivo daría un audio corrupto.
     */
    fun checkFormat(context: Context, key: String, itag: Int) {
        val p = formats(context)
        val old = p.getInt(key, -1)
        if (old != -1 && old != itag) {
            try {
                get(context).removeResource(key)
            } catch (e: Exception) {
                // si no se puede borrar, el reproductor reintentará con la red
            }
        }
        if (old != itag) p.edit().putInt(key, itag).apply()
    }
}

/** Borra primero lo menos usado, como LeastRecentlyUsedCacheEvictor de media3, pero con un límite que se puede cambiar. */
@androidx.annotation.OptIn(UnstableApi::class)
private class ResizableLruEvictor(@Volatile var maxBytes: Long) : CacheEvictor {

    private val spans = TreeSet<CacheSpan>(
        Comparator { a, b ->
            if (a.lastTouchTimestamp == b.lastTouchTimestamp) a.compareTo(b)
            else a.lastTouchTimestamp.compareTo(b.lastTouchTimestamp)
        }
    )
    private var currentSize = 0L

    override fun requiresCacheSpanTouches() = true

    override fun onCacheInitialized() {}

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) evict(cache, length)
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        spans.add(span)
        currentSize += span.length
        evict(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        spans.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun trim(cache: Cache) = evict(cache, 0)

    private fun evict(cache: Cache, requiredSpace: Long) {
        while (currentSize + requiredSpace > maxBytes && spans.isNotEmpty()) {
            cache.removeSpan(spans.first())
        }
    }
}
