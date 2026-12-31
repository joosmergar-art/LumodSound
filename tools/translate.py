import glob, sys
T = """
${downloads.size} canciones|${downloads.size} songs
Buscando el vídeo oficial…|Looking for the official video…
No hay vídeo oficial para esta canción|No official video for this song
No se encontró el álbum de esta canción|Couldn't find this song's album
Se reproducirá a continuación|Will play next
Agregada a la cola|Added to queue
No se pudo reproducir esta canción|Couldn't play this song
No se pudo abrir ${collection.title}|Couldn't open ${collection.title}
Artista desconocido|Unknown artist
No se pudo cargar la canción|Couldn't load the song
Sin título|Untitled
La descarga se cortó|The download was interrupted
No había un inicio de sesión en curso|No sign-in was in progress
Respuesta de Discord no válida|Invalid response from Discord
Discord rechazó el inicio de sesión: $reason|Discord rejected the sign-in: $reason
Discord no devolvió el token de acceso|Discord didn't return the access token
reinicio pedido por Discord|restart requested by Discord
fallo de conexión|connection failed
Discord no devolvió ninguna respuesta|Discord didn't return a response
Discord no devolvió el código: ${uri.toString().take(120)}|Discord didn't return the code: ${uri.toString().take(120)}
Discord conectado|Discord connected
Escuchar en YouTube Music|Listen on YouTube Music
Artistas|Artists
Álbumes|Albums
Canciones|Songs
Música local|Local music
Videos musicales|Music videos
Descargas|Downloads
Caché|Cache
Letra por palabras (TTML) por ISRC|Word-by-word lyrics (TTML) by ISRC
Letra sincronizada por líneas, base abierta|Line-synced lyrics, open database
Letra sincronizada por líneas o palabras|Line- or word-synced lyrics
Letra por palabras o líneas por ISRC|Word or line lyrics by ISRC
Letra por sílabas|Syllable-synced lyrics
Solo con la sesión de Spotify iniciada|Only when signed in to Spotify
Letras enviadas por la comunidad|Community-submitted lyrics
Letra sincronizada por líneas|Line-synced lyrics
La letra que trae YouTube Music, sin tiempos|YouTube Music's own lyrics, not synced
Letra sin tiempos|Unsynced lyrics
No se reconoce el idioma de la letra|Couldn't detect the lyrics language
Artista no encontrado|Artist not found
Página de artista vacía|Empty artist page
Éxitos del momento|Today's hits
SELECCIÓN PARA TI|PICKED FOR YOU
Para empezar el día|To start your day
NUEVO|NEW
canciones nuevas esta semana|new songs this week
Pop en español|Spanish pop
Relájate|Relax
Rock clásico|Classic rock
Sin streams de audio|No audio streams
Sin vídeo oficial|No official video
Sin pistas de vídeo|No video tracks
No se pudo comprobar|Couldn't check
Ya tienes la última versión|You already have the latest version
Descarga incompleta|Incomplete download
No se pudo descargar la actualización|Couldn't download the update
Activa el permiso y vuelve para instalar|Enable the permission and come back to install
Listas|Playlists
Nuevos lanzamientos|New releases
Desconocido|Unknown
Compositor|Composer
Letrista|Lyricist
Productor|Producer
Arreglista|Arranger
Autor|Author
Editorial|Publisher
Intérprete asociado|Associated performer
Intérprete|Performer
Voz|Vocals
Mezcla|Mixing
Masterización|Mastering
Grabación|Recording
Ingeniero|Engineer
Inicio|Home
Novedades|New
Biblioteca|Library
Buscar|Search
${tab.label}: próximamente|${tab.label}: coming soon
Verificando la sesión…|Checking session…
No se pudo cargar este álbum.|Couldn't load this album.
Reintentar|Retry
${tracks.size} canciones|${tracks.size} songs
Reproducir|Play
Aleatorio|Shuffle
Atrás|Back
No se pudo cargar este artista.|Couldn't load this artist.
Canciones populares|Popular songs
Ver menos|Show less
Ver más|Show more
Álbum|Album
Sencillos y EP|Singles and EPs
Sencillo|Single
Videos oficiales|Official videos
Acerca de|About
${fmt(n / 1_000_000.0)} M de suscriptores|${fmt(n / 1_000_000.0)}M subscribers
${fmt(n / 1_000.0)} k de suscriptores|${fmt(n / 1_000.0)}K subscribers
$n suscriptores|$n subscribers
Pausar|Pause
Siguiente|Next
Abrir|Open
Reproducir a continuación|Play next
Agregar a la cola|Add to queue
Ir al álbum|Go to album
Ir al artista|Go to artist
Copiar enlace|Copy link
Compartir|Share
Quitar descarga|Remove download
Cancelar descarga|Cancel download
Descargar|Download
Quitar de la biblioteca|Remove from library
Cancelar|Cancel
Información|Info
Listo|Done
Género|Genre
Artista|Artist
Año|Year
Duración|Duration
Sello|Label
Lanzamiento|Release
Derechos|Rights
Descripción|Description
Buscar en Musixmatch|Search on Musixmatch
Buscar en Genius|Search on Genius
Menos|Less
Más|More
Quitar video|Remove video
Ver video|Watch video
Usar audio de la canción|Use song audio
Usar audio del video|Use video audio
Quitar de Favoritos|Remove from Favorites
Agregar a Favoritos|Add to Favorites
Perfil y configuración|Profile and settings
No se pudo cargar la música|Couldn't load music
Revisa tu conexión e inténtalo otra vez.|Check your connection and try again.
${list.size} canciones · ${bytesText(totalBytes)}|${list.size} songs · ${bytesText(totalBytes)}
Todavía no hay canciones en la caché. Las que escuches aparecerán aquí.|No cached songs yet. Songs you play will appear here.
Quitar de la caché|Remove from cache
Editar|Edit
Agregado recientemente|Recently added
Aún no has agregado nada. Usa “Agregar a Favoritos” en el menú de los tres puntitos de una canción y aparecerá aquí.|You haven't added anything yet. Use “Add to Favorites” in a song's three-dot menu and it will appear here.
Ocultar|Hide
Subir|Move up
Bajar|Move down
Aún no hay videos musicales.|No music videos yet.
Aún no hay descargas.|No downloads yet.
Todavía no hay nada aquí. Agrega música a Favoritos y aparecerá en esta lista.|Nothing here yet. Add music to Favorites and it will show up in this list.
Sin permiso no puedo leer la música del teléfono. Puedes dárselo en los ajustes de la app.|Without permission I can't read the music on your phone. You can grant it in the app settings.
Para mostrar la música de tu teléfono necesito acceso a tus archivos de audio.|To show the music on your phone I need access to your audio files.
Permitir acceso|Allow access
No encontré música en este teléfono.|No music found on this phone.
En este teléfono|On this phone
Traducir letra|Translate lyrics
Traducido por Google|Translated by Google
Sin traducción|No translation
Seleccionado|Selected
Color de la portada|Cover color
Negro|Black
Blanco|White
Degradado|Gradient
No se pudo crear la imagen|Couldn't create the image
Cerrar|Close
Tarjeta de letra|Lyric card
Marca de agua|Watermark
Creando imagen…|Creating image…
Letra|Lyrics
Compartir letra|Share lyrics
No se pudo traducir la letra|Couldn't translate the lyrics
Cancelar selección|Cancel selection
No hay letra para esta canción|No lyrics for this song
No se pudo cargar la letra|Couldn't load the lyrics
Máximo $MaxShareLines líneas|Maximum $MaxShareLines lines
Toca hasta $MaxShareLines líneas de la letra|Tap up to $MaxShareLines lyric lines
Continuar (${selected.size}/$MaxShareLines)|Continue (${selected.size}/$MaxShareLines)
Letra sin sincronizar|Unsynced lyrics
Quitar de favoritos|Remove from favorites
Añadir a favoritos|Add to favorites
Más opciones|More options
Anterior|Previous
Conectar a una TV|Connect to a TV
Cola|Queue
Aleatorio activado|Shuffle on
Aleatorio desactivado|Shuffle off
Repetir desactivado|Repeat off
Repetir toda la cola|Repeat whole queue
Repetir esta canción|Repeat this song
Reproducción automática activada|Autoplay on
Reproducción automática desactivada|Autoplay off
Continuar reproduciendo|Continue playing
No hay más canciones en la cola|No more songs in the queue
Reproducción automática|Autoplay
Buscando música parecida…|Finding similar music…
Seguirá con música parecida cuando termine la cola|Similar music will play when the queue ends
Quitar|Remove
Reordenar|Reorder
Artistas, canciones, letras y más|Artists, songs, lyrics and more
Borrar texto|Clear text
Busca artistas, canciones, álbumes y más.|Search for artists, songs, albums and more.
Recientes|Recent
Borrar|Clear
Usar sugerencia|Use suggestion
No se pudo buscar. Revisa tu conexión.|Search failed. Check your connection.
Sin resultados para «${search.submitted.orEmpty()}».|No results for “${search.submitted.orEmpty()}”.
Mejor resultado|Top result
Canción|Song
No se pudieron cargar las categorías.|Couldn't load categories.
Explorar todo|Browse all
No se pudo cargar esta categoría.|Couldn't load this category.
Muestra lo que escuchas|Show what you're listening to
Se usa el inicio de sesión oficial de Discord (OAuth2): la app nunca ve tu contraseña y el acceso se guarda cifrado en este teléfono.|Uses Discord's official sign-in (OAuth2): the app never sees your password and access is stored encrypted on this phone.
Cuenta|Account
Conectado|Connected
No conectado|Not connected
Desconectar|Disconnect
Discord desconectado|Discord disconnected
Conectar con Discord|Connect to Discord
Vista previa|Preview
Así se verá tu perfil en Discord con lo que estás escuchando.|This is how your Discord profile will look with what you're listening to.
Presencia|Presence
El álbum es el texto que Discord muestra al pasar el cursor sobre la portada. Si lo ocultas, la portada va sin texto.|The album is the text Discord shows when hovering over the cover. If you hide it, the cover has no text.
Mostrar en Discord|Show on Discord
Barra de progreso|Progress bar
Botón “Escuchar”|“Listen” button
Ocultar al pausar|Hide when paused
Mostrar álbum|Show album
Título en Discord|Title on Discord
Nombre de la canción|Song name
Nombre del artista|Artist name
Texto de actividad|Activity text
Escuchando|Listening to
Viendo|Watching
Jugando|Playing
Nombre tras el verbo|Name after the verb
Texto fijo|Fixed text
Texto (p. ej. LumodSound)|Text (e.g. LumodSound)
Estado|Status
En línea|Online
Ausente|Idle
No molestar|Do not disturb
Jugando a|Playing
Tu nombre de Discord|Your Discord name
Iniciar sesión con Google|Sign in with Google
Letras|Lyrics
Proveedores y prioridad|Providers and priority
Proveedores|Providers
Se consultan todos a la vez. Si varios encuentran la letra, gana el que está más arriba. |All are queried at once. If several find the lyrics, the highest one wins. 
Usa las flechas para cambiar el orden y el interruptor para activar o apagar cada uno.|Use the arrows to change the order and the switch to turn each one on or off.
Requiere iniciar sesión en Spotify y activar sus letras|Requires signing in to Spotify and enabling its lyrics
Si la letra que gana solo está sincronizada por líneas, se sigue buscando una por palabras en los |If the winning lyrics are only line-synced, a word-synced version is still searched in the 
demás proveedores. Gasta un poco más de datos.|other providers. Uses a bit more data.
Priorizar letra por sílabas|Prioritize syllable lyrics
Con un idioma de traducción elegido, la línea sobre el título muestra la traducción en vez del original.|With a translation language chosen, the line above the title shows the translation instead of the original.
Traducción sobre el título|Translation above title
Restablecer proveedores|Reset providers
Ilimitado|Unlimited
Configuración|Settings
Mi música|My music
Google conectado|Google connected
Servicios|Services
Cuenta de Google|Google account
Conectada|Connected
Iniciar sesión|Sign in
Desactivado|Off
Activado|On
Apariencia|Appearance
Tema|Theme
Sistema usa el modo claro u oscuro de tu teléfono.|System follows your phone's light or dark mode.
Reproducción|Playback
Al terminar la cola sigue sonando música parecida.|Similar music keeps playing when the queue ends.
Datos móviles|Mobile data
Ahorro de datos|Data saver
Audio de menor calidad (también al descargar), sin precargar la siguiente canción, sin Canvas y videos a 360p.|Lower quality audio (downloads too), no preloading of the next song, no Canvas and 360p videos.
Reproductor|Player
Portada completa|Full cover
Desenfoque bajo los controles|Blur under controls
La portada y el vídeo se difuminan poco a poco por debajo de los controles. Desactívalo si notas el móvil lento.|The cover and video gradually blur under the controls. Turn it off if your phone feels slow.
Almacenamiento|Storage
Audio en caché|Cached audio
Tamaño de la caché|Cache size
Videos de Canvas|Canvas videos
Borrar cachés|Clear caches
Al llegar al límite se borran las canciones más antiguas de la caché. Las descargas no cuentan.|When the limit is reached, the oldest cached songs are deleted. Downloads don't count.
Versión|Version
Buscar actualizaciones|Check for updates
¿Cerrar sesión de Google?|Sign out of Google?
Inicio y Novedades volverán a mostrarse sin tu cuenta de YouTube Music.|Home and New will be shown without your YouTube Music account.
Cerrar sesión|Sign out
¿Borrar cachés?|Clear caches?
Se borrarán ${formatBytes(audioBytes + canvasBytes)} de audio y videos de la caché. Tu música no se pierde: se vuelve a cargar al escucharla.|${formatBytes(audioBytes + canvasBytes)} of cached audio and video will be deleted. You won't lose your music: it loads again when you play it.
Preparando el inicio de sesión…|Preparing sign-in…
Iniciar sesión en Spotify|Sign in to Spotify
Cargando ${hostOf(url)}…|Loading ${hostOf(url)}…
Página cargada: ${hostOf(url)}|Page loaded: ${hostOf(url)}
Abriendo accounts.spotify.com…|Opening accounts.spotify.com…
Letras sincronizadas y Canvas|Synced lyrics and Canvas
Inicia sesión en Spotify para ver sus letras sincronizadas y el video Canvas de cada canción en el reproductor. Tu contraseña nunca la ve la app.|Sign in to Spotify to see its synced lyrics and each song's Canvas video in the player. The app never sees your password.
Sesión iniciada como ${s.userName}|Signed in as ${s.userName}
Sesión sin verificar|Session not verified
Verificando…|Checking…
Verificar sesión|Check session
Spotify desconectado|Spotify disconnected
O pega la cookie sp_dc|Or paste the sp_dc cookie
Si iniciar sesión no funciona, copia el valor de la cookie sp_dc de open.spotify.com desde un navegador y pégalo aquí.|If signing in doesn't work, copy the sp_dc cookie value from open.spotify.com in a browser and paste it here.
Guardar|Save
No se pudo guardar la cookie|Couldn't save the cookie
Funciones|Features
Letras sincronizadas|Synced lyrics
Canvas en el reproductor|Canvas in player
Último resultado|Last result
Aún nada: se prueba al reproducir o con “Probar conexión”.|Nothing yet: it's tested on playback or with “Test connection”.
Probando…|Testing…
Probar conexión|Test connection
Nueva versión ${update?.version.orEmpty()}|New version ${update?.version.orEmpty()}
Sin notas en esta versión.|No notes for this version.
Descargando ${(progress * 100).toInt()} %|Downloading ${(progress * 100).toInt()}%
Instalar|Install
Actualizar|Update
Más tarde|Later
Sistema|System
Claro|Light
Oscuro|Dark
No se pudo cargar el vídeo oficial de esta canción.|Couldn't load this song's official video.
Pantalla completa|Full screen
La cookie sp_dc no vale (caducó o está mal copiada)|The sp_dc cookie is invalid (expired or copied wrong)
No se encontró la canción en Spotify|Song not found on Spotify
No se pudo usar la sesión de Spotify|Couldn't use the Spotify session
Sin letra en Spotify|No lyrics on Spotify
Error desconocido|Unknown error
No hay sesión de Spotify|No Spotify session
Sesión iniciada como $name|Signed in as $name
"""
# Nested quotes, and the language requested from YouTube
RAW = [
    ('locale.language.ifBlank { "es" }', '"en"'),
    (' respondió HTTP ', ' returned HTTP '),
    ('"No se pudo cargar ${', '"Couldn\'t load ${'),
]
pairs = [l.split('|', 1) for l in T.split('\n') if '|' in l]
used = set()
for f in glob.glob('app/src/main/java/**/*.kt', recursive=True):
    s = old = open(f, encoding='utf-8').read()
    for a, b in pairs:
        q = '"' + a + '"'
        if q in s:
            s = s.replace(q, '"' + b + '"'); used.add(a)
    for a, b in RAW:
        if a in s:
            s = s.replace(a, b); used.add(a)
    if s != old:
        open(f, 'w', encoding='utf-8').write(s)
missing = [a for a, _ in pairs + RAW if a not in used]
print(len(used), 'translated; missing:', missing)
sys.exit(1 if missing else 0)
