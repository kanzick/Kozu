package vn.kozu.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.graphics.shapes.Morph
import vn.kozu.R
import vn.kozu.data.update.UpdateChecker
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassContentColor
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.onboarding.LocalReplayOnboarding
import vn.kozu.ui.theme.MorphShape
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

private data class AboutRow(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val setting: Setting?,
    val onClick: () -> Unit,
)

@Composable
fun AboutPage(onOpenLicenses: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { UpdateChecker.installedVersion(context) }
    var privacyOpen by remember { mutableStateOf(false) }
    val replayOnboarding = LocalReplayOnboarding.current
    val reveal = rememberHubRevealState()

    val linksTitle = stringResource(R.string.settings_links)
    val infoTitle = stringResource(R.string.settings_app_information)
    val rateTitle = stringResource(R.string.rate_kozu)
    val rateSubtitle = stringResource(R.string.s_star_us_on_github)
    val shareTitle = stringResource(R.string.share_app)
    val shareSubtitle = stringResource(R.string.s_recommend_kozu_to_others)
    val privacyTitle = stringResource(R.string.privacy_policy)
    val privacySubtitle = stringResource(R.string.s_how_kozu_handles_your_data)
    val guideTitle = stringResource(R.string.s_setup_guide)
    val guideSubtitle = stringResource(R.string.s_run_the_welcome_wizard_again)
    val licensesTitle = stringResource(R.string.licenses)
    val licensesSubtitle = stringResource(R.string.s_libraries_and_fonts)

    val tiles =
        listOf(
            HubTileData(
                "github",
                "GitHub",
                "kanzick/Kozu",
                Icons.Rounded.Code,
                HubGlyphs.Appearance,
                HubTone.PRIMARY,
            ) {
                context.openLink(GITHUB_URL)
            },
            HubTileData(
                "osu",
                "osu!",
                "osu.ppy.sh",
                Icons.Rounded.Language,
                HubGlyphs.Library,
                HubTone.TERTIARY,
            ) {
                context.openLink(OSU_URL)
            },
        )

    val rows = buildList {
        add(
            AboutRow("rate", Icons.Rounded.Star, rateTitle, rateSubtitle, Setting.RATE_APP) {
                context.openLink(GITHUB_URL)
            }
        )
        add(
            AboutRow("share", Icons.Rounded.Share, shareTitle, shareSubtitle, Setting.SHARE_APP) {
                shareApp(context)
            }
        )
        add(
            AboutRow(
                "privacy",
                Icons.Rounded.Security,
                privacyTitle,
                privacySubtitle,
                Setting.PRIVACY_ENTRY,
            ) {
                privacyOpen = true
            }
        )
        if (replayOnboarding != null) {
            add(
                AboutRow("guide", Icons.Rounded.AutoAwesome, guideTitle, guideSubtitle, null) {
                    replayOnboarding()
                }
            )
        }
        add(
            AboutRow(
                "licenses",
                Icons.Rounded.Layers,
                licensesTitle,
                licensesSubtitle,
                Setting.LICENSES_ENTRY,
            ) {
                onOpenLicenses()
            }
        )
    }
    val accents =
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary,
        )

    HubScaffold(title = stringResource(R.string.about), onBack = onBack) {
        item(key = "hero") {
            AboutHero(version = version, modifier = Modifier.hubReveal(reveal, "hero", 0))
        }
        item(key = "links_header") {
            HubSectionHeader(
                title = linksTitle,
                modifier = Modifier.hubReveal(reveal, "links_header", 1),
            )
        }
        item(key = "links_grid") { HubTileGrid(tiles = tiles, reveal = reveal, orderStart = 2) }
        item(key = "info_header") {
            HubSectionHeader(
                title = infoTitle,
                modifier = Modifier.hubReveal(reveal, "info_header", 4),
            )
        }
        itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
            HubListItem(
                title = row.title,
                subtitle = row.subtitle,
                icon = row.icon,
                index = index,
                count = rows.size,
                onClick = row.onClick,
                accent = accents[index % accents.size],
                setting = row.setting,
                modifier = Modifier.hubReveal(reveal, row.key, 5 + index),
            )
        }
        item(key = "disclaimer") {
            Text(
                text =
                    stringResource(R.string.kozu_is_an_unofficial_fan_project_and_is_not_affilia),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            )
        }
    }

    if (privacyOpen) {
        GlassAlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { privacyOpen = false },
            title = { Text(stringResource(R.string.privacy_policy)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(privacyText(), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { privacyOpen = false }) {
                    Text(stringResource(R.string.close))
                }
            },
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
        context.startActivity(
            Intent.createChooser(send, AppStrings.get(R.string.s_share_kozu))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutHero(version: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val performance = LocalPerformanceMode.current
    val colors = MaterialTheme.colorScheme
    val icon = remember {
        runCatching {
                context.packageManager
                    .getApplicationIcon(context.packageName)
                    .toBitmap(256, 256)
                    .asImageBitmap()
            }
            .getOrNull()
    }
    val morph = remember { Morph(HubGlyphs.Appearance, HubGlyphs.Library) }
    val transition = rememberInfiniteTransition(label = "aboutHero")
    val progress =
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "aboutMorph",
        )
    val spin =
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(tween(durationMillis = 24_000, easing = LinearEasing)),
            label = "aboutSpin",
        )
    Surface(
        modifier = modifier.fillMaxWidth().glassCard(RoundedCornerShape(32.dp)),
        shape = RoundedCornerShape(32.dp),
        color = glassContainerColor(colors.primaryContainer),
        contentColor = glassContentColor(colors.onPrimaryContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(modifier = Modifier.size(156.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier =
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                rotationZ = if (performance) 0f else spin.value
                                shape =
                                    MorphShape(morph, if (performance) 1f else 1f - progress.value)
                                clip = true
                            }
                            .background(colors.primary.copy(alpha = 0.2f))
                )
                Box(
                    modifier =
                        Modifier.size(112.dp)
                            .graphicsLayer {
                                shape = MorphShape(morph, if (performance) 0f else progress.value)
                                clip = true
                            }
                            .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = stringResource(R.string.kozu),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.kozu),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    TAGLINE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                )
            }
            Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                Text(
                    version,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FeatureChip(
                    Icons.Rounded.CloudDownload,
                    AppStrings.get(R.string.online_and_offline),
                )
                FeatureChip(Icons.Rounded.Palette, "Material 3 Expressive")
                FeatureChip(Icons.Rounded.Code, AppStrings.get(R.string.open_source))
            }
        }
    }
}

@Composable
private fun FeatureChip(icon: ImageVector, label: String) {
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
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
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
