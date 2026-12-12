package vn.kozu.ui.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.domain.model.BrowseExtra
import vn.kozu.domain.model.BrowseFilters
import vn.kozu.domain.model.BrowseGeneral
import vn.kozu.domain.model.BrowseGenre
import vn.kozu.domain.model.BrowseLanguage
import vn.kozu.domain.model.BrowsePlayed
import vn.kozu.domain.model.BrowseRank
import vn.kozu.domain.model.BrowseSortField
import vn.kozu.domain.model.BrowseStatus
import vn.kozu.domain.model.ModeFilter
import vn.kozu.ui.components.DirectionChip
import vn.kozu.ui.components.FilterSection
import vn.kozu.ui.components.KozuFilterSheet
import vn.kozu.ui.components.LocalIsSupporter
import vn.kozu.ui.components.MultiChoiceChips
import vn.kozu.ui.components.SingleChoiceChips
import vn.kozu.ui.components.toggled
import vn.kozu.util.AppStrings

@Composable
fun BrowseFilterSheet(
    initial: BrowseFilters,
    isLoggedIn: Boolean,
    modeLocked: Boolean = false,
    resetDefaults: BrowseFilters = initial.resetFilters(),
    onDismiss: () -> Unit,
    onApply: (BrowseFilters) -> Unit,
) {
    var draft by
        remember(initial, modeLocked) {
            mutableStateOf(if (modeLocked) initial.copy(mode = ModeFilter.MANIA) else initial)
        }
    val resetTarget = if (modeLocked) resetDefaults.copy(mode = ModeFilter.MANIA) else resetDefaults
    val isSupporter = LocalIsSupporter.current
    KozuFilterSheet(
        title = stringResource(R.string.filters),
        resetEnabled = draft != resetTarget,
        onReset = { draft = resetTarget },
        onApply = { onApply(if (modeLocked) draft.copy(mode = ModeFilter.MANIA) else draft) },
        onDismiss = onDismiss,
    ) {
        FilterSection(AppStrings.get(R.string.lazer_filter_mode)) {
            SingleChoiceChips(ModeFilter.entries, draft.mode, { it.label }, enabled = !modeLocked) {
                draft = draft.copy(mode = it)
            }
        }
        FilterSection(AppStrings.get(R.string.lazer_filter_status)) {
            val statusOptions = buildList {
                addAll(
                    listOf(
                        BrowseStatus.HAS_LEADERBOARD,
                        BrowseStatus.RANKED,
                        BrowseStatus.QUALIFIED,
                        BrowseStatus.LOVED,
                        BrowseStatus.PENDING,
                        BrowseStatus.WIP,
                        BrowseStatus.GRAVEYARD,
                        BrowseStatus.ANY,
                    ),
                )
                if (isLoggedIn) addAll(listOf(BrowseStatus.FAVOURITES, BrowseStatus.MINE))
            }
            MultiChoiceChips(
                options = statusOptions,
                selected = draft.effectiveStatuses,
                label = { it.label },
            ) { option ->
                val selected = draft.effectiveStatuses
                val changed =
                    when {
                        option == BrowseStatus.ANY -> setOf(BrowseStatus.ANY)
                        BrowseStatus.ANY in selected -> setOf(option)
                        option in selected -> selected - option
                        else -> selected + option
                    }
                draft =
                    draft.copy(
                        status = BrowseStatus.ANY,
                        statusFilters = normalizeBrowseStatusSelection(changed),
                    )
            }
        }
        FilterSection(AppStrings.get(R.string.s_genre)) {
            SingleChoiceChips(BrowseGenre.entries, draft.genre, { it.label }) {
                draft = draft.copy(genre = it)
            }
        }
        FilterSection(AppStrings.get(R.string.language)) {
            SingleChoiceChips(BrowseLanguage.entries, draft.language, { it.label }) {
                draft = draft.copy(language = it)
            }
        }
        FilterSection(AppStrings.get(R.string.s_extra)) {
            MultiChoiceChips(BrowseExtra.entries, draft.extras, { it.label }) {
                draft = draft.copy(extras = draft.extras.toggled(it))
            }
        }
        FilterSection(AppStrings.get(R.string.s_general)) {
            MultiChoiceChips(
                options = BrowseGeneral.entries.filter { isLoggedIn || !it.requiresLogin },
                selected = draft.general,
                label = { it.label },
            ) {
                draft = draft.copy(general = draft.general.toggled(it))
            }
        }
        if (isLoggedIn) {
            FilterSection(
                title = AppStrings.get(R.string.played),
                hint = if (isSupporter) null else AppStrings.get(R.string.s_osu_supporter_feature),
            ) {
                SingleChoiceChips(BrowsePlayed.entries, draft.played, { it.label }) {
                    draft = draft.copy(played = it)
                }
            }
            FilterSection(
                title = AppStrings.get(R.string.rank_achieved),
                hint = if (isSupporter) null else AppStrings.get(R.string.s_osu_supporter_feature),
            ) {
                MultiChoiceChips(BrowseRank.entries, draft.ranks, { it.label }) {
                    draft = draft.copy(ranks = draft.ranks.toggled(it))
                }
            }
        }
        FilterSection(AppStrings.get(R.string.content)) {
            MultiChoiceChips(
                listOf(true),
                if (draft.explicit) setOf(true) else emptySet(),
                { AppStrings.get(R.string.show_explicit_content) },
            ) {
                draft = draft.copy(explicit = !draft.explicit)
            }
        }
        FilterSection(AppStrings.get(R.string.sort)) {
            SingleChoiceChips(BrowseSortField.entries, draft.sort.option, { it.label }) {
                draft = draft.copy(sortField = it)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectionChip(
                    label = AppStrings.get(R.string.descending),
                    selected = !draft.ascending,
                    ascending = false,
                ) {
                    draft = draft.copy(ascending = false)
                }
                DirectionChip(
                    label = AppStrings.get(R.string.ascending),
                    selected = draft.ascending,
                    ascending = true,
                ) {
                    draft = draft.copy(ascending = true)
                }
            }
        }
    }
}

private fun normalizeBrowseStatusSelection(selection: Set<BrowseStatus>): Set<BrowseStatus> {
    val specific = selection - BrowseStatus.ANY
    if (specific.isEmpty()) return setOf(BrowseStatus.ANY)
    val normalized =
        if (BrowseStatus.HAS_LEADERBOARD in specific) {
            specific -
                setOf(
                    BrowseStatus.RANKED,
                    BrowseStatus.QUALIFIED,
                    BrowseStatus.LOVED,
                    BrowseStatus.APPROVED,
                )
        } else {
            specific
        }
    return normalized.ifEmpty { setOf(BrowseStatus.ANY) }
}
