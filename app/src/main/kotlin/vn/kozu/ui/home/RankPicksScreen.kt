package vn.kozu.ui.home

import vn.kozu.ui.components.AutoRefreshBox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.components.CenteredHeader
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.LocalTrackActions
import vn.kozu.ui.components.TrackRow
import vn.kozu.ui.components.scrollMotionBlur
import vn.kozu.ui.components.segmentedShape
import vn.kozu.ui.components.tonalBackdrop

/** Every beatmap picked for the player's rank, opened from the arrow on the home section. */
@Composable
fun RankPicksScreen(
    picks: List<Beatmap>,
    targetStars: Double,
    onBack: () -> Unit,
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actions = LocalTrackActions.current
    Column(modifier.fillMaxSize().tonalBackdrop()) {
        CenteredHeader(
            title = stringResource(R.string.picked_for_your_rank),
            leading = {
                HeaderAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    onClick = onBack,
                    startPadding = 0.dp,
                )
            },
            trailing = {},
        )
        Text(
            text = stringResource(R.string.picked_rank_subtitle, targetStars),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        AutoRefreshBox(onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().scrollMotionBlur(),
                contentPadding =
                    PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = LocalOverlayBottomInset.current + 24.dp,
                    ),
            ) {
                itemsIndexed(picks, key = { _, beatmap -> "pick-${beatmap.id}" }) { index, beatmap ->
                    TrackRow(
                        beatmap = beatmap,
                        shape = segmentedShape(index, picks.size),
                        modifier = Modifier.padding(vertical = 1.5.dp),
                        onClick = { actions.play(picks, index) },
                    )
                }
            }
        }
    }
}
