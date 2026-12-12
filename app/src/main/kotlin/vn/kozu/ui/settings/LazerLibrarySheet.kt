package vn.kozu.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.lazer.LazerAccessException
import vn.kozu.data.lazer.LazerAccessProblem
import vn.kozu.data.lazer.LazerCollection
import vn.kozu.data.lazer.LazerDataSource
import vn.kozu.data.lazer.LazerImporter
import vn.kozu.data.lazer.LazerLibrary
import vn.kozu.data.lazer.LazerLibraryData
import vn.kozu.data.lazer.LazerLibraryFilter
import vn.kozu.data.lazer.LazerLibraryScope
import vn.kozu.data.lazer.LazerLibrarySet
import vn.kozu.data.lazer.LazerOrigin
import vn.kozu.data.lazer.LazerSort
import vn.kozu.data.lazer.LazerStatusFilter
import vn.kozu.data.lazer.shizuku.ShizukuAccess
import vn.kozu.data.lazer.shizuku.ShizukuState
import vn.kozu.ui.components.DirectionChip
import vn.kozu.ui.components.FilterSection
import vn.kozu.ui.components.HeaderAction
import vn.kozu.ui.components.KozuFilterSheet
import vn.kozu.ui.components.MultiChoiceChips
import vn.kozu.ui.components.SearchField
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.SingleChoiceChips
import vn.kozu.ui.components.formatStarRating
import vn.kozu.ui.components.headerIndicatorColor
import vn.kozu.ui.components.toggled
import vn.kozu.util.AppStrings

private const val CHOOSER_HEIGHT_FRACTION = 0.88f

private val OSU_MODES = listOf(0 to "osu!", 1 to "taiko", 2 to "catch", 3 to "mania")

private sealed interface LibraryStage {
    data object Sources : LibraryStage

    class Reading(
        val copiedBytes: Long,
    ) : LibraryStage

    class Choose(
        val source: LazerDataSource,
        val data: LazerLibraryData,
    ) : LibraryStage
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LazerLibrarySheet(
    library: LazerLibrary,
    importer: LazerImporter,
    libraryIds: suspend () -> Set<Long>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<LibraryStage>(LibraryStage.Sources) }
    var error by remember { mutableStateOf<String?>(null) }
    var shizuku by remember { mutableStateOf(ShizukuAccess.state(context)) }
    var direct by remember { mutableStateOf(library.directSource() != null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var existing by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var handedOver by remember { mutableStateOf(false) }
    val onSources = stage is LibraryStage.Sources

    LaunchedEffect(onSources) {
        while (onSources) {
            shizuku = ShizukuAccess.state(context)
            delay(1_200)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val current = stage
            if (current is LibraryStage.Choose && !handedOver) {
                try {
                    current.source.close()
                } catch (_: Exception) {}
            }
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            direct = library.directSource() != null
        }
    LaunchedEffect(Unit) {
        if (
            library.needsLegacyStoragePermission() &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun scan(open: suspend () -> LazerDataSource) {
        scope.launch {
            error = null
            stage = LibraryStage.Reading(0L)
            var source: LazerDataSource? = null
            try {
                source = open()
                val data =
                    library.scan(source) { copied ->
                        scope.launch(Dispatchers.Main.immediate) {
                            if (stage is LibraryStage.Reading) {
                                stage = LibraryStage.Reading(copied)
                            }
                        }
                    }
                existing = libraryIds()
                selected = data.sets.filter { it.expectedId !in existing }.map { it.key }.toSet()
                stage = LibraryStage.Choose(source, data)
            } catch (e: CancellationException) {
                source?.close()
                throw e
            } catch (e: Throwable) {
                source?.close()
                Log.e("KozuLazerLibrary", "Failed to read osu!lazer library", e)
                error = accessMessage(context, e)
                stage = LibraryStage.Sources
            }
        }
    }

    val folderLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) scan { library.treeSource(tree) }
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        dragHandle = { SheetHandle() },
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        when (val current = stage) {
            LibraryStage.Sources -> {
                SourcePicker(
                    error = error,
                    direct = direct,
                    shizuku = shizuku,
                    onDirect = {
                        scan {
                            library.directSource()
                                ?: throw LazerAccessException(LazerAccessProblem.DATA_NOT_FOUND)
                        }
                    },
                    onShizuku = {
                        when (shizuku) {
                            ShizukuState.MISSING,
                            ShizukuState.UNSUPPORTED -> {
                                openLink(context, ShizukuAccess.DOWNLOAD_URL.toUri())
                            }

                            ShizukuState.STOPPED -> {
                                context.packageManager
                                    .getLaunchIntentForPackage(ShizukuAccess.MANAGER_PACKAGE)
                                    ?.let {
                                        runCatching { context.startActivity(it) }
                                            .fold(onSuccess = {}, onFailure = {})
                                    }
                            }

                            ShizukuState.NEEDS_PERMISSION,
                            ShizukuState.READY -> {
                                scan { library.shizukuSource() }
                            }
                        }
                    },
                    onFolder = { folderLauncher.launch(null) },
                )
            }

            is LibraryStage.Reading -> {
                ReadingState(current.copiedBytes)
            }

            is LibraryStage.Choose -> {
                LibraryChooser(
                    data = current.data,
                    existing = existing,
                    selected = selected,
                    onSelectedChange = { selected = it },
                    onBack = {
                        current.source.close()
                        stage = LibraryStage.Sources
                    },
                    onImport = { chosen, collections ->
                        handedOver = true
                        importer.importLibrary(current.source, library, chosen, collections)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    subtitle: String?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourcePicker(
    error: String?,
    direct: Boolean,
    shizuku: ShizukuState,
    onDirect: () -> Unit,
    onShizuku: () -> Unit,
    onFolder: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SheetHeader(
            stringResource(R.string.lazer_library_title),
            stringResource(R.string.lazer_library_hint),
        )
        if (error != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
        if (direct) {
            SourceCard(
                icon = Icons.Rounded.PhoneAndroid,
                title = stringResource(R.string.lazer_source_direct),
                subtitle = stringResource(R.string.lazer_source_direct_desc),
                onClick = onDirect,
            )
        }
        SourceCard(
            icon = Icons.Rounded.Usb,
            title = stringResource(R.string.lazer_source_shizuku),
            subtitle = shizukuSubtitle(shizuku),
            badge =
                if (shizuku == ShizukuState.READY) stringResource(R.string.lazer_shizuku_ready)
                else null,
            onClick = onShizuku,
        )
        SourceCard(
            icon = Icons.Rounded.FolderOpen,
            title = stringResource(R.string.lazer_source_folder),
            subtitle = stringResource(R.string.lazer_source_folder_desc),
            onClick = onFolder,
        )
    }
}

@Composable
private fun ReadingState(copiedBytes: Long) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(strokeWidth = 3.dp)
        Column {
            Text(
                stringResource(R.string.lazer_reading),
                style = MaterialTheme.typography.titleMedium,
            )
            if (copiedBytes > 0L) {
                Text(
                    stringResource(R.string.lazer_copied, formatBytes(copiedBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SourceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    badge: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.padding(12.dp).size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (badge != null) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryChooser(
    data: LazerLibraryData,
    existing: Set<Long>,
    selected: Set<String>,
    onSelectedChange: (Set<String>) -> Unit,
    onBack: () -> Unit,
    onImport: (List<LazerLibrarySet>, List<LazerCollection>) -> Unit,
) {
    var filter by remember { mutableStateOf(LazerLibraryFilter()) }
    var filtersOpen by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf(true) }
    val visible =
        remember(data, filter, existing) { filter.apply(data.sets, data.collections, existing) }
    val numbers = remember { NumberFormat.getIntegerInstance() }

    Column(
        modifier =
            Modifier.fillMaxWidth().fillMaxHeight(CHOOSER_HEIGHT_FRACTION).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            SheetHeader(
                title = stringResource(R.string.lazer_library_title),
                subtitle =
                    stringResource(R.string.lazer_found_count, numbers.format(data.sets.size)),
            )
        }
        if (data.sets.isEmpty()) {
            Text(
                stringResource(R.string.lazer_library_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).weight(1f),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(
                    query = filter.query,
                    onQueryChange = { filter = filter.copy(query = it) },
                    onSearch = {},
                    placeholder = stringResource(R.string.lazer_export_search),
                    modifier = Modifier.weight(1f),
                )
                HeaderAction(
                    icon = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.filters),
                    onClick = { filtersOpen = true },
                    showIndicator = filter.activeCount > 0,
                    indicatorColor = headerIndicatorColor(),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(
                            R.string.lazer_selected_count,
                            numbers.format(selected.size),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                    Text(
                        stringResource(
                            R.string.lazer_showing,
                            numbers.format(visible.size),
                            numbers.format(data.sets.size),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { onSelectedChange(selected + visible.map { it.key }) },
                        enabled = visible.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.lazer_select_shown), maxLines = 1)
                    }
                    TextButton(
                        onClick = { onSelectedChange(emptySet()) },
                        enabled = selected.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.lazer_select_none), maxLines = 1)
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(visible, key = { it.key }) { set ->
                    SetRow(
                        set = set,
                        checked = set.key in selected,
                        owned = set.expectedId in existing,
                        onToggle = { onSelectedChange(selected.toggled(set.key)) },
                    )
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (data.collections.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.lazer_create_playlists),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                stringResource(
                                    R.string.lazer_create_playlists_desc,
                                    data.collections.size,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = playlists, onCheckedChange = { playlists = it })
                    }
                }
                Button(
                    onClick = {
                        val chosen = data.sets.filter { it.key in selected }
                        val collections =
                            if (playlists) {
                                data.collections.filter { collection ->
                                    collection.sets.any { it.key in selected }
                                }
                            } else {
                                emptyList()
                            }
                        onImport(chosen, collections)
                    },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        stringResource(
                            R.string.lazer_import_selected,
                            numbers.format(selected.size),
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.lazer_back_to_sources), maxLines = 1)
                }
            }
        }
    }

    if (filtersOpen) {
        LazerFilterSheet(
            initial = filter,
            collections = data.collections,
            onDismiss = { filtersOpen = false },
            onApply = {
                filter = it
                filtersOpen = false
            },
        )
    }
}

@Composable
private fun SetRow(
    set: LazerLibrarySet,
    checked: Boolean,
    owned: Boolean,
    onToggle: () -> Unit,
) {
    val modes = OSU_MODES.filter { it.first in set.rulesets }.joinToString(" · ") { it.second }
    val details =
        listOfNotNull(
                if (set.stars > 0.0) "★ " + formatStarRating(set.stars) else null,
                stringResource(R.string.lazer_diffs, set.difficulties),
                modes.takeIf { it.isNotEmpty() },
                lazerStatusText(set.status),
            )
            .joinToString(" · ")
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(20.dp),
        color =
            if (checked) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector =
                    if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint =
                    if (checked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    set.title.ifBlank { set.key },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(set.artist, set.author).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (set.hasMania) {
                Icon(
                    Icons.Rounded.SportsEsports,
                    contentDescription = stringResource(R.string.lazer_game_tag),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp),
                )
            }
            if (owned) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.lazer_scope_owned),
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LazerFilterSheet(
    initial: LazerLibraryFilter,
    collections: List<LazerCollection>,
    onDismiss: () -> Unit,
    onApply: (LazerLibraryFilter) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    val reset = LazerLibraryFilter(query = initial.query)
    KozuFilterSheet(
        title = stringResource(R.string.filters),
        resetEnabled = draft != reset,
        onReset = { draft = reset },
        onApply = { onApply(draft) },
        onDismiss = onDismiss,
    ) {
        FilterSection(stringResource(R.string.lazer_filter_mode)) {
            MultiChoiceChips(
                OSU_MODES.map { it.first },
                draft.modes,
                { mode -> OSU_MODES.first { it.first == mode }.second },
            ) {
                draft = draft.copy(modes = draft.modes.toggled(it))
            }
        }
        FilterSection(
            title = stringResource(R.string.lazer_filter_status),
            hint = stringResource(R.string.lazer_filter_status_hint),
        ) {
            MultiChoiceChips(
                LazerStatusFilter.entries,
                draft.statuses,
                { lazerStatusFilterText(it) },
            ) {
                draft = draft.copy(statuses = draft.statuses.toggled(it))
            }
            if (draft.statuses.isNotEmpty()) {
                TextButton(
                    onClick = { draft = draft.copy(statuses = emptySet()) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(stringResource(R.string.lazer_clear_statuses))
                }
            }
        }
        FilterSection(stringResource(R.string.lazer_filter_origin)) {
            val labels =
                mapOf(
                    LazerOrigin.ALL to stringResource(R.string.lazer_all),
                    LazerOrigin.ONLINE to stringResource(R.string.lazer_origin_online),
                    LazerOrigin.LOCAL to stringResource(R.string.lazer_origin_local),
                )
            SingleChoiceChips(LazerOrigin.entries, draft.origin, { labels.getValue(it) }) {
                draft = draft.copy(origin = it)
            }
        }
        FilterSection(stringResource(R.string.lazer_filter_library)) {
            val labels =
                mapOf(
                    LazerLibraryScope.ALL to stringResource(R.string.lazer_all),
                    LazerLibraryScope.NEW to stringResource(R.string.lazer_scope_new),
                    LazerLibraryScope.OWNED to stringResource(R.string.lazer_scope_owned),
                )
            SingleChoiceChips(LazerLibraryScope.entries, draft.scope, { labels.getValue(it) }) {
                draft = draft.copy(scope = it)
            }
        }
        FilterSection(stringResource(R.string.lazer_filter_stars)) {
            val any = stringResource(R.string.lazer_stars_any)
            val template = stringResource(R.string.lazer_stars_min)
            SingleChoiceChips(
                listOf(0, 3, 4, 5, 6),
                draft.minStars,
                { if (it == 0) any else String.format(template, it) },
            ) {
                draft = draft.copy(minStars = it)
            }
        }
        if (collections.isNotEmpty()) {
            FilterSection(stringResource(R.string.lazer_filter_collection)) {
                val all = stringResource(R.string.lazer_all)
                SingleChoiceChips(
                    options = listOf(-1) + collections.indices.toList(),
                    selected = draft.collection,
                    label = { index ->
                        if (index < 0) all
                        else "${collections[index].name} (${collections[index].sets.size})"
                    },
                ) {
                    draft = draft.copy(collection = it)
                }
            }
        }
        FilterSection(stringResource(R.string.lazer_filter_sort)) {
            val labels =
                mapOf(
                    LazerSort.ARTIST to stringResource(R.string.lazer_sort_artist),
                    LazerSort.TITLE to stringResource(R.string.lazer_sort_title),
                    LazerSort.ADDED to stringResource(R.string.lazer_sort_added),
                    LazerSort.STARS to stringResource(R.string.lazer_sort_stars),
                )
            SingleChoiceChips(LazerSort.entries, draft.sort, { labels.getValue(it) }) {
                draft = draft.copy(sort = it)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectionChip(
                    stringResource(R.string.descending),
                    selected = draft.descending,
                    ascending = false,
                ) {
                    draft = draft.copy(descending = true)
                }
                DirectionChip(
                    stringResource(R.string.ascending),
                    selected = !draft.descending,
                    ascending = true,
                ) {
                    draft = draft.copy(descending = false)
                }
            }
        }
    }
}

private fun lazerStatusFilterText(filter: LazerStatusFilter): String =
    AppStrings.get(
        when (filter) {
            LazerStatusFilter.HAS_LEADERBOARD -> R.string.lazer_status_has_leaderboard
            LazerStatusFilter.RANKED -> R.string.lazer_status_ranked
            LazerStatusFilter.QUALIFIED -> R.string.lazer_status_qualified
            LazerStatusFilter.LOVED -> R.string.lazer_status_loved
            LazerStatusFilter.PENDING -> R.string.lazer_status_pending
            LazerStatusFilter.WIP -> R.string.lazer_status_wip
            LazerStatusFilter.GRAVEYARD -> R.string.lazer_status_graveyard
            LazerStatusFilter.LOCAL -> R.string.lazer_status_local
        },
    )

private fun lazerStatusText(status: Int): String =
    AppStrings.get(
        when (status) {
            1 -> R.string.lazer_status_ranked
            2 -> R.string.lazer_status_approved
            3 -> R.string.lazer_status_qualified
            4 -> R.string.lazer_status_loved
            0 -> R.string.lazer_status_pending
            -1 -> R.string.lazer_status_wip
            -2 -> R.string.lazer_status_graveyard
            else -> R.string.lazer_status_local
        },
    )

@Composable
private fun shizukuSubtitle(state: ShizukuState): String =
    when (state) {
        ShizukuState.MISSING ->
            stringResource(R.string.lazer_shizuku_missing) +
                " · " +
                stringResource(R.string.lazer_shizuku_get)
        ShizukuState.STOPPED -> stringResource(R.string.lazer_shizuku_stopped)
        ShizukuState.UNSUPPORTED -> stringResource(R.string.lazer_shizuku_unsupported)
        ShizukuState.NEEDS_PERMISSION -> stringResource(R.string.lazer_shizuku_permission)
        ShizukuState.READY -> stringResource(R.string.lazer_source_shizuku_desc)
    }

private fun openLink(
    context: Context,
    uri: Uri,
) {
    runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        .fold(onSuccess = {}, onFailure = {})
}

private fun accessMessage(
    context: Context,
    error: Throwable,
): String =
    if (error is LazerAccessException) {
        when (error.problem) {
            LazerAccessProblem.SHIZUKU_MISSING -> {
                context.getString(R.string.lazer_err_shizuku_missing)
            }

            LazerAccessProblem.SHIZUKU_STOPPED -> {
                context.getString(R.string.lazer_err_shizuku_stopped)
            }

            LazerAccessProblem.SHIZUKU_SERVICE -> {
                context.getString(
                    R.string.lazer_err_shizuku_service,
                    error.message ?: error.javaClass.simpleName,
                )
            }

            LazerAccessProblem.SHIZUKU_UNSUPPORTED -> {
                context.getString(R.string.lazer_err_shizuku_unsupported)
            }

            LazerAccessProblem.SHIZUKU_DENIED -> {
                context.getString(R.string.lazer_err_shizuku_denied)
            }

            LazerAccessProblem.DATA_NOT_FOUND -> {
                context.getString(R.string.lazer_err_not_found)
            }

            LazerAccessProblem.NOT_LAZER -> {
                context.getString(R.string.lazer_err_not_lazer)
            }

            LazerAccessProblem.STORAGE_FULL -> {
                context.getString(R.string.lazer_err_storage_full)
            }

            LazerAccessProblem.DATABASE -> {
                context.getString(
                    R.string.lazer_err_database,
                    error.message ?: error.javaClass.simpleName,
                )
            }
        }
    } else {
        context.getString(R.string.lazer_err_database, error.message ?: error.javaClass.simpleName)
    }
