package vn.kozu.ui.settings

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.kozu.R
import vn.kozu.domain.model.ArtworkShape
import vn.kozu.domain.model.IconStyle
import vn.kozu.domain.model.PlaybackIcon
import vn.kozu.domain.model.PlayerLayoutStyle
import vn.kozu.domain.model.SliderStyle
import vn.kozu.domain.model.TransportShape
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.playbackIconVector
import vn.kozu.ui.components.toShape
import vn.kozu.ui.player.PlayerDesignSheet
import vn.kozu.util.AppStrings

@Composable
fun PlayerStylePage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appearance = settings.appearance
    var showDesigns by remember { mutableStateOf(false) }

    SettingsScaffold(title = stringResource(R.string.player_and_mini_player), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_full_player)) {
            navigation(
                Setting.PLAYER_LAYOUT,
                value = appearance.playerLayoutStyle.label,
                onClick = { showDesigns = true },
            )
            dropdown(
                Setting.SLIDER_STYLE,
                appearance.sliderStyle,
                SliderStyle.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(sliderStyle = value) }
            }
            switch(
                Setting.VOLUME_BAR,
                appearance.showVolumeBar,
                enabled = appearance.playerLayoutStyle.supportsVolumeBar,
            ) { enabled ->
                viewModel.updateAppearance { copy(showVolumeBar = enabled) }
            }
            dropdown(
                Setting.PLAYER_ART_SHAPE,
                appearance.playerArtShape,
                ArtworkShape.entries.toList(),
                {
                    if (it == ArtworkShape.DEFAULT) AppStrings.get(R.string.follow_album_art)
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
        SettingsSection(stringResource(R.string.settings_player_bar)) {
            switch(Setting.MINI_CONTROLS, appearance.miniShowControls) { enabled ->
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
        SettingsSection(null) {
            action(Setting.RESET_PLAYER_STYLE, label = AppStrings.get(R.string.reset)) {
                viewModel.updateAppearance {
                    copy(
                        miniShowControls = true,
                        miniShowArtist = true,
                        miniSpinArtwork = true,
                        miniSwipeToSkip = true,
                        playerLayoutStyle = PlayerLayoutStyle.KINETIC,
                        sliderStyle = SliderStyle.WAVY,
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
internal fun ShapeSwatch(shape: ArtworkShape) {
    Surface(
        modifier = Modifier.size(24.dp),
        shape = shape.toShape(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.primary,
    ) {}
}
