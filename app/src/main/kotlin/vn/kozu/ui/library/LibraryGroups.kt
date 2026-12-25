package vn.kozu.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.LocalAppSettings
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.playbackIconVector
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.theme.Cookies

private fun groupIcon(tab: LibraryTab): ImageVector =
    when (tab) {
        LibraryTab.ARTISTS -> Icons.Rounded.Person
        LibraryTab.MAPPERS -> Icons.Rounded.Draw
        else -> Icons.Rounded.Album
    }

private fun groupArtShape(tab: LibraryTab): Shape =
    when (tab) {
        LibraryTab.ARTISTS,
        LibraryTab.MAPPERS -> CircleShape
        else -> RoundedCornerShape(18.dp)
    }

@Composable
internal fun GroupPane(
    groups: List<LibraryGroup>,
    tab: LibraryTab,
    grid: Boolean,
    compactRows: Boolean,
    bottomPadding: Dp,
    onOpen: (String) -> Unit,
) {
    if (groups.isEmpty()) {
        RefreshableEmptyState(
            icon = groupIcon(tab),
            title = stringResource(R.string.library_group_empty_title),
            message = stringResource(R.string.library_group_empty),
            shape = Cookies.Soft9,
            modifier = Modifier.padding(top = 32.dp),
        )
        return
    }
    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (compactRows) 132.dp else 150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(groups, key = { it.key }) { group ->
                GroupTile(group, tab, onClick = { onOpen(group.key) })
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(groups, key = { _, group -> group.key }) { index, group ->
                GroupRow(
                    group = group,
                    tab = tab,
                    shape = segmentedShape(index, groups.size, large = 22.dp),
                    compact = compactRows,
                    onClick = { onOpen(group.key) },
                )
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: LibraryGroup,
    tab: LibraryTab,
    shape: Shape,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val artSize = if (compact) 44.dp else 56.dp
    Surface(
        modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.975f, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier =
                Modifier.padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeatmapArt(
                beatmap = group.tracks.first(),
                modifier = Modifier.size(artSize),
                shape = groupArtShape(tab),
                followGlobalShape = false,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.library_group_songs, group.tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupTile(group: LibraryGroup, tab: LibraryTab, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.96f, onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BeatmapArt(
                beatmap = group.tracks.first(),
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                shape = if (tab == LibraryTab.ALBUMS) RoundedCornerShape(20.dp) else CircleShape,
                large = true,
                followGlobalShape = false,
            )
            Spacer(Modifier.size(10.dp))
            Text(
                text = group.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.library_group_songs, group.tracks.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun GroupDetail(
    group: LibraryGroup,
    tab: LibraryTab,
    compactRows: Boolean,
    bottomPadding: Dp,
    onBack: () -> Unit,
) {
    val actions = LocalTrackActions.current
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(48.dp).bounceClick(onClick = onBack),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            BeatmapArt(
                beatmap = group.tracks.first(),
                modifier = Modifier.size(52.dp).clip(groupArtShape(tab)),
                shape = groupArtShape(tab),
                followGlobalShape = false,
            )
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.library_group_songs, group.tracks.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillButton(
                icon = playbackIconVector(LocalAppSettings.current.playbackIcon, false),
                label = stringResource(R.string.library_group_play),
                onClick = { actions.play(group.tracks, 0) },
            )
            PillButton(
                icon = Icons.Rounded.Shuffle,
                label = stringResource(R.string.shuffle),
                onClick = { actions.playShuffled(group.tracks) },
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            PillButton(
                icon = Icons.Rounded.Download,
                label = stringResource(R.string.offline),
                onClick = { actions.downloadAll(group.tracks) },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(group.tracks, key = { _, beatmap -> beatmap.id }) { index, beatmap ->
                TrackRow(
                    beatmap = beatmap,
                    shape = segmentedShape(index, group.tracks.size, large = 22.dp),
                    compact = compactRows,
                    onClick = { actions.play(group.tracks, index) },
                )
            }
        }
    }
}
