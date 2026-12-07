package vn.kozu.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import vn.kozu.R
import vn.kozu.data.update.UpdateChecker
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.onboarding.LocalReplayOnboarding
import vn.kozu.util.AppStrings

private const val GITHUB_URL = "https://github.com/kanzick/Kozu"
private const val OSU_URL = "https://osu.ppy.sh"
private const val TAGLINE = "Simple osu! music player."

private fun privacyText(): String =
    AppStrings.get(R.string.s_kozu_does_not_include_ads_analytics_or) +
        AppStrings.get(R.string.s_your_settings_favorites_playlists_list) +
        AppStrings.get(R.string.s_osu_osu_ppy_sh_and_assets_ppy_sh_for_t) +
        AppStrings.get(R.string.s_if_you_sign_in_with_osu_the_access_tok) +
        AppStrings.get(R.string.s_uninstalling_app_removes_all_of_its_lo)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutPage(
    onOpenLicenses: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember { UpdateChecker.installedVersion(context) }
    var privacyOpen by remember { mutableStateOf(false) }

    val replayOnboarding = LocalReplayOnboarding.current

    SettingsScaffold(title = stringResource(R.string.about), onBack = onBack) {
        SettingsSection(null) {
            custom { shape -> HeroCard(shape, version) }
        }
        SettingsSection(stringResource(R.string.settings_links)) {
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Code, "GitHub", "kanzick/Kozu") { context.openLink(GITHUB_URL) }
            }
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Language, "osu!", "osu.ppy.sh") { context.openLink(OSU_URL) }
            }
        }
        SettingsSection(stringResource(R.string.settings_app_information)) {
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Star, AppStrings.get(R.string.rate_kozu), AppStrings.get(R.string.s_star_us_on_github), Setting.RATE_APP) {
                    context.openLink(GITHUB_URL)
                }
            }
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Share, AppStrings.get(R.string.share_app), AppStrings.get(R.string.s_recommend_kozu_to_others), Setting.SHARE_APP) {
                    shareApp(context)
                }
            }
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Security, AppStrings.get(R.string.privacy_policy), AppStrings.get(R.string.s_how_kozu_handles_your_data), Setting.PRIVACY_ENTRY) {
                    privacyOpen = true
                }
            }
            if (replayOnboarding != null) {
                custom { shape ->
                    LinkItem(shape, Icons.Rounded.Star, AppStrings.get(R.string.s_setup_guide), AppStrings.get(R.string.s_run_the_welcome_wizard_again)) { replayOnboarding() }
                }
            }
            custom { shape ->
                LinkItem(shape, Icons.Rounded.Layers, AppStrings.get(R.string.licenses), AppStrings.get(R.string.s_libraries_and_fonts), Setting.LICENSES_ENTRY) {
                    onOpenLicenses()
                }
            }
        }
        Text(
            text = stringResource(R.string.kozu_is_an_unofficial_fan_project_and_is_not_affilia),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }

    if (privacyOpen) {
        AlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { privacyOpen = false },
            title = { Text(stringResource(R.string.privacy_policy)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(privacyText(), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { privacyOpen = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

private fun shareApp(context: Context) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Kozu")
            .putExtra(Intent.EXTRA_TEXT, "Kozu: $TAGLINE $GITHUB_URL")
    try {
        context.startActivity(Intent.createChooser(send, AppStrings.get(R.string.s_share_kozu)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(
    shape: Shape,
    version: String,
) {
    val context = LocalContext.current
    val icon =
        remember {
            runCatching {
                context.packageManager
                    .getApplicationIcon(context.packageName)
                    .toBitmap(192, 192)
                    .asImageBitmap()
            }.getOrNull()
        }
    val colors = MaterialTheme.colorScheme
    SettingCard(setting = null, shape = shape, onClick = null) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary))),
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(132.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                        .size(88.dp)
                        .clip(RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        Image(bitmap = icon, contentDescription = stringResource(R.string.kozu), modifier = Modifier.size(88.dp))
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(44.dp))
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
                    shape = CircleShape,
                    color = colors.surface.copy(alpha = 0.88f),
                    contentColor = colors.onSurface,
                ) {
                    Text(version, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(stringResource(R.string.kozu), style = MaterialTheme.typography.headlineLarge)
                Text(
                    TAGLINE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                FeatureChip(Icons.Rounded.CloudDownload, AppStrings.get(R.string.online_and_offline))
                FeatureChip(Icons.Rounded.Palette, "Material 3 Expressive")
                FeatureChip(Icons.Rounded.Code, AppStrings.get(R.string.open_source))
            }
        }
    }
}

@Composable
private fun FeatureChip(
    icon: ImageVector,
    label: String,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun LinkItem(
    shape: Shape,
    icon: ImageVector,
    title: String,
    subtitle: String,
    setting: Setting? = null,
    onClick: () -> Unit,
) {
    SettingCard(setting = setting, shape = shape, onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(icon)
            Spacer(Modifier.width(14.dp))
            ItemText(title, subtitle, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
