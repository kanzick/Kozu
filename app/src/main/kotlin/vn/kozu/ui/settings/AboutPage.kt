package vn.kozu.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import coil3.compose.AsyncImage
import vn.kozu.MainApplication
import vn.kozu.R
import vn.kozu.data.update.Contributor
import vn.kozu.data.update.UpdateChecker
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.InlineLoading
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.onboarding.LocalReplayOnboarding
import vn.kozu.ui.theme.MorphShape
import vn.kozu.util.AppStrings

private const val OSU_CREATOR_AVATAR_URL = "https://a.ppy.sh/2"
private const val GITHUB_URL = "https://github.com/kanzick/Kozu"
private const val ISSUES_URL = "https://github.com/kanzick/Kozu/issues"
private const val CONTRIBUTORS_URL = "https://github.com/kanzick/Kozu/graphs/contributors"
private const val OSU_URL = "https://osu.ppy.sh"
private const val LEAD_LOGIN = "kanzick"

// Contact links shown on the lead developer card. Edit these two lines to change them.
private const val LEAD_GITHUB_URL = "https://github.com/kanzick"
private const val LEAD_DISCORD_URL = "https://discord.com/users/1134460613192601610"
private const val CONTRIBUTORS_SHOWN = 12

private fun privacyText(): String =
    AppStrings.get(R.string.kozu_not_include) +
        AppStrings.get(R.string.settings_favorites_playlists) +
        AppStrings.get(R.string.osu_osu_ppy) +
        AppStrings.get(R.string.sign_osu_access) +
        AppStrings.get(R.string.uninstalling_app_removes)

private enum class LinkTone {
    PRIMARY,
    TERTIARY,
    NEUTRAL,
}

@Immutable
private class LinkTileData(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val tone: LinkTone,
    val onClick: () -> Unit,
)

@Composable
fun AboutPage(onOpenLicenses: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val updates = remember { (context.applicationContext as MainApplication).container.updates }
    val version = remember { UpdateChecker.installedVersion(context) }
    var privacyOpen by remember { mutableStateOf(false) }
    val replayOnboarding = LocalReplayOnboarding.current
    val reveal = rememberHubRevealState()
    val listState = rememberLazyListState()
    val titleVisible by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    var contributors by remember { mutableStateOf<List<Contributor>?>(null) }
    LaunchedEffect(Unit) { contributors = updates.contributors() }

    val tiles =
        listOf(
            LinkTileData("github", Icons.Rounded.Code, "GitHub", LinkTone.PRIMARY) {
                context.openLink(GITHUB_URL)
            },
            LinkTileData("osu", Icons.Rounded.Language, "osu!", LinkTone.NEUTRAL) {
                context.openLink(OSU_URL)
            },
            LinkTileData(
                "issues",
                Icons.Rounded.BugReport,
                stringResource(R.string.about_issues),
                LinkTone.NEUTRAL,
            ) {
                context.openLink(ISSUES_URL)
            },
            LinkTileData(
                "rate",
                Icons.Rounded.Star,
                stringResource(R.string.about_rate),
                LinkTone.TERTIARY,
            ) {
                context.openLink(GITHUB_URL)
            },
            LinkTileData(
                "share",
                Icons.Rounded.Share,
                stringResource(R.string.about_share),
                LinkTone.NEUTRAL,
            ) {
                shareApp(context)
            },
            LinkTileData(
                "privacy",
                Icons.Rounded.Security,
                stringResource(R.string.about_privacy),
                LinkTone.NEUTRAL,
            ) {
                privacyOpen = true
            },
        )

    HubScaffold(
        title = stringResource(R.string.about),
        onBack = onBack,
        compact = true,
        titleVisible = titleVisible,
        listState = listState,
        onRefresh = { contributors = updates.contributors() },
    ) {
        item(key = "hero") {
            AboutHero(version = version, modifier = Modifier.hubReveal(reveal, "hero", 0))
        }
        item(key = "links_header") {
            HubSectionHeader(
                title = stringResource(R.string.settings_links),
                modifier = Modifier.hubReveal(reveal, "links_header", 1),
            )
        }
        tiles.chunked(3).forEachIndexed { row, group ->
            item(key = "links_$row") {
                Row(
                    modifier =
                        Modifier.fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    group.forEachIndexed { column, tile ->
                        LinkTile(
                            tile = tile,
                            modifier =
                                Modifier.weight(1f)
                                    .fillMaxHeight()
                                    .hubReveal(reveal, tile.key, 2 + row * 3 + column),
                        )
                    }
                }
            }
        }
        item(key = "project_header") {
            HubSectionHeader(
                title = stringResource(R.string.about_project),
                modifier = Modifier.hubReveal(reveal, "project_header", 8),
            )
        }
        item(key = "project_cards") {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (replayOnboarding != null) {
                    ProjectCard(
                        icon = Icons.Rounded.AutoAwesome,
                        glyph = HubGlyphs.Appearance,
                        title = stringResource(R.string.setup_guide),
                        subtitle = stringResource(R.string.run_welcome_wizard),
                        onClick = { replayOnboarding() },
                        modifier =
                            Modifier.weight(1f).fillMaxHeight().hubReveal(reveal, "guide", 9),
                    )
                }
                ProjectCard(
                    icon = Icons.Rounded.Layers,
                    glyph = HubGlyphs.Burst,
                    title = stringResource(R.string.licenses),
                    subtitle = stringResource(R.string.libraries_fonts),
                    onClick = onOpenLicenses,
                    modifier =
                        Modifier.weight(1f).fillMaxHeight().hubReveal(reveal, "licenses", 10),
                )
            }
        }
        item(key = "lead") {
            LeadDeveloperCard(
                avatar =
                    contributors?.firstOrNull { it.login == LEAD_LOGIN }?.avatarUrl
                        ?: "https://github.com/$LEAD_LOGIN.png",
                onGithub = { context.openLink(LEAD_GITHUB_URL) },
                onDiscord = { context.openLink(LEAD_DISCORD_URL) },
                modifier = Modifier.padding(top = 10.dp).hubReveal(reveal, "lead", 11),
            )
        }
        item(key = "contributors_header") {
            ContributorsHeader(
                count = contributors?.size,
                modifier = Modifier.hubReveal(reveal, "contributors_header", 12),
            )
        }
        item(key = "contributors") {
            ContributorsCard(
                contributors = contributors,
                onOpen = { url -> context.openLink(url) },
                onSeeAll = { context.openLink(CONTRIBUTORS_URL) },
                modifier = Modifier.hubReveal(reveal, "contributors", 13),
            )
        }
        item(key = "respecter_header") {
            RespecterHeader(modifier = Modifier.hubReveal(reveal, "respecter_header", 14))
        }
        item(key = "respecter") {
            RespecterRow(
                name = "osu!",
                description = stringResource(R.string.about_osu_credit),
                onClick = { context.openLink(OSU_URL) },
                modifier = Modifier.hubReveal(reveal, "respecter", 15),
            )
        }
        item(key = "disclaimer") {
            Text(
                text = stringResource(R.string.app_unofficial_fan),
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
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, GITHUB_URL)
        }
    val _ = runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

private fun abiLabel(): String =
    when (Build.SUPPORTED_ABIS.firstOrNull()) {
        "arm64-v8a" -> "ARM64"
        "armeabi-v7a" -> "ARM32"
        "x86_64" -> "X86_64"
        "x86" -> "X86"
        else -> Build.SUPPORTED_ABIS.firstOrNull().orEmpty().uppercase()
    }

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
    val morph = remember { Morph(HubGlyphs.Appearance, HubGlyphs.Burst) }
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
    Column(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                    Modifier.matchParentSize()
                        .graphicsLayer {
                            rotationZ = if (performance) 0f else spin.value
                            shape = MorphShape(morph, if (performance) 1f else 1f - progress.value)
                            clip = true
                        }
                        .background(colors.primaryContainer),
            )
            Box(
                modifier =
                    Modifier.size(128.dp)
                        .graphicsLayer {
                            shape = MorphShape(morph, if (performance) 0f else progress.value)
                            clip = true
                        }
                        .background(colors.secondaryContainer),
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
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(56.dp),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.kozu),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(version, abiLabel())
                .filter { it.isNotBlank() }
                .forEach { label ->
                    Surface(
                        shape = CircleShape,
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
        }
    }
}

@Composable
private fun LinkTile(tile: LinkTileData, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container: Color
    val content: Color
    when (tile.tone) {
        LinkTone.PRIMARY -> {
            container = colors.primaryContainer
            content = colors.onPrimaryContainer
        }

        LinkTone.TERTIARY -> {
            container = colors.tertiaryContainer
            content = colors.onTertiaryContainer
        }

        LinkTone.NEUTRAL -> {
            container = colors.surfaceContainerHigh
            content = colors.onSurface
        }
    }
    Surface(
        onClick = tile.onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = content,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(tile.icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(
                text = tile.label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProjectCard(
    icon: ImageVector,
    glyph: RoundedPolygon,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(
                    icon = icon,
                    glyph = glyph,
                    container = colors.secondaryContainer,
                    content = colors.onSecondaryContainer,
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LeadDeveloperCard(
    avatar: String,
    onGithub: () -> Unit,
    onDiscord: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = remember { MorphShape(Morph(HubGlyphs.Burst, HubGlyphs.Burst), 0f) }
    SurfaceCard(modifier = modifier, container = colors.primaryContainer, padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = avatar,
                contentDescription = LEAD_LOGIN,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(92.dp).clip(shape),
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.about_lead_developer),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Text(
                    text = LEAD_LOGIN,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onPrimaryContainer,
                )
                Text(
                    text = stringResource(R.string.about_lead_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LeadContactButton(R.drawable.at_github, "GitHub", onGithub)
            LeadContactButton(R.drawable.at_discord, "Discord", onDiscord)
        }
    }
}

@Composable
private fun LeadContactButton(icon: Int, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.onPrimaryContainer.copy(alpha = 0.14f),
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ContributorsHeader(count: Int?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp, start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.about_contributors),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        if (count != null && count > 0) {
            Surface(shape = CircleShape, color = colors.surfaceContainerHighest) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ContributorsCard(
    contributors: List<Contributor>?,
    onOpen: (String) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    SurfaceCard(modifier = modifier) {
        when {
            contributors == null -> {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    InlineLoading()
                }
            }

            contributors.isEmpty() -> {
                Text(
                    text = stringResource(R.string.about_no_contributors),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    contributors.take(CONTRIBUTORS_SHOWN).chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { person ->
                                Column(
                                    modifier =
                                        Modifier.weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onOpen(person.url) }
                                            .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AsyncImage(
                                        model = person.avatarUrl,
                                        contentDescription = person.login,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(64.dp).clip(CircleShape),
                                    )
                                    Text(
                                        text = person.login,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = onSeeAll) {
                            Text(stringResource(R.string.about_see_all))
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RespecterHeader(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp, start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.about_respecter),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.Rounded.Favorite,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
        )
    }
}

@Composable
private fun RespecterRow(
    name: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                GlyphBadge(
                    icon = Icons.Rounded.MusicNote,
                    glyph = HubGlyphs.Flower,
                    container = colors.tertiaryContainer,
                    content = colors.onTertiaryContainer,
                )
                AsyncImage(
                    model = OSU_CREATOR_AVATAR_URL,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Rounded.Language,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
        }
    }
}
