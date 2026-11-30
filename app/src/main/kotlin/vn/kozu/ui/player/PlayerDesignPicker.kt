package vn.kozu.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import vn.kozu.R
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.PlayerLayoutStyle
import vn.kozu.player.RepeatState
import vn.kozu.util.AppStrings

@Composable
fun PlayerDesignLivePreview(
    style: PlayerLayoutStyle,
    modifier: Modifier = Modifier,
) {
    val beatmap =
        remember {
            Beatmap(
                id = 0L,
                title = "PASSO BEM SOLTO",
                artist = "ATLXS",
                mapper = "Kozu",
            )
        }
    val position = remember { MutableStateFlow(40_000L) }
    val duration = remember { MutableStateFlow(103_000L) }
    var playing by remember { mutableStateOf(false) }
    var favorite by remember { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(false) }
    var repeat by remember { mutableStateOf(RepeatState.OFF) }
    var sleepActive by remember { mutableStateOf(false) }

    val previewUi =
        remember(beatmap, position, duration, playing, favorite, shuffle, repeat, sleepActive) {
            PlayerUi(
                beatmap = beatmap,
                title = beatmap.title,
                artist = beatmap.artist,
                mapper = beatmap.mapper,
                queueLabel = null,
                isPlaying = playing,
                isFavorite = favorite,
                shuffle = shuffle,
                repeat = repeat,
                position = position,
                duration = duration,
                fileInfo = "OPUS",
                sleepActive = sleepActive,
                animated = false,
                compact = true,
                artShape = RoundedCornerShape(24.dp),
                useOriginalArtwork = false,
                coverScale = 1f,
                artworkSwipe = false,
                showToggleRow = true,
                showVolume = false,
                onClose = {},
                onQueue = {},
                onSleep = { sleepActive = !sleepActive },
                onMore = {},
                onPlayPause = { playing = !playing },
                onPrevious = {},
                onNext = {},
                onSeek = { position.value = it.coerceIn(0L, duration.value) },
                onShuffle = { shuffle = !shuffle },
                onRepeat = {
                    repeat =
                        when (repeat) {
                            RepeatState.OFF -> RepeatState.ALL
                            RepeatState.ALL -> RepeatState.ONE
                            RepeatState.ONE -> RepeatState.OFF
                        }
                },
                onFavorite = { favorite = !favorite },
                onShare = {},
                onArtist = {},
                onMapper = {},
                previewMode = true,
            )
        }

    Surface(
        modifier = modifier.clip(RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(Modifier.fillMaxSize()) {
            PlayerDesignContent(design = style, ui = previewUi)
        }
    }
}

@Composable
fun PlayerDesignSheet(
    selected: PlayerLayoutStyle,
    onSelect: (PlayerLayoutStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    vn.kozu.ui.settings.OptionSheet(
        title = AppStrings.get(R.string.s_player_design_2),
        options = PlayerLayoutStyle.entries.toList(),
        selected = selected,
        label = { it.label },
        onSelect = { style ->
            onSelect(style)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
