package vn.kozu.ui.player

import androidx.compose.runtime.Composable
import vn.kozu.R
import vn.kozu.domain.model.PlayerLayoutStyle
import vn.kozu.util.AppStrings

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
