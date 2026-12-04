package vn.kozu.game.mania.previewstage.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.game.mania.skin.SkinRecord
import vn.kozu.game.mania.skin.SkinStore
import vn.kozu.ui.components.bounceClick

@Composable
internal fun SkinSelector(store: SkinStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var skins by remember(store) { mutableStateOf<List<SkinRecord>>(emptyList()) }
    var selected by remember(store) { mutableStateOf<String?>(null) }
    var busy by remember(store) { mutableStateOf(true) }
    var error by remember(store) { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        val state = withContext(Dispatchers.IO) { store.list() to store.selectedId() }
        skins = state.first
        selected = state.second
    }

    LaunchedEffect(store) {
        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            busy = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) {
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            } ?: "skin.osk"
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw java.io.IOException("Cannot open selected file")
                        input.use { store.import(it, name) }
                    }
                    refresh()
                    error = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                } finally {
                    busy = false
                }
            }
        }
    }

    fun select(id: String?) {
        scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) { store.select(id) }
                selected = id
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                .bounceClick(pressedScale = 0.99f) { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.game_skin), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(if (expanded) R.string.hide else R.string.show), style = MaterialTheme.typography.labelMedium)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) {
                    Text(stringResource(R.string.game_skin_import))
                }
                SkinChoice(stringResource(R.string.game_skin_default), selected == null, !busy) { select(null) }
                skins.forEach { skin ->
                    SkinChoice(skin.name, selected == skin.id, !busy) { select(skin.id) }
                }
                error?.let {
                    Text(
                        stringResource(R.string.game_skin_error, it),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SkinChoice(name: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
        Text(name, modifier = Modifier.weight(1f))
    }
}
