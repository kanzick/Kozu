package vn.kozu.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.util.AppStrings

private enum class DeveloperConfirm {
    RESET,
    CACHES,
}

@Composable
fun DeveloperPage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = viewModel.appContainer
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<DeveloperConfirm?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    SettingsScaffold(title = stringResource(R.string.developer_options_text), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_maintenance)) {
            action(
                Setting.REFRESH_CATALOG,
                label =
                    if (catalog.isRefreshing) AppStrings.get(R.string.refreshing)
                    else AppStrings.get(R.string.s_force_refresh),
                enabled = !catalog.isRefreshing,
            ) {
                container.catalog.clearMixCache()
                viewModel.refreshCatalog()
                status = AppStrings.get(R.string.s_catalog_refresh_started)
            }
            action(
                Setting.REBUILD_LIBRARY,
                label =
                    if (syncing) AppStrings.get(R.string.s_rebuilding)
                    else AppStrings.get(R.string.s_rebuild),
                enabled = !syncing && !working,
            ) {
                scope.launch {
                    working = true
                    status =
                        try {
                            val report = container.sync.run()
                            AppStrings.get(
                                R.string.s_library_rebuilt_songs_checked_refreshe,
                                report.checked,
                                report.refreshed,
                                report.outdated,
                            )
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "Library rebuild failed: ${e.message ?: "unknown error"}"
                        }
                    working = false
                }
            }
            action(
                Setting.REGENERATE_STATS,
                label = AppStrings.get(R.string.regenerate),
                enabled = !working,
            ) {
                scope.launch {
                    working = true
                    status =
                        try {
                            val fixed = container.history.normalize()
                            if (fixed == 0) {
                                AppStrings.get(R.string.s_stats_recomputed_everything_was_alread)
                            } else {
                                AppStrings.get(
                                    R.string.s_stats_recomputed_inconsistent_entries,
                                    fixed,
                                )
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "Could not regenerate stats: ${e.message ?: "unknown error"}"
                        }
                    working = false
                }
            }
            action(
                Setting.CLEAR_ALL_CACHES,
                label = AppStrings.get(R.string.clear),
                enabled = !working,
            ) {
                confirm = DeveloperConfirm.CACHES
            }
            action(
                Setting.RESET_SETTINGS,
                label = AppStrings.get(R.string.reset),
                destructive = true,
            ) {
                confirm = DeveloperConfirm.RESET
            }
            status?.let { message ->
                custom { shape -> NoteCard(shape, AppStrings.get(R.string.s_result), message) }
            }
        }
    }

    when (confirm) {
        DeveloperConfirm.RESET -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.reset_all_settings_text),
                text =
                    AppStrings.get(R.string.every_preference_returns_to_its_default_value_your_o),
                action = AppStrings.get(R.string.reset),
                onConfirm = {
                    confirm = null
                    viewModel.save { resetAll() }
                    status = AppStrings.get(R.string.s_all_settings_were_reset_to_their_defau)
                },
                onDismiss = { confirm = null },
            )
        }

        DeveloperConfirm.CACHES -> {
            ConfirmDialog(
                title = AppStrings.get(R.string.clear_all_caches_text),
                text =
                    AppStrings.get(R.string.cached_streams_artwork_and_catalog_pages_will_be_del),
                action = AppStrings.get(R.string.clear),
                onConfirm = {
                    confirm = null
                    scope.launch {
                        working = true
                        viewModel.clearStreamCache()
                        container.catalog.clearMixCache()
                        withContext(Dispatchers.IO) {
                            val loader = SingletonImageLoader.get(context)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                        status = AppStrings.get(R.string.s_stream_artwork_and_catalog_caches_were)
                        working = false
                    }
                },
                onDismiss = { confirm = null },
            )
        }

        null -> {}
    }
}
