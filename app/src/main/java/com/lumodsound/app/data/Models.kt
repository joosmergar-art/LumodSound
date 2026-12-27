package com.lumodsound.app.data

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationSec: Long,
    val url: String,
    /** true si es un álbum o lista del Inicio: al tocarlo se cargan sus canciones y se reproducen. */
    val isCollection: Boolean = false,
    /** true si es un vídeo musical oficial (Inicio, artista): al tocarlo se abre el reproductor de vídeo. */
    val isVideo: Boolean = false
) {
    /** Las carátulas de YouTube Music aceptan tamaño en la URL (=w226-h226...). */
    fun artwork(size: Int = 600): String? =
        artworkUrl?.let { Regex("=w\\d+-h\\d+").replace(it, "=w$size-h$size") }
}

enum class SectionStyle { POSTER, SQUARE, LIST, VIDEO }

data class HomeSection(
    val title: String,
    val subtitle: String?,
    val style: SectionStyle,
    val tracks: List<Track>
)

/** Canción del teléfono (MediaStore): su id empieza por "local:" y su url es un content:// que se reproduce directo. */
val Track.isLocal: Boolean get() = id.startsWith("local:")

/** Resultado de una búsqueda ya convertido a modelos de la app. Los álbumes van como colecciones (se abren con la pantalla de álbum). */
data class SearchPage(
    /** Mejor resultado: una canción o un álbum (topArtist si es un artista). */
    val topTrack: Track?,
    val topArtist: ArtistHit?,
    val songs: List<Track>,
    val albums: List<Track>,
    val artists: List<ArtistHit>
) {
    val isEmpty: Boolean get() = topTrack == null && topArtist == null && songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}
