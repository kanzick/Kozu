package vn.kozu.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.mutableFloatStateOf
import vn.kozu.ui.components.rememberBackdropArt
import vn.kozu.ui.components.LocalBackdropArt
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.graphics.TransformOrigin
import kotlinx.coroutines.CoroutineScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import kotlin.math.roundToInt
import androidx.compose.runtime.derivedStateOf
import vn.kozu.ui.components.LocalNavCollapse
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.kozu.MainApplication
import vn.kozu.R
import vn.kozu.data.local.DownloadedSet
import vn.kozu.data.news.NewsReadState
import vn.kozu.data.update.UpdateResult
import vn.kozu.data.update.checkIfDue
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.AppSettings
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.Playlist
import vn.kozu.domain.model.StartTab
import vn.kozu.domain.model.ThemeMode
import vn.kozu.domain.model.ThemePreset
import vn.kozu.domain.model.isLocal
import vn.kozu.game.mania.previewstage.PreviewStageModule
import vn.kozu.game.mania.previewstage.audio.PreviewPlayer
import vn.kozu.game.ui.game.GameViewModel
import vn.kozu.ui.backdrop.backdrops.layerBackdrop
import vn.kozu.ui.backdrop.backdrops.rememberLayerBackdrop
import vn.kozu.ui.components.BeatmapInfoSheet
import vn.kozu.ui.components.DownloadInfo
import vn.kozu.ui.components.GlassScope
import vn.kozu.ui.components.GlassStyle
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalBackgroundResolver
import vn.kozu.ui.components.LocalDownloads
import vn.kozu.ui.components.LocalFavoriteIds
import vn.kozu.ui.components.LocalGlassBackdrop
import vn.kozu.ui.components.LocalGlassStyle
import vn.kozu.ui.components.LocalGlassSurfaceBackdrop
import vn.kozu.ui.components.LocalIsSupporter
import vn.kozu.ui.components.LocalMetered
import vn.kozu.ui.components.LocalMotionBlurIntensity
import vn.kozu.ui.components.LocalNowPlaying
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.NowPlayingInfo
import vn.kozu.ui.components.PlaylistPickerSheet
import vn.kozu.ui.components.TrackActions
import vn.kozu.ui.components.TrackMenuSheet
import vn.kozu.ui.components.rememberIsMetered
import vn.kozu.ui.components.rememberTonalGlow
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.ui.explore.AllBeatmapsScreen
import vn.kozu.ui.explore.ExploreScreen
import vn.kozu.ui.game.GameScreen
import vn.kozu.ui.home.HomeScreen
import vn.kozu.ui.library.LibraryScreen
import vn.kozu.ui.navigation.FloatingNavBar
import vn.kozu.ui.navigation.NavigationTab
import vn.kozu.ui.onboarding.LocalReplayOnboarding
import vn.kozu.ui.onboarding.OnboardingScreen
import vn.kozu.ui.person.PersonKind
import vn.kozu.ui.person.PersonScreen
import vn.kozu.ui.player.MiniPlayer
import vn.kozu.ui.player.PlayerScreen
import vn.kozu.ui.search.SearchScreen
import vn.kozu.ui.settings.SettingsScreen
import vn.kozu.ui.theme.AppTheme
import vn.kozu.ui.theme.ArtworkPalette
import vn.kozu.ui.theme.Motion
import vn.kozu.ui.theme.Transitions
import vn.kozu.ui.theme.rememberWallpaperSeed
import vn.kozu.util.AppLocaleManager
import vn.kozu.util.AppStrings
import vn.kozu.util.hostActivity

@Composable
fun App() {
    ProvideAppLocale { AppContent() }
}

@Composable
private fun ProvideAppLocale(content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        content()
        return
    }
    val base = LocalContext.current
    val revision by AppLocaleManager.revision.collectAsStateWithLifecycle()
    val localized = remember(base, revision) { AppLocaleManager.localizedContext(base) }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        LocalResources provides localized.resources,
        content = content,
    )
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as MainApplication).container }
    val playback = container.playback
    val cachedTheme = remember { container.settings.cachedThemeMode }
    val cachedAccent = remember { container.settings.cachedAccent }
    val cachedAmoled = remember { container.settings.cachedAmoled }
    val loadedSettings by
        container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val settings =
        loadedSettings
            ?: AppSettings(
                themeMode = cachedTheme,
                accent = cachedAccent,
                themePreset = container.settings.cachedThemePreset,
                amoled = cachedAmoled,
                startTab = container.settings.cachedStartTab,
                appFont = container.settings.cachedAppFont,
                appearance = container.settings.cachedAppearance,
                paletteStyle = container.settings.cachedPaletteStyle,
                performanceMode = container.settings.cachedPerformanceMode,
                liquidGlass = container.settings.cachedLiquidGlass,
            )

    val state by playback.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { container.localMusic.launchAutoScan() }
    val systemDark = isSystemInDarkTheme()
    val dark =
        when (settings.themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    var artworkSeed by remember { mutableStateOf<Color?>(null) }
    val currentTrack = state.current
    LaunchedEffect(currentTrack?.id, settings.artworkColors) {
        artworkSeed =
            when {
                !settings.artworkColors || currentTrack == null -> null
                currentTrack.isLocal -> {
                    container.streams.resolveBackground(currentTrack.id, false)?.let {
                        ArtworkPalette.seedColor(it.toURI().toString())
                    }
                }
                else -> ArtworkPalette.seedColor(currentTrack.thumbUrl)
            }
    }

    val preset = settings.themePreset
    val wallpaperSeed = rememberWallpaperSeed(enabled = preset == ThemePreset.DYNAMIC)
    val artwork = if (state.current != null && settings.artworkColors) artworkSeed else null
    val seed =
        artwork
            ?: when (preset) {
                ThemePreset.CUSTOM -> settings.accent.color
                ThemePreset.DYNAMIC -> wallpaperSeed ?: preset.seed
                else -> preset.seed
            }
    val paletteStyle =
        if (artwork != null || preset == ThemePreset.CUSTOM) settings.paletteStyle else preset.style
    val fixedPreset = artwork == null && preset != ThemePreset.CUSTOM

    val glassEnabled = settings.glassActive

    AppTheme(
        seed = seed,
        darkTheme = dark,
        amoled = settings.amoled,
        glass = glassEnabled,
        animateColors = true,
        appStyle = settings.appStyle,
        appFont = settings.appFont,
        appearance = settings.appearance,
        paletteStyle = paletteStyle,
        secondarySeed = if (fixedPreset) preset.secondary else null,
        tertiarySeed = if (fixedPreset) preset.tertiary else null,
        useSystemDynamic =
            preset == ThemePreset.DYNAMIC && wallpaperSeed == null && artwork == null,
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
        Box(Modifier.fillMaxSize()) {
            if (loadedSettings != null) {
                AppShell(container = container, settings = settings)
            } else {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            }
            val switchingLanguage by AppLocaleManager.switching.collectAsStateWithLifecycle()
            AnimatedVisibility(
                visible = switchingLanguage,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(360)),
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            }
        }
    }
}

private val AppSettings.glassActive: Boolean
    get() = liquidGlass && !performanceMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private fun MutableTransitionState<Boolean>.isFullyShown(): Boolean = currentState && targetState

@Composable
private fun AppShell(container: AppContainer, settings: AppSettings) {
    val context = LocalContext.current
    val playback = container.playback
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val state by playback.state.collectAsStateWithLifecycle()
    val favoriteIds by
        container.favorites.favoriteIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val isSupporter by
        container.accounts.isSupporter.collectAsStateWithLifecycle(initialValue = false)
    val playlists by
        container.playlists.playlists.collectAsStateWithLifecycle(
            initialValue = emptyList<Playlist>(),
        )
    val downloadedSets by
        container.downloadsStore.sets.collectAsStateWithLifecycle(
            initialValue = emptyList<DownloadedSet>(),
        )
    val activeDownloads by container.downloads.status.collectAsStateWithLifecycle()

    val downloadInfo =
        remember(downloadedSets, activeDownloads) {
            DownloadInfo(
                downloaded = downloadedSets.map { it.beatmap.id }.toSet(),
                outdated = downloadedSets.filter { it.outdated }.map { it.beatmap.id }.toSet(),
                active = activeDownloads,
            )
        }

    var tab by rememberSaveable { mutableStateOf(settings.startTab.toNavigationTab()) }
    val navCollapsed = remember { mutableStateOf(false) }
    val navHide = remember { Animatable(0f) }
    var navHeightPx by remember { mutableFloatStateOf(0f) }
    val navInteractive by remember { derivedStateOf { navHide.value < 0.9f } }
    LaunchedEffect(tab) { navCollapsed.value = false }
    LaunchedEffect(navCollapsed.value) {
        navHide.animateTo(
            if (navCollapsed.value) 1f else 0f,
            tween(280, easing = FastOutSlowInEasing),
        )
    }
    var searchFocusSignal by remember { mutableIntStateOf(0) }
    var lastSearchTap by remember { mutableLongStateOf(0L) }
    var lastMainTab by rememberSaveable { mutableStateOf(NavigationTab.HOME) }
    LaunchedEffect(tab) { if (tab != NavigationTab.SEARCH) lastMainTab = tab }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var newsOpen by rememberSaveable { mutableStateOf(false) }
    var personName by rememberSaveable { mutableStateOf<String?>(null) }
    var personKindKey by rememberSaveable { mutableStateOf(PersonKind.ARTIST.name) }
    var personOnTopOfPlayer by rememberSaveable { mutableStateOf(false) }
    var lastPersonName by remember { mutableStateOf("") }
    var lastPersonKind by remember { mutableStateOf(PersonKind.ARTIST) }
    LaunchedEffect(personName) {
        personName?.let {
            lastPersonName = it
            lastPersonKind = PersonKind.valueOf(personKindKey)
        }
    }
    val showOnboardingFirst = remember { !container.settings.onboardingCompleted }
    var onboardingOpen by rememberSaveable { mutableStateOf(showOnboardingFirst) }
    var allBeatmapsOpen by rememberSaveable { mutableStateOf(false) }
    var formgamepage by rememberSaveable { mutableStateOf(false) }
    var gameMapPickerViewModel by remember { mutableStateOf<GameViewModel?>(null) }
    var gamePlayActive by remember { mutableStateOf(false) }

    val settingsVisibility = remember {
        MutableTransitionState(settingsOpen)
    }
        .apply { targetState = settingsOpen }
    val allBeatmapsVisibility = remember {
        MutableTransitionState(allBeatmapsOpen)
    }
        .apply { targetState = allBeatmapsOpen }
    val statsVisibility = remember {
        MutableTransitionState(statsOpen)
    }
        .apply { targetState = statsOpen }
    val newsVisibility = remember {
        MutableTransitionState(newsOpen)
    }
        .apply { targetState = newsOpen }
    val playerVisibility = remember {
        MutableTransitionState(false)
    }
        .apply { targetState = playerOpen && state.current != null && !personOnTopOfPlayer }
    val playerProgress = remember { Animatable(0f) }
    val playerOvershoot = remember { Animatable(1f) }
    var miniBounds by remember { mutableStateOf<Rect?>(null) }
    var playerDragging by remember { mutableStateOf(false) }
    var playerWarm by remember { mutableStateOf(false) }
    var gestureSettled by remember { mutableStateOf(false) }
    val playerShown = playerOpen && state.current != null && !personOnTopOfPlayer
    val playerContainerVisible by
        remember { derivedStateOf { playerWarm || playerProgress.value > 0.001f } }
    LaunchedEffect(playerShown) {
        if (gestureSettled) {
            gestureSettled = false
            return@LaunchedEffect
        }
        if (playerDragging) return@LaunchedEffect
        if (playerShown) {
            playerWarm = true
            withFrameNanos {}
            withFrameNanos {}
        }
        launch {
            playerOvershoot.snapTo(if (playerShown) 1f else 0.96f)
            playerOvershoot.animateTo(
                1f,
                if (playerShown) {
                    keyframes {
                        durationMillis = 250
                        1f at 0
                        1.02f at 125
                        1f at 250
                    }
                } else {
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                },
            )
        }
        playerProgress.animateTo(
            if (playerShown) 1f else 0f,
            tween(PLAYER_SHEET_MS, easing = FastOutSlowInEasing),
        )
        if (!playerShown) playerWarm = false
    }
    val settleSheet: (Boolean, Float, Float) -> Unit = { open, velocity, range ->
        playerDragging = false
        gestureSettled = open != playerOpen
        personOnTopOfPlayer = false
        playerOpen = open
        scope.launch {
            if (!open) {
                launch {
                    playerOvershoot.snapTo(0.96f)
                    playerOvershoot.animateTo(
                        1f,
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessVeryLow),
                    )
                }
            }
            playerProgress.animateTo(
                if (open) 1f else 0f,
                spring(dampingRatio = if (open) 0.9f else 0.7f, stiffness = Spring.StiffnessLow),
                initialVelocity = -velocity / range,
            )
            if (!open) playerWarm = false
        }
    }
    val personVisibility = remember {
        MutableTransitionState(false)
    }
        .apply { targetState = personName != null && (!playerOpen || personOnTopOfPlayer) }
    val onboardingVisibility = remember {
        MutableTransitionState(onboardingOpen)
    }
        .apply { targetState = onboardingOpen }

    DisposableEffect(playback) {
        vn.kozu.game.mania.previewstage.audio.PreviewPlayer.onAudible = { playback.pause() }
        onDispose { vn.kozu.game.mania.previewstage.audio.PreviewPlayer.onAudible = null }
    }
    LaunchedEffect(state.isPlaying) {
        if (state.isPlaying) {
            vn.kozu.game.mania.previewstage.PreviewStageModule.peek()?.stopPreview()
        }
    }
    var menuTarget by remember { mutableStateOf<Beatmap?>(null) }
    var playlistTarget by remember { mutableStateOf<Beatmap?>(null) }
    var infoTarget by remember { mutableStateOf<Beatmap?>(null) }
    var isAppRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(settingsOpen, allBeatmapsOpen, statsOpen, newsOpen, personName, onboardingOpen) {
        if (
            settingsOpen ||
                allBeatmapsOpen ||
                statsOpen ||
                newsOpen ||
                personName != null ||
                onboardingOpen
        ) {
            menuTarget = null
            playlistTarget = null
            infoTarget = null
        }
    }

    val density = LocalDensity.current
    var chromeHeightPx by remember { mutableIntStateOf(0) }
    val bottomPadding = with(density) { chromeHeightPx.toDp() } + 16.dp

    var overlayMiniPx by remember { mutableIntStateOf(0) }
    val overlayScreenOpen = settingsOpen || allBeatmapsOpen || statsOpen || newsOpen
    val pageDepth by
        animateFloatAsState(
            targetValue =
                if (
                    settingsVisibility.targetState ||
                        allBeatmapsVisibility.targetState ||
                        statsVisibility.targetState ||
                        newsVisibility.targetState ||
                        personVisibility.targetState
                ) {
                    1f
                } else {
                    0f
                },
            animationSpec = tween(320),
            label = "pageDepth",
        )
    val mainPageVisible =
        !(settingsVisibility.isFullyShown() ||
            allBeatmapsVisibility.isFullyShown() ||
            statsVisibility.isFullyShown() ||
            newsVisibility.isFullyShown() ||
            playerVisibility.isFullyShown() ||
            personVisibility.isFullyShown() ||
            onboardingVisibility.currentState ||
            onboardingVisibility.targetState)
    val overlayMiniInset =
        if (state.current != null) with(density) { overlayMiniPx.toDp() } else 0.dp

    fun closeAllBeatmaps() {
        allBeatmapsOpen = false
        formgamepage = false
    }

    fun closePerson() {
        personName = null
        personOnTopOfPlayer = false
    }

    val homeList = rememberLazyListState()
    val exploreList = rememberLazyListState()
    val libraryList = rememberLazyListState()

    fun notify(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun refreshApp() {
        if (isAppRefreshing) return
        isAppRefreshing = true
        container.discover.refresh()
        scope.launch {
            try {
                coroutineScope {
                    val catalogUpdate = async {
                        container.discover.state.first { !it.isRefreshing }
                    }
                    val profileUpdate = async { container.accounts.refreshIfSignedIn(force = true) }
                    val libraryUpdate = async { container.sync.run() }
                    profileUpdate.await()
                    libraryUpdate.await()
                    catalogUpdate.await()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                notify(AppStrings.get(R.string.s_some_app_data_could_not_be_refreshed))
            } finally {
                isAppRefreshing = false
            }
        }
    }

    val latestSettings by rememberUpdatedState(settings)
    val actions =
        remember(playback, container) {
            object : TrackActions {
                override fun play(queue: List<Beatmap>, index: Int) {
                    playback.playQueue(queue, index)
                    if (latestSettings.autoOpenPlayer) {
                        personOnTopOfPlayer = false
                        playerOpen = true
                    }
                }

                override fun togglePlayPause() {
                    playback.togglePlayPause()
                }

                override fun pause() {
                    playback.pause()
                }

                override fun playShuffled(queue: List<Beatmap>) {
                    playback.playShuffled(queue)
                    if (latestSettings.autoOpenPlayer) {
                        personOnTopOfPlayer = false
                        playerOpen = true
                    }
                }

                override fun playShuffledWithOrder(queue: List<Beatmap>): List<Beatmap> {
                    val shuffled = playback.playShuffledWithOrder(queue)
                    if (latestSettings.autoOpenPlayer) {
                        personOnTopOfPlayer = false
                        playerOpen = true
                    }
                    return shuffled
                }

                override fun toggleFavorite(beatmap: Beatmap) {
                    scope.launch { container.favorites.toggle(beatmap) }
                }

                override fun openMenu(beatmap: Beatmap) {
                    menuTarget = beatmap
                }

                override fun openInfo(beatmap: Beatmap) {
                    infoTarget = beatmap
                }

                override fun download(beatmap: Beatmap, force: Boolean) {
                    container.downloads.enqueue(beatmap, force)
                }

                override fun downloadAll(beatmaps: List<Beatmap>) {
                    container.downloads.enqueueAll(beatmaps)
                    if (beatmaps.isNotEmpty())
                        notify(AppStrings.get(R.string.s_downloading_songs, beatmaps.size))
                }

                override fun removeDownload(id: Long) {
                    scope.launch { container.downloads.delete(id) }
                }
            }
        }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, container) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                NewsReadState.initialize(context)
                scope.launch {
                    runCatching { container.news.load() }
                        .onSuccess { page -> NewsReadState.updateLatest(context, page.posts) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playback) { playback.messages.collect { notify(it) } }
    LaunchedEffect(container) { container.downloads.events.collect { notify(it) } }
    LaunchedEffect(container) { container.lazerImporter.events.collect { notify(it) } }
    LaunchedEffect(container) { container.accounts.events.collect { notify(it) } }
    LaunchedEffect(container) {
        container.settings.settings
            .map { it.autoSyncLibrary }
            .distinctUntilChanged()
            .collect { enabled -> if (enabled) container.sync.runIfStale() }
    }
    LaunchedEffect(container) { container.accounts.refreshIfSignedIn() }
    LaunchedEffect(container) {
        container.settings.settings
            .map { it.autoUpdateCheck }
            .distinctUntilChanged()
            .collect {
                val result = runCatching {
                    container.updates.checkIfDue(container.settings)
                }
                    .getOrNull()
                if (result is UpdateResult.Available)
                    notify(AppStrings.get(R.string.s_kozu_is_available, result.version))
            }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.current != null) {
        if (
            state.current != null &&
                !askedNotifications &&
                Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotifications = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val metered by rememberIsMetered()
    val backgroundResolver =
        remember<suspend (Long, Boolean) -> java.io.File?>(container) {
            { id, allowRemote -> container.streams.resolveBackground(id, allowRemote) }
        }
    val glassEnabled = settings.glassActive
    val secureView = LocalView.current
    LaunchedEffect(settings.disableScreenshot) {
        val window = secureView.context.hostActivity()?.window
        if (settings.disableScreenshot) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    val glassStyle =
        remember(
            settings.glassBlur,
            settings.glassLens,
            settings.glassTint,
            settings.glassVibrancy,
            settings.glassDispersion,
            settings.glassNav,
            settings.glassMini,
            settings.glassPopups,
        ) {
            GlassStyle(
                blur = settings.glassBlur,
                lens = settings.glassLens,
                tint = settings.glassTint,
                vibrancy = settings.glassVibrancy,
                dispersion = settings.glassDispersion,
                nav = settings.glassNav,
                mini = settings.glassMini,
                popups = settings.glassPopups,
            )
        }
    val glassBackdrop = rememberLayerBackdrop()
    val backdropArt =
        if (glassEnabled && !settings.performanceMode) rememberBackdropArt(state.current) else null
    val tonalGlow = rememberTonalGlow(backdropArt)
    val surfaceBackdrop =
        rememberLayerBackdrop(onDraw = remember(tonalGlow) { { tonalGlow.drawSurface(this) } })

    CompositionLocalProvider(
        LocalBackgroundResolver provides backgroundResolver,
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        LocalAppSettings provides settings,
        LocalMetered provides metered,
        LocalPerformanceMode provides settings.performanceMode,
        LocalMotionBlurIntensity provides
            if (settings.performanceMode) 0f else settings.motionBlur.intensity,
        LocalGlassBackdrop provides glassBackdrop.takeIf { glassEnabled },
        LocalGlassSurfaceBackdrop provides surfaceBackdrop.takeIf { glassEnabled },
        LocalGlassStyle provides glassStyle,
        LocalBackdropArt provides backdropArt,
        LocalTrackActions provides actions,
        LocalNavCollapse provides navCollapsed,
        LocalNowPlaying provides NowPlayingInfo(state.current?.id, state.isPlaying),
        LocalFavoriteIds provides favoriteIds,
        LocalIsSupporter provides isSupporter,
        LocalDownloads provides downloadInfo,
    ) {
        Box(Modifier.fillMaxSize().tonalBackdrop()) {
            if (mainPageVisible) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val depth = 1f - 0.05f * pageDepth
                            scaleX = depth
                            scaleY = depth
                            alpha = 1f - 0.3f * pageDepth
                        }
                        .then(
                            if (glassEnabled) Modifier.tonalBackdrop().layerBackdrop(glassBackdrop)
                            else Modifier,
                        ),
                ) {
                    TabHost(selected = tab) { current ->
                        when (current) {
                            NavigationTab.HOME -> {
                                HomeScreen(
                                    listState = homeList,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = { settingsOpen = true },
                                    onOpenExplore = { tab = NavigationTab.EXPLORE },
                                    onOpenLibrary = { tab = NavigationTab.LIBRARY },
                                    onOpenStats = { statsOpen = true },
                                    onOpenNews = { newsOpen = true },
                                    onRefresh = ::refreshApp,
                                    isAppRefreshing = isAppRefreshing,
                                )
                            }

                            NavigationTab.EXPLORE -> {
                                ExploreScreen(
                                    listState = exploreList,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = { settingsOpen = true },
                                    onOpenNews = { newsOpen = true },
                                    onOpenLibrary = { tab = NavigationTab.LIBRARY },
                                    onOpenSearch = { tab = NavigationTab.SEARCH },
                                    onOpenAllBeatmaps = {
                                        formgamepage = false
                                        allBeatmapsOpen = true
                                    },
                                    onRefresh = ::refreshApp,
                                    isAppRefreshing = isAppRefreshing,
                                )
                            }

                            NavigationTab.LIBRARY -> {
                                LibraryScreen(
                                    listState = libraryList,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = { settingsOpen = true },
                                    onOpenNews = { newsOpen = true },
                                    onSyncError = ::notify,
                                )
                            }

                            NavigationTab.SEARCH -> {
                                SearchScreen(
                                    focusSignal = searchFocusSignal,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = { settingsOpen = true },
                                    onRefresh = ::refreshApp,
                                    isAppRefreshing = isAppRefreshing,
                                )
                            }

                            NavigationTab.GAME -> {
                                GameScreen(
                                    isSelected = tab == NavigationTab.GAME,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = { settingsOpen = true },
                                    onOpenNews = { newsOpen = true },
                                    onGameplayChanged = { active ->
                                        if (active != gamePlayActive) {
                                            gamePlayActive = active
                                            if (active) playback.pause()
                                        }
                                    },
                                    onOpenAllBeatmapsFromPreview = { gameViewModel ->
                                        gameMapPickerViewModel = gameViewModel
                                        formgamepage = true
                                        allBeatmapsOpen = true
                                    },
                                )
                            }
                        }
                    }
                }

                if (!gamePlayActive) {
                    Column(
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .then(
                                    if (glassEnabled) {
                                        Modifier
                                    } else {
                                        Modifier.background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.3f to
                                                    MaterialTheme.colorScheme.surface.copy(
                                                        alpha = 0.92f,
                                                    ),
                                                0.5f to MaterialTheme.colorScheme.surface,
                                            ),
                                        )
                                    },
                                )
                                .onSizeChanged { chromeHeightPx = it.height },
                    ) {
                        AnimatedVisibility(
                            visible = state.current != null,
                            enter = slideInVertically(Motion.spatial()) { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            state.current?.let { beatmap ->
                                val dragRange =
                                    with(density) {
                                        (LocalConfiguration.current.screenHeightDp.dp.toPx() -
                                                (miniBounds?.height ?: 0f))
                                            .coerceAtLeast(1f)
                                    }
                                Box(
                                    Modifier.graphicsLayer {
                                            alpha = 1f - (playerProgress.value * 4f).coerceAtMost(1f)
                                            translationY = navHeightPx * navHide.value
                                        }
                                        .onGloballyPositioned { miniBounds = it.boundsInRoot() }
                                        .sheetDrag(
                                            key = beatmap.id,
                                            range = dragRange,
                                            progress = playerProgress,
                                            scope = scope,
                                            onDragging = {
                                                playerDragging = it
                                                if (it) playerWarm = true
                                            },
                                            onSettle = settleSheet,
                                        ),
                                ) {
                                    GlassScope(settings.glassMini) {
                                        MiniPlayer(
                                            beatmap = beatmap,
                                            isPlaying = state.isPlaying,
                                            position = playback.position,
                                            duration = playback.duration,
                                            onOpen = {
                                                personOnTopOfPlayer = false
                                                playerOpen = true
                                            },
                                            onPlayPause = playback::togglePlayPause,
                                            onPrevious = playback::previous,
                                            onNext = playback::next,
                                            onDismiss = playback::clearQueue,
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            Modifier.onSizeChanged { navHeightPx = it.height.toFloat() }
                                .graphicsLayer {
                                    val hide = navHide.value
                                    alpha = 1f - hide
                                    scaleX = 1f - 0.12f * hide
                                    scaleY = 1f - 0.55f * hide
                                    translationY = size.height * 0.2f * hide
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                }
                                .pointerInput(navInteractive) {
                                    if (!navInteractive) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Initial)
                                                    .changes
                                                    .forEach { it.consume() }
                                            }
                                        }
                                    }
                                },
                        ) {
                        GlassScope(settings.glassNav) {
                            FloatingNavBar(
                                selected = tab,
                                style = settings.navigationStyle,
                                compact = settings.compactNavigation,
                                cornerRadius = settings.navCornerRadius,
                                onSelect = { target ->
                                    if (
                                        target == NavigationTab.SEARCH &&
                                            latestSettings.doubleTapSearch
                                    ) {
                                        val now = SystemClock.elapsedRealtime()
                                        if (now - lastSearchTap <= 380L) searchFocusSignal++
                                        lastSearchTap = now
                                    }
                                    tab = target
                                },
                            )
                        }
                        }
                    }
                }

                if (tab == NavigationTab.SEARCH) {
                    BackHandler { tab = lastMainTab }
                }
            }

            CompositionLocalProvider(
                LocalOverlayBottomInset provides overlayMiniInset,
                LocalReplayOnboarding provides
                    {
                        settingsOpen = false
                        onboardingOpen = true
                    },
            ) {
                AnimatedVisibility(
                    visibleState = settingsVisibility,
                    enter =
                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } +
                            fadeIn(tween(180)),
                    exit =
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 6 } +
                            fadeOut(tween(150)),
                ) {
                    SettingsScreen(onBack = { settingsOpen = false })
                }

                AnimatedVisibility(
                    visibleState = allBeatmapsVisibility,
                    enter = Transitions.pageEnter,
                    exit = Transitions.pageExit,
                ) {
                    AllBeatmapsScreen(
                        onBack = ::closeAllBeatmaps,
                        onRetry = ::refreshApp,
                        isAppRefreshing = isAppRefreshing,
                        formgamepage = formgamepage,
                        gameViewModel = if (formgamepage) gameMapPickerViewModel else null,
                        onPlayGameMap = { beatmapSetId ->
                            gameMapPickerViewModel?.requestOpenMap(beatmapSetId)
                            closeAllBeatmaps()
                        },
                    )
                }

                AnimatedVisibility(
                    visibleState = statsVisibility,
                    enter = Transitions.pageEnter,
                    exit = Transitions.pageExit,
                ) {
                    val settingsViewModel: vn.kozu.ui.settings.SettingsViewModel =
                        androidx.lifecycle.viewmodel.compose.viewModel(
                            factory = vn.kozu.ui.settings.SettingsViewModel.Factory,
                        )
                    Box(
                        Modifier.fillMaxSize().tonalBackdrop().pointerInput(Unit) {
                            detectTapGestures {}
                        },
                    ) {
                        vn.kozu.ui.settings.StatsPage(settingsViewModel) { statsOpen = false }
                    }
                }

                AnimatedVisibility(
                    visibleState = newsVisibility,
                    enter = Transitions.pageEnter,
                    exit = Transitions.pageExit,
                ) {
                    vn.kozu.ui.news.NewsScreen(onBack = { newsOpen = false }, container = container)
                }
            }
            if (allBeatmapsOpen && !settingsOpen && !statsOpen) BackHandler { closeAllBeatmaps() }
            if (statsOpen && !settingsOpen) BackHandler { statsOpen = false }

            AnimatedVisibility(
                visibleState = playerVisibility,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
            ) {}
            if (playerContainerVisible) {
                state.current?.let { beatmap ->
                    val expandedDragRange =
                        with(density) {
                            (LocalConfiguration.current.screenHeightDp.dp.toPx() -
                                    (miniBounds?.height ?: 0f))
                                .coerceAtLeast(1f)
                        }
                    PlayerContainer(
                        progress = { playerProgress.value },
                        overshoot = { playerOvershoot.value },
                        miniBounds = miniBounds,
                        miniCorner = settings.appearance.miniCorner.dp,
                        dragModifier =
                            Modifier.sheetDrag(
                                key = beatmap.id,
                                range = expandedDragRange,
                                progress = playerProgress,
                                scope = scope,
                                onDragging = { playerDragging = it },
                                onSettle = settleSheet,
                            ),
                    ) {
                        PlayerScreen(
                        beatmap = beatmap,
                        state = state,
                        position = playback.position,
                        duration = playback.duration,
                        isFavorite = beatmap.id in favoriteIds,
                        onClose = { playerOpen = false },
                        onPlayPause = playback::togglePlayPause,
                        onPrevious = playback::previous,
                        onNext = playback::next,
                        onSeek = playback::seekTo,
                        onToggleAutoplay = {
                            scope.launch { container.settings.setAutoplay(!settings.autoplay) }
                        },
                        onShuffle = playback::toggleShuffle,
                        onRepeat = playback::cycleRepeat,
                        onFavorite = { actions.toggleFavorite(beatmap) },
                        onMore = { menuTarget = beatmap },
                        onArtistClick = { artist ->
                            if (artist.isNotBlank()) {
                                personKindKey = PersonKind.ARTIST.name
                                personOnTopOfPlayer = true
                                personName = artist
                            }
                        },
                        onMapperClick = { mapper ->
                            if (mapper.isNotBlank()) {
                                personKindKey = PersonKind.MAPPER.name
                                personOnTopOfPlayer = true
                                personName = mapper
                            }
                        },
                        onSkipToQueueItem = playback::skipToQueueItem,
                        onRemoveFromQueue = playback::removeFromQueue,
                        audioInfo = playback.audioInfo,
                        sleepTimer = playback.sleepTimer,
                        onSetSleepTimer = playback::setSleepTimer,
                        onSleepAtEndOfTrack = playback::sleepAtEndOfTrack,
                        onCancelSleepTimer = playback::cancelSleepTimer,
                        onClearQueue = playback::clearQueue,
                        onMoveQueueItem = playback::moveQueueItem,
                        onSaveAsPlaylist = { tracks ->
                            val unique = tracks.distinctBy { it.id }
                            if (unique.isNotEmpty()) {
                                scope.launch {
                                    val id =
                                        container.playlists.create(
                                            AppStrings.get(R.string.s_queue_tracks, unique.size),
                                        )
                                    unique.forEach { container.playlists.addTrack(id, it) }
                                    snackbar.showSnackbar(
                                        context.getString(R.string.saved_playlist, unique.size),
                                    )
                                }
                            }
                        },
                    )
                    }
                }
            }
            if (playerOpen && !personOnTopOfPlayer) BackHandler { playerOpen = false }

            AnimatedVisibility(
                visibleState = personVisibility,
                enter = Transitions.pageEnter,
                exit = Transitions.pageExit,
            ) {
                CompositionLocalProvider(LocalOverlayBottomInset provides overlayMiniInset) {
                    PersonScreen(
                        kind =
                            personName?.let { PersonKind.valueOf(personKindKey) } ?: lastPersonKind,
                        name = personName ?: lastPersonName,
                        onBack = ::closePerson,
                    )
                }
            }
            if (personName != null && (!playerOpen || personOnTopOfPlayer))
                BackHandler { closePerson() }

            AnimatedVisibility(
                visible =
                    state.current != null &&
                        ((personName != null && (!playerOpen || personOnTopOfPlayer)) ||
                            (overlayScreenOpen && !playerOpen)),
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(160)) + slideInVertically(Motion.spatial()) { it / 2 },
                exit = fadeOut(tween(120)) + slideOutVertically { it / 2 },
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.3f to MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    0.5f to MaterialTheme.colorScheme.surface,
                                ),
                            )
                            .navigationBarsPadding(),
                ) {
                    Spacer(Modifier.height(20.dp))
                    Box(Modifier.onSizeChanged { overlayMiniPx = it.height }) {
                        state.current?.let { beatmap ->
                            GlassScope(settings.glassMini) {
                                MiniPlayer(
                                    beatmap = beatmap,
                                    isPlaying = state.isPlaying,
                                    position = playback.position,
                                    duration = playback.duration,
                                    onOpen = {
                                        personOnTopOfPlayer = false
                                        playerOpen = true
                                    },
                                    onPlayPause = playback::togglePlayPause,
                                    onPrevious = playback::previous,
                                    onNext = playback::next,
                                    onDismiss = playback::clearQueue,
                                )
                            }
                        }
                    }
                }
            }

            val overlayOpen = settingsOpen || playerOpen || allBeatmapsOpen || statsOpen || newsOpen
            SnackbarHost(
                hostState = snackbar,
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .then(
                            if (overlayOpen) {
                                Modifier.navigationBarsPadding()
                                    .padding(
                                        bottom = 16.dp + if (playerOpen) 0.dp else overlayMiniInset,
                                    )
                            } else {
                                Modifier.padding(bottom = bottomPadding)
                            },
                        ),
            )

            AnimatedVisibility(
                visibleState = onboardingVisibility,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(260)),
            ) {
                OnboardingScreen(
                    container = container,
                    onFinish = {
                        container.settings.onboardingCompleted = true
                        onboardingOpen = false
                    },
                )
            }
        }

        menuTarget?.let { beatmap ->
            TrackMenuSheet(
                beatmap = beatmap,
                isFavorite = beatmap.id in favoriteIds,
                isDownloaded = beatmap.id in downloadInfo.downloaded,
                isOutdated = beatmap.id in downloadInfo.outdated,
                onDismiss = { menuTarget = null },
                onPlayNext = {
                    playback.playNext(beatmap)
                    menuTarget = null
                    notify(AppStrings.get(R.string.will_play_next))
                },
                onAddToQueue = {
                    playback.addToQueue(beatmap)
                    menuTarget = null
                    notify(AppStrings.get(R.string.added_to_queue))
                },
                onToggleFavorite = {
                    actions.toggleFavorite(beatmap)
                    menuTarget = null
                },
                onAddToPlaylist = {
                    playlistTarget = beatmap
                    menuTarget = null
                },
                onDownload = {
                    actions.download(beatmap, beatmap.id in downloadInfo.outdated)
                    menuTarget = null
                    notify(AppStrings.get(R.string.s_downloading, beatmap.title))
                },
                onRemoveDownload = {
                    actions.removeDownload(beatmap.id)
                    menuTarget = null
                    notify(AppStrings.get(R.string.removed_offline_copy))
                },
                onInfo = {
                    infoTarget = beatmap
                    menuTarget = null
                },
                onOpenInOsu = {
                    if (!beatmap.isLocal)
                        context.startActivity(Intent(Intent.ACTION_VIEW, beatmap.webUrl.toUri()))
                    menuTarget = null
                },
                onRemoveLocal = {
                    scope.launch { container.localMusic.remove(setOf(beatmap.id)) }
                    menuTarget = null
                },
                onShare = {
                    val send =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                listOfNotNull(
                                        "${beatmap.title} — ${beatmap.artist}",
                                        beatmap.webUrl.takeUnless { beatmap.isLocal },
                                    )
                                    .joinToString("\n"),
                            )
                        }
                    context.startActivity(Intent.createChooser(send, null))
                    menuTarget = null
                },
            )
        }

        playlistTarget?.let { beatmap ->
            PlaylistPickerSheet(
                beatmap = beatmap,
                playlists = playlists,
                onDismiss = { playlistTarget = null },
                onPick = { playlist ->
                    scope.launch { container.playlists.addTrack(playlist.id, beatmap) }
                    playlistTarget = null
                    notify(AppStrings.get(R.string.s_added_to, playlist.name))
                },
                onCreate = { name ->
                    scope.launch { container.playlists.create(name, beatmap) }
                    playlistTarget = null
                    notify(AppStrings.get(R.string.s_added_to_2, name))
                },
            )
        }

        infoTarget?.let { beatmap ->
            BeatmapInfoSheet(
                beatmap = beatmap,
                loadInfo = container.catalog::setInfo,
                onDismiss = { infoTarget = null },
            )
        }
    }
}

private fun StartTab.toNavigationTab(): NavigationTab =
    when (this) {
        StartTab.HOME -> NavigationTab.HOME
        StartTab.EXPLORE -> NavigationTab.EXPLORE
        StartTab.LIBRARY -> NavigationTab.LIBRARY
        StartTab.GAME -> NavigationTab.GAME
    }

@Composable
private fun TabHost(selected: NavigationTab, content: @Composable (NavigationTab) -> Unit) {
    AnimatedContent(
        targetState = selected,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            Transitions.axis(forward = targetState.ordinal > initialState.ordinal)
        },
        label = "appTabs",
    ) { tab ->
        content(tab)
    }
}

private const val PLAYER_SHEET_MS = 255

private fun Modifier.sheetDrag(
    key: Any?,
    range: Float,
    progress: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    onDragging: (Boolean) -> Unit,
    onSettle: (Boolean, Float, Float) -> Unit,
): Modifier =
    pointerInput(key, range) {
        val tracker = VelocityTracker()
        val settle = { velocity: Float ->
            val open =
                when {
                    velocity < -150f -> true
                    velocity > 150f -> false
                    else -> progress.value > 0.5f
                }
            onSettle(open, velocity, range)
        }
        detectVerticalDragGestures(
            onDragStart = {
                tracker.resetTracking()
                onDragging(true)
                scope.launch { progress.stop() }
            },
            onVerticalDrag = { change, dy ->
                tracker.addPosition(change.uptimeMillis, change.position)
                if (dy < 0f || progress.value > 0f) {
                    change.consume()
                    scope.launch {
                        progress.snapTo((progress.value - dy / range).coerceIn(0f, 1f))
                    }
                }
            },
            onDragEnd = { settle(tracker.calculateVelocity().y) },
            onDragCancel = { settle(0f) },
        )
    }

@Composable
private fun PlayerContainer(
    progress: () -> Float,
    overshoot: () -> Float,
    miniBounds: Rect?,
    miniCorner: Dp,
    dragModifier: Modifier,
    content: @Composable () -> Unit,
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth
        val fullH = constraints.maxHeight
        val density = LocalDensity.current
        val bounds = miniBounds ?: Rect(0f, fullH.toFloat() - 1f, fullW.toFloat(), fullH.toFloat())
        val startCorner = with(density) { miniCorner.coerceAtLeast(24.dp).toPx() }
        val offsetY = with(density) { 24.dp.toPx() }
        Box(
            Modifier.layout { measurable, _ ->
                    val p = progress()
                    val width = (bounds.width + (fullW - bounds.width) * p).roundToInt().coerceAtLeast(1)
                    val height =
                        (bounds.height + (fullH - bounds.height) * p).roundToInt().coerceAtLeast(1)
                    val x = (bounds.left * (1f - p)).roundToInt()
                    val y = (bounds.top * (1f - p)).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(fullW, fullH) { placeable.place(x, y) }
                }
                .graphicsLayer {
                    val p = progress()
                    shape = RoundedCornerShape(startCorner * (1f - p))
                    clip = true
                    scaleY = overshoot()
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(container)
                .then(dragModifier),
        ) {
            Box(
                Modifier.requiredSize(
                        with(density) { fullW.toDp() },
                        with(density) { fullH.toDp() },
                    )
                    .graphicsLayer {
                        val alpha = ((progress() - 0.25f).coerceIn(0f, 0.75f)) / 0.75f
                        this.alpha = alpha
                        translationY = offsetY * (1f - alpha)
                    },
            ) {
                content()
            }
        }
    }
}
