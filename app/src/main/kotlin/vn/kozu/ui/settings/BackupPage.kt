package vn.kozu.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.popupContainerColor
import androidx.compose.material3.TextButton
import android.accounts.AccountManager
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.data.backup.BackupException
import vn.kozu.data.backup.BackupInfo
import vn.kozu.data.backup.BackupScheduler
import vn.kozu.data.backup.BackupSection
import vn.kozu.data.backup.DriveAuth
import vn.kozu.data.backup.DriveBackup
import vn.kozu.data.backup.DriveBackupFile
import vn.kozu.data.backup.MAX_BACKUP_ARCHIVE_BYTES
import vn.kozu.data.backup.PlaylistTransfer
import vn.kozu.data.backup.ScheduledBackupSections
import vn.kozu.domain.model.BackupSchedule
import vn.kozu.domain.model.ImportSource
import vn.kozu.ui.components.ActionSheet
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.SheetItem
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.util.AppStrings

private sealed interface BackupPicker {
    data object Create : BackupPicker

    data class Restore(val file: File, val info: BackupInfo) : BackupPicker
}

private data class BackupOutcome(val success: Boolean, val text: String)

private enum class BackupSheet {
    SCHEDULE,
    CUSTOM_DAYS,
    IMPORT_SOURCE,
    DRIVE_ACCOUNT,
}

private val CustomDayOptions = listOf(2, 3, 5, 10, 14, 21, 30, 45, 60, 90)

@Composable
fun BackupPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = viewModel.appContainer
    val backup = container.backup
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val drive = remember { DriveBackup(context, container.httpClient) }
    var picker by remember { mutableStateOf<BackupPicker?>(null) }
    var sheet by remember { mutableStateOf<BackupSheet?>(null) }
    var pending by remember { mutableStateOf<Set<BackupSection>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var outcome by remember { mutableStateOf<BackupOutcome?>(null) }
    var driveInfo by remember { mutableStateOf<DriveBackupFile?>(null) }
    var driveLoaded by remember { mutableStateOf(false) }
    var driveTick by remember { mutableIntStateOf(0) }
    val exportable by
        produceState(0, settings.scheduledBackup, outcome) {
            value = container.playlists.snapshot().count { it.tracks.isNotEmpty() }
        }

    fun failure(error: Exception, fallback: Int): BackupOutcome =
        BackupOutcome(
            false,
            (error as? BackupException)?.message
                ?: AppStrings.get(
                    fallback,
                    error.message ?: AppStrings.get(R.string.unknown_error_lc),
                ),
        )

    val directoryLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val _ = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.save {
                setBackupDirectory(uri.toString())
                setScheduledBackup(true)
            }
        }

    val createLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = true
                outcome =
                    try {
                        withContext(Dispatchers.IO) {
                            val stream =
                                context.contentResolver.openOutputStream(uri, "wt")
                                    ?: throw IOException(
                                        AppStrings.get(R.string.not_open_selected),
                                    )
                            stream.use { backup.create(pending, it) }
                        }
                        BackupOutcome(
                            true,
                            AppStrings.get(
                                R.string.backup_saved,
                                pending.joinToString { it.label.lowercase() },
                            ),
                        )
                    } catch (e: Exception) {
                        failure(e, R.string.err_not_save)
                    }
                busy = false
            }
        }

    suspend fun stageRestore(copy: suspend (File) -> Unit) {
        busy = true
        try {
            val temp = File(context.cacheDir, "kozu-restore-${System.currentTimeMillis()}.backup")
            try {
                withContext(Dispatchers.IO) { copy(temp) }
                val info = withContext(Dispatchers.IO) { backup.inspect(temp) }
                picker = BackupPicker.Restore(temp, info)
            } catch (error: Exception) {
                temp.delete()
                throw error
            }
        } catch (e: Exception) {
            outcome = failure(e, R.string.err_could_not_read_file)
        }
        busy = false
    }

    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                stageRestore { temp ->
                    val stream =
                        context.contentResolver.openInputStream(uri)
                            ?: throw IOException(
                                AppStrings.get(R.string.not_open_selected),
                            )
                    stream.use { input ->
                        temp.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > MAX_BACKUP_ARCHIVE_BYTES) {
                                    throw IOException(
                                        AppStrings.get(R.string.backup_archive_too),
                                    )
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                }
            }
        }

    fun importPlaylists(uri: Uri, csv: Boolean) {
        scope.launch {
            busy = true
            progress = 0f
            outcome =
                try {
                    val (name, text) =
                        withContext(Dispatchers.IO) {
                            val label =
                                context.contentResolver
                                    .query(
                                        uri,
                                        arrayOf(OpenableColumns.DISPLAY_NAME),
                                        null,
                                        null,
                                        null,
                                    )
                                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                                    ?.substringBeforeLast('.')
                                    .orEmpty()
                                    .ifBlank { AppStrings.get(R.string.new_playlist) }
                            val body =
                                context.contentResolver.openInputStream(uri)?.use {
                                    it.readBytes().toString(Charsets.UTF_8)
                                }
                                    ?: throw IOException(
                                        AppStrings.get(R.string.not_open_selected),
                                    )
                            label to body
                        }
                    val entries =
                        if (csv) PlaylistTransfer.parseCsv(text, name)
                        else PlaylistTransfer.parseM3u(text, name)
                    if (entries.isEmpty()) {
                        BackupOutcome(false, AppStrings.get(R.string.import_nothing_found))
                    } else {
                        val result =
                            PlaylistTransfer.import(
                                entries = entries,
                                source = settings.importSource,
                                catalog = container.catalog,
                                downloads = container.downloadsStore,
                                localMusic = container.localMusic,
                                playlists = container.playlists,
                                onProgress = { progress = it },
                            )
                        BackupOutcome(
                            result.matched > 0,
                            AppStrings.get(
                                R.string.import_result,
                                result.playlists,
                                result.matched,
                                result.unmatched,
                            ),
                        )
                    }
                } catch (e: Exception) {
                    failure(e, R.string.err_could_not_read_file)
                }
            progress = null
            busy = false
        }
    }

    val m3uLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importPlaylists(uri, csv = false)
        }
    val csvLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importPlaylists(uri, csv = true)
        }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri
            ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = true
                outcome =
                    try {
                        val data = PlaylistTransfer.exportCsv(container.playlists.snapshot())
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri, "wt")?.use {
                                it.write(data.toByteArray(Charsets.UTF_8))
                            }
                                ?: throw IOException(
                                    AppStrings.get(R.string.not_open_selected),
                                )
                        }
                        BackupOutcome(true, AppStrings.get(R.string.export_playlists_done))
                    } catch (e: Exception) {
                        failure(e, R.string.err_not_save)
                    }
                busy = false
            }
        }

    var pendingDriveAccount by rememberSaveable { mutableStateOf<String?>(null) }

    var driveError by rememberSaveable { mutableStateOf<String?>(null) }

    fun driveFailed(message: String) {
        outcome = BackupOutcome(false, message)
        driveError = message
    }

    driveError?.let { message ->
        GlassAlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { driveError = null },
            title = { Text(stringResource(R.string.drive_auth_failed)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        context
                            .getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("SHA-1", drive.signingSha1()))
                        driveError = null
                    },
                ) {
                    Text(stringResource(R.string.drive_copy_sha))
                }
            },
            dismissButton = {
                TextButton(onClick = { driveError = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    fun saveDrive(auth: DriveAuth.Granted) {
        val account = auth.email ?: pendingDriveAccount ?: AppStrings.get(R.string.drive_connected)
        viewModel.save { setDriveAccount(account) }
        outcome = null
        driveTick++
    }

    val consentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            result ->
            scope.launch {
                when (val auth = drive.complete(result.data, pendingDriveAccount)) {
                    is DriveAuth.Granted -> saveDrive(auth)
                    is DriveAuth.Failed -> driveFailed(auth.message)
                    is DriveAuth.NeedsConsent -> Unit
                }
            }
        }

    fun requestConsent(auth: DriveAuth.NeedsConsent) {
        try {
            consentLauncher.launch(IntentSenderRequest.Builder(auth.intent.intentSender).build())
        } catch (e: IntentSender.SendIntentException) {
            driveFailed(e.message ?: AppStrings.get(R.string.drive_auth_failed))
        }
    }

    val accountLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            val account = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (result.resultCode == Activity.RESULT_OK && !account.isNullOrBlank()) {
                pendingDriveAccount = account
                scope.launch {
                    when (val auth = drive.authorize(account)) {
                        is DriveAuth.Granted -> saveDrive(auth)
                        is DriveAuth.NeedsConsent -> requestConsent(auth)
                        is DriveAuth.Failed -> driveFailed(auth.message)
                    }
                }
            }
        }

    fun pickDriveAccount() {
        try {
            accountLauncher.launch(drive.accountPicker())
        } catch (e: ActivityNotFoundException) {
            driveFailed(e.message ?: AppStrings.get(R.string.drive_auth_failed))
        }
    }

    suspend fun driveToken(): String? =
        when (val auth = drive.authorize(settings.driveAccount)) {
            is DriveAuth.Granted -> auth.token
            is DriveAuth.NeedsConsent -> {
                pendingDriveAccount = settings.driveAccount.takeIf { '@' in it }
                requestConsent(auth)
                null
            }

            is DriveAuth.Failed -> {
                outcome = BackupOutcome(false, auth.message)
                null
            }
        }

    LaunchedEffect(settings.driveAccount, driveTick) {
        driveLoaded = false
        driveInfo = null
        if (settings.driveAccount.isNotBlank()) {
            val auth = drive.authorize(settings.driveAccount)
            if (auth is DriveAuth.Granted) {
                driveInfo = runCatching { drive.latest(auth.token) }.getOrNull()
            }
        }
        driveLoaded = true
    }

    fun backupToDrive() {
        scope.launch {
            busy = true
            val temp = File(context.cacheDir, "kozu-drive-backup.zip")
            outcome =
                try {
                    if (settings.driveWifiOnly && BackupScheduler.isMetered(context)) {
                        BackupOutcome(false, AppStrings.get(R.string.drive_wifi_required))
                    } else {
                        val token = driveToken()
                        if (token == null) {
                            null
                        } else {
                            withContext(Dispatchers.IO) {
                                temp.outputStream().use {
                                    backup.create(ScheduledBackupSections, it)
                                }
                            }
                            val stamp =
                                SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
                            drive.upload(token, temp, "${DriveBackup.FILE_PREFIX}-$stamp.zip")
                            driveTick++
                            BackupOutcome(true, AppStrings.get(R.string.drive_backup_done))
                        }
                    }
                } catch (e: Exception) {
                    failure(e, R.string.err_not_save)
                } finally {
                    temp.delete()
                }
            busy = false
        }
    }

    fun restoreFromDrive() {
        scope.launch {
            val token = driveToken() ?: return@launch
            val latest = driveInfo ?: runCatching { drive.latest(token) }.getOrNull()
            if (latest == null) {
                outcome = BackupOutcome(false, AppStrings.get(R.string.drive_no_backup))
                return@launch
            }
            stageRestore { temp -> drive.download(token, latest.id, temp) }
        }
    }

    fun backupNow() {
        scope.launch {
            busy = true
            outcome =
                BackupScheduler.runNow(context, container)
                    .fold(
                        onSuccess = {
                            BackupOutcome(true, AppStrings.get(R.string.backup_now_done))
                        },
                        onFailure = {
                            failure(
                                (it as? Exception) ?: Exception(it),
                                R.string.err_not_save,
                            )
                        },
                    )
            busy = false
        }
    }

    val reveal = rememberHubRevealState()
    val pageTitle = stringResource(R.string.backup_and_restore_text)
    val workingLabel = stringResource(R.string.working)
    val scheduleLabels =
        BackupSchedule.entries.associateWith { entry ->
            when (entry) {
                BackupSchedule.DAILY -> stringResource(R.string.backup_schedule_daily)
                BackupSchedule.WEEKLY -> stringResource(R.string.backup_schedule_weekly)
                BackupSchedule.MONTHLY -> stringResource(R.string.backup_schedule_monthly)
                BackupSchedule.CUSTOM ->
                    stringResource(R.string.backup_schedule_custom_days, settings.backupCustomDays)
            }
        }
    val directoryName =
        remember(settings.backupDirectory) {
            settings.backupDirectory
                .takeIf { it.isNotBlank() }
                ?.let { uri ->
                    runCatching {
                        Uri.decode(uri).substringAfterLast(':').substringAfterLast('/').ifBlank {
                            null
                        }
                    }
                        .getOrNull()
                }
        }
    val directoryReady = settings.backupDirectory.isNotBlank()
    val driveConnected = settings.driveAccount.isNotBlank()
    val sourceLabels =
        ImportSource.entries.associateWith { entry ->
            when (entry) {
                ImportSource.CATALOG_ONLY -> stringResource(R.string.import_source_catalog)
                ImportSource.LIBRARY_FIRST -> stringResource(R.string.import_source_library_first)
                ImportSource.LIBRARY_ONLY -> stringResource(R.string.import_source_library)
            }
        }

    HubScaffold(
        title = pageTitle,
        onBack = onBack,
        compact = true,
        onRefresh = { driveTick++ },
    ) {
        item(key = "scheduled_header") {
            HubSectionHeader(
                title = stringResource(R.string.backup_scheduled_header),
                first = true,
                modifier = Modifier.hubReveal(reveal, "scheduled_header", 0),
            )
        }
        item(key = "scheduled_enable") {
            SettingRow(
                title = stringResource(R.string.backup_enable_scheduled),
                subtitle =
                    if (settings.scheduledBackup && directoryReady) {
                        stringResource(
                            R.string.backup_scheduled_on,
                            scheduleLabels.getValue(settings.backupSchedule).lowercase(),
                            settings.lastScheduledBackupAt.takeIf { it > 0L }?.let(::formatDateTime)
                                ?: stringResource(R.string.not_checked),
                        )
                    } else {
                        stringResource(R.string.backup_scheduled_paused)
                    },
                icon = Icons.Rounded.Autorenew,
                index = 0,
                count = 5,
                checked = settings.scheduledBackup && directoryReady,
                onClick = {
                    if (!directoryReady) {
                        directoryLauncher.launch(null)
                    } else {
                        viewModel.save { setScheduledBackup(!settings.scheduledBackup) }
                    }
                },
                modifier = Modifier.hubReveal(reveal, "scheduled_enable", 1),
            )
        }
        item(key = "scheduled_schedule") {
            SettingRow(
                title = stringResource(R.string.backup_schedule),
                subtitle = stringResource(R.string.backup_schedule_desc),
                icon = Icons.Rounded.CalendarMonth,
                index = 1,
                count = 5,
                chip = scheduleLabels.getValue(settings.backupSchedule),
                showArrow = true,
                onClick = { sheet = BackupSheet.SCHEDULE },
                modifier = Modifier.hubReveal(reveal, "scheduled_schedule", 2),
            )
        }
        item(key = "scheduled_directory") {
            SettingRow(
                title = stringResource(R.string.backup_directory),
                subtitle = directoryName ?: stringResource(R.string.backup_directory_hint),
                icon = Icons.Rounded.FolderOpen,
                index = 2,
                count = 5,
                onClick = { directoryLauncher.launch(null) },
                modifier = Modifier.hubReveal(reveal, "scheduled_directory", 3),
            )
        }
        item(key = "scheduled_overwrite") {
            SettingRow(
                title = stringResource(R.string.backup_overwrite),
                subtitle = stringResource(R.string.backup_overwrite_desc),
                icon = Icons.Rounded.CloudSync,
                index = 3,
                count = 5,
                enabled = directoryReady,
                checked = settings.backupOverwrite,
                onClick = { viewModel.save { setBackupOverwrite(!settings.backupOverwrite) } },
                modifier = Modifier.hubReveal(reveal, "scheduled_overwrite", 4),
            )
        }
        item(key = "scheduled_now") {
            SettingRow(
                title = stringResource(R.string.backup_now),
                subtitle = stringResource(R.string.backup_now_desc),
                icon = Icons.Rounded.Upload,
                index = 4,
                count = 5,
                enabled = directoryReady && !busy,
                onClick = { backupNow() },
                modifier = Modifier.hubReveal(reveal, "scheduled_now", 5),
            )
        }

        item(key = "drive_header") {
            HubSectionHeader(
                title = stringResource(R.string.drive_header),
                modifier = Modifier.hubReveal(reveal, "drive_header", 6),
            )
        }
        item(key = "drive_account") {
            SettingRow(
                title = stringResource(R.string.drive_account),
                subtitle =
                    if (driveConnected) settings.driveAccount
                    else stringResource(R.string.drive_choose_account),
                icon = Icons.Rounded.AccountCircle,
                index = 0,
                count = 5,
                showArrow = true,
                onClick = {
                    if (driveConnected) {
                        sheet = BackupSheet.DRIVE_ACCOUNT
                    } else {
                        pickDriveAccount()
                    }
                },
                modifier = Modifier.hubReveal(reveal, "drive_account", 7),
            )
        }
        item(key = "drive_last") {
            SettingRow(
                title = stringResource(R.string.drive_last_backup),
                subtitle =
                    when {
                        !driveConnected -> stringResource(R.string.drive_description)
                        !driveLoaded -> stringResource(R.string.working)
                        driveInfo != null ->
                            stringResource(
                                R.string.drive_last_backup_value,
                                formatDateTime(driveInfo?.modifiedAt ?: 0L),
                                formatBytes(driveInfo?.sizeBytes ?: 0L),
                            )
                        else ->
                            stringResource(R.string.drive_no_backup) +
                                "\n" +
                                stringResource(R.string.drive_description)
                    },
                icon = Icons.Rounded.CloudDone,
                index = 1,
                count = 5,
                enabled = false,
                onClick = {},
                modifier = Modifier.hubReveal(reveal, "drive_last", 8),
            )
        }
        item(key = "drive_backup") {
            SettingRow(
                title = stringResource(R.string.drive_backup_action),
                subtitle = null,
                icon = Icons.Rounded.CloudUpload,
                index = 2,
                count = 5,
                enabled = driveConnected && !busy,
                onClick = { backupToDrive() },
                modifier = Modifier.hubReveal(reveal, "drive_backup", 9),
            )
        }
        item(key = "drive_restore") {
            SettingRow(
                title = stringResource(R.string.drive_restore_action),
                subtitle = stringResource(R.string.drive_restore_desc),
                icon = Icons.Rounded.CloudDownload,
                index = 3,
                count = 5,
                enabled = driveConnected && !busy,
                onClick = { restoreFromDrive() },
                modifier = Modifier.hubReveal(reveal, "drive_restore", 10),
            )
        }
        item(key = "drive_wifi") {
            SettingRow(
                title = stringResource(R.string.drive_wifi_only),
                subtitle = stringResource(R.string.drive_wifi_only_desc),
                icon = Icons.Rounded.Wifi,
                index = 4,
                count = 5,
                enabled = driveConnected,
                checked = settings.driveWifiOnly,
                onClick = { viewModel.save { setDriveWifiOnly(!settings.driveWifiOnly) } },
                modifier = Modifier.hubReveal(reveal, "drive_wifi", 11),
            )
        }

        item(key = "internal_header") {
            HubSectionHeader(
                title = stringResource(R.string.backup_internal_header),
                modifier = Modifier.hubReveal(reveal, "internal_header", 12),
            )
        }
        item(key = "create") {
            SettingRow(
                title = stringResource(R.string.create_backup),
                subtitle = stringResource(R.string.hub_backup_create_hint),
                icon = Icons.Rounded.CloudUpload,
                index = 0,
                count = 6,
                enabled = !busy,
                setting = Setting.EXPORT_BACKUP,
                onClick = { picker = BackupPicker.Create },
                modifier = Modifier.hubReveal(reveal, "create", 13),
            )
        }
        item(key = "restore") {
            SettingRow(
                title = stringResource(R.string.restore_backup),
                subtitle = stringResource(R.string.hub_backup_restore_hint),
                icon = Icons.Rounded.CloudDownload,
                index = 1,
                count = 6,
                enabled = !busy,
                setting = Setting.IMPORT_BACKUP,
                onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.hubReveal(reveal, "restore", 14),
            )
        }
        item(key = "import_source") {
            SettingRow(
                title = stringResource(R.string.import_source_priority),
                subtitle = stringResource(R.string.import_source_priority_desc),
                icon = Icons.Rounded.Tune,
                index = 2,
                count = 6,
                chip = sourceLabels.getValue(settings.importSource),
                showArrow = true,
                onClick = { sheet = BackupSheet.IMPORT_SOURCE },
                modifier = Modifier.hubReveal(reveal, "import_source", 15),
            )
        }
        item(key = "import_m3u") {
            SettingRow(
                title = stringResource(R.string.import_m3u),
                subtitle = stringResource(R.string.import_m3u_desc),
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                index = 3,
                count = 6,
                enabled = !busy,
                onClick = { m3uLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.hubReveal(reveal, "import_m3u", 16),
            )
        }
        item(key = "import_csv") {
            SettingRow(
                title = stringResource(R.string.import_csv),
                subtitle = stringResource(R.string.import_csv_desc),
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                index = 4,
                count = 6,
                enabled = !busy,
                onClick = { csvLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.hubReveal(reveal, "import_csv", 17),
            )
        }
        item(key = "export_csv") {
            SettingRow(
                title = stringResource(R.string.export_playlists_csv),
                subtitle =
                    if (exportable > 0)
                        stringResource(R.string.export_playlists_csv_desc, exportable)
                    else stringResource(R.string.export_playlists_none),
                icon = Icons.Rounded.Download,
                index = 5,
                count = 6,
                enabled = exportable > 0 && !busy,
                onClick = { exportLauncher.launch("kozu-playlists.csv") },
                modifier = Modifier.hubReveal(reveal, "export_csv", 18),
            )
        }
        outcome?.let { result ->
            item(key = "result_header") {
                HubSectionHeader(
                    title = stringResource(R.string.settings_last_result),
                    modifier = Modifier.hubReveal(reveal, "result_header", 19),
                )
            }
            item(key = "result") {
                OutcomeCard(outcome = result, modifier = Modifier.hubReveal(reveal, "result", 20))
            }
        }
    }

    if (busy) {
        HubProgressDialog(
            title = pageTitle,
            message = progress?.let { "${(it * 100).toInt()}%" } ?: workingLabel,
        )
    }

    when (sheet) {
        BackupSheet.SCHEDULE -> {
            OptionSheet(
                title = stringResource(R.string.backup_schedule),
                options = BackupSchedule.entries,
                selected = settings.backupSchedule,
                label = { scheduleLabels.getValue(it) },
                onSelect = { value ->
                    viewModel.save { setBackupSchedule(value) }
                    if (value == BackupSchedule.CUSTOM) sheet = BackupSheet.CUSTOM_DAYS
                },
                onDismiss = { if (sheet == BackupSheet.SCHEDULE) sheet = null },
            )
        }

        BackupSheet.CUSTOM_DAYS -> {
            LimitSheet(
                title = stringResource(R.string.backup_schedule_custom),
                description = null,
                options = CustomDayOptions,
                selected = settings.backupCustomDays,
                label = { context.getString(R.string.backup_schedule_custom_days, it) },
                onApply = { value -> viewModel.save { setBackupCustomDays(value) } },
                onDismiss = { sheet = null },
            )
        }

        BackupSheet.IMPORT_SOURCE -> {
            OptionSheet(
                title = stringResource(R.string.import_source_priority),
                options = ImportSource.entries,
                selected = settings.importSource,
                label = { sourceLabels.getValue(it) },
                onSelect = { value -> viewModel.save { setImportSource(value) } },
                onDismiss = { sheet = null },
            )
        }

        BackupSheet.DRIVE_ACCOUNT -> {
            ActionSheet(
                title = settings.driveAccount,
                actions =
                    listOf(
                        SheetItem(
                            label = stringResource(R.string.drive_switch_account),
                            icon = Icons.Rounded.AccountCircle,
                            onClick = { pickDriveAccount() },
                        ),
                        SheetItem(
                            label = stringResource(R.string.drive_disconnect),
                            icon = Icons.Rounded.Close,
                            destructive = true,
                            onClick = { viewModel.save { setDriveAccount("") } },
                        ),
                    ),
                onDismiss = { sheet = null },
            )
        }

        null -> {}
    }

    when (val current = picker) {
        BackupPicker.Create -> {
            SectionSheet(
                title = AppStrings.get(R.string.create_backup),
                confirm = AppStrings.get(R.string.choose_file),
                available = BackupSection.entries,
                counts = emptyMap(),
                onConfirm = { selected ->
                    picker = null
                    pending = selected
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    createLauncher.launch("kozu-backup-$stamp.zip")
                },
                onDismiss = { picker = null },
            )
        }

        is BackupPicker.Restore -> {
            SectionSheet(
                title = AppStrings.get(R.string.restore_backup),
                confirm = AppStrings.get(R.string.restore),
                available = BackupSection.entries.filter { it in current.info.sections },
                counts = current.info.counts,
                subtitle =
                    if (current.info.createdAt > 0L)
                        AppStrings.get(R.string.created, formatDateTime(current.info.createdAt))
                    else null,
                onConfirm = { selected ->
                    picker = null
                    scope.launch {
                        busy = true
                        try {
                            outcome =
                                try {
                                    BackupOutcome(true, backup.restore(current.file, selected))
                                } catch (e: Exception) {
                                    failure(e, R.string.err_restore_failed)
                                }
                        } finally {
                            current.file.delete()
                            busy = false
                        }
                    }
                },
                onDismiss = {
                    current.file.delete()
                    picker = null
                },
            )
        }

        null -> {}
    }
}

@Composable
private fun OutcomeCard(outcome: BackupOutcome, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container = if (outcome.success) colors.primaryContainer else colors.errorContainer
    val content = if (outcome.success) colors.onPrimaryContainer else colors.onErrorContainer
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = if (outcome.success) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (outcome.success) stringResource(R.string.done)
                    else stringResource(R.string.err_something_wrong),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(outcome.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionSheet(
    title: String,
    confirm: String,
    available: List<BackupSection>,
    counts: Map<BackupSection, Int>,
    subtitle: String? = null,
    onConfirm: (Set<BackupSection>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(available) { mutableStateOf(available.toSet()) }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .sheetContentMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            available.forEachIndexed { index, section ->
                val checked = section in selected
                Surface(
                    onClick = {
                        selected = if (checked) selected - section else selected + section
                    },
                    shape = groupShape(index, available.size),
                    color =
                        if (checked) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selected = if (it) selected + section else selected - section
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(section.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                section.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        counts[section]?.let {
                            Text(
                                "$it",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                if (index < available.lastIndex) Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = { onConfirm(selected) },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(confirm)
                }
            }
        }
    }
}