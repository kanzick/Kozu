@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import vn.kozu.R
import vn.kozu.data.update.UpdateChecker
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.Surface
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.tonalBackdrop

private fun parentOf(page: SettingsPage): SettingsPage =
    when (page) {
        SettingsPage.LICENSES -> SettingsPage.ABOUT
        SettingsPage.CHANGELOG -> SettingsPage.UPDATES
        else -> SettingsPage.ROOT
    }

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialPage: SettingsPage = SettingsPage.ROOT,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    var page by rememberSaveable(initialPage) { mutableStateOf(initialPage) }
    val pageStateHolder = rememberSaveableStateHolder()
    var highlight by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var proxyOpen by rememberSaveable { mutableStateOf(false) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { keyboard?.hide() }

    BackHandler(enabled = true) {
        when {
            proxyOpen -> {
                proxyOpen = false
            }

            searchOpen -> {
                searchOpen = false
            }

            initialPage != SettingsPage.ROOT && page == initialPage -> {
                onBack()
            }

            page != SettingsPage.ROOT -> {
                page = parentOf(page)
                highlight = null
            }

            else -> {
                onBack()
            }
        }
    }

    val close = {
        if (initialPage != SettingsPage.ROOT && page == initialPage) {
            onBack()
        } else {
            page = parentOf(page)
            highlight = null
        }
    }

    Box(modifier.fillMaxSize().tonalBackdrop()) {
        CompositionLocalProvider(LocalSettingsHighlight provides highlight) {
            AnimatedContent(
                targetState = searchOpen,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val origin = TransformOrigin(0.5f, 0.12f)
                    if (targetState) {
                        (fadeIn(tween(240, delayMillis = 60)) +
                            scaleIn(
                                tween(300, delayMillis = 60, easing = FastOutSlowInEasing),
                                initialScale = 0.92f,
                                transformOrigin = origin,
                            ) +
                            slideInVertically(tween(300, delayMillis = 60)) {
                                it / 16
                            }) togetherWith fadeOut(tween(90))
                    } else {
                        fadeIn(tween(220, delayMillis = 90)) togetherWith
                            (fadeOut(tween(120)) +
                                scaleOut(
                                    tween(180),
                                    targetScale = 0.94f,
                                    transformOrigin = origin,
                                ))
                    }
                },
                label = "settingsSearch",
            ) { searching ->
                if (searching) {
                    SettingsSearchOverlay(
                        onClose = { searchOpen = false },
                        onPick = { setting ->
                            highlight = setting.name
                            page = setting.page
                            searchOpen = false
                        },
                    )
                } else {
                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val forward =
                                (initialState == SettingsPage.ROOT &&
                                    targetState != SettingsPage.ROOT) ||
                                    targetState == SettingsPage.LICENSES ||
                                    targetState == SettingsPage.CHANGELOG
                            if (forward) {
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                                    it / 10
                                } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(
                                        tween(160, easing = FastOutSlowInEasing),
                                    ) {
                                        -it / 20
                                    } + fadeOut(tween(120)))
                            } else {
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                                    -it / 20
                                } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(
                                        tween(160, easing = FastOutSlowInEasing),
                                    ) {
                                        it / 10
                                    } + fadeOut(tween(120)))
                            }
                        },
                        label = "settingsPages",
                    ) { current ->
                        pageStateHolder.SaveableStateProvider(current.name) {
                            when (current) {
                                SettingsPage.ROOT -> {
                                    SettingsRoot(
                                        viewModel = viewModel,
                                        onBack = onBack,
                                        onOpen = { page = it },
                                        onSearch = { searchOpen = true },
                                    )
                                }

                                SettingsPage.ACCOUNT -> {
                                    AccountPage(viewModel, close)
                                }

                                SettingsPage.CONTENT -> {
                                    ContentPage(viewModel, { proxyOpen = true }, close)
                                }

                                SettingsPage.LANGUAGE -> {
                                    LanguagePage(close)
                                }

                                SettingsPage.APPEARANCE -> {
                                    AppearancePage(viewModel, onBack = close)
                                }

                                SettingsPage.PLAYER_STYLE -> {
                                    PlayerStylePage(viewModel, close)
                                }

                                SettingsPage.PLAYBACK -> {
                                    PlaybackPage(viewModel, close)
                                }

                                SettingsPage.BEHAVIOR -> {
                                    BehaviorPage(viewModel, close)
                                }

                                SettingsPage.BACKUP -> {
                                    BackupPage(viewModel, close)
                                }

                                SettingsPage.LAZER -> {
                                    LazerPage(viewModel, close)
                                }

                                SettingsPage.STORAGE -> {
                                    StoragePage(viewModel, close)
                                }

                                SettingsPage.EQUALIZER -> {
                                    EqualizerPage(viewModel, close)
                                }

                                SettingsPage.DEVICE -> {
                                    DevicePage(viewModel, close)
                                }

                                SettingsPage.DOWNLOADS -> {
                                    OfflinePage(viewModel, close)
                                }

                                SettingsPage.STATS -> {
                                    StatsPage(viewModel, close)
                                }

                                SettingsPage.UPDATES -> {
                                    UpdatesPage(
                                        viewModel,
                                        { page = SettingsPage.CHANGELOG },
                                        close,
                                    )
                                }

                                SettingsPage.ABOUT -> {
                                    AboutPage({ page = SettingsPage.LICENSES }, close)
                                }

                                SettingsPage.LICENSES -> {
                                    LicensesPage(close)
                                }

                                SettingsPage.CHANGELOG -> {
                                    ChangelogPage(viewModel, close)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (proxyOpen) {
            ProxySettingsDialog(
                current = settings.proxy,
                onDismiss = { proxyOpen = false },
                onSave = { value ->
                    viewModel.save { setProxy(value) }
                    proxyOpen = false
                },
            )
        }
    }
}

private data class RootEntry(
    val page: SettingsPage,
    val title: String,
    val subtitle: String?,
    val dot: Boolean = false,
)

@Composable
private fun rootEntry(
    page: SettingsPage,
    subtitle: String? = null,
    dot: Boolean = false,
): RootEntry =
    RootEntry(
        page = page,
        title = page.titleText(),
        subtitle = subtitle ?: page.subtitleText().takeIf { it.isNotBlank() },
        dot = dot,
    )

private fun LazyListScope.rootSection(
    key: String,
    entries: List<RootEntry>,
    reveal: HubRevealState,
    orderStart: Int,
    accents: List<Color>,
    onOpen: (SettingsPage) -> Unit,
): Int {
    var order = orderStart
    entries.forEachIndexed { index, entry ->
        val rowOrder = order++
        item(key = "${key}_${entry.page.name}") {
            HubListItem(
                title = entry.title,
                subtitle = entry.subtitle,
                icon = entry.page.icon,
                index = index,
                count = entries.size,
                onClick = { onOpen(entry.page) },
                accent = accents[index % accents.size],
                showDot = entry.dot,
                highlightSubtitle = entry.dot,
                modifier = Modifier.hubReveal(reveal, "${key}_${entry.page.name}", rowOrder),
            )
        }
    }
    return order
}

private fun LazyListScope.rootGroupSpacing(key: String) {
    item(key = "${key}_group_spacing") { Spacer(Modifier.height(14.dp)) }
}

@Composable
private fun SettingsSearchBar(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsRoot(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onSearch: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val loggedIn by viewModel.loggedIn.collectAsStateWithLifecycle()
    val update by viewModel.appContainer.updates.available.collectAsStateWithLifecycle()
    val version = remember { UpdateChecker.installedVersion(context) }
    val reveal = rememberHubRevealState()

    val searchLabel = stringResource(R.string.search_settings)
    val accountSummary = stringResource(R.string.account_sync_summary)

    val currentUpdate = update
    val updateSubtitle =
        if (currentUpdate != null) {
            stringResource(R.string.hub_update_ready_subtitle, currentUpdate.version)
        } else {
            "$version · ${settings.updateChannel.label}"
        }

    val profileSubtitle =
        profile?.let { value ->
            listOfNotNull(
                    value.countryName.takeIf { it.isNotBlank() },
                    value.globalRank.takeIf { it > 0 }?.let { "#$it" },
                )
                .joinToString(" · ")
                .ifBlank { accountSummary }
        } ?: accountSummary
    val currentProfile = profile
    val essentialsEntries =
        listOf(
                SettingsPage.APPEARANCE,
                SettingsPage.PLAYER_STYLE,
                SettingsPage.PLAYBACK,
                SettingsPage.STATS,
            )
            .map { rootEntry(it) }
    val accountEntries = listOf(rootEntry(SettingsPage.ACCOUNT, subtitle = profileSubtitle))
    val playerEntries =
        listOf(
                SettingsPage.CONTENT,
                SettingsPage.EQUALIZER,
                SettingsPage.BEHAVIOR,
                SettingsPage.LANGUAGE,
            )
            .map { rootEntry(it) }
    val libraryEntries =
        listOf(
                SettingsPage.DOWNLOADS,
                SettingsPage.STORAGE,
                SettingsPage.BACKUP,
                SettingsPage.LAZER,
            )
            .map { rootEntry(it) }
    val appEntries =
        listOf(
            rootEntry(SettingsPage.DEVICE),
            rootEntry(SettingsPage.UPDATES, subtitle = updateSubtitle, dot = currentUpdate != null),
            rootEntry(SettingsPage.ABOUT),
        )
    val accents = listOf(colors.primary, colors.secondary, colors.tertiary)
    HubScaffold(
        title = stringResource(R.string.settings),
        onBack = onBack,
        large = true,
    ) {
        var order = 0

        item(key = "settings_search_bar") {
            SettingsSearchBar(label = searchLabel, onClick = onSearch)
        }
        item(key = "settings_search_spacing") {
            Spacer(Modifier.height(14.dp))
        }

        if (currentUpdate != null) {
            val bannerOrder = order++
            item(key = "update_banner") {
                HubBanner(
                    title = stringResource(R.string.update_available_title),
                    subtitle =
                        stringResource(R.string.hub_update_ready_subtitle, currentUpdate.version),
                    icon = SettingsPage.UPDATES.icon,
                    glyph = HubGlyphs.Burst,
                    tone = HubTone.TERTIARY,
                    onClick = { onOpen(SettingsPage.UPDATES) },
                    modifier = Modifier.hubReveal(reveal, "update_banner", bannerOrder),
                )
            }
            item(key = "update_group_spacing") {
                Spacer(Modifier.height(18.dp))
            }
        }

        if (loggedIn && currentProfile != null) {
            val profileOrder = order++
            item(key = "account_profile") {
                HubMiniProfileItem(
                    profile = currentProfile,
                    subtitle = profileSubtitle,
                    onClick = { onOpen(SettingsPage.ACCOUNT) },
                    modifier = Modifier.hubReveal(reveal, "account_profile", profileOrder),
                )
            }
        } else {
            order = rootSection("account", accountEntries, reveal, order, accents, onOpen)
        }
        rootGroupSpacing("account")
        order = rootSection("essentials", essentialsEntries, reveal, order, accents, onOpen)
        rootGroupSpacing("essentials")
        order = rootSection("player", playerEntries, reveal, order, accents, onOpen)
        rootGroupSpacing("player")
        order = rootSection("library", libraryEntries, reveal, order, accents, onOpen)
        rootGroupSpacing("library")
        rootSection("app", appEntries, reveal, order, accents, onOpen)
    }
}

@Composable
private fun SettingsSearchOverlay(
    onClose: () -> Unit,
    onPick: (Setting) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val queryState = rememberSyncedTextFieldState(query) { query = it }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val results = remember(query, context) { SettingsSearch.search(context, query) }
    val history = remember { SettingsSearchHistory(context) }
    val resultsState = rememberLazyListState()
    LaunchedEffect(results) { resultsState.scrollToItem(0) }

    LaunchedEffect(Unit) {
        delay(320)
        focus.requestFocus()
    }

    Column(
        modifier = Modifier.fillMaxSize().tonalBackdrop().imePadding(),
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                modifier =
                    Modifier.statusBarsPadding()
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        onClose()
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
                TextField(
                    state = queryState,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    lineLimits =
                        androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 2),
                    placeholder = { Text(stringResource(R.string.search_settings)) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = {
                        history.add(query)
                        keyboard?.hide()
                    },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clear),
                        )
                    }
                }
            }
        }

        if (query.isBlank()) {
            SearchHint(history = history, onSelect = { query = it })
        } else if (results.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.SearchOff,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.no_settings_found),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.try_different_word),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                state = resultsState,
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = searchBottomSpace(),
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { it.name }) { setting ->
                    val index = results.indexOf(setting)
                    val resultTitle = setting.titleText()
                    val resultDescription = setting.descriptionText()
                    val resultPageTitle = setting.page.titleText()
                    Surface(
                        modifier =
                            Modifier.fillMaxWidth().bounceClick(pressedScale = 0.985f) {
                                history.add(query)
                                keyboard?.hide()
                                onPick(setting)
                            },
                        shape = groupShape(index, results.size),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(setting.icon)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    resultTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    resultDescription,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    resultPageTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun searchBottomSpace(): Dp {
    if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) return 24.dp
    return WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        LocalOverlayBottomInset.current +
        24.dp
}

@Composable
private fun SearchHint(
    history: SettingsSearchHistory,
    onSelect: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accents = listOf(colors.primary, colors.secondary, colors.tertiary)
    val listState = rememberLazyListState()
    LaunchedEffect(history.items.size) { listState.scrollToItem(0) }
    LazyColumn(
        state = listState,
        contentPadding =
            PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = searchBottomSpace()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (history.items.isEmpty()) {
            item(key = "hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier =
                            Modifier.size(80.dp)
                                .background(
                                    colors.primary.copy(alpha = 0.16f),
                                    RoundedCornerShape(28.dp),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ManageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = colors.primary,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.find_a_setting),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.try_theme_playback),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            settingsSearchHistoryItems(history = history, onSelect = onSelect)
        }
        item(key = "suggestions_header") {
            Row(
                modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.search_suggestions),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primary,
                )
            }
        }
        itemsIndexed(SUGGESTED_PAGES, key = { _, page -> "suggestion_${page.name}" }) { index, page
            ->
            val label = page.titleText()
            HubListItem(
                title = label,
                subtitle = page.subtitleText(),
                icon = page.icon,
                index = index,
                count = SUGGESTED_PAGES.size,
                onClick = { onSelect(label) },
                accent = accents[index % accents.size],
                trailing = {
                    Icon(
                        Icons.Rounded.NorthWest,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }
    }
}

private val SUGGESTED_PAGES =
    listOf(
        SettingsPage.APPEARANCE,
        SettingsPage.PLAYER_STYLE,
        SettingsPage.PLAYBACK,
        SettingsPage.STORAGE,
        SettingsPage.DOWNLOADS,
        SettingsPage.LANGUAGE,
    )