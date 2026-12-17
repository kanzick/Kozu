package vn.kozu.ui.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import vn.kozu.R
import vn.kozu.data.repository.BeatmapRepository
import vn.kozu.data.repository.CatalogSource
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.BeatmapDifficultyInfo
import vn.kozu.domain.model.BeatmapSetInfo
import vn.kozu.game.ui.game.GameMapDownloadState
import vn.kozu.game.ui.game.GameViewModel
import vn.kozu.ui.components.CenteredHeader
import vn.kozu.ui.components.DifficultyStrip
import vn.kozu.ui.components.EmptyState
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.Loading
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalDownloads
import vn.kozu.ui.components.LocalFavoriteIds
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.RefreshIndicator
import vn.kozu.ui.components.StatusBadge
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.formatStarRating
import vn.kozu.ui.components.osuDifficultyColor
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.components.softTopEdge
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.util.AppStrings
import vn.kozu.util.formatTime

private const val BEATMAPS_PER_PAGE = 30

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AllBeatmapsScreen(
    onBack: () -> Unit,
    onRetry: () -> Unit,
    isAppRefreshing: Boolean,
    modifier: Modifier = Modifier,
    viewModel: BrowseViewModel = viewModel(factory = BrowseViewModel.Factory),
    formgamepage: Boolean = false,
    gameViewModel: GameViewModel? = null,
    onPlayGameMap: (Long) -> Unit = {},
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val actions = LocalTrackActions.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val gameDownloadsFlow =
        remember(gameViewModel) {
            gameViewModel?.downloads ?: MutableStateFlow(emptyMap<Long, GameMapDownloadState>())
        }
    val gameLocalMapIdsFlow =
        remember(gameViewModel) {
            gameViewModel?.localMapIds ?: MutableStateFlow(emptySet<Long>())
        }
    val gamePreviewErrorFlow: StateFlow<String?> =
        remember(gameViewModel) {
            gameViewModel?.previewError ?: MutableStateFlow(null)
        }
    val gameDownloads by gameDownloadsFlow.collectAsStateWithLifecycle()
    val gameLocalMapIds by gameLocalMapIdsFlow.collectAsStateWithLifecycle()
    val gamePreviewError by gamePreviewErrorFlow.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var currentPage by rememberSaveable { mutableIntStateOf(0) }
    var gameCatalogError by remember(gameViewModel) { mutableStateOf<String?>(null) }
    val refreshing = ui.isRefreshing || isAppRefreshing

    val listBottom =
        if (WindowInsets.isImeVisible) 16.dp else 12.dp + LocalOverlayBottomInset.current
    val pageStart = currentPage * BEATMAPS_PER_PAGE
    val pageItems =
        ui.items.drop((pageStart - ui.baseOffset).coerceAtLeast(0)).take(BEATMAPS_PER_PAGE)
    val loadedEnd = ui.baseOffset + ui.items.size
    val loadedPages = ((loadedEnd + BEATMAPS_PER_PAGE - 1) / BEATMAPS_PER_PAGE).coerceAtLeast(1)

    val reachableTotal =
        ui.total?.let {
            if (ui.source == CatalogSource.PUBLIC_MIRROR)
                minOf(it, BeatmapRepository.MIRROR_RESULT_WINDOW)
            else it
        }
    val estimatedPages = reachableTotal?.let {
        ((it + BEATMAPS_PER_PAGE - 1) / BEATMAPS_PER_PAGE).coerceAtLeast(1)
    }
    val pageCount =
        when {
            ui.hasMore && ui.source == CatalogSource.PUBLIC_MIRROR && estimatedPages != null ->
                maxOf(estimatedPages, loadedPages)
            ui.hasMore -> maxOf(loadedPages + 1, estimatedPages ?: 0)
            else -> loadedPages
        }

    LaunchedEffect(viewModel, formgamepage) { viewModel.onEnter(formgamepage) }
    DisposableEffect(formgamepage, gameViewModel) {
        onDispose {
            if (formgamepage) gameViewModel?.stopSearchPreview()
        }
    }
    LaunchedEffect(gameViewModel, formgamepage) {
        if (formgamepage && gameViewModel == null) {
            gameCatalogError = AppStrings.get(R.string.s_game_session_is_unavailable_return_to)
        } else if (formgamepage && gameViewModel != null) {
            gameCatalogError = null
            try {
                gameViewModel.ensureCatalogLoaded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                gameCatalogError =
                    e.message ?: AppStrings.get(R.string.s_could_not_load_local_mania_maps)
            }
        }
    }
    LaunchedEffect(ui.filters) {
        currentPage = 0
        listState.scrollToItem(0)
    }
    LaunchedEffect(currentPage) { listState.scrollToItem(0) }
    LaunchedEffect(
        currentPage,
        ui.items.size,
        ui.baseOffset,
        ui.hasMore,
        ui.isLoadingMore,
        ui.loadMoreError,
        ui.source,
    ) {
        val start = currentPage * BEATMAPS_PER_PAGE
        val requiredEnd = start + BEATMAPS_PER_PAGE
        val loadedEndNow = ui.baseOffset + ui.items.size
        val outsideWindow = start < ui.baseOffset || start > loadedEndNow + BEATMAPS_PER_PAGE * 2
        when {
            outsideWindow && ui.source == CatalogSource.PUBLIC_MIRROR && !ui.isLoadingMore -> {
                viewModel.jumpToIndex(start)
            }

            loadedEndNow < requiredEnd &&
                ui.hasMore &&
                !ui.isLoadingMore &&
                ui.loadMoreError == null -> {
                viewModel.loadMore()
            }

            loadedEndNow < requiredEnd &&
                !ui.hasMore &&
                !ui.isLoadingMore &&
                currentPage > 0 &&
                ui.items.isNotEmpty() -> {
                currentPage = ((loadedEndNow - 1).coerceAtLeast(0) / BEATMAPS_PER_PAGE)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().tonalBackdrop().imePadding().navigationBarsPadding(),
    ) {
        CenteredHeader(
            title = AppStrings.get(R.string.all_beatmaps),
            leading = {
                HeaderAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    onClick = onBack,
                    startPadding = 0.dp,
                )
            },
            trailing = {
                FilterAction(
                    active = ui.filters.hasActiveFilters,
                    onClick = {
                        keyboard?.hide()
                        focus.clearFocus()
                        showFilters = true
                    },
                )
            },
        )

        BrowseSearchField(
            query = ui.filters.query,
            onQueryChange = viewModel::onQueryChange,
            onSearch = {
                viewModel.submitQuery()
                keyboard?.hide()
                focus.clearFocus()
            },
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        vn.kozu.ui.components.SearchSyntaxChips(ui.filters.query)
        if (ui.filters.hasActiveFilters) {
            Spacer(Modifier.height(4.dp))
            ActiveFilterChips(
                filters = ui.filters.activeFilters,
                onRemove = { filter -> viewModel.updateFilters(filter.clear) },
                onReset = viewModel::resetFilters,
            )
        }
        BrowseSourceNote(ui, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        Spacer(Modifier.height(4.dp))

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!isAppRefreshing && !ui.isRefreshing) {
                    currentPage = 0
                    viewModel.refresh()
                    onRetry()
                }
            },
            state = pullState,
            modifier = Modifier.weight(1f),
            indicator = {
                RefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().softTopEdge(listState).scrollMotionBlur(),
                contentPadding =
                    PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 4.dp,
                        bottom = listBottom + 18.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (formgamepage) {
                    gameCatalogError?.let { message ->
                        item(key = "game-catalog-error") {
                            Text(
                                stringResource(R.string.local_mania_load_failed, message),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    gamePreviewError?.let { message ->
                        item(key = "game-preview-error") {
                            Text(
                                message,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                when {
                    ui.isLoading && ui.items.isEmpty() -> {
                        item(key = "browse-loading") {
                            Loading()
                        }
                    }

                    ui.error != null && ui.items.isEmpty() -> {
                        item(key = "browse-error") {
                            EmptyState(
                                icon = Icons.Rounded.CloudOff,
                                title = AppStrings.get(R.string.catalog_unavailable),
                                message =
                                    ui.error.orEmpty() +
                                        "\n" +
                                        AppStrings.get(R.string.pull_to_retry),
                            )
                        }
                    }

                    ui.items.isEmpty() -> {
                        item(key = "browse-empty") {
                            EmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = AppStrings.get(R.string.no_beatmaps_found),
                                message = AppStrings.get(R.string.try_another_search_or_filter),
                                action =
                                    if (ui.filters.hasActiveFilters) {
                                        {
                                            TextButton(onClick = viewModel::resetFilters) {
                                                Text(stringResource(R.string.reset_filters))
                                            }
                                        }
                                    } else {
                                        null
                                    },
                            )
                        }
                    }

                    else -> {
                        if (ui.error != null) {
                            item(key = "browse-refresh-error") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                ) {
                                    Row(
                                        modifier =
                                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = ui.error.orEmpty(),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }
                        }
                        itemsIndexed(
                            items = pageItems,
                            key = { _, beatmap -> "browse-${beatmap.id}" },
                        ) { index, beatmap ->
                            BrowseRow(
                                beatmap = beatmap,
                                index = index,
                                count = pageItems.size,
                                onPlay = { actions.play(ui.items, pageStart + index) },
                                loadInfo = viewModel::loadBeatmapInfo,
                                formgamepage = formgamepage,
                                isGameMapAdded = beatmap.id in gameLocalMapIds,
                                gameDownload = gameDownloads[beatmap.id],
                                onPreview = {
                                    if (formgamepage) gameViewModel?.playSearchPreview(beatmap.id)
                                },
                                onGameDownload = {
                                    if (gameViewModel == null) {
                                        gameCatalogError =
                                            AppStrings.get(
                                                R.string.s_game_session_is_unavailable_return_to,
                                            )
                                    } else {
                                        gameViewModel.download(beatmap)
                                    }
                                },
                                onPlayGameMap = onPlayGameMap,
                            )
                        }
                        item(key = "browse-pagination") {
                            BrowsePagination(
                                currentPage = currentPage,
                                pageCount = pageCount,
                                hasMore = ui.hasMore,
                                loadingMore = ui.isLoadingMore,
                                loadMoreError = ui.loadMoreError,
                                onSelect = { page -> currentPage = page },
                                onRetry = viewModel::loadMore,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        BrowseFilterSheet(
            initial = ui.filters,
            isLoggedIn = ui.isLoggedIn,
            modeLocked = formgamepage,
            onDismiss = { showFilters = false },
            onApply = {
                currentPage = 0
                viewModel.applyFilters(it)
                showFilters = false
            },
        )
    }
}

@Composable
private fun BrowseRow(
    beatmap: Beatmap,
    index: Int,
    count: Int,
    onPlay: () -> Unit,
    loadInfo: suspend (Long) -> BeatmapSetInfo?,
    formgamepage: Boolean,
    isGameMapAdded: Boolean,
    gameDownload: GameMapDownloadState?,
    onPreview: () -> Unit,
    onGameDownload: () -> Unit,
    onPlayGameMap: (Long) -> Unit,
) {
    val actions = LocalTrackActions.current
    val downloads = LocalDownloads.current
    val favorites = LocalFavoriteIds.current
    val showMapper = LocalAppSettings.current.showMapper
    var expanded by rememberSaveable(beatmap.id) { mutableStateOf(false) }
    var attempt by remember(beatmap.id) { mutableIntStateOf(0) }
    var difficultyInfo by remember(beatmap.id) { mutableStateOf<BeatmapSetInfo?>(null) }
    var loadingDifficulties by remember(beatmap.id) { mutableStateOf(false) }
    var difficultyError by remember(beatmap.id) { mutableStateOf<String?>(null) }
    val difficultyStars =
        remember(beatmap.difficultyStars, difficultyInfo) {
            beatmap.difficultyStars.ifEmpty {
                difficultyInfo?.difficulties.orEmpty().map { it.stars }.filter { it > 0.0 }.sorted()
            }
        }
    val isDownloaded = beatmap.id in downloads.downloaded
    val isOutdated = beatmap.id in downloads.outdated
    val isDownloading = beatmap.id in downloads.active

    LaunchedEffect(beatmap.id, expanded, attempt) {
        if ((expanded || beatmap.difficultyStars.isEmpty()) && difficultyInfo == null) {
            loadingDifficulties = true
            difficultyError = null
            try {
                difficultyInfo = loadInfo(beatmap.id)
                if (difficultyInfo == null)
                    difficultyError = AppStrings.get(R.string.s_could_not_load_difficulty_details)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                difficultyError =
                    e.message ?: AppStrings.get(R.string.s_could_not_load_difficulty_details)
            } finally {
                loadingDifficulties = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackRow(
                beatmap = beatmap,
                shape = segmentedShape(index, count, large = 22.dp),
                modifier = Modifier.weight(1f),
                onClick = {
                    expanded = !expanded
                    onPreview()
                },
                subtitleSuffix =
                    if (showMapper && beatmap.mapper.isNotBlank()) {
                        " · " + AppStrings.get(R.string.mapped_by, beatmap.mapper)
                    } else {
                        null
                    },
                compact = false,
                showDownloadBadge = false,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { actions.toggleFavorite(beatmap) }) {
                            Icon(
                                imageVector =
                                    if (beatmap.id in favorites) Icons.Rounded.Favorite
                                    else Icons.Rounded.FavoriteBorder,
                                contentDescription =
                                    if (beatmap.id in favorites)
                                        AppStrings.get(R.string.s_remove_from_liked)
                                    else AppStrings.get(R.string.s_add_to_liked),
                                tint =
                                    if (beatmap.id in favorites) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                        IconButton(onClick = { actions.openMenu(beatmap) }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (formgamepage) {
                            BrowseDownloadButton(
                                formgamepage = true,
                                isDownloaded = isDownloaded,
                                isOutdated = isOutdated,
                                isDownloading = isDownloading,
                                gameDownload = gameDownload,
                                isGameMapAdded = isGameMapAdded,
                                onDownload = onGameDownload,
                                onPlayGameMap = { onPlayGameMap(beatmap.id) },
                            )
                        }
                    }
                },
                details = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (beatmap.status.isNotBlank()) StatusBadge(beatmap.status)
                            DifficultyStrip(difficultyStars, beatmap.modes.minOrNull() ?: 0)
                            Spacer(Modifier.weight(1f))
                        }
                        if (formgamepage) {
                            gameDownload?.error?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            gameDownload?.ratingWarning?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            DifficultyExpansion(
                info = difficultyInfo,
                loading = loadingDifficulties,
                error = difficultyError,
                onRetry = { attempt += 1 },
                onPlay = if (formgamepage) null else onPlay,
                onDownload =
                    if (formgamepage || (isDownloaded && !isOutdated) || isDownloading) null
                    else ({ actions.download(beatmap, force = isOutdated) }),
            )
        }
    }
}

@Composable
private fun BrowseDownloadButton(
    formgamepage: Boolean,
    isDownloaded: Boolean,
    isOutdated: Boolean,
    isDownloading: Boolean,
    gameDownload: GameMapDownloadState?,
    isGameMapAdded: Boolean,
    onDownload: () -> Unit,
    onPlayGameMap: () -> Unit,
) {
    val gameDownloadInProgress =
        formgamepage && gameDownload != null && gameDownload.error == null && !isGameMapAdded
    val downloading = isDownloading || gameDownloadInProgress
    val enabled =
        when {
            formgamepage -> !isGameMapAdded && !gameDownloadInProgress
            else -> !isDownloading && (!isDownloaded || isOutdated)
        }

    IconButton(
        onClick = if (formgamepage && isGameMapAdded) onPlayGameMap else onDownload,
        enabled = if (formgamepage && isGameMapAdded) true else enabled,
    ) {
        when {
            downloading -> {
                val progress = if (formgamepage) gameDownload?.progress else null
                if (progress == null || progress < 0f) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(12.dp).size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.padding(12.dp).size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            formgamepage && isGameMapAdded -> {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = AppStrings.get(R.string.s_go_to_map),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            !formgamepage && isDownloaded && !isOutdated -> {
                Icon(
                    Icons.Rounded.DownloadDone,
                    contentDescription = AppStrings.get(R.string.s_downloaded),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            else -> {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription =
                        when {
                            formgamepage && gameDownload?.error != null ->
                                AppStrings.get(R.string.s_retry_map_download)
                            formgamepage -> AppStrings.get(R.string.s_download_and_import_mania_map)
                            isOutdated -> AppStrings.get(R.string.update_offline_copy)
                            else -> AppStrings.get(R.string.download_for_offline)
                        },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DifficultyExpansion(
    info: BeatmapSetInfo?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onPlay: (() -> Unit)?,
    onDownload: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onPlay != null || onDownload != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onPlay != null) {
                        FilledTonalButton(onClick = onPlay) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.play))
                        }
                    }
                    if (onDownload != null) {
                        OutlinedButton(onClick = onDownload) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.download))
                        }
                    }
                }
            }
            Text(
                text =
                    if (info == null) AppStrings.get(R.string.s_difficulties_2)
                    else AppStrings.get(R.string.s_difficulties_3, info.difficulties.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            when {
                loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                    )
                }

                error != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = error,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                    }
                }

                info?.difficulties.isNullOrEmpty() -> {
                    Text(
                        stringResource(R.string.no_difficulty_details),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        info.difficulties.forEach { difficulty ->
                            DifficultyDetail(difficulty)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DifficultyDetail(difficulty: BeatmapDifficultyInfo) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = difficulty.version,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        if (difficulty.lengthSeconds > 0) {
                            formatTime(difficulty.lengthSeconds * 1000L)
                        } else {
                            "—"
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text =
                        "CS ${compact(difficulty.circleSize)} · AR ${compact(difficulty.approachRate)} · " +
                            "OD ${compact(difficulty.overallDifficulty)} · HP ${compact(difficulty.hpDrain)}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "★ ${formatStarRating(difficulty.stars)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = osuDifficultyColor(difficulty.stars),
                )
            }
        }
    }
}

@Composable
private fun BrowsePagination(
    currentPage: Int,
    pageCount: Int,
    hasMore: Boolean,
    loadingMore: Boolean,
    loadMoreError: String?,
    onSelect: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    val pages = visiblePages(currentPage + 1, pageCount).map { it?.minus(1) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (loadingMore) {
            Loading()
        } else if (loadMoreError != null) {
            Text(
                loadMoreError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        } else if (!hasMore && currentPage + 1 >= pageCount) {
            Text(
                stringResource(R.string.end_of_results),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pageCount > 1 || currentPage > 0 || hasMore) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = { onSelect(currentPage - 1) },
                    enabled = currentPage > 0 && !loadingMore,
                    modifier = Modifier.width(44.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("‹")
                }
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        pages.forEach { page ->
                            if (page == null) {
                                Text(
                                    "…",
                                    modifier = Modifier.padding(horizontal = 3.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Surface(
                                    onClick = { onSelect(page) },
                                    enabled = page != currentPage && !loadingMore,
                                    shape = CircleShape,
                                    color =
                                        if (page == currentPage)
                                            MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor =
                                        if (page == currentPage)
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                ) {
                                    Text(
                                        text = (page + 1).toString(),
                                        modifier =
                                            Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { onSelect(currentPage + 1) },
                    enabled = hasMore && !loadingMore,
                    modifier = Modifier.width(44.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("›")
                }
            }
        }
        if (pageCount > 1) {
            Text(
                stringResource(R.string.page, currentPage + 1),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun visiblePages(
    current: Int,
    total: Int,
): List<Int?> {
    if (total <= 7) return (1..total).map { it }
    val pages = linkedSetOf<Int?>()
    pages.add(1)
    val start = (current - 1).coerceAtLeast(2)
    val end = (current + 1).coerceAtMost(total - 1)
    if (start > 2) pages.add(null)
    (start..end).forEach { pages.add(it) }
    if (end < total - 1) pages.add(null)
    pages.add(total)
    return pages.toList()
}

private fun compact(value: Double): String =
    String.format(Locale.US, "%.1f", value).removeSuffix(".0")
