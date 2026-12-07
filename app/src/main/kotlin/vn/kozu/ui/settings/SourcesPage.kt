@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import vn.kozu.R
import vn.kozu.data.mirror.MirrorTestResult
import vn.kozu.domain.model.Mirror
import vn.kozu.domain.model.Mirrors
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.transformTextInput

@Composable
fun SourcesPage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val results by viewModel.mirrorResults.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val official by viewModel.officialPreview.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    val mirrors = Mirrors.builtIn + settings.customMirrors

    SettingsScaffold(
        title = stringResource(R.string.sources),
        onBack = onBack,
        onRefresh = {
            viewModel.testMirrors()
            delay(150)
            viewModel.testing.first { !it }
        },
    ) {
        SettingsGroup(
            title = null,
            items =
                listOf({
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.how_kozu_finds_audio), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.full_song_mode_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PrimaryPill(
                                if (testing) stringResource(R.string.settings_testing) else stringResource(R.string.settings_test_sources),
                                enabled = !testing,
                            ) { viewModel.testMirrors() }
                            Spacer(Modifier.width(12.dp))
                            when (official) {
                                true -> {
                                    Text(
                                        stringResource(R.string.osu_preview_reachable),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                false -> {
                                    Text(
                                        stringResource(R.string.osu_preview_unreachable),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }

                                null -> {}
                            }
                        }
                    }
                }),
        )
        Spacer(Modifier.height(24.dp))
        SettingsGroup(
            title = stringResource(R.string.mirrors),
            items =
                mirrors.map { mirror ->
                    @Composable {
                        MirrorRow(
                            mirror = mirror,
                            enabled = mirror.id !in settings.disabledMirrors,
                            result = results[mirror.id],
                            onToggle = { viewModel.setMirrorEnabled(mirror.id, it) },
                            onRemove = if (mirror.builtIn) null else ({ viewModel.removeMirror(mirror.id) }),
                        )
                    }
                } +
                    listOf<@Composable () -> Unit>({
                        ActionRow(
                            stringResource(R.string.settings_add_custom_mirror),
                            stringResource(R.string.settings_use_id_where_the_beatmapset_id_goes),
                            { showAdd = true },
                        )
                    }),
        )
    }

    if (showAdd) {
        AddMirrorDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, download, preview ->
                showAdd = false
                viewModel.addMirror(name, download, preview)
            },
        )
    }
}

@Composable
private fun MirrorRow(
    mirror: Mirror,
    enabled: Boolean,
    result: MirrorTestResult?,
    onToggle: (Boolean) -> Unit,
    onRemove: (() -> Unit)?,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(mirror.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    mirror.downloadUrl.substringAfter("://").substringBefore('/'),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
        if (result != null) {
            Spacer(Modifier.height(6.dp))
            val color = if (result.reachable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Text(
                "${result.note} · ${result.millis} ms" +
                    when (result.previewOk) {
                        true -> " · preview ok"
                        false -> " · preview failed"
                        null -> ""
                    },
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
        if (onRemove != null) {
            TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) }
        }
    }
}

@Composable
private fun AddMirrorDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var download by remember { mutableStateOf("https://") }
    var preview by remember { mutableStateOf("") }
    val nameState = rememberSyncedTextFieldState(name) { name = it }
    val downloadState = rememberSyncedTextFieldState(download) { download = it }
    val previewState = rememberSyncedTextFieldState(preview) { preview = it }
    val valid = name.isNotBlank() && download.startsWith("http") && download.contains("{id}")

    AlertDialog(
        containerColor = popupContainerColor(),
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.add_mirror)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    state = nameState,
                    inputTransformation = transformTextInput { it.take(30) },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    label = { Text(stringResource(R.string.name)) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    state = downloadState,
                    inputTransformation = transformTextInput { it.replace("\n", "").trim() },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 3),
                    label = { Text(stringResource(R.string.download_url)) },
                    placeholder = { Text("https://example.com/d/{id}") },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    state = previewState,
                    inputTransformation = transformTextInput { it.replace("\n", "").trim() },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 3),
                    label = { Text(stringResource(R.string.preview_url_optional)) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, download, preview) }, enabled = valid) { Text(stringResource(R.string.add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
