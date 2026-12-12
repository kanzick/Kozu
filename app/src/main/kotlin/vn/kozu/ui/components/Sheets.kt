@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.components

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
private fun SheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState = rememberKozuSheetState(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.navigationBarsPadding()
                .sheetContentMaxHeight()
                .verticalScroll(rememberScrollState()),
        ) {
            SheetTrackHeader(beatmap)
            Spacer(Modifier.height(8.dp))
            SheetAction(
                Icons.AutoMirrored.Rounded.PlaylistPlay,
                stringResource(R.string.play_next),
                onPlayNext,
            )
            SheetAction(
                Icons.AutoMirrored.Rounded.QueueMusic,
                stringResource(R.string.add_to_queue),
                onAddToQueue,
            )
            SheetAction(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(
                    if (isFavorite) R.string.remove_from_liked_songs
                    else R.string.add_to_liked_songs,
                ),
                onToggleFavorite,
            )
            SheetAction(
                Icons.AutoMirrored.Rounded.PlaylistAdd,
                stringResource(R.string.add_to_playlist),
                onAddToPlaylist,
            )
            if (isDownloaded) {
                if (isOutdated)
                    SheetAction(
                        Icons.Rounded.Update,
                        stringResource(R.string.update_offline_copy),
                        onDownload,
                    )
                SheetAction(
                    Icons.Rounded.Delete,
                    stringResource(R.string.remove_download),
                    onRemoveDownload,
                )
            } else if (!beatmap.isLocal) {
                SheetAction(
                    Icons.Rounded.Download,
                    stringResource(R.string.download_for_offline),
                    onDownload,
                )
            }
            if (!beatmap.isLocal) {
                SheetAction(Icons.Rounded.Info, stringResource(R.string.beatmap_info), onInfo)
                SheetAction(
                    Icons.Rounded.Language,
                    stringResource(R.string.open_on_osu),
                    onOpenInOsu,
                )
            }
            if (beatmap.isLocalAudio && onRemoveLocal != null) {
                SheetAction(
                    Icons.Rounded.Delete,
                    stringResource(R.string.local_remove_from_library),
                    onRemoveLocal,
                )
            }
            SheetAction(Icons.Rounded.Share, stringResource(R.string.share), onShare)
            Spacer(Modifier.height(16.dp))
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState = rememberKozuSheetState(),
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
    AlertDialog(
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
fun rememberKozuSheetState() =
    rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

@Composable
fun Modifier.sheetContentMaxHeight(fraction: Float = 0.8f): Modifier =
    heightIn(max = (LocalConfiguration.current.screenHeightDp * fraction).dp)
