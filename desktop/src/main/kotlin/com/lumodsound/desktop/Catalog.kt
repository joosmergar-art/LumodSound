package com.lumodsound.desktop

import com.lumodsound.app.AppLanguage
import com.lumodsound.app.data.AlbumUi
import com.lumodsound.app.data.BetterLyricsClient
import com.lumodsound.app.data.LrcLibClient
import com.lumodsound.app.data.LyricsProviders
import com.lumodsound.app.data.LyricsState
import com.lumodsound.app.data.NewPipeDownloader
import com.lumodsound.app.data.SongUi
import com.lumodsound.app.data.Track
import com.lumodsound.app.data.USER_AGENT
import com.lumodsound.app.data.YtMusicApi
import com.lumodsound.app.data.cleanArtist
import com.lumodsound.app.data.cleanTitle
import com.lumodsound.app.data.forLyricsSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File
import java.util.concurrent.TimeUnit

class Results(val songs: List<Track>, val albums: List<Track>)

/** Search, audio download and lyrics. */
object Catalog {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val cacheDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "LumodSound/cache")

    private const val CHUNK = 1024L * 1024
    private const val MAX_CACHE = 1024L * 1024 * 1024

    private val country get() = AppLanguage.locale.country.ifBlank { "US" }

    fun init() {
        NewPipe.init(
            NewPipeDownloader.instance,
            Localization.fromLocale(AppLanguage.locale),
            ContentCountry(country)
        )
    }

    suspend fun search(query: String): Results = withContext(Dispatchers.IO) {
        val hits = YtMusicApi.search(query, AppLanguage.locale.language, country)
        Results(
            songs = (listOfNotNull(hits.topSong) + hits.songs).map { it.toTrack() }.distinctBy { it.id },
            albums = (listOfNotNull(hits.topAlbum) + hits.albums).map { it.toTrack() }.distinctBy { it.id }
        )
    }

    suspend fun albumTracks(album: Track): List<Track> = withContext(Dispatchers.IO) {
        val id = album.url.removePrefix(YtMusicApi.YTM_ALBUM).removePrefix(YtMusicApi.YTM_PLAYLIST)
        val browseId = if (album.url.startsWith(YtMusicApi.YTM_PLAYLIST) && !id.startsWith("VL")) "VL$id" else id
        YtMusicApi.parsePageSongs(YtMusicApi.browse(browseId)).map { song ->
            val track = song.toTrack()
            track.copy(
                artist = track.artist.ifBlank { album.artist },
                artworkUrl = track.artworkUrl ?: album.artworkUrl
            )
        }
    }

    private fun SongUi.toTrack() = Track(url, title, artist, thumb, durationSec, url)

    private fun AlbumUi.toTrack() = Track(
        id = url,
        title = name,
        artist = artist.ifBlank { subtitle.orEmpty() },
        artworkUrl = thumb,
        durationSec = 0,
        url = url,
        isCollection = true
    )

    /**
     * Downloads the song to the cache and returns the file. It is requested in ranges because YouTube
     * throttles long single requests (the Android app does the same in ChunkedDataSource).
     */
    suspend fun audioFile(track: Track): File = withContext(Dispatchers.IO) {
        cacheDir.mkdirs()
        val name = track.url.substringAfter("v=").substringBefore('&').replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(cacheDir, "$name.audio")
        if (file.length() > 0) return@withContext file.also { it.setLastModified(System.currentTimeMillis()) }

        val streams = StreamInfo.getInfo(ServiceList.YouTube, track.url).audioStreams.filter { it.isUrl }
        val best = streams.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: streams.maxByOrNull { it.averageBitrate }
            ?: error("No audio streams")

        val part = File.createTempFile(name, ".part", cacheDir)
        try {
            part.outputStream().use { out ->
                var position = 0L
                var total = Long.MAX_VALUE
                while (position < total) {
                    ensureActive()
                    val request = Request.Builder().url(best.content)
                        .header("User-Agent", USER_AGENT)
                        .header("Range", "bytes=$position-${position + CHUNK - 1}")
                        .build()
                    http.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val bytes = response.body?.bytes() ?: error("Empty response")
                        if (bytes.isEmpty()) error("Empty response")
                        out.write(bytes)
                        position += bytes.size
                        total = if (response.code == 206) {
                            response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                                ?: error("Unknown size")
                        } else position
                    }
                }
            }
            if (!part.renameTo(file) && file.length() == 0L) error("Could not save the song")
        } finally {
            part.delete()
        }
        trim(file)
        file
    }

    /** Removes the oldest songs when the cache passes 1 GB. */
    private fun trim(keep: File) {
        val files = cacheDir.listFiles { f -> f.name.endsWith(".audio") }?.sortedBy { it.lastModified() } ?: return
        var size = files.sumOf { it.length() }
        for (f in files) {
            if (size <= MAX_CACHE) break
            if (f != keep) {
                val length = f.length()
                if (f.delete()) size -= length
            }
        }
    }

    private val lrclib = LrcLibClient()
    private val betterLyrics = BetterLyricsClient()

    /** Asks every provider at once; the first synced answer in priority order wins, then plain text. */
    suspend fun lyrics(track: Track): LyricsState = coroutineScope {
        val artist = cleanArtist(track.artist)
        val title = track.title.forLyricsSearch().let { if (it.contains(" - ")) cleanTitle(it, artist) else it }
        val ms = track.durationSec * 1000
        val videoId = track.url.substringAfter("v=", "").substringBefore('&')

        fun source(block: suspend () -> LyricsState?) = async(Dispatchers.IO) {
            try {
                withTimeoutOrNull(12_000) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LyricsState.Error
            }
        }

        val jobs = listOf(
            source { betterLyrics.fetch(track.title, track.artist, track.durationSec) },
            source { lrclib.fetch(track.title, track.artist, track.durationSec) },
            source { runInterruptible { LyricsProviders.lrcRed(title, artist, ms) } },
            source { runInterruptible { LyricsProviders.kugou(title, artist, ms) } },
            source { runInterruptible { LyricsProviders.youtubeMusic(videoId) } },
            source { runInterruptible { LyricsProviders.genius(title, artist) } }
        )
        var fallback: LyricsState? = null
        var failed = false
        for (job in jobs) {
            when (val result = job.await()) {
                is LyricsState.Synced -> {
                    jobs.forEach { it.cancel() }
                    return@coroutineScope result
                }
                is LyricsState.Plain, is LyricsState.Instrumental -> if (fallback == null) fallback = result
                is LyricsState.Error -> failed = true
                else -> Unit
            }
        }
        fallback ?: if (failed) LyricsState.Error else LyricsState.NotFound
    }
}
