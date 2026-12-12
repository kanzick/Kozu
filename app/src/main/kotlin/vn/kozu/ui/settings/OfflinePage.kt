package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import vn.kozu.R
import vn.kozu.ui.components.KozuInlineLoading
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.util.AppStrings

@Composable
fun OfflinePage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmClearLocal by remember { mutableStateOf(false) }
    val localCount by viewModel.localTrackCount.collectAsStateWithLifecycle()
    val total = downloads.sumOf { it.sizeBytes }
    val outdated = downloads.count { it.outdated }
    val lastSync =
        if (settings.lastSyncAt > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(settings.lastSyncAt))
        } else {
            AppStrings.get(R.string.never)
        }

    val songsTitle =
        pluralStringResource(
            R.plurals.song_count_with_size,
            downloads.size,
            downloads.size,
            formatBytes(total),
        )
    val updateNote =
        if (outdated > 0) {
            pluralStringResource(R.plurals.update_needed_count, outdated, outdated)
        } else {
            stringResource(R.string.everything_is_up_to_date)
        }
    val deleteAllTitle = stringResource(R.string.settings_delete_all_downloads)
    val deleteAllDesc =
        stringResource(R.string.settings_removes_every_offline_song_from_this_device)
    val deleteLabel = stringResource(R.string.delete)
    val wifiTitle = stringResource(R.string.wi_fi_only)
    val wifiDesc = stringResource(R.string.wait_for_wi_fi_before_downloading_songs)
    val mirrorTitle = stringResource(R.string.public_mirror_downloads)
    val mirrorDesc = stringResource(R.string.downloads_use_the_same_public_mirror_sources_for_gue)
    val keepFullTitle = stringResource(R.string.keep_full_beatmap)
    val keepFullDesc = stringResource(R.string.store_charts_hitsounds_and_images_needed_for_play_as)
    val syncTitle = stringResource(R.string.sync_library)
    val syncDesc = stringResource(R.string.offline_sync_summary, lastSync)
    val syncLabel =
        if (syncing) stringResource(R.string.syncing) else stringResource(R.string.sync_now)
    val autoUpdateTitle = stringResource(R.string.auto_update_downloads)
    val autoUpdateDesc =
        stringResource(R.string.re_download_offline_songs_automatically_when_a_newer)
    val localCountTitle = pluralStringResource(R.plurals.local_track_count, localCount, localCount)
    val autoScanTitle = stringResource(R.string.local_auto_scan)
    val autoScanDesc = stringResource(R.string.local_auto_scan_desc)
    val minDurationTitle = stringResource(R.string.local_min_duration)
    val minDurationDesc =
        stringResource(R.string.local_min_duration_desc, settings.localMinDurationSec)
    val rescanTitle = stringResource(R.string.local_rescan)
    val rescanDesc = stringResource(R.string.local_rescan_desc)
    val clearTitle = stringResource(R.string.local_clear)
    val clearDesc = stringResource(R.string.local_clear_desc)

    SettingsScaffold(
        title = stringResource(R.string.music_management),
        onBack = onBack,
        onRefresh = { viewModel.runSync() },
    ) {
        SettingsSection(title = stringResource(R.string.storage_sense)) {
            entry(icon = Icons.Rounded.Storage, title = songsTitle, description = updateNote)
            entry(
                icon = Icons.Rounded.DeleteSweep,
                title = deleteAllTitle,
                description = deleteAllDesc,
                onClick = { confirmDelete = true },
                trailing = { PrefPill(deleteLabel, destructive = true) },
            )
        }
        SettingsSection(title = stringResource(R.string.downloading)) {
            toggle(
                icon = Icons.Rounded.Wifi,
                title = wifiTitle,
                description = wifiDesc,
                checked = settings.wifiOnlyDownloads,
                onChange = viewModel::setWifiOnlyDownloads,
            )
            entry(icon = Icons.Rounded.Public, title = mirrorTitle, description = mirrorDesc)
            toggle(
                icon = Icons.Rounded.CloudDownload,
                title = keepFullTitle,
                description = keepFullDesc,
                checked = settings.keepFullBeatmap,
                onChange = viewModel::setKeepFull,
            )
        }
        SettingsSection(title = stringResource(R.string.keep_songs_up_to_date)) {
            entry(
                icon = Icons.Rounded.Sync,
                title = syncTitle,
                description = syncDesc,
                onClick = { if (!syncing) viewModel.syncNow() },
                trailing = { PrefPill(syncLabel, enabled = !syncing) },
                content =
                    if (syncing) {
                        {
                            Spacer(Modifier.height(10.dp))
                            KozuInlineLoading()
                        }
                    } else {
                        null
                    },
            )
            toggle(
                icon = Icons.Rounded.Update,
                title = autoUpdateTitle,
                description = autoUpdateDesc,
                checked = settings.autoUpdateDownloads,
                onChange = viewModel::setAutoUpdate,
            )
        }
        SettingsSection(title = stringResource(R.string.local_music)) {
            entry(icon = Icons.Rounded.LibraryMusic, title = localCountTitle)
            toggle(
                icon = Icons.Rounded.Refresh,
                title = autoScanTitle,
                description = autoScanDesc,
                checked = settings.localAutoScan,
                onChange = { viewModel.save { setLocalAutoScan(it) } },
            )
            slide(
                icon = Icons.Rounded.Timer,
                title = minDurationTitle,
                description = minDurationDesc,
                value = settings.localMinDurationSec.toFloat(),
                range = 0f..180f,
                steps = 17,
                valueLabel = { "${it.toInt()} s" },
                onChange = { viewModel.save { setLocalMinDurationSec(it.toInt()) } },
            )
            entry(
                icon = Icons.Rounded.Refresh,
                title = rescanTitle,
                description = rescanDesc,
                onClick = { viewModel.rescanLocal() },
            )
            entry(
                icon = Icons.Rounded.Delete,
                title = clearTitle,
                description = clearDesc,
                onClick = { confirmClearLocal = true },
                trailing = { PrefPill(deleteLabel, destructive = true) },
            )
        }
    }

    if (confirmClearLocal) {
        ConfirmDialog(
            title = stringResource(R.string.local_clear),
            text = stringResource(R.string.local_clear_confirm),
            action = stringResource(R.string.delete),
            onConfirm = {
                confirmClearLocal = false
                viewModel.clearLocal()
            },
            onDismiss = { confirmClearLocal = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_all_downloads)) },
            text = {
                Text(stringResource(R.string.offline_songs_will_be_removed_from_this_device_you_c))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.deleteAllDownloads()
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
