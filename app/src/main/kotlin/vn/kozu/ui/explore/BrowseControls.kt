package vn.kozu.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.data.repository.CatalogSource
import vn.kozu.domain.model.ActiveBrowseFilter
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.KozuSearchField
import vn.kozu.ui.components.headerIndicatorColor
import vn.kozu.util.AppStrings
import java.text.NumberFormat

@Composable
fun FilterAction(
    active: Boolean,
    onClick: () -> Unit,
) {
    HeaderAction(
        icon = Icons.Rounded.Tune,
        contentDescription = if (active) AppStrings.get(R.string.s_filters_some_active) else AppStrings.get(R.string.filters),
        onClick = onClick,
        startPadding = 0.dp,
        showIndicator = active,
        indicatorColor = if (active) headerIndicatorColor() else MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun BrowseSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    vn.kozu.ui.components.KozuSearchField(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
        placeholder = AppStrings.get(R.string.s_search_or_try_stars_8_ranked_2025),
        modifier = modifier,
    )
}

@Composable
internal fun BrowseSummary(
    ui: BrowseUiState,
    modifier: Modifier = Modifier,
) {
    val total = ui.total
    val count =
        when {
            ui.isLoading -> AppStrings.get(R.string.s_searching)
            total != null -> AppStrings.plural(R.plurals.browse_results_count, total, NumberFormat.getIntegerInstance().format(total))
            ui.items.isNotEmpty() -> AppStrings.plural(R.plurals.browse_results_count, ui.items.size, "${ui.items.size}${if (ui.hasMore) "+" else ""}")
            else -> AppStrings.get(R.string.s_no_results)
        }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = count,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Text(
            text = stringResource(R.string.sorted_by, ui.filters.sort.label),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
internal fun BrowseSourceNote(
    ui: BrowseUiState,
    modifier: Modifier = Modifier,
) {
    if (ui.isLoading || ui.source != CatalogSource.PUBLIC_MIRROR) return
    val text =
        if (ui.ignoredFilters.isEmpty()) {
            AppStrings.get(R.string.s_public_mirror_in_use_add_osu_api_crede)
        } else {
            "Public mirror in use. Not applied: ${ui.ignoredFilters.joinToString(", ")}."
        }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
fun ActiveFilterChips(
    filters: List<ActiveBrowseFilter>,
    onRemove: (ActiveBrowseFilter) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEach { filter ->
            FilterChip(
                selected = true,
                onClick = { onRemove(filter) },
                label = { Text(filter.label, maxLines = 1) },
                trailingIcon = {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.remove_item, filter.label),
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
        TextButton(onClick = onReset) { Text(stringResource(R.string.reset)) }
    }
}
