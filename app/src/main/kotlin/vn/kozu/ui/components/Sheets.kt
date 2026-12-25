@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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
private fun MenuSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 4.dp),
    )
}

@Composable
private fun MenuGroup(entries: List<MenuEntry>) {
    SheetCardSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column {
            entries.forEachIndexed { index, entry ->
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .bounceClick(pressedScale = 0.99f, onClick = entry.onClick)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        entry.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        entry.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 58.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingCard(beatmap: Beatmap) {
    SheetCardSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeatmapArt(beatmap, Modifier.size(64.dp), shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    beatmap.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
}

@Composable
private fun VolumeCard() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    val colors = MaterialTheme.colorScheme
    SheetCardSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (volume == 0) Icons.AutoMirrored.Rounded.VolumeOff
                    else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.menu_volume),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${volume * 100 / max}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            Slider(
                value = volume.toFloat(),
                valueRange = 0f..max.toFloat(),
                onValueChange = {
                    val next = it.roundToInt()
                    if (next != volume) {
                        volume = next
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                    }
                },
            )
        }
    }
}

@Composable
private fun MenuTile(entry: MenuEntry, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    SheetCardSurface(
        modifier =
            modifier
                .heightIn(min = 84.dp)
                .bounceClick(pressedScale = 0.95f, onClick = entry.onClick),
        shape = RoundedCornerShape(20.dp),
        active = entry.active,
        color = if (entry.active) colors.primaryContainer else sheetCardColor(),
        contentColor =
            if (entry.active && !isGlassActive()) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(entry.icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                entry.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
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
        if (isDownloaded && isOutdated) {
            add(
                MenuEntry(
                    Icons.Rounded.Update,
                    stringResource(R.string.update_offline_copy),
                    onDownload,
                ),
            )
        }
        if (beatmap.isLocalAudio && onRemoveLocal != null) {
            add(
                MenuEntry(
                    Icons.Rounded.Delete,
                    stringResource(R.string.local_remove_library),
                    onRemoveLocal,
                ),
            )
        }
    }
    val tiles = buildList {
        add(
            MenuEntry(
                Icons.AutoMirrored.Rounded.PlaylistPlay,
                stringResource(R.string.play_next),
                onPlayNext,
            ),
        )
        add(
            MenuEntry(
                Icons.AutoMirrored.Rounded.QueueMusic,
                stringResource(R.string.add_to_queue),
                onAddToQueue,
            ),
        )
        add(
            MenuEntry(
                Icons.AutoMirrored.Rounded.PlaylistAdd,
                stringResource(R.string.add_to_playlist),
                onAddToPlaylist,
            ),
        )
        add(
            MenuEntry(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(
                    if (isFavorite) R.string.remove_from_liked_songs
                    else R.string.add_to_liked_songs,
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
        if (isDownloaded) {
            add(
                MenuEntry(
                    Icons.Rounded.Delete,
                    stringResource(R.string.remove_download),
                    onRemoveDownload,
                ),
            )
        } else if (!beatmap.isLocal) {
            add(MenuEntry(Icons.Rounded.Download, stringResource(R.string.download), onDownload))
        }
    }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState = rememberSheetState(),
        containerColor = sheetBaseColor(),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .sheetContentMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NowPlayingCard(beatmap)
            VolumeCard()
            tiles.chunked(4).forEach { rowTiles ->
                Row(
                    modifier = Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowTiles.forEach { MenuTile(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(4 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (offlineEntries.isNotEmpty()) {
                MenuSectionTitle(stringResource(R.string.menu_offline))
                MenuGroup(offlineEntries)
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
