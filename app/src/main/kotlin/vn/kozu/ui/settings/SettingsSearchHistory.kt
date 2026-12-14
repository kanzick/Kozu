package vn.kozu.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.bounceClick

class SettingsSearchHistory(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val entries = mutableStateListOf<String>().apply { addAll(load()) }

    val items: List<String>
        get() = entries

    fun add(query: String) {
        val clean = query.replace('\n', ' ').trim()
        if (clean.isEmpty()) return
        entries.removeAll { it.equals(clean, ignoreCase = true) }
        entries.add(0, clean)
        while (entries.size > MAX_ENTRIES) entries.removeAt(entries.lastIndex)
        persist()
    }

    fun remove(query: String) {
        if (entries.remove(query)) persist()
    }

    fun clear() {
        entries.clear()
        persist()
    }

    private fun load(): List<String> =
        prefs.getString(KEY, null)?.split(SEPARATOR)?.filter { it.isNotBlank() }.orEmpty()

    private fun persist() {
        prefs.edit().putString(KEY, entries.joinToString(SEPARATOR)).apply()
    }

    private companion object {
        const val PREFS = "kozu_settings_search"
        const val KEY = "history"
        const val SEPARATOR = "\n"
        const val MAX_ENTRIES = 10
    }
}

@Composable
fun SettingsSearchHistoryList(
    history: SettingsSearchHistory,
    onSelect: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val items = history.items
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            Modifier.navigationBarsPadding().padding(bottom = LocalOverlayBottomInset.current),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.recent_searches),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = history::clear) { Text(stringResource(R.string.clear_all)) }
            }
        }
        itemsIndexed(items, key = { _, item -> item }) { index, item ->
            Surface(
                modifier =
                    Modifier.fillMaxWidth().bounceClick(pressedScale = 0.985f) { onSelect(item) },
                shape = groupShape(index, items.size),
                color = colors.surfaceContainer,
            ) {
                Row(
                    modifier =
                        Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { history.remove(item) }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.remove),
                        )
                    }
                }
            }
        }
    }
}
