package vn.kozu.game.mania.gamestage.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.kozu.R
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.popupContainerColor

@Composable
internal fun ModSelectionDialog(
    mods: GameMods,
    onChange: (GameMods) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassAlertDialog(
        containerColor = popupContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.game_mod_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.game_mod_easy),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(GameMod.HT, GameMod.NF).forEach { mod ->
                        FilterChip(
                            selected = mod in mods.enabled,
                            onClick = { onChange(mods.toggle(mod)) },
                            label = { Text(mod.name) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.game_mod_easy_description),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.game_mod_hard),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(GameMod.DT, GameMod.FL, GameMod.HD).forEach { mod ->
                        FilterChip(
                            selected = mod in mods.enabled,
                            onClick = { onChange(mods.toggle(mod)) },
                            label = { Text(mod.name) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.game_mod_hard_description),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (GameMod.HD in mods.enabled && GameMod.FL in mods.enabled) {
                    Text(
                        stringResource(R.string.game_mod_hidden_combination),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    stringResource(R.string.game_mod_multiplier, mods.scoreMultiplier),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
        dismissButton = {
            TextButton(onClick = { onChange(GameMods()) }) {
                Text(stringResource(R.string.game_mod_clear))
            }
        },
    )
}
