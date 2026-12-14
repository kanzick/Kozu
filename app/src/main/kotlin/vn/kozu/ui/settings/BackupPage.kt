package vn.kozu.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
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
import vn.kozu.data.backup.BackupSection
import vn.kozu.data.backup.MAX_BACKUP_ARCHIVE_BYTES
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassContentColor
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.ui.theme.MorphShape
import vn.kozu.util.AppStrings

private sealed interface BackupPicker {
    data object Create : BackupPicker

    data class Restore(val file: File, val info: BackupInfo) : BackupPicker
}

private data class BackupOutcome(val success: Boolean, val text: String)

@Composable
fun BackupPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backup = viewModel.appContainer.backup
    var picker by remember { mutableStateOf<BackupPicker?>(null) }
    var pending by remember { mutableStateOf<Set<BackupSection>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<BackupOutcome?>(null) }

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
                                        AppStrings.get(R.string.s_could_not_open_the_selected_file),
                                    )
                            stream.use { backup.create(pending, it) }
                        }
                        BackupOutcome(
                            true,
                            AppStrings.get(
                                R.string.s_backup_saved_with,
                                pending.joinToString { it.label.lowercase() },
                            ),
                        )
                    } catch (e: BackupException) {
                        BackupOutcome(false, e.message ?: AppStrings.get(R.string.s_backup_failed))
                    } catch (e: Exception) {
                        BackupOutcome(
                            false,
                            AppStrings.get(
                                R.string.err_could_not_save_backup,
                                e.message ?: AppStrings.get(R.string.unknown_error_lc),
                            ),
                        )
                    }
                busy = false
            }
        }

    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = true
                try {
                    val temp =
                        File(context.cacheDir, "kozu-restore-${System.currentTimeMillis()}.backup")
                    try {
                        withContext(Dispatchers.IO) {
                            val stream =
                                context.contentResolver.openInputStream(uri)
                                    ?: throw IOException(
                                        AppStrings.get(R.string.s_could_not_open_the_selected_file),
                                    )
                            stream.use { input ->
                                temp.outputStream().buffered().use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    var total = 0L
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        if (total > MAX_BACKUP_ARCHIVE_BYTES)
                                            throw IOException(
                                                AppStrings.get(
                                                    R.string.s_the_backup_archive_is_too_large,
                                                ),
                                            )
                                        output.write(buffer, 0, count)
                                    }
                                }
                            }
                        }
                        val info = withContext(Dispatchers.IO) { backup.inspect(temp) }
                        picker = BackupPicker.Restore(temp, info)
                    } catch (error: Exception) {
                        temp.delete()
                        throw error
                    }
                } catch (e: BackupException) {
                    outcome =
                        BackupOutcome(false, e.message ?: AppStrings.get(R.string.s_invalid_backup))
                } catch (e: Exception) {
                    outcome =
                        BackupOutcome(
                            false,
                            AppStrings.get(
                                R.string.err_could_not_read_file,
                                e.message ?: AppStrings.get(R.string.unknown_error_lc),
                            ),
                        )
                }
                busy = false
            }
        }

    val reveal = rememberHubRevealState()
    val pageTitle = stringResource(R.string.backup_and_restore_text)
    val pageSubtitle = stringResource(R.string.export_and_restore_data)
    val dataTitle = stringResource(R.string.settings_your_data)
    val resultTitle = stringResource(R.string.settings_last_result)
    val includedTitle = stringResource(R.string.hub_backup_included)
    val workingLabel = stringResource(R.string.s_working)
    val createLabel = stringResource(R.string.create_backup)
    val restoreLabel = stringResource(R.string.restore_backup)
    val createHint = stringResource(R.string.hub_backup_create_hint)
    val restoreHint = stringResource(R.string.hub_backup_restore_hint)
    val sections = BackupSection.entries

    HubScaffold(title = pageTitle, onBack = onBack) {
        item(key = "hero") {
            BackupHero(
                title = pageTitle,
                subtitle = pageSubtitle,
                modifier = Modifier.hubReveal(reveal, "hero", 0),
            )
        }
        item(key = "data_header") {
            HubSectionHeader(
                title = dataTitle,
                modifier = Modifier.hubReveal(reveal, "data_header", 1),
            )
        }
        item(key = "create") {
            HubListItem(
                title = if (busy) workingLabel else createLabel,
                subtitle = createHint,
                icon = Icons.Rounded.Upload,
                index = 0,
                count = 2,
                enabled = !busy,
                setting = Setting.EXPORT_BACKUP,
                onClick = { picker = BackupPicker.Create },
                modifier = Modifier.hubReveal(reveal, "create", 2),
            )
        }
        item(key = "restore") {
            HubListItem(
                title = if (busy) workingLabel else restoreLabel,
                subtitle = restoreHint,
                icon = Icons.Rounded.Restore,
                index = 1,
                count = 2,
                enabled = !busy,
                setting = Setting.IMPORT_BACKUP,
                accent = MaterialTheme.colorScheme.tertiary,
                onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.hubReveal(reveal, "restore", 3),
            )
        }
        outcome?.let { result ->
            item(key = "result_header") {
                HubSectionHeader(
                    title = resultTitle,
                    modifier = Modifier.hubReveal(reveal, "result_header", 4),
                )
            }
            item(key = "result") {
                OutcomeCard(outcome = result, modifier = Modifier.hubReveal(reveal, "result", 5))
            }
        }
        item(key = "included_header") {
            HubSectionHeader(
                title = includedTitle,
                modifier = Modifier.hubReveal(reveal, "included_header", 6),
            )
        }
        itemsIndexed(sections, key = { _, section -> "section_${section.name}" }) { index, section
            ->
            HubListItem(
                title = section.label,
                subtitle = section.description,
                icon = Icons.Rounded.Layers,
                index = index,
                count = sections.size,
                enabled = false,
                accent = MaterialTheme.colorScheme.secondary,
                onClick = {},
                trailing = {},
                modifier = Modifier.hubReveal(reveal, "section_${section.name}", 7 + index),
            )
        }
    }

    if (busy) HubProgressDialog(title = pageTitle, message = workingLabel)

    when (val current = picker) {
        BackupPicker.Create -> {
            SectionSheet(
                title = AppStrings.get(R.string.create_backup),
                confirm = AppStrings.get(R.string.s_choose_file),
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
                confirm = AppStrings.get(R.string.s_restore),
                available = BackupSection.entries.filter { it in current.info.sections },
                counts = current.info.counts,
                subtitle =
                    if (current.info.createdAt > 0L)
                        AppStrings.get(R.string.s_created, formatDateTime(current.info.createdAt))
                    else null,
                onConfirm = { selected ->
                    picker = null
                    scope.launch {
                        busy = true
                        try {
                            outcome =
                                try {
                                    BackupOutcome(true, backup.restore(current.file, selected))
                                } catch (e: BackupException) {
                                    BackupOutcome(
                                        false,
                                        e.message ?: AppStrings.get(R.string.s_restore_failed),
                                    )
                                } catch (e: Exception) {
                                    BackupOutcome(
                                        false,
                                        AppStrings.get(
                                            R.string.err_restore_failed_detail,
                                            e.message ?: AppStrings.get(R.string.unknown_error_lc),
                                        ),
                                    )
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
private fun BackupHero(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = remember { MorphShape(Morph(HubGlyphs.Playback, HubGlyphs.Playback), 0f) }
    Surface(
        modifier = modifier.fillMaxWidth().glassCard(RoundedCornerShape(32.dp)),
        shape = RoundedCornerShape(32.dp),
        color = glassContainerColor(colors.secondaryContainer),
        contentColor = glassContentColor(colors.onSecondaryContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.matchParentSize().background(colors.secondary, shape))
                Icon(
                    imageVector = Icons.Rounded.Upload,
                    contentDescription = null,
                    tint = colors.onSecondary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSecondaryContainer.copy(alpha = 0.82f),
                )
            }
        }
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
