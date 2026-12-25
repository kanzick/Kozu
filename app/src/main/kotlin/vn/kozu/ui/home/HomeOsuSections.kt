package vn.kozu.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.concurrent.TimeUnit
import vn.kozu.R
import vn.kozu.data.repository.DailyChallenge
import vn.kozu.domain.model.Beatmap
import vn.kozu.ui.components.BeatmapArt
import vn.kozu.ui.components.OsuModeGlyph
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.segmentedShape

private const val OSU_ROW_ARTWORK_DP = 56

@Composable
internal fun OsuDashboardSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Spacer(Modifier.size(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
    }
}

@Composable
internal fun OsuBeatmapRow(
    beatmap: Beatmap,
    index: Int,
    count: Int,
    meta: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, onClick = onClick),
        shape = segmentedShape(index, count, large = 18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BeatmapArt(
                beatmap = beatmap,
                modifier = Modifier.size(OSU_ROW_ARTWORK_DP.dp),
                shape = RoundedCornerShape(12.dp),
                followGlobalShape = false,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OsuModeGlyph(
                        mode = beatmap.modes.minOrNull() ?: 0,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 14.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        beatmap.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    beatmap.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun rankedMeta(beatmap: Beatmap, nowMillis: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes((nowMillis - beatmap.rankedAt).coerceAtLeast(0))
    val ago =
        when {
            beatmap.rankedAt <= 0L -> ""
            minutes < 60 -> stringResource(R.string.osu_minutes_ago, minutes)
            minutes < 60 * 24 -> stringResource(R.string.osu_hours_ago, minutes / 60)
            else -> stringResource(R.string.osu_days_ago, minutes / (60 * 24))
        }
    val by = stringResource(R.string.osu_by_mapper, beatmap.mapper)
    return if (ago.isEmpty()) by else "$by · $ago"
}

@Composable
internal fun popularMeta(beatmap: Beatmap): String =
    stringResource(R.string.osu_by_mapper, beatmap.mapper) +
        " · ♥ " +
        NumberFormat.getIntegerInstance().format(beatmap.favouriteCount)

@Composable
internal fun dailyMeta(daily: DailyChallenge, nowMillis: Long): String {
    val by = stringResource(R.string.osu_by_mapper, daily.beatmap.mapper)
    val minutes = TimeUnit.MILLISECONDS.toMinutes((daily.endsAt - nowMillis).coerceAtLeast(0))
    val left =
        if (minutes >= 60) {
            stringResource(R.string.osu_resets_hours, minutes / 60)
        } else {
            stringResource(R.string.osu_resets_minutes, minutes)
        }
    return if (daily.endsAt <= 0L) by else "$by · $left"
}

@Composable
internal fun OsuModeToggle(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(4) { mode ->
            Box(
                Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (mode == selected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                    )
                    .clickable { onSelect(mode) },
                contentAlignment = Alignment.Center,
            ) {
                OsuModeGlyph(
                    mode = mode,
                    color =
                        if (mode == selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.primary,
                    size = 18.dp,
                )
            }
        }
    }
}
