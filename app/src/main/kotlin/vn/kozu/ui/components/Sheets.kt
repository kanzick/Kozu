@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.data.localmusic.isLocalAudio
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.Playlist
import vn.kozu.domain.model.isLocal

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SheetTrackHeader(beatmap: Beatmap) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BeatmapArt(beatmap, Modifier.size(56.dp), shape = RoundedCornerShape(18.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                beatmap.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                beatmap.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private class MenuEntry(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val active: Boolean = false,
)

@Composable
private fun MenuIcon(icon: ImageVector, size: Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    if (isGlassActive()) {
        Icon(icon, contentDescription = null, modifier = modifier.size(size))
    } else {
        Surface(
            modifier = modifier.size(size + 16.dp),
            shape = CircleShape,
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(size))
            }
        }
    }
}

@Composable
private fun MenuHeader(beatmap: Beatmap) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BeatmapArt(beatmap, Modifier.size(68.dp), shape = RoundedCornerShape(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.now_playing),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                beatmap.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                beatmap.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MenuPill(
    entry: MenuEntry,
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    wide: Boolean = false,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .bounceClick(pressedScale = 0.97f, onClick = entry.onClick),
        shape = RoundedCornerShape(corner),
        color = sheetCardColor(),
        border = sheetCardBorder(),
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = if (wide) 20.dp else 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuIcon(entry.icon, 24.dp)
            Spacer(Modifier.width(if (wide) 16.dp else 10.dp))
            Text(
                entry.label,
                style =
                    if (wide) MaterialTheme.typography.bodyLarge
                    else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MenuGroup(entries: List<MenuEntry>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = sheetCardColor(),
        border = sheetCardBorder(),
    ) {
        Column {
            entries.forEachIndexed { index, entry ->
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable(onClick = entry.onClick)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MenuIcon(entry.icon, 24.dp)
                    Spacer(Modifier.width(18.dp))
                    Text(entry.label, style = MaterialTheme.typography.titleMedium)
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 62.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuTile(entry: MenuEntry, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier =
            modifier.heightIn(min = 96.dp).bounceClick(pressedScale = 0.95f, onClick = entry.onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (entry.active) colors.primaryContainer else sheetCardColor(),
        contentColor = if (entry.active) colors.onPrimaryContainer else colors.onSurface,
        border = sheetCardBorder(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MenuIcon(entry.icon, 26.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                entry.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMenuSheet(
    beatmap: Beatmap,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isOutdated: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onInfo: () -> Unit,
    onOpenInOsu: () -> Unit,
    onShare: () -> Unit,
    onRemoveLocal: (() -> Unit)? = null,
) {
    val offlineEntries = buildList {
        if (isDownloaded) {
            if (isOutdated) {
                add(
                    MenuEntry(
                        Icons.Rounded.Update,
                        stringResource(R.string.update_offline_copy),
                        onDownload,
                    ),
                )
            }
            add(
                MenuEntry(
                    Icons.Rounded.Delete,
                    stringResource(R.string.remove_download),
                    onRemoveDownload,
                ),
            )
        } else if (!beatmap.isLocal) {
            add(
                MenuEntry(
                    Icons.Rounded.Download,
                    stringResource(R.string.download_for_offline),
                    onDownload,
                ),
            )
        }
        if (beatmap.isLocalAudio && onRemoveLocal != null) {
            add(
                MenuEntry(
                    Icons.Rounded.Delete,
                    stringResource(R.string.local_remove_from_library),
                    onRemoveLocal,
                ),
            )
        }
    }
    val tiles = buildList {
        add(
            MenuEntry(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(
                    if (isFavorite) R.string.remove_from_liked_songs else R.string.add_to_liked_songs,
                ),
                onToggleFavorite,
                active = isFavorite,
            ),
        )
        add(MenuEntry(Icons.Rounded.Share, stringResource(R.string.share), onShare))
        if (!beatmap.isLocal) {
            add(MenuEntry(Icons.Rounded.Info, stringResource(R.string.beatmap_info), onInfo))
            add(
                MenuEntry(
                    Icons.Rounded.Language,
                    stringResource(R.string.open_on_osu),
                    onOpenInOsu,
                ),
            )
        }
    }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState = rememberSheetState(),
        containerColor = sheetBaseColor(),
    ) {
      GlassArtScope(beatmap) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .sheetContentMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MenuHeader(beatmap)
            MenuPill(
                MenuEntry(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    stringResource(R.string.play_next),
                    onPlayNext,
                ),
                corner = 28.dp,
                wide = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MenuPill(
                    MenuEntry(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        stringResource(R.string.add_to_queue),
                        onAddToQueue,
                    ),
                    Modifier.weight(1f),
                )
                MenuPill(
                    MenuEntry(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        stringResource(R.string.add_to_playlist),
                        onAddToPlaylist,
                    ),
                    Modifier.weight(1f),
                )
            }
            if (offlineEntries.isNotEmpty()) MenuGroup(offlineEntries)
            tiles.chunked(3).forEach { rowTiles ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowTiles.forEach { MenuTile(it, Modifier.weight(1f)) }
                    repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
      }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    beatmap: Beatmap,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onPick: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }

    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState = rememberSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                stringResource(R.string.add_to_playlist),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            SheetTrackHeader(beatmap)
            Spacer(Modifier.height(8.dp))
            SheetAction(Icons.Rounded.Add, stringResource(R.string.new_playlist)) {
                showCreate = true
            }
            val addedLabel = stringResource(R.string.added)
            LazyColumn {
                items(playlists, key = { it.id }) { playlist ->
                    val already = playlist.tracks.any { it.id == beatmap.id }
                    SheetAction(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = if (already) "${playlist.name} · $addedLabel" else playlist.name,
                        onClick = { if (!already) onPick(playlist) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCreate) {
        NamePlaylistDialog(
            title = stringResource(R.string.new_playlist),
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showCreate = false },
            onConfirm = {
                showCreate = false
                onCreate(it)
            },
        )
    }
}

@Composable
fun NamePlaylistDialog(
    title: String,
    confirmLabel: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    val nameState = rememberSyncedTextFieldState(name) { name = it }
    GlassAlertDialog(
        containerColor = popupContainerColor(),
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                state = nameState,
                inputTransformation = transformTextInput { it.take(40) },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                placeholder = { Text(stringResource(R.string.playlist_name)) },
                shape = RoundedCornerShape(20.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun rememberSheetState() =
    rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

@Composable
fun Modifier.sheetContentMaxHeight(fraction: Float = 0.9f): Modifier =
    heightIn(max = (LocalConfiguration.current.screenHeightDp * fraction).dp)
