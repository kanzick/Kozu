package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext as withCoroutineContext
import vn.kozu.R
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.util.AppStrings

private data class DependencyLicense(
    val name: String,
    val version: String,
    val licenses: List<LicenseDetails>,
    val coordinate: String,
) {
    val licenseLabel: String
        get() =
            licenses
                .map { it.name }
                .filter(String::isNotBlank)
                .distinct()
                .joinToString(", ")
                .ifBlank { AppStrings.get(R.string.s_license_metadata_not_provided) }
}

private data class LicenseDetails(
    val name: String,
    val spdxId: String?,
    val url: String?,
    val content: String?,
)

private data class AttributionEntry(
    val name: String,
    val license: String,
    val description: String,
    val url: String,
)

private fun attributions() =
    listOf(
        AttributionEntry(
            name = AppStrings.get(R.string.s_kozu_source_code),
            license = "GNU General Public License v3.0",
            description =
                AppStrings.get(R.string.the_kozu_source_code_is_licensed_under_gpl_3_0_the_f),
            url = "https://www.gnu.org/licenses/gpl-3.0.html",
        ),
        AttributionEntry(
            name = "Quicksand",
            license = "SIL Open Font License 1.1",
            description =
                AppStrings.get(R.string.bundled_font_copyright_2011_the_quicksand_project_au),
            url = "https://github.com/andrew-paglinawan/QuicksandFamily",
        ),
        AttributionEntry(
            name = "Google Sans",
            license = "SIL Open Font License 1.1",
            description =
                AppStrings.get(R.string.bundled_font_original_font_software_and_license_noti),
            url = "https://github.com/googlefonts/googlesans",
        ),
        AttributionEntry(
            name = "Google Sans Flex",
            license = "SIL Open Font License 1.1",
            description =
                AppStrings.get(R.string.bundled_variable_font_original_font_software_and_lic),
            url = "https://github.com/googlefonts/googlesans-flex",
        ),
        AttributionEntry(
            name = "Comfortaa",
            license = "SIL Open Font License 1.1",
            description = "Comfortaa font family by The Comfortaa Project Authors.",
            url = "https://github.com/alexeiva/comfortaa",
        ),
        AttributionEntry(
            name = AppStrings.get(R.string.s_osu_api_and_assets),
            license = AppStrings.get(R.string.s_third_party_terms_and_creator_rights),
            description =
                AppStrings.get(R.string.kozu_accesses_beatmap_metadata_covers_and_previews_f),
            url = "https://osu.ppy.sh/docs/index.html",
        ),
        AttributionEntry(
            name = AppStrings.get(R.string.s_community_beatmap_mirrors),
            license = AppStrings.get(R.string.s_terms_set_by_each_operator),
            description =
                AppStrings.get(R.string.optional_third_party_sources_used_for_streaming_and),
            url = "https://osu.ppy.sh/wiki/en/Community/Beatmap_mirrors",
        ),
        AttributionEntry(
            name = "GitHub Releases API",
            license = AppStrings.get(R.string.s_github_terms_and_api_policies),
            description =
                AppStrings.get(R.string.used_to_check_published_kozu_releases_and_display_re),
            url = "https://docs.github.com/en/rest/releases/releases",
        ),
    )

@Composable
fun LicensesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var dependencies by remember { mutableStateOf<List<DependencyLicense>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedDependency by remember { mutableStateOf<DependencyLicense?>(null) }
    var visibleCount by remember { mutableIntStateOf(30) }

    LaunchedEffect(context) {
        loading = true
        val result =
            withCoroutineContext(Dispatchers.IO) {
                runCatching {
                    Libs.Builder()
                        .withContext(context)
                        .build()
                        .libraries
                        .map { library ->
                            DependencyLicense(
                                name = library.name.ifBlank { library.uniqueId },
                                version =
                                    library.artifactVersion?.takeIf(String::isNotBlank)
                                        ?: AppStrings.get(R.string.s_version_not_provided),
                                licenses =
                                    library.licenses
                                        .map { license ->
                                            LicenseDetails(
                                                name = license.name,
                                                spdxId = license.spdxId,
                                                url = license.url,
                                                content = license.licenseContent,
                                            )
                                        }
                                        .sortedBy { it.name.lowercase() },
                                coordinate = library.uniqueId,
                            )
                        }
                        .distinctBy { it.coordinate }
                        .sortedBy { it.name.lowercase() }
                }
            }
        dependencies = result.getOrDefault(emptyList())
        visibleCount = 30
        loadError =
            result.exceptionOrNull()?.let {
                "Could not load generated dependency metadata: ${it.message ?: "unknown error"}"
            }
        loading = false
    }

    val unknownCount = dependencies.count { dependency ->
        dependency.licenses.isEmpty() ||
            dependency.licenses.any {
                it.name.contains("NOASSERTION", ignoreCase = true) ||
                    it.spdxId.equals("NOASSERTION", ignoreCase = true) ||
                    it.spdxId.equals("LicenseRef-scancode-unknown", ignoreCase = true)
            }
    }

    SettingsScaffold(title = stringResource(R.string.licenses), onBack = onBack) {
        SettingsSection(
            stringResource(R.string.settings_open_source_dependencies_count, dependencies.size),
        ) {
            if (loading) {
                custom { shape ->
                    SettingCard(setting = null, shape = shape, onClick = null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.width(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                stringResource(R.string.reading_generated_dependency_licenses),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            } else if (loadError != null) {
                val message = loadError.orEmpty()
                custom { shape -> LicenseNote(shape, message) }
            } else if (dependencies.isEmpty()) {
                custom { shape ->
                    LicenseNote(
                        shape,
                        AppStrings.get(R.string.s_the_generated_dependency_list_is_empty),
                    )
                }
            } else {
                if (unknownCount > 0) {
                    custom { shape ->
                        LicenseNote(
                            shape,
                            AppStrings.get(
                                R.string.s_dependency_entries_have_missing_or_unr,
                                unknownCount,
                            ),
                        )
                    }
                }
                dependencies.take(visibleCount).forEach { entry ->
                    custom { shape -> DependencyCard(shape, entry) { selectedDependency = entry } }
                }
                if (visibleCount < dependencies.size) {
                    custom { shape ->
                        SettingCard(
                            setting = null,
                            shape = shape,
                            onClick = null,
                        ) {
                            TextButton(
                                onClick = {
                                    visibleCount =
                                        (visibleCount + 30).coerceAtMost(dependencies.size)
                                },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            ) {
                                Text(
                                    stringResource(
                                        R.string.show_more_licenses,
                                        dependencies.size - visibleCount,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        SettingsSection(stringResource(R.string.settings_project_fonts_services)) {
            attributions().forEach { entry ->
                custom { shape -> AttributionCard(shape, entry) { context.openLink(entry.url) } }
            }
            custom { shape ->
                LicenseNote(
                    shape,
                    AppStrings.get(R.string.s_full_license_notices_are_bundled_under),
                )
            }
        }
        SettingsSection(stringResource(R.string.settings_project_notice)) {
            custom { shape ->
                LicenseNote(
                    shape,
                    AppStrings.get(R.string.s_kozu_is_an_unofficial_fan_project_and),
                )
            }
        }
    }

    selectedDependency?.let { dependency ->
        AlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { selectedDependency = null },
            title = { Text(dependency.name) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "${dependency.coordinate}:${dependency.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (dependency.licenses.isEmpty()) {
                        Text(
                            stringResource(
                                R.string.no_license_information_was_provided_by_the_dependenc,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    dependency.licenses.forEach { license ->
                        Text(license.name, style = MaterialTheme.typography.titleSmall)
                        license.spdxId?.let { id ->
                            Text(
                                stringResource(R.string.spdx_label, id),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val content = license.content?.takeIf(String::isNotBlank)
                        if (content != null) {
                            Text(content, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(
                                stringResource(
                                    R.string.full_license_text_was_not_included_in_the_generated,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        license.url?.takeIf(String::isNotBlank)?.let { url ->
                            TextButton(onClick = { context.openLink(url) }) {
                                Text(stringResource(R.string.open_license_source))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDependency = null }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
}

@Composable
private fun DependencyCard(
    shape: androidx.compose.ui.graphics.Shape,
    entry: DependencyLicense,
    onClick: () -> Unit,
) {
    SettingCard(setting = null, shape = shape, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.version,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                entry.licenseLabel,
                style = MaterialTheme.typography.titleSmall,
                color =
                    if (
                        entry.licenseLabel ==
                            AppStrings.get(R.string.s_license_metadata_not_provided) ||
                            entry.licenseLabel.contains("NOASSERTION", true)
                    ) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
            Text(
                entry.coordinate,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AttributionCard(
    shape: androidx.compose.ui.graphics.Shape,
    entry: AttributionEntry,
    onClick: () -> Unit,
) {
    SettingCard(setting = null, shape = shape, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.license,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    entry.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    entry.url.removePrefix("https://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.open_source),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LicenseNote(
    shape: androidx.compose.ui.graphics.Shape,
    text: String,
) {
    SettingCard(setting = null, shape = shape, onClick = null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
