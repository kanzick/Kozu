package vn.kozu.game.mania.previewstage.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.game.mania.skin.SkinRecord
import vn.kozu.game.mania.skin.SkinStore
import vn.kozu.ui.components.popupContainerColor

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

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    busy = true
                    try {
                        withContext(Dispatchers.IO) {
                            val name =
                                context.contentResolver
                                    .query(
                                        uri,
                                        arrayOf(OpenableColumns.DISPLAY_NAME),
                                        null,
                                        null,
                                        null,
                                    )
                                    ?.use { cursor ->
                                        if (cursor.moveToFirst()) cursor.getString(0) else null
                                    } ?: "skin.osk"
                            val input =
                                context.contentResolver.openInputStream(uri)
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

    val skinTitle = stringResource(R.string.game_skin)
    val defaultName = stringResource(R.string.game_skin_default)
    val currentName = skins.firstOrNull { it.id == selected }?.name ?: defaultName

    Box {
        GamePill(
            icon = Icons.Rounded.Palette,
            title = skinTitle,
            value = currentName,
            enabled = !busy,
            onClick = { expanded = true },
        )
        DropdownMenu(
            containerColor = popupContainerColor(),
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            SkinChoice(defaultName, selected == null) {
                expanded = false
                select(null)
            }
            skins.forEach { skin ->
                SkinChoice(skin.name, selected == skin.id) {
                    expanded = false
                    select(skin.id)
                }
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.game_skin_import)) },
                leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                onClick = {
                    expanded = false
                    picker.launch(arrayOf("*/*"))
                },
            )
            error?.let {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.game_skin_error, it),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
private fun SkinChoice(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(name) },
        trailingIcon = { if (selected) Icon(Icons.Rounded.Check, contentDescription = null) },
        onClick = onClick,
    )
}
