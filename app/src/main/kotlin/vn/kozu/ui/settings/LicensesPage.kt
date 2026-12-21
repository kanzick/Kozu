package vn.kozu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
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
import vn.kozu.ui.components.GlassAlertDialog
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
                AppStrings.get(R.string.app_accesses_beatmap_metadata_covers_and_previews_f),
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

private object LicenseCache {
    @Volatile var entries: List<DependencyLicense>? = null
}

private const val PAGE_SIZE = 12
private const val PARAGRAPH_LIMIT = 1_200

/** Splits a long license text into blocks so the dialog can lay them out lazily. */
private fun licenseParagraphs(text: String): List<String> =
    text.replace("\r\n", "\n")
        .split("\n\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .flatMap { block -> if (block.length <= PARAGRAPH_LIMIT) listOf(block) else block.chunked(PARAGRAPH_LIMIT) }

@Composable
fun LicensesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var dependencies by remember { mutableStateOf<List<DependencyLicense>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedDependency by remember { mutableStateOf<DependencyLicense?>(null) }
    var visibleCount by remember { mutableIntStateOf(PAGE_SIZE) }

    LaunchedEffect(context) {
        val cached = LicenseCache.entries
        if (cached != null) {
            dependencies = cached
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val result =
            withCoroutineContext(Dispatchers.Default) {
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
        if (result.isSuccess) LicenseCache.entries = dependencies
        loadError =
            result.exceptionOrNull()?.let {
                "Could not load generated dependency metadata: ${it.message ?: "unknown error"}"
            }
        loading = false
    }

    val unknownCount =
        remember(dependencies) {
            dependencies.count { dependency ->
                dependency.licenses.isEmpty() ||
                    dependency.licenses.any {
                        it.name.contains("NOASSERTION", ignoreCase = true) ||
                            it.spdxId.equals("NOASSERTION", ignoreCase = true) ||
                            it.spdxId.equals("LicenseRef-scancode-unknown", ignoreCase = true)
                    }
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
                    custom { DependencyCard(entry) { selectedDependency = entry } }
                }
                if (visibleCount < dependencies.size) {
                    custom { shape ->
                        SettingCard(setting = null, shape = shape, onClick = null) {
                            TextButton(
                                onClick = {
                                    visibleCount =
                                        (visibleCount + PAGE_SIZE).coerceAtMost(dependencies.size)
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
                custom { AttributionCard(entry) { context.openLink(entry.url) } }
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
                LicenseNote(shape, AppStrings.get(R.string.s_kozu_is_an_unofficial_fan_project_and))
            }
        }
    }

    selectedDependency?.let { dependency ->
        GlassAlertDialog(
            containerColor = popupContainerColor(),
            onDismissRequest = { selectedDependency = null },
            title = { Text(dependency.name) },
            text = {
                val bodies =
                    remember(dependency) {
                        dependency.licenses.map { license ->
                            license.content?.takeIf(String::isNotBlank)?.let(::licenseParagraphs)
                        }
                    }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(
                            "${dependency.coordinate}:${dependency.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (dependency.licenses.isEmpty()) {
                        item {
                            Text(
                                stringResource(
                                    R.string.no_license_information_was_provided_by_the_dependenc,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    dependency.licenses.forEachIndexed { index, license ->
                        item { Text(license.name, style = MaterialTheme.typography.titleSmall) }
                        license.spdxId?.let { id ->
                            item {
                                Text(
                                    stringResource(R.string.spdx_label, id),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val paragraphs = bodies[index]
                        if (paragraphs != null) {
                            items(paragraphs) { Text(it, style = MaterialTheme.typography.bodySmall) }
                        } else {
                            item {
                                Text(
                                    stringResource(
                                        R.string.full_license_text_was_not_included_in_the_generated,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        license.url?.takeIf(String::isNotBlank)?.let { url ->
                            item {
                                TextButton(onClick = { context.openLink(url) }) {
                                    Text(stringResource(R.string.open_license_source))
                                }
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
private fun DependencyCard(entry: DependencyLicense, onClick: () -> Unit) {
    val missing =
        entry.licenseLabel == AppStrings.get(R.string.s_license_metadata_not_provided) ||
            entry.licenseLabel.contains("NOASSERTION", true)
    PrefItem(
        title = entry.name,
        description = entry.version,
        onClick = onClick,
        trailing = { PrefChevron() },
        content = {
            Spacer(Modifier.height(6.dp))
            Text(
                entry.licenseLabel,
                style = MaterialTheme.typography.titleSmall,
                color =
                    if (missing) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
            )
            Text(
                entry.coordinate,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun AttributionCard(entry: AttributionEntry, onClick: () -> Unit) {
    PrefItem(
        title = entry.name,
        description = entry.description,
        icon = Icons.Rounded.Description,
        onClick = onClick,
        trailing = {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.open_source),
                modifier = Modifier.size(22.dp),
            )
        },
        content = {
            Spacer(Modifier.height(6.dp))
            Text(
                entry.license,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                entry.url.removePrefix("https://"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun LicenseNote(shape: androidx.compose.ui.graphics.Shape, text: String) {
    SettingCard(setting = null, shape = shape, onClick = null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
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
