package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import vn.kozu.R
import vn.kozu.domain.model.AppearancePrefs
import vn.kozu.domain.model.ArtworkShape
import vn.kozu.domain.model.Beatmap
import vn.kozu.domain.model.IconStyle
import vn.kozu.domain.model.MiniPlayerColors
import vn.kozu.domain.model.MiniPlayerProgress
import vn.kozu.domain.model.MiniPlayerStyle
import vn.kozu.domain.model.PlaybackIcon
import vn.kozu.domain.model.PlayerLayoutStyle
import vn.kozu.domain.model.SliderStyle
import vn.kozu.domain.model.TransportShape
import vn.kozu.ui.components.WavySlider
import vn.kozu.ui.components.playbackIconVector
import vn.kozu.ui.components.toShape
import vn.kozu.ui.player.MiniPlayer
import vn.kozu.ui.player.PlayerDesignSheet
import vn.kozu.util.AppStrings

@Composable
fun PlayerStylePage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appearance = settings.appearance
    var showDesigns by remember { mutableStateOf(false) }

    SettingsScaffold(title = stringResource(R.string.player_and_mini_player), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_live_preview)) {
            custom { shape -> PlayerPreviewCard(shape, appearance.sliderStyle) }
        }
        SettingsSection(stringResource(R.string.settings_player_bar)) {
            dropdown(
                Setting.MINI_STYLE,
                appearance.miniStyle,
                MiniPlayerStyle.entries.toList(),
                { it.label },
                description = appearance.miniStyle.description,
            ) { value ->
                viewModel.updateAppearance { copy(miniStyle = value) }
            }
            dropdown(
                Setting.MINI_COLORS,
                appearance.miniColors,
                MiniPlayerColors.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(miniColors = value) }
            }
            dropdown(
                Setting.MINI_PROGRESS,
                appearance.miniProgress,
                MiniPlayerProgress.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(miniProgress = value) }
            }
            dropdown(
                Setting.MINI_ART_SHAPE,
                appearance.miniArtShape,
                ArtworkShape.entries.toList(),
                {
                    if (it == ArtworkShape.DEFAULT)
                        AppStrings.get(R.string.s_follow_album_art_shape)
                    else it.label
                },
                leading = { value -> ShapeSwatch(value) },
            ) { value ->
                viewModel.updateAppearance { copy(miniArtShape = value) }
            }
            slider(
                Setting.MINI_CORNER,
                appearance.miniCorner.coerceIn(0, AppearancePrefs.MINI_CORNER_MAX).toFloat(),
                0f..AppearancePrefs.MINI_CORNER_MAX.toFloat(),
                valueLabel = { "${it.toInt()} dp" },
                unit = 1f,
            ) { value ->
                viewModel.updateAppearance {
                    copy(miniCorner = value.toInt().coerceIn(0, AppearancePrefs.MINI_CORNER_MAX))
                }
            }
            switch(
                Setting.MINI_CONTROLS,
                appearance.miniShowControls,
                enabled = appearance.miniStyle != MiniPlayerStyle.MINIMAL,
            ) { enabled ->
                viewModel.updateAppearance { copy(miniShowControls = enabled) }
            }
            switch(Setting.MINI_ARTIST, appearance.miniShowArtist) { enabled ->
                viewModel.updateAppearance { copy(miniShowArtist = enabled) }
            }
            switch(
                Setting.MINI_SPIN,
                appearance.miniSpinArtwork,
                enabled = !settings.performanceMode,
            ) { enabled ->
                viewModel.updateAppearance { copy(miniSpinArtwork = enabled) }
            }
            switch(Setting.MINI_SWIPE, appearance.miniSwipeToSkip) { enabled ->
                viewModel.updateAppearance { copy(miniSwipeToSkip = enabled) }
            }
        }
        SettingsSection(stringResource(R.string.settings_full_player)) {
            navigation(
                Setting.PLAYER_LAYOUT,
                value = appearance.playerLayoutStyle.label,
                description = appearance.playerLayoutStyle.description,
                onClick = { showDesigns = true },
            )
            dropdown(
                Setting.PLAYER_ART_SHAPE,
                appearance.playerArtShape,
                ArtworkShape.entries.toList(),
                {
                    if (it == ArtworkShape.DEFAULT)
                        AppStrings.get(R.string.s_follow_album_art_shape)
                    else it.label
                },
                leading = { value -> ShapeSwatch(value) },
            ) { value ->
                viewModel.updateAppearance { copy(playerArtShape = value) }
            }
            dropdown(
                Setting.TRANSPORT_SHAPE,
                appearance.transportShape,
                TransportShape.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(transportShape = value) }
            }
            dropdown(
                Setting.ICON_STYLE,
                appearance.iconStyle,
                vn.kozu.domain.model.IconStyle.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(iconStyle = value) }
            }
            dropdown(
                Setting.PLAYBACK_ICON,
                settings.playbackIcon,
                PlaybackIcon.entries.toList(),
                { it.label },
                leading = { icon ->
                    Icon(
                        imageVector = playbackIconVector(icon, isPlaying = false),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                },
            ) { icon ->
                viewModel.save { setPlaybackIcon(icon) }
            }
            switch(
                Setting.VOLUME_BAR,
                appearance.showVolumeBar,
                enabled = appearance.playerLayoutStyle.supportsVolumeBar,
            ) { enabled ->
                viewModel.updateAppearance { copy(showVolumeBar = enabled) }
            }
            switch(Setting.TOGGLE_ROW, appearance.showToggleRow) { enabled ->
                viewModel.updateAppearance { copy(showToggleRow = enabled) }
            }
            switch(Setting.SHOW_FILE_INFO, settings.showFileInfo) { enabled ->
                viewModel.save { setShowFileInfo(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.background)) {
            switch(Setting.BLUR_PLAYER, settings.blurPlayer, enabled = !settings.performanceMode) {
                enabled ->
                viewModel.save { setBlurPlayer(enabled) }
            }
            slider(
                Setting.BLUR_INTENSITY,
                settings.blurIntensity.toFloat(),
                0f..120f,
                valueLabel = { "${it.toInt()} dp" },
                enabled = settings.blurPlayer && !settings.performanceMode,
                unit = 5f,
            ) { value ->
                viewModel.save { setBlurIntensity(value.toInt()) }
            }
        }
        SettingsSection(null) {
            action(Setting.RESET_PLAYER_STYLE, label = AppStrings.get(R.string.reset)) {
                viewModel.updateAppearance {
                    copy(
                        miniStyle = MiniPlayerStyle.FLOATING,
                        miniColors = MiniPlayerColors.GRADIENT,
                        miniProgress = MiniPlayerProgress.RING,
                        miniArtShape = ArtworkShape.CIRCLE,
                        miniCorner = 32,
                        miniShowControls = true,
                        miniShowArtist = true,
                        miniSpinArtwork = true,
                        miniSwipeToSkip = true,
                        playerLayoutStyle = PlayerLayoutStyle.CLASSIC,
                        showVolumeBar = true,
                        playerArtShape = ArtworkShape.DEFAULT,
                        transportShape = TransportShape.PILL,
                        iconStyle = vn.kozu.domain.model.IconStyle.ROUNDED,
                        showToggleRow = true,
                    )
                }
            }
        }
    }

    if (showDesigns) {
        vn.kozu.ui.player.PlayerDesignSheet(
            selected = appearance.playerLayoutStyle,
            onSelect = { style ->
                viewModel.updateAppearance { copy(playerLayoutStyle = style) }
                showDesigns = false
            },
            onDismiss = { showDesigns = false },
        )
    }
}

@Composable
private fun PlayerPreviewCard(shape: Shape, sliderStyle: SliderStyle) {
    val sample = remember {
        Beatmap(id = 0L, title = "Dracula (feat. JENNIE)", artist = "Tame Impala")
    }
    val duration = remember { MutableStateFlow(214_000L) }
    val position = remember { MutableStateFlow(68_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(400)
            position.value = (position.value + 400L) % duration.value
        }
    }
    var seek by remember { mutableFloatStateOf(0.3f) }

    SettingCard(setting = null, shape = shape, onClick = null) {
        Column(Modifier.padding(vertical = 14.dp)) {
            MiniPlayer(
                beatmap = sample,
                isPlaying = true,
                position = position,
                duration = duration,
                onOpen = {},
                onPlayPause = {},
                onPrevious = {},
                onNext = {},
                onDismiss = {},
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.padding(horizontal = 22.dp)) {
                WavySlider(
                    progress = seek,
                    isPlaying = true,
                    onScrub = { seek = it },
                    onScrubFinished = { seek = it },
                    activeColor = MaterialTheme.colorScheme.primary,
                    inactiveColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    style = sliderStyle,
                )
            }
        }
    }
}

@Composable
internal fun ShapeSwatch(shape: ArtworkShape) {
    Surface(
        modifier = Modifier.size(24.dp),
        shape = shape.toShape(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.primary,
    ) {}
}
