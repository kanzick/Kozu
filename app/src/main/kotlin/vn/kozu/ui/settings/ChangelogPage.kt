package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import vn.kozu.R
import vn.kozu.data.update.ReleaseEntry
import vn.kozu.data.update.ReleasesResult
import vn.kozu.ui.components.KozuLoading

@Composable
fun ChangelogPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updates = viewModel.appContainer.updates
    var result by remember { mutableStateOf<ReleasesResult?>(null) }
    val reveal = rememberHubRevealState()
    val emptyLabel = stringResource(R.string.no_releases_found)

    LaunchedEffect(settings.updateChannel) {
        result = null
        result = updates.releases(settings.updateChannel)
    }

    HubScaffold(
        title = stringResource(R.string.view_changelog),
        onBack = onBack,
        onRefresh = { result = updates.releases(settings.updateChannel) },
    ) {
        val current = result
        when {
            current == null -> {
                item(key = "loading") { KozuLoading() }
            }

            current.releases.isEmpty() -> {
                item(key = "empty") {
                    SettingCard(setting = null, shape = groupShape(0, 1), onClick = null) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = current.error ?: emptyLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            else -> {
                itemsIndexed(current.releases, key = { _, release -> release.tag }) { index, release
                    ->
                    ReleaseCard(
                        release = release,
                        onOpen = { context.openLink(release.url) },
                        modifier = Modifier.hubReveal(reveal, release.tag, index),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: ReleaseEntry, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val date =
        remember(release.date) {
            runCatching { formatDateTime(Instant.parse(release.date).toEpochMilli()) }.getOrNull()
        }
    Surface(
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ) {
                    Text(
                        text = release.tag,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                if (release.prerelease) {
                    Surface(
                        shape = CircleShape,
                        color = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.pre_release),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (date != null) {
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (release.title != release.tag) {
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val notes = remember(release.notes) { cleanReleaseNotes(release.notes) }
            if (notes.isNotBlank()) {
                ReleaseNotesMarkdown(markdown = notes)
            }
            FilledTonalButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.open_on_github))
            }
        }
    }
}
