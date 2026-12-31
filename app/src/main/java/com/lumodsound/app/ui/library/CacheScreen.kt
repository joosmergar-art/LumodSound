package com.lumodsound.app.ui.library

import com.lumodsound.app.AppLanguage
import com.lumodsound.app.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumodsound.app.data.AudioCache
import com.lumodsound.app.data.CachedTracks
import com.lumodsound.app.data.Track
import com.lumodsound.app.ui.components.fadeSlideIn
import com.lumodsound.app.ui.components.pressClickable
import com.lumodsound.app.ui.theme.AccentRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Una canción de la caché con sus datos. */
private class CachedRow(val track: Track, val entry: AudioCache.Entry)

/** Biblioteca → Caché: las canciones guardadas en la caché de audio, enteras o no. Se completan al escucharlas enteras. */
@Composable
fun CacheScreen(
    currentId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }

    // Se vuelve a leer cada par de segundos: la canción que suena va creciendo en la caché
    val rows by produceState<List<CachedRow>?>(null, refresh) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    AudioCache.entries(context).map { e ->
                        CachedRow(CachedTracks.get(context, e.key) ?: CachedTracks.placeholder(e.key), e)
                    }
                }.getOrDefault(emptyList())
            }
            delay(2_000)
        }
    }

    val list = rows.orEmpty()
    val tracks = remember(list) { list.map { it.track } }
    val totalBytes = list.sumOf { it.entry.cachedBytes }
    val ink = MaterialTheme.colorScheme.onBackground
    val gray = MaterialTheme.colorScheme.onSurfaceVariant

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                bottom = bottomPadding + 24.dp
            )
        ) {
            item(key = "header") {
                Column(Modifier.fadeSlideIn().fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp)) {
                    Box(Modifier.size(44.dp).pressClickable(onBack), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Atrás", "Back"), tint = AccentRed)
                    }
                    Text(
                        tr("Caché", "Cache"),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                    )
                    if (list.isNotEmpty()) {
                        Text(
                            tr("${list.size} canciones · ${bytesText(totalBytes)}", "${list.size} songs · ${bytesText(totalBytes)}"),
                            fontSize = 14.sp,
                            color = gray,
                            modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
                        )
                    }
                }
            }

            when {
                rows == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentRed)
                    }
                }

                list.isEmpty() -> item(key = "empty") {
                    Text(
                        tr("Todavía no hay canciones en la caché. Las que escuches aparecerán aquí.", "No cached songs yet. Songs you play will show up here."),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                else -> {
                    items(list, key = { it.entry.key }) { row ->
                        CacheLine(
                            row = row,
                            current = row.track.id == currentId,
                            isPlaying = isPlaying,
                            onClick = { onPlay(row.track, tracks) },
                            onRemove = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { AudioCache.remove(context, row.entry.key) }
                                    refresh++
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CacheLine(
    row: CachedRow,
    current: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val track = row.track
    val gray = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (track.artworkUrl != null) {
                AsyncImage(
                    model = track.artwork(200),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp)
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = gray)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (current) AccentRed else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (track.artist.isNotBlank()) {
                Text(track.artist, fontSize = 14.sp, color = gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.size(40.dp).pressClickable(onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Delete, contentDescription = tr("Quitar de la caché", "Remove from cache"), tint = gray, modifier = Modifier.size(22.dp))
        }
    }
}

private fun bytesText(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(AppLanguage.locale, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1L shl 20 -> String.format(AppLanguage.locale, "%.1f MB", bytes / (1024.0 * 1024))
    else -> String.format(AppLanguage.locale, "%d KB", bytes / 1024)
}
