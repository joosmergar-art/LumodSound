package com.lumodsound.app.data

/** Artista tal como lo devuelve la búsqueda de YouTube Music (el browseId empieza por "UC"). */
data class ArtistUi(
    val browseId: String,
    val name: String,
    val thumb: String?,
    val subscribers: Long
)

/** Enlace "ver todo" de un carrusel: se pide con browseId + params. */
class MoreRef(val browseId: String, val params: String?)

/** Lo que trae la página real del artista en YouTube Music (misma lógica que LumodSound). */
class ParsedArtist(
    val subscribers: Long,
    val description: String?,
    /** Foto grande de la cabecera de la página del artista. */
    val hero: String?,
    /** Las ~5 canciones top, en el orden real de YouTube Music. */
    val topSongs: List<SongUi>,
    /** Lista completa de canciones del artista (ordenada por popularidad), si existe (browseId "VL..."). */
    val songsBrowseId: String?,
    val albums: List<AlbumUi>,
    val albumsMore: MoreRef?,
    val singles: List<AlbumUi>,
    val singlesMore: MoreRef?,
    /** Vídeos oficiales del artista (carrusel "Videos" de su página). */
    val videos: List<SongUi> = emptyList()
)

/** Pantalla de artista ya lista para dibujar. Los álbumes son "colecciones": al tocarlos se reproducen enteros. */
data class ArtistPage(
    val artist: ArtistUi,
    val hero: String?,
    val description: String?,
    val subscribers: Long,
    val popular: List<Track>,
    val albums: List<Track>,
    val singles: List<Track>,
    /** Vídeos musicales oficiales del artista. */
    val videos: List<Track> = emptyList()
)
