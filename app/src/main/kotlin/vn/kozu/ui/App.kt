package vn.kozu.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import kotlinx.coroutines.CoroutineScope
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
import vn.kozu.ui.components.BackdropArtLayer
import vn.kozu.ui.components.BeatmapInfoSheet
import vn.kozu.ui.components.CARD_ART_SIZE
import vn.kozu.ui.components.DownloadInfo
import vn.kozu.ui.components.GlassChrome
import vn.kozu.ui.components.GlassStyle
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalBackgroundResolver
import vn.kozu.ui.components.LocalChromeBackdrop
import vn.kozu.ui.components.LocalDownloads
import vn.kozu.ui.components.LocalFavoriteIds
import vn.kozu.ui.components.LocalGlassBackdrop
import vn.kozu.ui.components.LocalGlassRich
import vn.kozu.ui.components.LocalGlassStyle
import vn.kozu.ui.components.LocalGlassSurfaceBackdrop
import vn.kozu.ui.components.LocalHeaderProfile
import vn.kozu.ui.components.LocalIsSupporter
import vn.kozu.ui.components.LocalMetered
import vn.kozu.ui.components.LocalMotionBlurIntensity
import vn.kozu.ui.components.LocalNavCollapse
import vn.kozu.ui.components.LocalNowPlaying
import vn.kozu.ui.components.LocalOpenAccount
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.NowPlayingInfo
import vn.kozu.ui.components.PAGE_ART_BLUR
import vn.kozu.ui.components.PAGE_ART_SIZE
import vn.kozu.ui.components.PlaylistPickerSheet
import vn.kozu.ui.components.TrackActions
import vn.kozu.ui.components.TrackMenuSheet
import vn.kozu.ui.components.cardArtBlur
import vn.kozu.ui.components.glassSaturation
import vn.kozu.ui.components.rememberBackdropArt
import vn.kozu.ui.components.rememberIsMetered
import vn.kozu.ui.components.rememberTonalGlow
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.ui.explore.AllBeatmapsScreen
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
import vn.kozu.ui.settings.SettingsPage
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
    ProvideAppLocale {
        AppContent()
        CrashReportPrompt()
    }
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
        glassTint = settings.glassTint,
        animateColors = true,
        appStyle = settings.appStyle,
        appFont = settings.appFont,
        customFontStamp = settings.customFontStamp,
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
    val headerProfile by container.accounts.profile.collectAsStateWithLifecycle(initialValue = null)
    val navHide = remember { Animatable(0f) }
    var navHeightPx by remember { mutableFloatStateOf(0f) }
    val navInteractive by remember { derivedStateOf { navHide.value < 0.9f } }
    LaunchedEffect(tab) { navCollapsed.value = false }
    val chromeScroll =
        remember(navCollapsed) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < -6f) {
                        if (!navCollapsed.value) navCollapsed.value = true
                    } else if (available.y > 6f) {
                        if (navCollapsed.value) navCollapsed.value = false
                    }
                    return Offset.Zero
                }
            }
        }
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
    var settingsStartPage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    val openSettings: () -> Unit = {
        settingsStartPage = SettingsPage.ROOT
        settingsOpen = true
    }
    val openAccount: () -> Unit = {
        settingsStartPage = SettingsPage.ACCOUNT
        settingsOpen = true
    }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var newsOpen by rememberSaveable { mutableStateOf(false) }
    var rankPicksOpen by rememberSaveable { mutableStateOf(false) }
    var rankPicks by remember { mutableStateOf<List<Beatmap>>(emptyList()) }
    var rankTarget by remember { mutableStateOf(0.0) }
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
    val rankPicksVisibility = remember {
        MutableTransitionState(rankPicksOpen)
    }
        .apply { targetState = rankPicksOpen }
    val playerVisibility = remember {
        MutableTransitionState(false)
    }
        .apply { targetState = playerOpen && state.current != null && !personOnTopOfPlayer }
    val playerProgress = remember { Animatable(0f) }
    var miniBounds by remember { mutableStateOf<Rect?>(null) }
    var playerDragging by remember { mutableStateOf(false) }
    var playerWarm by remember { mutableStateOf(false) }
    var gestureSettled by remember { mutableStateOf(false) }
    val playerShown = playerOpen && state.current != null && !personOnTopOfPlayer
    val playerContainerVisible by remember {
        derivedStateOf { playerWarm || playerProgress.value > 0.001f }
    }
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
        playerProgress.animateTo(if (playerShown) 1f else 0f, PlayerSheetSoftSpec)
        if (!playerShown) playerWarm = false
    }
    val settleSheet: (Boolean, Float, Float) -> Unit = { open, velocity, range ->
        playerDragging = false
        gestureSettled = open != playerOpen
        personOnTopOfPlayer = false
        playerOpen = open
        scope.launch {
            playerProgress.animateTo(
                if (open) 1f else 0f,
                PlayerSheetSpec,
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

    LaunchedEffect(
        settingsOpen,
        allBeatmapsOpen,
        statsOpen,
        newsOpen,
        rankPicksOpen,
        personName,
        onboardingOpen,
    ) {
        if (
            settingsOpen ||
                allBeatmapsOpen ||
                statsOpen ||
                newsOpen ||
                rankPicksOpen ||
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
    val overlayScreenOpen =
        settingsOpen || allBeatmapsOpen || statsOpen || newsOpen || rankPicksOpen
    val pageDepth by
        animateFloatAsState(
            targetValue =
                if (
                    settingsVisibility.targetState ||
                        allBeatmapsVisibility.targetState ||
                        statsVisibility.targetState ||
                        newsVisibility.targetState ||
                        rankPicksVisibility.targetState ||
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
            rankPicksVisibility.isFullyShown() ||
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
    val libraryList = rememberLazyListState()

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
                    val _ = libraryUpdate.await()
                    val _ = catalogUpdate.await()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {} finally {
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
                container.discover.refreshIfStale()
                scope.launch {
                    runCatching { container.news.load() }
                        .onSuccess { page -> NewsReadState.updateLatest(context, page.posts) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(container) {
        val _ = runCatching { container.sync.run() }
    }
    LaunchedEffect(container) { container.accounts.refreshIfSignedIn() }
    LaunchedEffect(container) {
        container.settings.settings
            .map { it.autoUpdateCheck }
            .distinctUntilChanged()
            .collect {
                val _ = runCatching { container.updates.checkIfDue(container.settings) }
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
            settings.glassNav,
            settings.glassMini,
            settings.glassPopups,
            settings.glassApp,
        ) {
            GlassStyle(
                blur = settings.glassBlur,
                lens = settings.glassLens,
                tint = settings.glassTint,
                vibrancy = settings.glassVibrancy,
                nav = settings.glassNav,
                mini = settings.glassMini,
                popups = settings.glassPopups,
                app = settings.glassApp,
            )
        }
    val glassBackdrop = rememberLayerBackdrop()
    val playerBackdrop = rememberLayerBackdrop()
    val overlayBackdrop = rememberLayerBackdrop()
    val artSource = state.current.takeUnless { settings.performanceMode }
    val backdropArt = rememberBackdropArt(artSource, PAGE_ART_SIZE, PAGE_ART_BLUR)
    val cardArt =
        rememberBackdropArt(
            artSource.takeIf { glassEnabled },
            CARD_ART_SIZE,
            cardArtBlur(settings.glassBlur),
        )
    val tonalGlow = rememberTonalGlow(cardArt, glassSaturation(settings.glassVibrancy))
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
        LocalGlassBackdrop provides glassBackdrop.takeIf { glassEnabled && settings.glassApp },
        LocalGlassRich provides (glassEnabled && settings.glassApp),
        LocalChromeBackdrop provides
            when {
                playerShown -> playerBackdrop
                settingsOpen || allBeatmapsOpen || statsOpen || newsOpen || rankPicksOpen ->
                    overlayBackdrop
                else -> glassBackdrop
            }.takeIf { glassEnabled },
        LocalGlassSurfaceBackdrop provides surfaceBackdrop.takeIf { glassEnabled },
        LocalGlassStyle provides glassStyle,
        LocalTrackActions provides actions,
        LocalNavCollapse provides navCollapsed,
        LocalHeaderProfile provides headerProfile,
        LocalOpenAccount provides openAccount,
        LocalNowPlaying provides NowPlayingInfo(state.current?.id, state.isPlaying),
        LocalFavoriteIds provides favoriteIds,
        LocalIsSupporter provides isSupporter,
        LocalDownloads provides downloadInfo,
    ) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).tonalBackdrop(),
        ) {
            if (glassEnabled) {
                Box(Modifier.fillMaxSize().layerBackdrop(surfaceBackdrop))
            }
            if (mainPageVisible) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val depth = 1f - 0.05f * pageDepth
                            scaleX = depth
                            scaleY = depth
                            alpha = 1f - 0.3f * pageDepth
                        }
                        .nestedScroll(chromeScroll)
                        .then(
                            if (glassEnabled) Modifier.tonalBackdrop().layerBackdrop(glassBackdrop)
                            else Modifier,
                        ),
                ) {
                    BackdropArtLayer(backdropArt)
                    TabHost(selected = tab) { current ->
                        when (current) {
                            NavigationTab.HOME -> {
                                HomeScreen(
                                    listState = homeList,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = openSettings,
                                    onOpenAllBeatmaps = {
                                        formgamepage = false
                                        allBeatmapsOpen = true
                                    },
                                    onOpenLibrary = { tab = NavigationTab.LIBRARY },
                                    onOpenStats = { statsOpen = true },
                                    onOpenNews = { newsOpen = true },
                                    onOpenRankPicks = { list, target ->
                                        rankPicks = list
                                        rankTarget = target
                                        rankPicksOpen = true
                                    },
                                    onRefresh = ::refreshApp,
                                    isAppRefreshing = isAppRefreshing,
                                )
                            }

                            NavigationTab.LIBRARY -> {
                                LibraryScreen(
                                    listState = libraryList,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = openSettings,
                                    onOpenNews = { newsOpen = true },
                                    onSyncError = { message ->
                                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                    },
                                )
                            }

                            NavigationTab.SEARCH -> {
                                SearchScreen(
                                    focusSignal = searchFocusSignal,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = openSettings,
                                    onOpenNews = { newsOpen = true },
                                    onRefresh = ::refreshApp,
                                    isAppRefreshing = isAppRefreshing,
                                )
                            }

                            NavigationTab.GAME -> {
                                GameScreen(
                                    isSelected = tab == NavigationTab.GAME,
                                    bottomPadding = bottomPadding,
                                    onOpenSettings = openSettings,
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
                            Modifier.align(Alignment.BottomCenter).onSizeChanged {
                                chromeHeightPx = it.height
                            },
                    ) {
                        AnimatedVisibility(
                            visible = state.current != null && !allBeatmapsVisibility.targetState,
                            enter = slideInVertically(Motion.spatial()) { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            state.current?.let { beatmap ->
                                val dragRange = (miniBounds?.top ?: 1f).coerceAtLeast(1f)
                                Box(
                                    Modifier.onGloballyPositioned { miniBounds = it.boundsInRoot() }
                                        .graphicsLayer {
                                            alpha =
                                                1f - (playerProgress.value * 4f).coerceAtMost(1f)
                                            translationY = navHeightPx * navHide.value
                                        }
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
                                    GlassChrome(settings.glassMini) {
                                        MiniPlayer(
                                            beatmap = beatmap,
                                            isPlaying = state.isPlaying,
                                            isBuffering = state.isBuffering,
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
                            GlassChrome(settings.glassNav) {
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
                Box(
                    Modifier.fillMaxSize()
                        .drawWithContent {
                            if (!personVisibility.isFullyShown()) drawContent()
                        }
                        .then(
                            if (glassEnabled) Modifier.layerBackdrop(overlayBackdrop) else Modifier,
                        ),
                ) {
                    AnimatedVisibility(
                        visibleState = allBeatmapsVisibility,
                        enter = Transitions.pageEnter,
                        exit = Transitions.pageExit,
                    ) {
                        OpaquePage(backdropArt.takeIf { glassEnabled }) {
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
                        OpaquePage(backdropArt.takeIf { glassEnabled }) {
                            Box(
                                Modifier.fillMaxSize().tonalBackdrop().pointerInput(Unit) {
                                    detectTapGestures {}
                                },
                            ) {
                                vn.kozu.ui.settings.StatsPage(settingsViewModel) {
                                    statsOpen = false
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visibleState = newsVisibility,
                        enter = Transitions.pageEnter,
                        exit = Transitions.pageExit,
                    ) {
                        OpaquePage(backdropArt.takeIf { glassEnabled }) {
                            vn.kozu.ui.news.NewsScreen(
                                onBack = { newsOpen = false },
                                container = container,
                            )
                        }
                    }

                    AnimatedVisibility(
                        visibleState = rankPicksVisibility,
                        enter = Transitions.pageEnter,
                        exit = Transitions.pageExit,
                    ) {
                        OpaquePage(backdropArt.takeIf { glassEnabled }) {
                            val discover by container.discover.state.collectAsStateWithLifecycle()
                            vn.kozu.ui.home.RankPicksScreen(
                                picks = discover.recommended.ifEmpty { rankPicks },
                                onRefresh = {
                                    container.discover.refresh()
                                    val _ = container.discover.state.first { !it.isRefreshing }
                                },
                                targetStars = rankTarget,
                                onBack = { rankPicksOpen = false },
                            )
                        }
                    }

                    AnimatedVisibility(
                        visibleState = settingsVisibility,
                        enter =
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                                it / 6
                            } + fadeIn(tween(180)),
                        exit =
                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) {
                                it / 6
                            } + fadeOut(tween(150)),
                    ) {
                        OpaquePage(backdropArt.takeIf { glassEnabled }) {
                            SettingsScreen(
                                onBack = {
                                    settingsOpen = false
                                },
                                initialPage = settingsStartPage,
                            )
                        }
                    }
                }
            }
            if (allBeatmapsOpen && !settingsOpen && !statsOpen) BackHandler { closeAllBeatmaps() }
            if (statsOpen && !settingsOpen) BackHandler { statsOpen = false }
            if (rankPicksOpen && !settingsOpen) BackHandler { rankPicksOpen = false }

            AnimatedVisibility(
                visibleState = playerVisibility,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
            ) {}
            if (playerContainerVisible) {
                state.current?.let { beatmap ->
                    val expandedDragRange = (miniBounds?.top ?: 1f).coerceAtLeast(1f)
                    PlayerContainer(
                        progress = { playerProgress.value },
                        miniBounds = miniBounds,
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
                        Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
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
                                    scope.launch {
                                        container.settings.setAutoplay(!settings.autoplay)
                                    }
                                },
                                autoplayMix = playback.autoplayMix,
                                autoplayLoading = playback.autoplayLoading,
                                onAutoplayMix = playback::setAutoplayMix,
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
                                                    AppStrings.get(
                                                        R.string.queue_tracks,
                                                        unique.size,
                                                    ),
                                                )
                                            unique.forEach { container.playlists.addTrack(id, it) }
                                        }
                                    }
                                },
                            )
                        }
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
                    OpaquePage(backdropArt.takeIf { glassEnabled }) {
                        PersonScreen(
                            kind =
                                personName?.let { PersonKind.valueOf(personKindKey) }
                                    ?: lastPersonKind,
                            name = personName ?: lastPersonName,
                            onBack = ::closePerson,
                        )
                    }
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
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                ) {
                    Spacer(Modifier.height(20.dp))
                    Box(
                        Modifier.onSizeChanged { overlayMiniPx = it.height }
                            .onGloballyPositioned {
                                if (!playerShown) miniBounds = it.boundsInRoot()
                            },
                    ) {
                        state.current?.let { beatmap ->
                            GlassChrome(settings.glassMini) {
                                MiniPlayer(
                                    beatmap = beatmap,
                                    isPlaying = state.isPlaying,
                                    isBuffering = state.isBuffering,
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
                },
                onAddToQueue = {
                    playback.addToQueue(beatmap)
                    menuTarget = null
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
                },
                onRemoveDownload = {
                    actions.removeDownload(beatmap.id)
                    menuTarget = null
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
                },
                onCreate = { name ->
                    scope.launch { container.playlists.create(name, beatmap) }
                    playlistTarget = null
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

private val PlayerSheetSpec =
    spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
private val PlayerSheetSoftSpec =
    spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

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
private fun OpaquePage(art: Painter?, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        BackdropArtLayer(art)
        content()
    }
}

@Composable
private fun PlayerContainer(
    progress: () -> Float,
    miniBounds: Rect?,
    dragModifier: Modifier,
    content: @Composable () -> Unit,
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullH = constraints.maxHeight.toFloat()
        val restingTop = (miniBounds?.top ?: (fullH - 1f)).coerceIn(0f, fullH)
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val p = progress().coerceIn(0f, 1f)
                    translationY = restingTop * (1f - p)
                    val radius = if (p >= 1f) 0f else 16.dp.toPx()
                    shape =
                        RoundedCornerShape(
                            topStart = CornerSize(radius),
                            topEnd = CornerSize(radius),
                            bottomEnd = CornerSize(0f),
                            bottomStart = CornerSize(0f),
                        )
                    clip = true
                }
                .drawBehind {
                    drawRect(container.copy(alpha = container.alpha * progress().coerceIn(0f, 1f)))
                }
                .then(dragModifier),
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = ((progress() - 0.25f) * 4f).coerceIn(0f, 1f)
                },
            ) {
                content()
            }
        }
    }
}