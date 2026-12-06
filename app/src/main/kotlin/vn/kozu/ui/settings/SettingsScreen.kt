@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import vn.kozu.R
import vn.kozu.data.update.UpdateChecker
import vn.kozu.domain.model.UpdateChannel
import vn.kozu.ui.components.LocalOverlayBottomInset
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.scrollReveal
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.tonalBackdrop

private val rootPageGroups =
    listOf(
        listOf(SettingsPage.ACCOUNT, SettingsPage.STATS),
        listOf(SettingsPage.APPEARANCE, SettingsPage.LANGUAGE, SettingsPage.CONTENT),
        listOf(SettingsPage.MUSIC, SettingsPage.PLAYBACK, SettingsPage.EQUALIZER, SettingsPage.SOURCES),
        listOf(SettingsPage.DOWNLOADS, SettingsPage.STORAGE, SettingsPage.BACKUP, SettingsPage.LAZER),
        listOf(SettingsPage.BEHAVIOR, SettingsPage.DEVICE, SettingsPage.DEVELOPER),
        listOf(SettingsPage.UPDATES, SettingsPage.ABOUT),
    )

private fun parentOf(page: SettingsPage): SettingsPage =
    when (page) {
        SettingsPage.LICENSES -> SettingsPage.ABOUT
        SettingsPage.TYPOGRAPHY, SettingsPage.PLAYER_STYLE -> SettingsPage.APPEARANCE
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
        page = parentOf(page)
        highlight = null
    }

    Box(modifier.fillMaxSize().tonalBackdrop()) {
        CompositionLocalProvider(LocalSettingsHighlight provides highlight) {
            AnimatedContent(
                targetState = page,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val forward =
                        (initialState == SettingsPage.ROOT && targetState != SettingsPage.ROOT) ||
                            targetState == SettingsPage.LICENSES ||
                            targetState == SettingsPage.TYPOGRAPHY ||
                            targetState == SettingsPage.PLAYER_STYLE
                    if (forward) {
                        (
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 10 } +
                                fadeIn(tween(180))
                        ) togetherWith
                            (
                                slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { -it / 20 } +
                                    fadeOut(tween(120))
                            )
                    } else {
                        (
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 20 } +
                                fadeIn(tween(180))
                        ) togetherWith
                            (
                                slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { it / 10 } +
                                    fadeOut(tween(120))
                            )
                    }
                },
                label = "settingsPages",
            ) { current ->
                pageStateHolder.SaveableStateProvider(current.name) {
                    when (current) {
                        SettingsPage.ROOT -> {
                            SettingsRoot(
                                updateChannel = settings.updateChannel,
                                onBack = onBack,
                                onOpen = { page = it },
                                onSearch = { searchOpen = true },
                            )
                        }

                        SettingsPage.ACCOUNT -> {
                            AccountPage(viewModel, close)
                        }

                        SettingsPage.MUSIC -> {
                            MusicPage(viewModel, close)
                        }

                        SettingsPage.CONTENT -> {
                            ContentPage(viewModel, { proxyOpen = true }, close)
                        }

                        SettingsPage.LANGUAGE -> {
                            LanguagePage(close)
                        }

                        SettingsPage.APPEARANCE -> {
                            AppearancePage(
                                viewModel,
                                onOpenTypography = { page = SettingsPage.TYPOGRAPHY },
                                onOpenPlayerStyle = { page = SettingsPage.PLAYER_STYLE },
                                onBack = close,
                            )
                        }

                        SettingsPage.TYPOGRAPHY -> {
                            TypographyPage(viewModel, close)
                        }

                        SettingsPage.PLAYER_STYLE -> {
                            PlayerStylePage(viewModel, close)
                        }

                        SettingsPage.PLAYBACK -> {
                            PlaybackPage(viewModel, { page = SettingsPage.EQUALIZER }, close)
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

                        SettingsPage.DEVELOPER -> {
                            DeveloperPage(viewModel, close)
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

                        SettingsPage.SOURCES -> {
                            SourcesPage(viewModel, close)
                        }

                        SettingsPage.STATS -> {
                            StatsPage(viewModel, close)
                        }

                        SettingsPage.UPDATES -> {
                            UpdatesPage(viewModel, close)
                        }

                        SettingsPage.ABOUT -> {
                            AboutPage({ page = SettingsPage.LICENSES }, close)
                        }

                        SettingsPage.LICENSES -> {
                            LicensesPage(close)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { -it / 8 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it / 8 },
            modifier =
                Modifier
                    .fillMaxSize()
                    .zIndex(10f),
        ) {
            SettingsSearchOverlay(
                onClose = { searchOpen = false },
                onPick = { setting ->
                    searchOpen = false
                    highlight = setting.name
                    page = setting.page
                },
            )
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

@Composable
private fun SettingsRoot(
    updateChannel: UpdateChannel,
    onBack: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onSearch: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = remember { UpdateChecker.installedVersion(context) }

    SettingsPageScaffold(title = stringResource(R.string.settings), onBack = onBack) {
        Spacer(Modifier.height(4.dp))
        SearchEntryBar(onClick = onSearch)
        Spacer(Modifier.height(14.dp))
        rootPageGroups.forEachIndexed { groupIndex, pages ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                pages.forEachIndexed { itemIndex, page ->
                    SettingsPageCard(
                        page = page,
                        installedVersion = version,
                        updateChannel = updateChannel,
                        itemIndex = groupIndex + itemIndex,
                        shape = groupShape(itemIndex, pages.size),
                        onOpen = onOpen,
                    )
                }
            }
            if (groupIndex != rootPageGroups.lastIndex) Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsPageCard(
    page: SettingsPage,
    installedVersion: String,
    updateChannel: UpdateChannel,
    itemIndex: Int,
    shape: androidx.compose.ui.graphics.Shape,
    onOpen: (SettingsPage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pageTitleStyle =
        MaterialTheme.typography.titleMedium.copy(
            fontSize = 19.sp,
            lineHeight = 24.sp,
        )
    val pageSubtitleStyle =
        MaterialTheme.typography.bodySmall.copy(
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )
    val (iconContainer, iconContent) =
        when (itemIndex % 4) {
            0 -> colors.primaryContainer to colors.onPrimaryContainer
            1 -> colors.secondaryContainer to colors.onSecondaryContainer
            2 -> colors.tertiaryContainer to colors.onTertiaryContainer
            else -> colors.surfaceContainerHighest to colors.onSurface
        }
    val subtitle =
        when (page) {
            SettingsPage.UPDATES -> "$installedVersion · ${updateChannel.label}"
            else -> page.subtitleText()
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceContainer,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .scrollReveal()
                    .bounceClick(pressedScale = 0.99f) { onOpen(page) }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = iconContainer,
                contentColor = iconContent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(page.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = page.titleText(),
                    style = pageTitleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = pageSubtitleStyle,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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

    LaunchedEffect(Unit) {
        delay(120)
        focus.requestFocus()
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .tonalBackdrop()
                .imePadding(),
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                modifier =
                    Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    keyboard?.hide()
                    onClose()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                TextField(
                    state = queryState,
                    modifier =
                        Modifier
                            .weight(1f)
                            .focusRequester(focus),
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(1, 2),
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
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear))
                    }
                }
            }
        }

        if (query.isBlank()) {
            if (history.items.isEmpty()) SearchHint(onSelect = { query = it }) else SettingsSearchHistoryList(history = history, onSelect = { query = it })
        } else if (results.isEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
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
                Text(stringResource(R.string.no_settings_found), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.try_a_different_word_like_theme_crossfade_or_cache),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.navigationBarsPadding().padding(bottom = vn.kozu.ui.components.LocalOverlayBottomInset.current),
            ) {
                items(results, key = { it.name }) { setting ->
                    val index = results.indexOf(setting)
                    val resultTitle = setting.titleText()
                    val resultDescription = setting.descriptionText()
                    val resultPageTitle = setting.page.titleText()
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .bounceClick(pressedScale = 0.985f) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHint(onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = colors.onSurfaceVariant.copy(alpha = 0.32f),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.find_a_setting),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurfaceVariant.copy(alpha = 0.58f),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.try_theme_playback_cache_or_downloads),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant.copy(alpha = 0.38f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SUGGESTED_PAGES.forEach { page ->
                val label = page.titleText()
                AssistChip(onClick = { onSelect(label) }, label = { Text(label) })
            }
        }
    }
}

private val SUGGESTED_PAGES =
    listOf(
        SettingsPage.APPEARANCE,
        SettingsPage.PLAYBACK,
        SettingsPage.STORAGE,
        SettingsPage.DOWNLOADS,
        SettingsPage.LANGUAGE,
    )

@Composable
private fun SearchEntryBar(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(58.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = stringResource(R.string.search_settings),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.search_settings),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
