package vn.kozu.ui.person

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.kozu.R
import vn.kozu.domain.model.BrowseFilters
import vn.kozu.domain.model.BrowseStatus
import vn.kozu.ui.components.CenteredHeader
import vn.kozu.ui.components.EmptyState
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.KozuLoading
import vn.kozu.ui.components.KozuRefreshBox
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.softTopEdge
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.ui.explore.ActiveFilterChips
import vn.kozu.ui.explore.BrowseFilterSheet
import vn.kozu.ui.explore.FilterAction
import vn.kozu.util.AppStrings

@Composable
fun PersonScreen(
    kind: PersonKind,
    name: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: PersonViewModel =
        viewModel(key = "person:${kind.name}:$name", factory = PersonViewModel.factory(kind, name))
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val actions = LocalTrackActions.current
    val listState = rememberLazyListState()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val activeFilters = ui.filters.activeFilters(BrowseStatus.ANY)

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, ui.items.size, ui.hasMore) {
        if (nearEnd && ui.hasMore && !ui.isLoadingMore) viewModel.loadMore()
    }
    LaunchedEffect(ui.filters) { listState.scrollToItem(0) }

    Column(
        modifier =
            modifier.fillMaxSize().tonalBackdrop().pointerInput(Unit) { detectTapGestures {} },
    ) {
        CenteredHeader(
            title = stringResource(kind.titleRes),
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
                    active = ui.filters.hasActiveFilters(BrowseStatus.ANY),
                    onClick = { showFilters = true },
                )
            },
        )

        if (activeFilters.isNotEmpty()) {
            ActiveFilterChips(
                filters = activeFilters,
                onRemove = { viewModel.applyFilters(it.clear(ui.filters)) },
                onReset = viewModel::resetFilters,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        KozuRefreshBox(
            isRefreshing = ui.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                ui.isLoading -> {
                    KozuLoading()
                }

                ui.items.isEmpty() -> {
                    EmptyState(
                        icon =
                            if (ui.error == null) Icons.Rounded.Search else Icons.Rounded.CloudOff,
                        title =
                            if (ui.error == null) AppStrings.get(R.string.no_beatmaps_found)
                            else AppStrings.get(R.string.catalog_unavailable),
                        message =
                            ui.error
                                ?: AppStrings.get(
                                    R.string.s_nothing_in_the_catalog_is_credited_to,
                                    name,
                                ),
                        action =
                            if (ui.error == null) {
                                null
                            } else {
                                ({
                                    TextButton(onClick = viewModel::retry) {
                                        Text(stringResource(R.string.retry))
                                    }
                                })
                            },
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier =
                            Modifier.fillMaxSize().navigationBarsPadding().softTopEdge(listState),
                        contentPadding =
                            androidx.compose.foundation.layout.PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                bottom =
                                    28.dp + vn.kozu.ui.components.LocalOverlayBottomInset.current,
                            ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "hero") {
                            Column(Modifier.padding(top = 4.dp, bottom = 12.dp)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.displaySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text =
                                        AppStrings.plural(
                                            R.plurals.beatmap_count_text,
                                            ui.items.size,
                                            "${ui.items.size}${if (ui.hasMore) "+" else ""}",
                                        ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (!ui.exact) {
                                    Text(
                                        text = stringResource(R.string.closest_results),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { actions.play(ui.items, 0) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.play_all))
                                    }
                                    FilledTonalButton(
                                        onClick = { actions.playShuffled(ui.items) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.shuffle))
                                    }
                                }
                            }
                        }
                        itemsIndexed(ui.items, key = { _, beatmap -> beatmap.id }) { index, beatmap
                            ->
                            TrackRow(
                                beatmap = beatmap,
                                onClick = { actions.play(ui.items, index) },
                            )
                        }
                        if (ui.isLoadingMore) item(key = "more") { KozuLoading() }
                    }
                }
            }
        }
    }

    if (showFilters) {
        BrowseFilterSheet(
            initial = ui.filters,
            isLoggedIn = ui.isLoggedIn,
            resetDefaults =
                BrowseFilters(
                    query = name,
                    status = BrowseStatus.ANY,
                    explicit = ui.filters.explicit,
                ),
            onDismiss = { showFilters = false },
            onApply = {
                viewModel.applyFilters(it)
                showFilters = false
            },
        )
    }
}
