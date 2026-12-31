package com.lumodsound.app.ui

import com.lumodsound.app.tr
import androidx.compose.runtime.rememberUpdatedState
import com.lumodsound.app.ui.player.OfficialCanvas
import com.lumodsound.app.ui.player.LocalOfficialCanvas
import com.lumodsound.app.ui.video.VideoPlayerScreen
import com.lumodsound.app.ui.components.TrackActionSheet
import com.lumodsound.app.ui.local.LocalMusicScreen
import com.lumodsound.app.ui.library.LibraryScreen
import com.lumodsound.app.ui.library.LibraryCategoryScreen
import com.lumodsound.app.data.LibraryCategory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumodsound.app.MusicViewModel
import com.lumodsound.app.ui.components.LumodGlassSurface
import com.lumodsound.app.ui.components.LocalTrackActions
import com.lumodsound.app.ui.components.TrackActions
import com.lumodsound.app.ui.album.AlbumScreen
import com.lumodsound.app.ui.components.MiniPlayer
import com.lumodsound.app.ui.artist.ArtistScreen
import com.lumodsound.app.ui.components.realtimeBackdropBlur
import com.lumodsound.app.ui.search.SearchScreen
import com.lumodsound.app.ui.home.HomeScreen
import com.lumodsound.app.ui.player.NowPlayingScreen
import com.lumodsound.app.ui.settings.SettingsScreen
import com.lumodsound.app.ui.settings.GoogleLoginScreen
import com.lumodsound.app.ui.library.CacheScreen
import com.lumodsound.app.ui.settings.DiscordSettingsScreen
import com.lumodsound.app.ui.settings.LyricsSettingsScreen
import com.lumodsound.app.ui.settings.SpotifyLoginScreen
import com.lumodsound.app.ui.settings.SpotifySettingsScreen
import com.lumodsound.app.data.SpotifyService
import com.lumodsound.app.data.PlayerStyleStore
import com.lumodsound.app.data.SpotifyStore
import androidx.compose.ui.platform.LocalContext
import com.lumodsound.app.ui.theme.AccentRed
import com.lumodsound.app.ui.theme.LocalLumodSoundExtras
import com.lumodsound.app.ui.theme.isAppDark
import kotlinx.coroutines.launch

enum class Tab(private val es: String, private val en: String, val icon: ImageVector) {
    Home("Inicio", "Home", Icons.Rounded.Home),
    New("Novedades", "New", Icons.Rounded.GridView),
    Library("Biblioteca", "Library", Icons.Rounded.LibraryMusic),
    Search("Buscar", "Search", Icons.Rounded.Search);

    val label: String get() = tr(es, en)
}

@Composable
fun AppRoot(vm: MusicViewModel) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val buffering by vm.buffering.collectAsStateWithLifecycle()
    val positionMs by vm.positionMs.collectAsStateWithLifecycle()
    val durationMs by vm.durationMs.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val queueState by vm.queueState.collectAsStateWithLifecycle()
    val autoplayTracks by vm.autoplayTracks.collectAsStateWithLifecycle()
    val shuffle by vm.shuffle.collectAsStateWithLifecycle()
    val repeat by vm.repeat.collectAsStateWithLifecycle()
    val autoplay by vm.autoplay.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val explore by vm.explore.collectAsStateWithLifecycle()
    val news by vm.news.collectAsStateWithLifecycle()
    val artist by vm.artist.collectAsStateWithLifecycle()
    val album by vm.album.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val searchState by vm.search.collectAsStateWithLifecycle()
    val videoCanvas by vm.videoCanvas.collectAsStateWithLifecycle()
    val videoAudio by vm.videoAudio.collectAsStateWithLifecycle()
    // Vídeo oficial abierto (reproductor de vídeo a pantalla completa); la música se pausa mientras se ve
    var videoTrack by remember { mutableStateOf<com.lumodsound.app.data.Track?>(null) }
    LaunchedEffect(videoTrack != null) {
        if (videoTrack != null) vm.pauseForVideo() else vm.resumeAfterVideo()
    }
    val canvasUrl by vm.canvas.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    // Prepara las descargas al abrir la app (en el hilo principal) y retoma las pendientes
    LaunchedEffect(Unit) { com.lumodsound.app.data.Downloads.manager(appContext) }
    val spotifyStore = remember { SpotifyStore.get(appContext) }
    val spotifySettings by spotifyStore.settings.collectAsStateWithLifecycle()
    val playerStyleStore = remember { PlayerStyleStore.get(appContext) }
    val fullCover by playerStyleStore.fullCover.collectAsStateWithLifecycle()
    val videoBlur by playerStyleStore.videoBlur.collectAsStateWithLifecycle()
    // Menú de los tres puntitos: todas las acciones salen del ViewModel
    val trackActions = remember(vm, liked, videoCanvas?.trackId, videoAudio) {
        TrackActions(
            openArtist = { name ->
                vm.closeAlbum()
                vm.openArtist(name)
            },
            openAlbum = vm::openAlbumOf,
            playNext = vm::playNext,
            addToQueue = vm::addToQueue,
            toggleLike = vm::toggleLike,
            liked = liked,
            openVideo = { t -> videoTrack = t },
            toggleVideoCanvas = vm::toggleVideoCanvas,
            videoCanvasId = videoCanvas?.trackId,
            videoAudio = videoAudio,
            toggleVideoAudio = vm::toggleVideoAudio
        )
    }
    // Tocar un álbum o lista abre su pantalla; tocar una canción la reproduce
    val onPlayOrOpen: (com.lumodsound.app.data.Track, List<com.lumodsound.app.data.Track>) -> Unit = { t, list ->
        if (t.isVideo) videoTrack = t else if (t.isCollection) vm.openAlbum(t) else vm.play(t, list)
    }

    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    // Biblioteca: una categoría abierta, la música del teléfono y la canción cuyo menú de acciones está abierto
    var libraryCategory by rememberSaveable { mutableStateOf(LibraryCategory.Songs) }
    var libraryCategoryOpen by rememberSaveable { mutableStateOf(false) }
    var localOpen by rememberSaveable { mutableStateOf(false) }
    var cacheOpen by rememberSaveable { mutableStateOf(false) }
    var actionTrack by remember { mutableStateOf<com.lumodsound.app.data.Track?>(null) }
    // Al cambiar de pestaña se cierran las pantallas que se abrieron desde la Biblioteca
    LaunchedEffect(tab) {
        libraryCategoryOpen = false
        localOpen = false
        cacheOpen = false
    }
    // Configuración (icono de perfil) -> Spotify -> inicio de sesión
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var spotifyOpen by rememberSaveable { mutableStateOf(false) }
    var discordOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var spotifyLoginOpen by rememberSaveable { mutableStateOf(false) }
    var googleLoginOpen by rememberSaveable { mutableStateOf(false) }
    var miniArt by remember { mutableStateOf<Rect?>(null) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }

    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val spec = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 420f) }
    val showPlayer by remember { derivedStateOf { progress.value > 0.001f } }

    // El reproductor tiene siempre fondo oscuro: con el tema claro los iconos de la barra de estado se vuelven claros mientras está abierto
    val appDark = isAppDark()
    val rootView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(showPlayer, appDark) {
        val window = (rootView.context as? android.app.Activity)?.window
        if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, rootView).isAppearanceLightStatusBars = !appDark && !showPlayer
        }
        onDispose { }
    }
    val expanded by remember { derivedStateOf { progress.value > 0.5f } }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            vm.clearError()
        }
    }

    BackHandler(enabled = expanded) {
        scope.launch { progress.animateTo(0f, spec) }
    }
    // Pantallas de la Biblioteca: se cierran después del artista y el álbum (que se abren encima de ellas)
    BackHandler(enabled = actionTrack != null && !expanded) { actionTrack = null }
    BackHandler(enabled = localOpen && !expanded) { localOpen = false }
    BackHandler(enabled = cacheOpen && !expanded) { cacheOpen = false }
    BackHandler(enabled = libraryCategoryOpen && !expanded) { libraryCategoryOpen = false }
    // El gesto de atrás cierra primero el reproductor grande y después la pantalla del artista
    BackHandler(enabled = artist.visible && !expanded) { vm.closeArtist() }
    BackHandler(enabled = album.visible && !expanded) { vm.closeAlbum() }
    // La configuración va encima de todo: primero se cierra lo último que se abrió (el login lo maneja su propia pantalla)
    BackHandler(enabled = settingsOpen && !expanded) { settingsOpen = false }
    BackHandler(enabled = spotifyOpen && !spotifyLoginOpen && !expanded) { spotifyOpen = false }
    BackHandler(enabled = discordOpen && !expanded) { discordOpen = false }
    BackHandler(enabled = lyricsSettingsOpen && !expanded) { lyricsSettingsOpen = false }

    // Letras y Canvas se piden al abrir el reproductor y al cambiar de canción, o cuando cambia la sesión de Spotify
    LaunchedEffect(current?.id, showPlayer, spotifySettings.connected, spotifySettings.canvas, com.lumodsound.app.data.DataSaver.enabled) {
        val t = current
        if (showPlayer && t != null) vm.loadCanvas(t)
    }
    LaunchedEffect(spotifySettings.connected, spotifySettings.lyrics) {
        val t = current
        if (showPlayer && t != null) vm.loadLyrics(t)
    }

    CompositionLocalProvider(LocalTrackActions provides trackActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val heightPx = with(density) { maxHeight.toPx() }

        val dragState = rememberDraggableState { delta ->
            scope.launch {
                progress.snapTo((progress.value - delta / heightPx).coerceIn(0f, 1f))
            }
        }
        val settle: suspend (Float) -> Unit = { velocity ->
            val open = velocity < -700f || (velocity < 700f && progress.value > 0.5f)
            progress.animateTo(if (open) 1f else 0f, spec)
        }
        val dragModifier = Modifier.draggable(
            state = dragState,
            orientation = Orientation.Vertical,
            onDragStopped = { settle(it) }
        )

        val renderContent: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
          Box(Modifier.fillMaxSize()) {
            when (tab) {
                Tab.Home -> HomeScreen(
                    sections = sections,
                    loading = loading,
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onPlay = onPlayOrOpen,
                    onRetry = vm::loadHome,
                    contentPadding = padding,
                    onProfile = { settingsOpen = true }
                )
                Tab.New -> {
                    LaunchedEffect(Unit) { vm.loadNews() }
                    HomeScreen(
                        title = tr("Novedades", "New"),
                        sections = news.sections,
                        loading = news.sections.isEmpty() && !news.failed,
                        currentId = current?.id,
                        isPlaying = isPlaying,
                        onPlay = onPlayOrOpen,
                        onRetry = { vm.loadNews(force = true) },
                        contentPadding = padding,
                        onProfile = { settingsOpen = true }
                    )
                }
                Tab.Search -> SearchScreen(
                    explore = explore,
                    search = searchState,
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onLoad = { force -> vm.loadExplore(force) },
                    onNeedThumb = vm::ensureCategoryThumb,
                    onCategoryClick = vm::openCategory,
                    onBack = vm::closeCategory,
                    onPlay = onPlayOrOpen,
                    onArtist = { name -> vm.openArtist(name) },
                    onFocusChange = vm::setSearchFocus,
                    onQueryChange = vm::onSearchQuery,
                    onSubmit = vm::submitSearch,
                    onCancel = vm::clearSearch,
                    onRemoveRecent = vm::removeRecentSearch,
                    onClearRecents = vm::clearRecentSearches,
                    backEnabled = !artist.visible && !album.visible && !expanded,
                    contentPadding = padding
                )
                Tab.Library -> LibraryScreen(
                    recent = library,
                    onOpenCategory = { cat ->
                        if (cat == LibraryCategory.Local) {
                            localOpen = true
                        } else if (cat == LibraryCategory.Cache) {
                            cacheOpen = true
                        } else {
                            libraryCategory = cat
                            libraryCategoryOpen = true
                        }
                    },
                    onTrackClick = onPlayOrOpen,
                    onTrackLongPress = { actionTrack = it },
                    contentPadding = padding
                )
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        tr("${tab.label}: próximamente", "${tab.label}: coming soon"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Categoría de la Biblioteca y música del teléfono: encima de la pestaña, debajo del artista y el álbum
            AnimatedVisibility(
                visible = libraryCategoryOpen && tab == Tab.Library,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(320)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220))
            ) {
                LibraryCategoryScreen(
                    category = libraryCategory,
                    saved = library,
                    onBack = { libraryCategoryOpen = false },
                    onPlay = onPlayOrOpen,
                    onArtist = { name -> vm.openArtist(name) },
                    onLongPress = { actionTrack = it },
                    contentPadding = padding
                )
            }
            AnimatedVisibility(
                visible = localOpen && tab == Tab.Library,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(320)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220))
            ) {
                LocalMusicScreen(
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onBack = { localOpen = false },
                    onPlay = { t, list -> vm.play(t, list) },
                    bottomPadding = padding.calculateBottomPadding()
                )
            }

            AnimatedVisibility(
                visible = cacheOpen && tab == Tab.Library,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(320)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220))
            ) {
                CacheScreen(
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onBack = { cacheOpen = false },
                    onPlay = { t, list -> vm.play(t, list) },
                    bottomPadding = padding.calculateBottomPadding()
                )
            }

            // Pantalla del artista: aparece con un fundido y un pequeño zoom, encima de la pestaña actual
            AnimatedVisibility(
                visible = artist.visible,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(320)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220))
            ) {
                ArtistScreen(
                    state = artist,
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onBack = vm::closeArtist,
                    onRetry = vm::retryArtist,
                    onPlay = { t, list -> vm.play(t, list) },
                    onOpenAlbum = vm::openAlbum,
                    onWatchVideo = { videoTrack = it },
                    bottomPadding = padding.calculateBottomPadding()
                )
            }

            // Pantalla del álbum: encima del artista
            AnimatedVisibility(
                visible = album.visible,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(320)),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220))
            ) {
                AlbumScreen(
                    state = album,
                    currentId = current?.id,
                    isPlaying = isPlaying,
                    onBack = vm::closeAlbum,
                    onRetry = vm::retryAlbum,
                    onArtistClick = { name ->
                        vm.closeAlbum()
                        vm.openArtist(name)
                    },
                    onPlay = { t, list -> vm.play(t, list) },
                    bottomPadding = padding.calculateBottomPadding()
                )
            }

            // Configuración: entra deslizándose desde la derecha con un fundido, como en iOS
            val settingsEnter = slideInHorizontally(tween(340)) { it / 3 } + fadeIn(tween(260))
            val settingsExit = slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(200))
            // Sin barra de navegación ni mini reproductor en Configuración: solo queda el margen de la barra del sistema
            val settingsBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            AnimatedVisibility(visible = settingsOpen, enter = settingsEnter, exit = settingsExit) {
                SettingsScreen(
                    coverUrl = current?.artwork(800),
                    autoplay = autoplay,
                    crossfadeSeconds = vm.crossfadeSeconds.collectAsStateWithLifecycle().value,
                    onCrossfade = vm::cycleCrossfade,
                    onLanguage = vm::setLanguage,
                    onAutoplay = vm::toggleAutoplay,
                    onSpotify = { spotifyOpen = true },
                    onDiscord = { discordOpen = true },
                    onLyrics = { lyricsSettingsOpen = true },
                    googleConnected = loggedIn,
                    onGoogleLogin = { googleLoginOpen = true },
                    onGoogleLogout = vm::logout,
                    onBack = { settingsOpen = false },
                    bottomPadding = settingsBottomPadding
                )
            }
            AnimatedVisibility(visible = spotifyOpen, enter = settingsEnter, exit = settingsExit) {
                SpotifySettingsScreen(
                    coverUrl = current?.artwork(800),
                    onLogin = { spotifyLoginOpen = true },
                    onBack = { spotifyOpen = false },
                    bottomPadding = settingsBottomPadding
                )
            }
            AnimatedVisibility(visible = discordOpen, enter = settingsEnter, exit = settingsExit) {
                DiscordSettingsScreen(
                    coverUrl = current?.artwork(800),
                    track = current,
                    onBack = { discordOpen = false },
                    bottomPadding = settingsBottomPadding
                )
            }
            AnimatedVisibility(visible = lyricsSettingsOpen, enter = settingsEnter, exit = settingsExit) {
                LyricsSettingsScreen(
                    coverUrl = current?.artwork(800),
                    onBack = { lyricsSettingsOpen = false },
                    bottomPadding = settingsBottomPadding
                )
            }
          }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
              // En Configuración (y sus subpantallas) se esconden la barra de navegación y el mini reproductor
              AnimatedVisibility(
                  visible = !(settingsOpen || spotifyOpen || discordOpen || lyricsSettingsOpen),
                  enter = slideInVertically(tween(300)) { it },
                  exit = slideOutVertically(tween(240)) { it }
              ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { bottomBarHeightPx = it.size.height }
                ) {
                    // Capa de desenfoque en tiempo real del contenido subyacente
                    if (bottomBarHeightPx > 0) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .clipToBounds()
                                .realtimeBackdropBlur(52f)
                                .background(LocalLumodSoundExtras.current.barBlurTint)
                        )
                    }

                    Column(Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = current != null,
                            enter = slideInVertically { it } + fadeIn()
                        ) {
                            current?.let { track ->
                                MiniPlayer(
                                    track = track,
                                    isPlaying = isPlaying,
                                    buffering = buffering,
                                    onTap = { scope.launch { progress.animateTo(1f, spec) } },
                                    onToggle = vm::togglePlay,
                                    onNext = vm::next,
                                    modifier = Modifier
                                        .graphicsLayer { alpha = 1f - progress.value }
                                        .then(dragModifier),
                                    hideArtwork = showPlayer,
                                    onArtBounds = { miniArt = it }
                                )
                            }
                        }

                        // Separador ultradelgado (0.5dp) entre mini-reproductor y barra de navegación
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = LocalLumodSoundExtras.current.hairline
                        )

                        LumodGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            tintColor = LocalLumodSoundExtras.current.barTint,
                            topBorderColor = Color.Transparent
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .height(62.dp)
                            ) {
                                Tab.entries.forEach { t ->
                                    val selected = tab == t
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { tab = t },
                                        icon = { Icon(t.icon, contentDescription = t.label) },
                                        label = {
                                            Text(
                                                text = t.label,
                                                fontSize = 10.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AccentRed,
                                            selectedTextColor = AccentRed,
                                            indicatorColor = Color.Transparent,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
              }
            }
        ) { padding ->
            renderContent(padding)
        }

        // Menú de acciones de una canción (pulsación larga en la Biblioteca): estilo Action Sheet de iOS
        TrackActionSheet(
            track = actionTrack,
            inLibrary = actionTrack?.let { it.id in liked } == true,
            onDismiss = { actionTrack = null },
            onPrimary = { onPlayOrOpen(it, listOf(it)) }
        )

        val track = current
        val latestPositionMs by rememberUpdatedState(positionMs)
        val officialCanvas = remember(videoCanvas) {
            videoCanvas?.video?.let { v -> OfficialCanvas(v.lowUrl) { latestPositionMs } }
        }
        if (showPlayer && track != null) {
          CompositionLocalProvider(
            LocalOfficialCanvas provides (officialCanvas.takeIf { videoCanvas?.trackId == track.id })
          ) {
            NowPlayingScreen(
                track = track,
                isPlaying = isPlaying,
                buffering = buffering,
                positionMs = positionMs,
                durationMs = durationMs,
                liked = track.id in liked,
                onClose = { scope.launch { progress.animateTo(0f, spec) } },
                onToggle = vm::togglePlay,
                onNext = vm::next,
                onPrevious = vm::previous,
                onSeek = vm::seekTo,
                onLike = { vm.toggleLike(track) },
                queue = queueState,
                autoplayTracks = autoplayTracks,
                shuffle = shuffle,
                repeat = repeat,
                autoplay = autoplay,
                onShuffle = vm::toggleShuffle,
                onRepeat = vm::cycleRepeat,
                onAutoplay = vm::toggleAutoplay,
                onPlayQueueAt = vm::playQueueAt,
                onPlayAutoplayAt = vm::playAutoplayAt,
                onMoveQueue = vm::moveInQueue,
                onRemoveFromQueue = vm::removeFromQueue,
                lyrics = lyrics,
                onLoadLyrics = { vm.loadLyrics(it) },
                onRetryLyrics = vm::retryLyrics,
                // "Ver video" del reproductor grande: el vídeo oficial ocupa el lugar del canvas de Spotify
                canvasUrl = videoCanvas?.takeIf { it.trackId == track.id }?.video?.videoUrl ?: canvasUrl,
                progress = { progress.value },
                miniArt = miniArt,
                handleModifier = dragModifier,
                fullCover = fullCover,
                videoBlur = videoBlur
            )
          }
        }

        // Vídeo oficial: a pantalla completa, encima del reproductor grande
        videoTrack?.let { vt ->
            VideoPlayerScreen(track = vt, onClose = { videoTrack = null })
        }

        // Inicio de sesión de Google (WebView): sube desde abajo, encima de todo
        AnimatedVisibility(
            visible = googleLoginOpen,
            enter = slideInVertically(tween(360)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(200))
        ) {
            GoogleLoginScreen(
                onCookie = { cookie ->
                    googleLoginOpen = false
                    vm.onLoginSuccess(cookie)
                },
                onClose = { googleLoginOpen = false }
            )
        }

        // Inicio de sesión de Spotify (WebView): sube desde abajo, encima de todo
        AnimatedVisibility(
            visible = spotifyLoginOpen,
            enter = slideInVertically(tween(360)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(200))
        ) {
            SpotifyLoginScreen(
                onSpDc = { spDc ->
                    spotifyLoginOpen = false
                    if (spotifyStore.saveSpDc(spDc)) {
                        spotifyStore.setLastResult(tr("Verificando la sesión…", "Checking session…"))
                        scope.launch {
                            val result = SpotifyService.get(appContext).verifySession()
                            spotifyStore.setLastResult(result)
                        }
                    }
                },
                onClose = { spotifyLoginOpen = false }
            )
        }
    }
    }
}
