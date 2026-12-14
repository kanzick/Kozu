@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import vn.kozu.R
import vn.kozu.data.repository.CatalogSource
import vn.kozu.domain.model.AccentColor
import vn.kozu.domain.model.AppStyle
import vn.kozu.domain.model.ArtworkQuality
import vn.kozu.domain.model.ArtworkShape
import vn.kozu.domain.model.CrossfadeDuration
import vn.kozu.domain.model.LibraryDensity
import vn.kozu.domain.model.LibraryNavigationMode
import vn.kozu.domain.model.MixSize
import vn.kozu.domain.model.ModeFilter
import vn.kozu.domain.model.MotionBlurLevel
import vn.kozu.domain.model.NavigationStyle
import vn.kozu.domain.model.PaletteStyle
import vn.kozu.domain.model.ProxySettings
import vn.kozu.domain.model.QuickPicksLayout
import vn.kozu.domain.model.QuickPicksSource
import vn.kozu.domain.model.SliderStyle
import vn.kozu.domain.model.StartTab
import vn.kozu.domain.model.StatusFilter
import vn.kozu.domain.model.StreamMode
import vn.kozu.domain.model.ThemeMode
import vn.kozu.domain.model.ThemePreset
import vn.kozu.domain.model.TopSize
import vn.kozu.domain.model.UiDensity
import vn.kozu.domain.model.YourMixStyle
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.transformTextInput
import vn.kozu.util.AppIcon
import vn.kozu.util.AppStrings

@Composable
fun AppearancePage(
    viewModel: SettingsViewModel,
    onOpenTypography: () -> Unit,
    onOpenPlayerStyle: () -> Unit,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appearance = settings.appearance
    val context = LocalContext.current
    var appIcon by remember { mutableStateOf(AppIcon.current(context)) }
    val floating = settings.navigationStyle == NavigationStyle.FLOATING
    val supportsCompactNav = floating || settings.navigationStyle == NavigationStyle.DOCK
    var showPresets by remember { mutableStateOf(false) }

    val amoledDescription =
        stringResource(
            if (settings.amoled) {
                R.string.on_true_black_background_with_darker_cards_applies_i
            } else {
                R.string.off_standard_dark_surfaces_turn_on_for_a_true_black
            }
        )
    val accentDescription = stringResource(R.string.accent_switches_to_custom)

    SettingsScaffold(title = stringResource(R.string.appearance), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_group_theme)) {
            dropdown(
                Setting.APP_THEME,
                settings.themeMode,
                ThemeMode.entries.toList(),
                { it.label },
                onSelect = viewModel::setThemeMode,
            )
            switch(
                Setting.PURE_BLACK,
                settings.amoled,
                description = amoledDescription,
                onChange = viewModel::setAmoled,
            )
            dropdown(
                Setting.APP_ICON,
                appIcon,
                AppIcon.entries.toList(),
                { it.label },
                leading = { icon ->
                    Surface(
                        Modifier.size(22.dp),
                        shape = CircleShape,
                        color =
                            when (icon) {
                                AppIcon.DEFAULT -> Color(0xFFFF66AA)
                                AppIcon.MIDNIGHT -> Color(0xFF3B2F6B)
                                AppIcon.MINT -> Color(0xFF2BC4A8)
                                AppIcon.VIOLET -> Color(0xFF8C66FF)
                            },
                    ) {}
                },
            ) { chosen ->
                AppIcon.apply(context, chosen)
                appIcon = chosen
            }
            dropdown(
                Setting.APP_STYLE,
                settings.appStyle,
                AppStyle.entries.toList(),
                { it.label },
                onSelect = viewModel::setAppStyle,
            )
            navigation(
                Setting.THEME_PRESET,
                value = settings.themePreset.label,
                description = settings.themePreset.description,
                onClick = { showPresets = true },
            )
            dropdown(
                Setting.ACCENT_COLOR,
                settings.accent,
                AccentColor.entries.toList(),
                { it.label },
                leading = { accent ->
                    Surface(Modifier.size(22.dp), shape = CircleShape, color = accent.color) {}
                },
                description = accentDescription,
            ) { accent ->
                viewModel.save {
                    setAccent(accent)
                    setThemePreset(ThemePreset.CUSTOM)
                }
            }
            switch(
                Setting.ARTWORK_COLORS,
                settings.artworkColors,
                onChange = viewModel::setArtworkColors,
            )
            dropdown(
                Setting.PALETTE_STYLE,
                settings.paletteStyle,
                PaletteStyle.entries.toList(),
                { it.label },
                description =
                    AppStrings.get(
                        R.string.current_summary,
                        settings.paletteStyle.label,
                        settings.paletteStyle.description,
                    ),
            ) { style ->
                viewModel.save { setPaletteStyle(style) }
            }
            dropdown(
                Setting.UI_DENSITY,
                appearance.density,
                UiDensity.entries.toList(),
                { it.label },
                description =
                    AppStrings.get(
                        R.string.current_summary,
                        appearance.density.label,
                        appearance.density.description,
                    ),
            ) { value ->
                viewModel.updateAppearance { copy(density = value) }
            }
            switch(Setting.COMPACT_MODE, appearance.density != UiDensity.COMFORTABLE) { enabled ->
                viewModel.updateAppearance {
                    copy(density = if (enabled) UiDensity.COMPACT else UiDensity.COMFORTABLE)
                }
            }
            dropdown(
                Setting.ARTWORK_SHAPE,
                appearance.artworkShape,
                ArtworkShape.entries.toList(),
                {
                    if (it == ArtworkShape.DEFAULT) stringResource(R.string.default_per_screen)
                    else it.label
                },
                leading = { value -> ShapeSwatch(value) },
            ) { value ->
                viewModel.updateAppearance { copy(artworkShape = value) }
            }
            dropdown(
                Setting.SLIDER_STYLE,
                appearance.sliderStyle,
                SliderStyle.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.updateAppearance { copy(sliderStyle = value) }
            }
            custom { shape -> SliderPreviewCard(shape = shape, style = appearance.sliderStyle) }
            dropdown(
                Setting.MOTION_BLUR,
                settings.motionBlur,
                MotionBlurLevel.entries.toList(),
                { it.label },
                enabled =
                    !settings.performanceMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            ) { level ->
                viewModel.save { setMotionBlur(level) }
            }
            switch(Setting.PERFORMANCE_MODE, settings.performanceMode) { enabled ->
                viewModel.save { setPerformanceMode(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.liquid_glass)) {
            switch(
                Setting.LIQUID_GLASS,
                settings.liquidGlass,
                enabled =
                    !settings.performanceMode &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            ) { enabled ->
                viewModel.save { setLiquidGlass(enabled) }
            }
            slider(
                Setting.GLASS_BLUR,
                settings.glassBlur.toFloat(),
                0f..24f,
                valueLabel = { "${it.toInt()} dp" },
                enabled = settings.liquidGlass,
                unit = 1f,
            ) { value ->
                viewModel.save { setGlassBlur(value.toInt()) }
            }
            slider(
                Setting.GLASS_LENS,
                settings.glassLens.toFloat(),
                0f..100f,
                valueLabel = { "${it.toInt()}%" },
                enabled = settings.liquidGlass,
                unit = 5f,
            ) { value ->
                viewModel.save { setGlassLens(value.toInt()) }
            }
            slider(
                Setting.GLASS_TINT,
                settings.glassTint.toFloat(),
                0f..60f,
                valueLabel = { "${it.toInt()}%" },
                enabled = settings.liquidGlass,
                unit = 5f,
            ) { value ->
                viewModel.save { setGlassTint(value.toInt()) }
            }
            slider(
                Setting.GLASS_VIBRANCY,
                settings.glassVibrancy.toFloat(),
                0f..100f,
                valueLabel = { "${it.toInt()}%" },
                enabled = settings.liquidGlass,
                unit = 5f,
            ) { value ->
                viewModel.save { setGlassVibrancy(value.toInt()) }
            }
            switch(
                Setting.GLASS_DISPERSION,
                settings.glassDispersion,
                enabled =
                    settings.liquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            ) { enabled ->
                viewModel.save { setGlassDispersion(enabled) }
            }
            switch(Setting.GLASS_NAV, settings.glassNav, enabled = settings.liquidGlass) { enabled
                ->
                viewModel.save { setGlassNav(enabled) }
            }
            switch(Setting.GLASS_MINI, settings.glassMini, enabled = settings.liquidGlass) { enabled
                ->
                viewModel.save { setGlassMini(enabled) }
            }
            switch(Setting.GLASS_POPUPS, settings.glassPopups, enabled = settings.liquidGlass) {
                enabled ->
                viewModel.save { setGlassPopups(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.player)) {
            navigation(
                Setting.TYPOGRAPHY_ENTRY,
                value = settings.appFont.label,
                onClick = onOpenTypography,
            )
            navigation(
                Setting.PLAYER_PAGE_ENTRY,
                value = appearance.miniStyle.label,
                onClick = onOpenPlayerStyle,
            )
        }
        SettingsSection(stringResource(R.string.settings_group_misc)) {
            dropdown(
                Setting.NAV_STYLE,
                settings.navigationStyle,
                NavigationStyle.entries.toList(),
                {
                    stringResource(
                        when (it) {
                            NavigationStyle.FLOATING -> R.string.expressive_pill
                            NavigationStyle.DOCK -> R.string.navigation_style_dock
                            NavigationStyle.MINIMAL -> R.string.navigation_style_minimal
                            NavigationStyle.CLASSIC -> R.string.classic
                        }
                    )
                },
                onSelect = viewModel::setNavigationStyle,
            )
            switch(Setting.COMPACT_NAV, settings.compactNavigation, enabled = supportsCompactNav) {
                enabled ->
                viewModel.save { setCompactNavigation(enabled) }
            }
            if (floating) {
                slider(
                    Setting.NAV_RADIUS,
                    settings.navCornerRadius.toFloat(),
                    0f..32f,
                    valueLabel = { "${it.toInt()} dp" },
                    unit = 1f,
                ) { value ->
                    viewModel.save { setNavCornerRadius(value.toInt()) }
                }
            }
            dropdown(
                Setting.DEFAULT_TAB,
                settings.startTab,
                StartTab.entries.toList(),
                { it.label },
                onSelect = viewModel::setStartTab,
            )
            dropdown(
                Setting.LIBRARY_LAYOUT,
                settings.libraryNavigationMode,
                LibraryNavigationMode.entries.toList(),
                { it.label },
            ) { mode ->
                viewModel.save { setLibraryNavigationMode(mode) }
            }
            dropdown(
                Setting.LIBRARY_DENSITY,
                settings.libraryDensity,
                LibraryDensity.entries.toList(),
                { it.label },
            ) { density ->
                viewModel.save { setLibraryDensity(density) }
            }
        }
    }

    if (showPresets) {
        ThemePresetSheet(
            selected = settings.themePreset,
            accent = settings.accent,
            artworkColors = settings.artworkColors,
            onSelect = { preset -> viewModel.save { setThemePreset(preset) } },
            onArtworkColors = viewModel::setArtworkColors,
            onDismiss = { showPresets = false },
        )
    }
}

@Composable
fun PlaybackPage(viewModel: SettingsViewModel, onOpenEqualizer: () -> Unit, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val batteryLabel = stringResource(R.string.open_battery_settings)
    val equalizerValue =
        stringResource(if (settings.equalizerEnabled) R.string.on else R.string.off)

    SettingsScaffold(title = stringResource(R.string.playback), onBack = onBack) {
        SettingsSection(stringResource(R.string.player)) {
            dropdown(
                Setting.STREAM_QUALITY,
                settings.streamMode,
                StreamMode.entries.toList(),
                { it.label },
                onSelect = viewModel::setStreamMode,
            )
            switch(
                Setting.WIFI_ONLY_STREAM,
                settings.wifiOnlyStreaming,
                onChange = viewModel::setWifiOnlyStreaming,
            )
            switch(Setting.SKIP_SILENCE, settings.skipSilence, onChange = viewModel::setSkipSilence)
            dropdown(
                Setting.CROSSFADE,
                settings.crossfade,
                CrossfadeDuration.entries.toList(),
                { it.label },
            ) { value ->
                viewModel.save { setCrossfade(value) }
            }
            switch(Setting.HIFI, settings.hiFiMode) { enabled ->
                viewModel.save { setHiFiMode(enabled) }
            }
            switch(Setting.OFFLOAD, settings.hardwareOffload) { enabled ->
                viewModel.save { setHardwareOffload(enabled) }
            }
            switch(Setting.PRELOAD_NEXT, settings.preloadNext) { enabled ->
                viewModel.save { setPreloadNext(enabled) }
            }
            navigation(Setting.EQUALIZER_BANDS, value = equalizerValue, onClick = onOpenEqualizer)
        }
        SettingsSection(stringResource(R.string.queue)) {
            switch(Setting.REMEMBER_SHUFFLE, settings.rememberShuffle) { enabled ->
                viewModel.save { setRememberShuffle(enabled) }
            }
            switch(Setting.SHOW_QUEUE_HISTORY, settings.showQueueHistory) { enabled ->
                viewModel.save { setShowQueueHistory(enabled) }
            }
            switch(Setting.AUTOPLAY, settings.autoplay) { enabled ->
                viewModel.save { setAutoplay(enabled) }
            }
            switch(Setting.AVOID_REPEATS, settings.avoidRepeats, enabled = settings.autoplay) {
                enabled ->
                viewModel.save { setAvoidRepeats(enabled) }
            }
            switch(Setting.DEDUPE_QUEUE, settings.dedupeQueue) { enabled ->
                viewModel.save { setDedupeQueue(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.settings_group_misc)) {
            switch(Setting.KEEP_PLAYING, settings.keepPlayingAfterClose) { enabled ->
                viewModel.save { setKeepPlayingAfterClose(enabled) }
            }
            action(Setting.BATTERY_OPT, batteryLabel) { openBatterySettings(context) }
            switch(Setting.PAUSE_HEADSET, settings.pauseOnHeadsetDisconnect) { enabled ->
                viewModel.save { setPauseOnHeadsetDisconnect(enabled) }
            }
            switch(Setting.RESUME_HEADSET, settings.resumeOnHeadset) { enabled ->
                viewModel.save { setResumeOnHeadset(enabled) }
            }
        }
    }
}

@Composable
fun BehaviorPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val systemSettingsLabel = stringResource(R.string.open_system_settings)

    SettingsScaffold(title = stringResource(R.string.behavior), onBack = onBack) {
        SettingsSection(stringResource(R.string.player)) {
            switch(Setting.ARTWORK_SWIPE, settings.artworkSwipe) { enabled ->
                viewModel.save { setArtworkSwipe(enabled) }
            }
            switch(Setting.AUTO_OPEN_PLAYER, settings.autoOpenPlayer) { enabled ->
                viewModel.save { setAutoOpenPlayer(enabled) }
            }
            switch(Setting.KEEP_SCREEN_ON, settings.keepScreenOn) { enabled ->
                viewModel.save { setKeepScreenOn(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.search)) {
            switch(Setting.DOUBLE_TAP_SEARCH, settings.doubleTapSearch) { enabled ->
                viewModel.save { setDoubleTapSearch(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.haptics)) {
            switch(Setting.HAPTICS, settings.hapticFeedback) { enabled ->
                viewModel.save { setHapticFeedback(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.osu_link_integration)) {
            action(Setting.OSU_LINKS, systemSettingsLabel) { openDefaultLinkSettings(context) }
        }
    }
}

@Composable
fun MusicPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val lastSync =
        if (settings.lastSyncAt > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(settings.lastSyncAt))
        } else {
            stringResource(R.string.never)
        }
    val source =
        when (catalog.mixSource) {
            CatalogSource.OFFICIAL_OSU -> stringResource(R.string.official_osu)
            CatalogSource.PUBLIC_MIRROR -> stringResource(R.string.public_fallback)
            CatalogSource.MIXED -> stringResource(R.string.official_fallback)
            CatalogSource.NONE -> stringResource(R.string.connecting)
        }
    val syncLabel = stringResource(if (syncing) R.string.syncing else R.string.sync_now)
    val syncDescription = stringResource(R.string.sync_now_description, lastSync)
    val catalogSourceTitle = stringResource(R.string.catalog_source)
    val catalogHint =
        catalog.error ?: stringResource(R.string.beatmap_listings_and_updates_come_from_osu)
    val refreshLabel =
        stringResource(if (catalog.isRefreshing) R.string.refreshing else R.string.refresh_catalog)
    val statusSummary =
        settings.statusFilters
            .sortedBy { StatusFilter.OPTIONS.indexOf(it) }
            .joinToString(", ") { it.label }
            .ifBlank { stringResource(R.string.status_filter_any) }

    SettingsScaffold(title = stringResource(R.string.music), onBack = onBack) {
        SettingsSection(stringResource(R.string.default_filters)) {
            multiChoice(
                setting = Setting.DEFAULT_STATUS,
                selected = settings.statusFilters,
                options = StatusFilter.OPTIONS,
                label = { it.label },
                summary = statusSummary,
                toggle = { selected, option, checked ->
                    StatusFilter.toggleSelection(selected, option, checked)
                },
                onSelect = viewModel::setStatusFilters,
            )
            dropdown(
                Setting.DEFAULT_MODE,
                settings.modeFilter,
                ModeFilter.entries.toList(),
                { it.label },
                onSelect = viewModel::setModeFilter,
            )
        }
        SettingsSection(stringResource(R.string.sync_and_library)) {
            action(
                Setting.SYNC_NOW,
                label = syncLabel,
                description = syncDescription,
                enabled = !syncing,
            ) {
                viewModel.syncNow()
            }
            switch(Setting.AUTO_SYNC, settings.autoSyncLibrary) { enabled ->
                viewModel.save { setAutoSyncLibrary(enabled) }
            }
        }
        SettingsSection(stringResource(R.string.osu_catalog)) {
            info(
                icon = Setting.DEFAULT_MODE.icon,
                title = catalogSourceTitle,
                value = source,
                description = catalogHint,
            )
            action(Setting.REFRESH_CATALOG, label = refreshLabel, enabled = !catalog.isRefreshing) {
                viewModel.refreshCatalog()
            }
        }
        SettingsSection(stringResource(R.string.visual_quality)) {
            dropdown(
                Setting.ARTWORK_WIFI,
                settings.artworkQualityWifi,
                ArtworkQuality.entries.toList(),
                { "${it.label} · ${it.description}" },
            ) { value ->
                viewModel.save { setArtworkQualityWifi(value) }
            }
            dropdown(
                Setting.ARTWORK_MOBILE,
                settings.artworkQualityMobile,
                ArtworkQuality.entries.toList(),
                { "${it.label} · ${it.description}" },
            ) { value ->
                viewModel.save { setArtworkQualityMobile(value) }
            }
            slider(
                Setting.IMAGE_CACHE,
                settings.imageCacheMb.toFloat(),
                16f..256f,
                valueLabel = { "${it.toInt()} MB" },
                unit = 16f,
            ) { value ->
                viewModel.save { setImageCacheMb(value.toInt()) }
            }
        }
    }
}

@Composable
fun ContentPage(viewModel: SettingsViewModel, onOpenProxy: () -> Unit, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val clearHistoryLabel = stringResource(R.string.clear_history)
    val clearSearchesLabel = stringResource(R.string.clear_searches)

    SettingsScaffold(
        title = stringResource(R.string.content),
        onBack = onBack,
        onRefresh = { viewModel.refreshCatalog() },
    ) {
        SettingsSection(stringResource(R.string.settings_group_general)) {
            switch(Setting.SHOW_EXPLICIT, settings.showExplicit) { enabled ->
                viewModel.save { setShowExplicit(enabled) }
            }
            switch(Setting.PREFER_UNICODE, settings.preferUnicode) { enabled ->
                viewModel.save { setPreferUnicode(enabled) }
            }
            switch(Setting.SHOW_MAPPER, settings.showMapper) { enabled ->
                viewModel.save { setShowMapper(enabled) }
            }
            dropdown(Setting.TOP_SIZE, settings.topSize, TopSize.entries.toList(), { it.label }) {
                size ->
                viewModel.save { setTopSize(size) }
            }
        }
        SettingsSection(stringResource(R.string.home)) {
            switch(Setting.SHOW_QUICK_PICKS, settings.showQuickPicks) { enabled ->
                viewModel.save { setShowQuickPicks(enabled) }
            }
            dropdown(
                Setting.QUICK_PICKS_SOURCE,
                settings.quickPicksSource,
                QuickPicksSource.entries.toList(),
                { it.label },
                enabled = settings.showQuickPicks,
            ) { source ->
                viewModel.save { setQuickPicksSource(source) }
            }
            dropdown(
                Setting.QUICK_PICKS_LAYOUT,
                settings.quickPicksLayout,
                QuickPicksLayout.entries.toList(),
                { it.label },
                enabled = settings.showQuickPicks,
            ) { layout ->
                viewModel.save { setQuickPicksLayout(layout) }
            }
            dropdown(
                Setting.YOUR_MIX_STYLE,
                settings.yourMixStyle,
                YourMixStyle.entries.toList(),
                { it.label },
                enabled = settings.showMixCard,
            ) { style ->
                viewModel.save { setYourMixStyle(style) }
            }
            switch(Setting.SHOW_MIX_CARD, settings.showMixCard) { enabled ->
                viewModel.save { setShowMixCard(enabled) }
            }
            dropdown(Setting.MIX_SIZE, settings.mixSize, MixSize.entries.toList(), { it.label }) {
                size ->
                viewModel.save { setMixSize(size) }
            }
            custom { shape ->
                DisplayNameItem(
                    shape = shape,
                    name = settings.displayName,
                    onCommit = viewModel::setDisplayName,
                )
            }
        }
        SettingsSection(stringResource(R.string.network)) {
            navigation(Setting.PROXY, value = proxySummary(settings.proxy), onClick = onOpenProxy)
        }
        SettingsSection(stringResource(R.string.settings_group_listen_history)) {
            switch(Setting.PAUSE_LISTEN_HISTORY, settings.pauseListenHistory) { enabled ->
                viewModel.save { setPauseListenHistory(enabled) }
            }
            action(Setting.CLEAR_HISTORY, clearHistoryLabel, destructive = true) {
                viewModel.clearHistory()
            }
        }
        SettingsSection(stringResource(R.string.settings_group_search_history)) {
            switch(Setting.PAUSE_SEARCH_HISTORY, settings.pauseSearchHistory) { enabled ->
                viewModel.save { setPauseSearchHistory(enabled) }
            }
            action(Setting.CLEAR_SEARCHES, clearSearchesLabel, destructive = true) {
                viewModel.clearSearches()
            }
        }
        SettingsSection(stringResource(R.string.privacy)) {
            switch(Setting.DISABLE_SCREENSHOT, settings.disableScreenshot) { enabled ->
                viewModel.save { setDisableScreenshot(enabled) }
            }
        }
    }
}

@Composable
private fun DisplayNameItem(
    shape: androidx.compose.ui.graphics.Shape,
    name: String,
    onCommit: (String) -> Unit,
) {
    var draft by remember(name) { mutableStateOf(name) }
    val draftState = rememberSyncedTextFieldState(draft) { draft = it }
    SettingCard(setting = Setting.DISPLAY_NAME, shape = shape, onClick = null) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
            ItemText(Setting.DISPLAY_NAME.titleText(), Setting.DISPLAY_NAME.descriptionText())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                state = draftState,
                inputTransformation = transformTextInput { it.take(24) },
                modifier =
                    Modifier.fillMaxWidth().onFocusChanged { focus ->
                        if (!focus.isFocused && draft != name) onCommit(draft)
                    },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                placeholder = {
                    Text(stringResource(R.string.leave_blank_to_use_your_osu_username))
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { onCommit(draft) },
            )
        }
    }
}

fun proxySummary(proxy: ProxySettings): String =
    if (proxy.isActive) "${proxy.type.label} · ${proxy.host}:${proxy.port}"
    else AppStrings.get(R.string.disabled)

private fun openBatterySettings(context: android.content.Context) {
    val intents =
        listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    startFirst(context, intents)
}

private fun openDefaultLinkSettings(context: android.content.Context) {
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                Intent(
                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        }
        add(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        )
    }
    startFirst(context, intents)
}

private fun startFirst(context: android.content.Context, intents: List<Intent>) {
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {}
    }
}
