@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import vn.kozu.R
import vn.kozu.data.mirror.MirrorTestResult
import vn.kozu.domain.model.Mirror
import vn.kozu.domain.model.Mirrors
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.transformTextInput

@Composable
fun AudioSourcesSection(viewModel: SettingsViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val results by viewModel.mirrorResults.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    val mirrors = Mirrors.builtIn + settings.customMirrors
    val addTitle = stringResource(R.string.add_custom_mirror)
    val addDesc = stringResource(R.string.use_id_where)

    SettingsSection(title = stringResource(R.string.audio_sources)) {
        mirrors.forEach { mirror ->
            custom {
                MirrorEntry(
                    mirror = mirror,
                    enabled = mirror.id !in settings.disabledMirrors,
                    result = results[mirror.id],
                    onToggle = { viewModel.setMirrorEnabled(mirror.id, it) },
                    onRemove =
                        if (mirror.builtIn) null else ({ viewModel.removeMirror(mirror.id) }),
                )
            }
        }
        entry(
            icon = Icons.Rounded.Add,
            title = addTitle,
            description = addDesc,
            onClick = { showAdd = true },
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
private fun MirrorEntry(
    mirror: Mirror,
    enabled: Boolean,
    result: MirrorTestResult?,
    onToggle: (Boolean) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val removeLabel = stringResource(R.string.remove)
    val resultText = result?.let {
        "${it.note} · ${it.millis} ms" +
            when (it.previewOk) {
                true -> " · preview ok"
                false -> " · preview failed"
                null -> ""
            }
    }
    PrefItem(
        title = mirror.name,
        description = mirror.downloadUrl.substringAfter("://").substringBefore('/'),
        icon = Icons.Rounded.Public,
        checked = enabled,
        onCheckedChange = onToggle,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRemove != null) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Rounded.Delete, contentDescription = removeLabel)
                    }
                }
                PrefSwitchControl(checked = enabled, enabled = true)
            }
        },
        content =
            if (result != null && resultText != null) {
                {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = resultText,
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (result.reachable) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                null
            },
    )
}

@Composable
private fun AddMirrorDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var download by remember { mutableStateOf("https://") }
    var preview by remember { mutableStateOf("") }
    val nameState = rememberSyncedTextFieldState(name) { name = it }
    val downloadState = rememberSyncedTextFieldState(download) { download = it }
    val previewState = rememberSyncedTextFieldState(preview) { preview = it }
    val valid = name.isNotBlank() && download.startsWith("http") && download.contains("{id}")

    GlassAlertDialog(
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
                    lineLimits =
                        androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    label = { Text(stringResource(R.string.name)) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    state = downloadState,
                    inputTransformation = transformTextInput { it.replace("\n", "").trim() },
                    lineLimits =
                        androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 3),
                    label = { Text(stringResource(R.string.download_url)) },
                    placeholder = { Text("https://example.com/d/{id}") },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    state = previewState,
                    inputTransformation = transformTextInput { it.replace("\n", "").trim() },
                    lineLimits =
                        androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 3),
                    label = { Text(stringResource(R.string.preview_url_optional)) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, download, preview) }, enabled = valid) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
