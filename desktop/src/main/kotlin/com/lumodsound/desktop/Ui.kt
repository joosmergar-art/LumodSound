package com.lumodsound.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumodsound.app.AppLanguage
import com.lumodsound.app.LanguageMode
import com.lumodsound.app.data.LyricsState
import com.lumodsound.app.data.Track
import com.lumodsound.app.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

private val Accent = Color(0xFFFA243C)
private val Panel = Color(0xFF1C1C1E)
private val Muted = Color(0xFF98989F)

private enum class Page { Search, Queue, Lyrics, Settings }

private class SearchState {
    var text by mutableStateOf("")
    var results by mutableStateOf<Results?>(null)
    var album by mutableStateOf<Track?>(null)
    var albumTracks by mutableStateOf<List<Track>>(emptyList())
    var busy by mutableStateOf(false)
    var failed by mutableStateOf(false)
}

@Composable
fun App(player: Player) {
    var page by remember { mutableStateOf(Page.Search) }
    val search = remember { SearchState() }
    val colors = darkColorScheme(
        primary = Accent, background = Color.Black, surface = Panel, surfaceVariant = Color(0xFF2C2C2E),
        onBackground = Color.White, onSurface = Color.White, onSurfaceVariant = Muted
    )
    MaterialTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column {
                Row(Modifier.weight(1f)) {
                    Sidebar(page) { page = it }
                    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp, vertical = 18.dp)) {
                        when (page) {
                            Page.Search -> SearchPage(search, player)
                            Page.Queue -> QueuePage(player)
                            Page.Lyrics -> LyricsPage(player)
                            Page.Settings -> SettingsPage()
                        }
                    }
                }
                PlayerBar(player) { page = Page.Lyrics }
            }
        }
    }
}

@Composable
private fun Sidebar(selected: Page, onSelect: (Page) -> Unit) {
    Column(Modifier.width(210.dp).fillMaxHeight().background(Color(0xFF101012)).padding(12.dp)) {
        Text("LumodSound", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
        Text("BETA", fontSize = 11.sp, color = Accent, modifier = Modifier.padding(start = 10.dp, bottom = 12.dp))
        SidebarItem(Icons.Rounded.Search, tr("Buscar", "Search"), selected == Page.Search) { onSelect(Page.Search) }
        SidebarItem(Icons.Rounded.QueueMusic, tr("Cola", "Queue"), selected == Page.Queue) { onSelect(Page.Queue) }
        SidebarItem(Icons.Rounded.Lyrics, tr("Letra", "Lyrics"), selected == Page.Lyrics) { onSelect(Page.Lyrics) }
        Spacer(Modifier.weight(1f))
        SidebarItem(Icons.Rounded.Settings, tr("Configuración", "Settings"), selected == Page.Settings) { onSelect(Page.Settings) }
    }
}

@Composable
private fun SidebarItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xFF2C2C2E) else Color.Transparent)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) Accent else Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 14.sp)
    }
}

@Composable
private fun SearchPage(state: SearchState, player: Player) {
    val scope = rememberCoroutineScope()

    fun load(block: suspend () -> Unit) {
        if (state.busy) return
        state.busy = true
        state.failed = false
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                state.busy = false
                throw e
            } catch (e: Exception) {
                System.err.println("Search: $e")
                state.failed = true
            }
            state.busy = false
        }
    }

    fun run() {
        val query = state.text.trim()
        if (query.isNotEmpty()) load {
            state.results = Catalog.search(query)
            state.album = null
        }
    }

    Column {
        OutlinedTextField(
            value = state.text,
            onValueChange = { state.text = it },
            modifier = Modifier.fillMaxWidth().onPreviewKeyEvent {
                if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) {
                    run()
                    true
                } else false
            },
            singleLine = true,
            placeholder = { Text(tr("Artistas, canciones y álbumes", "Artists, songs and albums")) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run() })
        )
        Spacer(Modifier.height(12.dp))
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.failed) Text(tr("No se pudo buscar. Revisa tu conexión.", "Search failed. Check your connection."), color = Accent)

        val album = state.album
        val results = state.results
        LazyColumn(Modifier.fillMaxSize()) {
            if (album != null) {
                item {
                    TextButton(onClick = { state.album = null }) { Text("← " + tr("Atrás", "Back")) }
                    Header(album.title)
                }
                itemsIndexed(state.albumTracks) { i, track ->
                    TrackRow(track, player) { player.play(state.albumTracks, i) }
                }
            } else if (results != null) {
                if (results.songs.isEmpty() && results.albums.isEmpty()) {
                    item { Text(tr("Sin resultados", "No results"), color = Muted) }
                }
                if (results.songs.isNotEmpty()) item { Header(tr("Canciones", "Songs")) }
                itemsIndexed(results.songs) { i, track ->
                    TrackRow(track, player) { player.play(results.songs, i) }
                }
                if (results.albums.isNotEmpty()) item { Header(tr("Álbumes", "Albums")) }
                itemsIndexed(results.albums) { _, item ->
                    TrackRow(item, player) {
                        load {
                            state.albumTracks = Catalog.albumTracks(item)
                            state.album = item
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
}

@Composable
private fun TrackRow(track: Track, player: Player, highlighted: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(track.artwork(120), 44)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (highlighted) Accent else Color.White)
            Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, fontSize = 13.sp)
        }
        if (track.durationSec > 0) Text(time(track.durationSec * 1000), color = Muted, fontSize = 13.sp)
        if (trailing != null) {
            trailing()
        } else if (!track.isCollection) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, tr("Más opciones", "More options")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Reproducir a continuación", "Play next")) }, onClick = { player.playNext(track); menu = false })
                    DropdownMenuItem(text = { Text(tr("Agregar a la cola", "Add to queue")) }, onClick = { player.addToQueue(track); menu = false })
                }
            }
        }
    }
}

@Composable
private fun QueuePage(player: Player) {
    Column {
        Header(tr("Cola", "Queue"))
        if (player.queue.isEmpty()) Text(tr("La cola está vacía", "The queue is empty"), color = Muted)
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(player.queue) { i, track ->
                TrackRow(track, player, highlighted = i == player.index, trailing = {
                    IconButton(onClick = { player.remove(i) }, enabled = i != player.index) {
                        Icon(Icons.Rounded.Close, tr("Quitar", "Remove"))
                    }
                }) { player.jump(i) }
            }
        }
    }
}

@Composable
private fun LyricsPage(player: Player) {
    val track = player.current
    if (track == null) {
        Text(tr("Reproduce una canción para ver su letra", "Play a song to see its lyrics"), color = Muted)
        return
    }
    var attempt by remember { mutableStateOf(0) }
    var state by remember(track.id, attempt) { mutableStateOf<LyricsState>(LyricsState.Loading) }
    LaunchedEffect(track.id, attempt) {
        state = Catalog.lyrics(track)
    }
    Column(Modifier.fillMaxSize()) {
        Header(track.title)
        when (val lyrics = state) {
            is LyricsState.Loading -> CircularProgressIndicator()
            is LyricsState.Synced -> {
                val list = rememberLazyListState()
                val active = lyrics.lines.indexOfLast { it.timeMs <= player.positionMs }
                LaunchedEffect(active) {
                    if (active >= 0) list.animateScrollToItem((active - 3).coerceAtLeast(0))
                }
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    itemsIndexed(lyrics.lines) { i, line ->
                        Text(
                            line.text.ifBlank { "♪" },
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (i == active) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().clickable { player.seek(line.timeMs) }.padding(vertical = 7.dp)
                        )
                    }
                }
            }
            is LyricsState.Plain -> LazyColumn(Modifier.fillMaxSize()) {
                item { Text(tr("Letra sin sincronizar", "Unsynced lyrics"), color = Muted) }
                itemsIndexed(lyrics.lines) { _, line -> Text(line, fontSize = 20.sp, modifier = Modifier.padding(vertical = 3.dp)) }
            }
            is LyricsState.Instrumental -> Text("Instrumental ♪", color = Muted)
            is LyricsState.NotFound -> Text(tr("No hay letra para esta canción", "No lyrics for this song"), color = Muted)
            is LyricsState.Error -> {
                Text(tr("No se pudo cargar la letra", "Couldn't load the lyrics"), color = Muted)
                TextButton(onClick = { attempt++ }) { Text(tr("Reintentar", "Retry")) }
            }
        }
    }
}

@Composable
private fun SettingsPage() {
    Column {
        Header(tr("Configuración", "Settings"))
        Text(tr("Idioma de la app", "App language"), color = Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageMode.values().forEach { mode ->
                val label = when (mode) {
                    LanguageMode.System -> tr("Sistema", "System")
                    LanguageMode.Spanish -> "Español"
                    LanguageMode.English -> "English"
                }
                FilterChip(selected = AppLanguage.mode == mode, onClick = { AppLanguage.set(mode) }, label = { Text(label) })
            }
        }
    }
}

@Composable
private fun PlayerBar(player: Player, onLyrics: () -> Unit) {
    val track = player.current
    Row(
        Modifier.fillMaxWidth().background(Panel).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.width(260.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(track?.artwork(160), 56)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(track?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    player.error ?: track?.artist.orEmpty(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
                    color = if (player.error != null) Accent else Muted
                )
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { player.previous() }, enabled = track != null) {
                    Icon(Icons.Rounded.SkipPrevious, tr("Anterior", "Previous"))
                }
                IconButton(onClick = { player.toggle() }, enabled = track != null) {
                    if (player.loading) CircularProgressIndicator(Modifier.size(24.dp))
                    else Icon(
                        if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (player.playing) tr("Pausar", "Pause") else tr("Reproducir", "Play"),
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = { player.next() }, enabled = player.index < player.queue.lastIndex) {
                    Icon(Icons.Rounded.SkipNext, tr("Siguiente", "Next"))
                }
            }
            var drag by remember { mutableStateOf<Float?>(null) }
            val duration = player.durationMs.coerceAtLeast(1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time(player.positionMs), fontSize = 12.sp, color = Muted)
                Slider(
                    value = drag ?: (player.positionMs.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = { drag = it },
                    onValueChangeFinished = {
                        drag?.let { player.seek((it * duration).toLong()) }
                        drag = null
                    },
                    enabled = track != null,
                    modifier = Modifier.weight(1f).height(24.dp).padding(horizontal = 10.dp)
                )
                Text(time(player.durationMs), fontSize = 12.sp, color = Muted)
            }
        }
        IconButton(onClick = onLyrics) { Icon(Icons.Rounded.Lyrics, tr("Letra", "Lyrics")) }
        Icon(Icons.Rounded.VolumeUp, null, tint = Muted)
        Slider(
            value = player.volume / 100f,
            onValueChange = { player.changeVolume((it * 100).toInt()) },
            modifier = Modifier.width(120.dp).padding(start = 6.dp)
        )
    }
}

private val images = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > 300
}

@Composable
private fun Artwork(url: String?, size: Int) {
    var image by remember(url) { mutableStateOf(url?.let { images[it] }) }
    LaunchedEffect(url) {
        if (url != null && image == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    org.jetbrains.skia.Image.makeFromEncoded(URL(url).readBytes()).toComposeImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) {
                images[url] = loaded
                image = loaded
            }
        }
    }
    val modifier = Modifier.size(size.dp).clip(RoundedCornerShape(6.dp))
    val bitmap = image
    if (bitmap != null) Image(bitmap, null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Color(0xFF2C2C2E)))
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
