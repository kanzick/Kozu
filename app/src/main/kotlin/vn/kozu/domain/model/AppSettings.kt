package vn.kozu.domain.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import vn.kozu.R
import vn.kozu.util.AppStrings

enum class ThemeMode(val key: String, @param:StringRes private val labelRes: Int) {
    SYSTEM("system", R.string.theme_mode_system),
    LIGHT("light", R.string.theme_mode_light),
    DARK("dark", R.string.theme_mode_dark);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AppStyle(val key: String, @param:StringRes private val labelRes: Int) {
    EXPRESSIVE("expressive", R.string.app_style_expressive),
    CLASSIC("classic", R.string.app_style_classic);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): AppStyle = entries.firstOrNull { it.key == key } ?: EXPRESSIVE
    }
}

enum class NavigationStyle(val key: String, @param:StringRes private val labelRes: Int) {
    FLOATING("floating", R.string.navigation_style_floating),
    DOCK("dock", R.string.navigation_style_dock),
    MINIMAL("minimal", R.string.navigation_style_minimal),
    CLASSIC("classic", R.string.navigation_style_classic);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): NavigationStyle =
            entries.firstOrNull { it.key == key } ?: FLOATING
    }
}

enum class StartTab(val key: String, @param:StringRes private val labelRes: Int) {
    HOME("home", R.string.start_tab_home),
    EXPLORE("explore", R.string.start_tab_explore),
    LIBRARY("library", R.string.start_tab_library),
    GAME("game", R.string.start_tab_game);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): StartTab = entries.firstOrNull { it.key == key } ?: HOME
    }
}

enum class AccentColor(
    val key: String,
    @param:StringRes private val labelRes: Int,
    val color: Color,
) {
    PINK("pink", R.string.accent_color_pink, Color(0xFFFF66AA)),
    PURPLE("purple", R.string.accent_color_purple, Color(0xFF8C66FF)),
    BLUE("blue", R.string.accent_color_blue, Color(0xFF3FA9F5)),
    TEAL("teal", R.string.accent_color_teal, Color(0xFF2BC4A8)),
    GREEN("green", R.string.accent_color_green, Color(0xFF7ACB3F)),
    YELLOW("yellow", R.string.accent_color_yellow, Color(0xFFFFB800)),
    ORANGE("orange", R.string.accent_color_orange, Color(0xFFFF8A4C)),
    RED("red", R.string.accent_color_red, Color(0xFFFF5C5C));

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): AccentColor = entries.firstOrNull { it.key == key } ?: PINK
    }
}

enum class StreamMode(val key: String, @param:StringRes private val labelRes: Int) {
    FULL("full", R.string.stream_mode_full),
    PREVIEW("preview", R.string.stream_mode_preview);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): StreamMode = entries.firstOrNull { it.key == key } ?: FULL
    }
}

enum class ModeFilter(
    val key: String,
    @param:StringRes private val labelRes: Int,
    val apiValue: Int?,
) {
    ANY("any", R.string.mode_filter_any, null),
    OSU("osu", R.string.mode_filter_osu, 0),
    TAIKO("taiko", R.string.mode_filter_taiko, 1),
    CATCH("catch", R.string.mode_filter_catch, 2),
    MANIA("mania", R.string.mode_filter_mania, 3);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): ModeFilter = entries.firstOrNull { it.key == key } ?: ANY
    }
}

enum class StatusFilter(val key: String, @param:StringRes private val labelRes: Int) {
    HAS_LEADERBOARD("has_leaderboard", R.string.status_filter_has_leaderboard),
    RANKED("ranked", R.string.status_filter_ranked),
    QUALIFIED("qualified", R.string.status_filter_qualified),
    LOVED("loved", R.string.status_filter_loved),
    PENDING("pending", R.string.status_filter_pending),
    WIP("wip", R.string.status_filter_wip),
    GRAVEYARD("graveyard", R.string.status_filter_graveyard),
    ANY("any", R.string.status_filter_any);

    val label: String
        get() = AppStrings.get(labelRes)

    fun toBrowseStatus(): BrowseStatus? =
        when (this) {
            HAS_LEADERBOARD -> BrowseStatus.HAS_LEADERBOARD
            RANKED -> BrowseStatus.RANKED
            QUALIFIED -> BrowseStatus.QUALIFIED
            LOVED -> BrowseStatus.LOVED
            PENDING -> BrowseStatus.PENDING
            WIP -> BrowseStatus.WIP
            GRAVEYARD -> BrowseStatus.GRAVEYARD
            ANY -> BrowseStatus.ANY
        }

    companion object {
        val DEFAULT_SELECTION: Set<StatusFilter> = linkedSetOf(RANKED, LOVED)
        val OPTIONS: List<StatusFilter> =
            listOf(HAS_LEADERBOARD, RANKED, QUALIFIED, LOVED, PENDING, WIP, GRAVEYARD, ANY)

        fun toggleSelection(
            selection: Set<StatusFilter>,
            option: StatusFilter,
            checked: Boolean,
        ): Set<StatusFilter> {
            if (option == ANY)
                return if (checked) setOf(ANY) else normalizeSelection(selection - ANY)

            val current = selection - ANY
            val changed = if (checked) current + option else current - option
            return normalizeSelection(changed)
        }

        fun normalizeSelection(selection: Set<StatusFilter>): Set<StatusFilter> {
            val specific = selection - ANY
            if (specific.isEmpty()) return setOf(ANY)

            val normalized =
                if (HAS_LEADERBOARD in specific) {
                    specific - setOf(RANKED, QUALIFIED, LOVED)
                } else {
                    specific
                }
            return normalized.ifEmpty { setOf(ANY) }
        }

        fun fromStored(value: String?): Set<StatusFilter> {
            if (value.isNullOrBlank() || value == "default") return DEFAULT_SELECTION
            val parsed =
                value
                    .split(',')
                    .mapNotNull { key -> OPTIONS.firstOrNull { it.key == key.trim() } }
                    .toSet()
            return if (parsed.isEmpty()) DEFAULT_SELECTION else normalizeSelection(parsed)
        }

        fun encode(selection: Set<StatusFilter>): String =
            normalizeSelection(selection)
                .sortedBy { OPTIONS.indexOf(it) }
                .joinToString(",") { it.key }

        fun fromBrowseStatus(status: BrowseStatus): StatusFilter? =
            when (status) {
                BrowseStatus.HAS_LEADERBOARD -> HAS_LEADERBOARD
                BrowseStatus.RANKED -> RANKED
                BrowseStatus.QUALIFIED -> QUALIFIED
                BrowseStatus.LOVED -> LOVED
                BrowseStatus.PENDING -> PENDING
                BrowseStatus.WIP -> WIP
                BrowseStatus.GRAVEYARD -> GRAVEYARD
                BrowseStatus.ANY -> ANY
                BrowseStatus.APPROVED -> null
                else -> null
            }
    }
}

enum class AppFont(val key: String, @param:StringRes private val labelRes: Int) {
    COMFORTAA("comfortaa", R.string.app_font_comfortaa),
    GOOGLE_SANS_FLEX("google_sans_flex", R.string.app_font_google_sans_flex),
    GOOGLE_SANS("google_sans", R.string.app_font_google_sans),
    KOZU("kozu", R.string.app_font_kozu),
    SYSTEM("system", R.string.app_font_system);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): AppFont =
            entries.firstOrNull { it.key == key } ?: COMFORTAA
    }
}

enum class LibraryNavigationMode(val key: String, @param:StringRes private val labelRes: Int) {
    COMPACT("compact", R.string.library_navigation_mode_compact),
    TAB_ROW("tab_row", R.string.library_navigation_mode_tab_row);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): LibraryNavigationMode =
            entries.firstOrNull { it.key == key } ?: COMPACT
    }
}

enum class LibraryDensity(val key: String, @param:StringRes private val labelRes: Int) {
    COMFORTABLE("comfortable", R.string.library_density_comfortable),
    COMPACT("compact", R.string.library_density_compact);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): LibraryDensity = entries.firstOrNull { it.key == key } ?: COMPACT
    }
}

enum class PlaybackIcon(val key: String, @param:StringRes private val labelRes: Int) {
    ARROW("arrow", R.string.playback_icon_arrow),
    CIRCLE("circle", R.string.playback_icon_circle),
    CIRCLE_FILLED("circle_filled", R.string.playback_icon_circle_filled),
    CIRCLE_OUTLINE("circle_outline", R.string.playback_icon_circle_outline);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): PlaybackIcon = entries.firstOrNull { it.key == key } ?: ARROW
    }
}

enum class PaletteStyle(
    val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
) {
    TONAL_SPOT(
        "tonal_spot",
        R.string.palette_style_tonal_spot,
        R.string.palette_style_tonal_spot_desc,
    ),
    VIBRANT("vibrant", R.string.palette_style_vibrant, R.string.palette_style_vibrant_desc),
    EXPRESSIVE(
        "expressive",
        R.string.palette_style_expressive,
        R.string.palette_style_expressive_desc,
    ),
    NEUTRAL("neutral", R.string.palette_style_neutral, R.string.palette_style_neutral_desc),
    MONOCHROME(
        "monochrome",
        R.string.palette_style_monochrome,
        R.string.palette_style_monochrome_desc,
    );

    val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): PaletteStyle =
            entries.firstOrNull { it.key == key } ?: TONAL_SPOT
    }
}

enum class CrossfadeDuration(
    val key: String,
    @param:StringRes private val labelRes: Int,
    val millis: Int,
) {
    OFF("off", R.string.crossfade_duration_off, 0),
    SHORT("3", R.string.crossfade_duration_short, 3_000),
    MEDIUM("5", R.string.crossfade_duration_medium, 5_000),
    LONG("8", R.string.crossfade_duration_long, 8_000),
    EXTRA_LONG("12", R.string.crossfade_duration_extra_long, 12_000);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): CrossfadeDuration = entries.firstOrNull { it.key == key } ?: OFF
    }
}

enum class MixSize(val count: Int, @param:StringRes private val labelRes: Int) {
    TWENTY_FIVE(25, R.string.mix_size_twenty_five),
    FIFTY(50, R.string.mix_size_fifty),
    HUNDRED(100, R.string.mix_size_hundred);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromCount(count: Int?): MixSize = entries.firstOrNull { it.count == count } ?: HUNDRED
    }
}

enum class QuickPicksSource(val key: String, @param:StringRes private val labelRes: Int) {
    MIX("mix", R.string.quick_picks_source_mix),
    TRENDING("trending", R.string.quick_picks_source_trending),
    NEW_RELEASES("new", R.string.quick_picks_source_new_releases),
    LOVED("loved", R.string.quick_picks_source_loved);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): QuickPicksSource = entries.firstOrNull { it.key == key } ?: MIX
    }
}

enum class YourMixStyle(val key: String, @param:StringRes private val labelRes: Int) {
    PIXEL("pixel", R.string.your_mix_style_pixel),
    BAND("band", R.string.your_mix_style_band),
    BACKDROP("backdrop", R.string.your_mix_style_backdrop),
    CARD("card", R.string.your_mix_style_card);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): YourMixStyle = entries.firstOrNull { it.key == key } ?: PIXEL
    }
}

enum class MotionBlurLevel(
    val key: String,
    val intensity: Float,
    @param:StringRes private val labelRes: Int,
) {
    OFF("off", 0f, R.string.motion_blur_off),
    LOW("low", 0.5f, R.string.motion_blur_low),
    MEDIUM("medium", 1f, R.string.motion_blur_medium),
    HIGH("high", 1.6f, R.string.motion_blur_high);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): MotionBlurLevel = entries.firstOrNull { it.key == key } ?: OFF
    }
}

enum class QuickPicksLayout(val key: String, @param:StringRes private val labelRes: Int) {
    CAROUSEL("carousel", R.string.quick_picks_layout_carousel),
    COMPACT("compact", R.string.quick_picks_layout_compact),
    PIXEL("pixel", R.string.quick_picks_layout_pixel),
    SEKAI("sekai", R.string.quick_picks_layout_sekai);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): QuickPicksLayout =
            entries.firstOrNull { it.key == key } ?: PIXEL
    }
}

enum class ArtworkQuality(
    val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
) {
    LOW("low", R.string.artwork_quality_low, R.string.artwork_quality_low_desc),
    MEDIUM("medium", R.string.artwork_quality_medium, R.string.artwork_quality_medium_desc),
    HIGH("high", R.string.artwork_quality_high, R.string.artwork_quality_high_desc);

    val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): ArtworkQuality = entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class ProxyType(val key: String, @param:StringRes private val labelRes: Int) {
    DISABLED("disabled", R.string.proxy_type_disabled),
    HTTP("http", R.string.proxy_type_http),
    SOCKS5("socks5", R.string.proxy_type_socks5);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): ProxyType = entries.firstOrNull { it.key == key } ?: DISABLED
    }
}

enum class TopSize(val count: Int, @param:StringRes private val labelRes: Int) {
    TEN(10, R.string.top_size_ten),
    TWENTY_FIVE(25, R.string.top_size_twenty_five),
    FIFTY(50, R.string.top_size_fifty),
    HUNDRED(100, R.string.top_size_hundred);

    val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromCount(count: Int?): TopSize = entries.firstOrNull { it.count == count } ?: FIFTY
    }
}

data class ProxySettings(
    val type: ProxyType = ProxyType.DISABLED,
    val host: String = "",
    val port: Int = 0,
    val username: String = "",
    val password: String = "",
) {
    val isActive: Boolean
        get() = type != ProxyType.DISABLED && host.isNotBlank() && port in 1..65535
}

enum class UpdateChannel(
    val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
    val isPrerelease: Boolean,
    val branch: String,
) {
    STABLE(
        "stable",
        R.string.update_channel_stable,
        R.string.update_channel_stable_desc,
        false,
        "main",
    ),
    DEV("dev", R.string.update_channel_dev, R.string.update_channel_dev_desc, true, "dev");

    val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): UpdateChannel = entries.firstOrNull { it.key == key } ?: STABLE
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appStyle: AppStyle = AppStyle.EXPRESSIVE,
    val navigationStyle: NavigationStyle = NavigationStyle.FLOATING,
    val startTab: StartTab = StartTab.HOME,
    val amoled: Boolean = false,
    val artworkColors: Boolean = true,
    val accent: AccentColor = AccentColor.PINK,
    val themePreset: ThemePreset = ThemePreset.DYNAMIC,
    val displayName: String = "",
    val osuClientId: String = "",
    val osuClientSecret: String = "",
    val streamMode: StreamMode = StreamMode.FULL,
    val wifiOnlyStreaming: Boolean = false,
    val streamCacheMb: Int = 64,
    val skipSilence: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerGains: List<Float> = List(5) { 0f },
    val disabledMirrors: Set<String> = emptySet(),
    val customMirrors: List<Mirror> = emptyList(),
    val keepFullBeatmap: Boolean = false,
    val wifiOnlyDownloads: Boolean = false,
    val autoUpdateDownloads: Boolean = true,
    val showExplicit: Boolean = false,
    val modeFilter: ModeFilter = ModeFilter.ANY,
    val statusFilters: Set<StatusFilter> = StatusFilter.DEFAULT_SELECTION,
    val lastSyncAt: Long = 0L,
    val appFont: AppFont = AppFont.COMFORTAA,
    val appearance: AppearancePrefs = AppearancePrefs(),
    val libraryNavigationMode: LibraryNavigationMode = LibraryNavigationMode.COMPACT,
    val libraryDensity: LibraryDensity = LibraryDensity.COMPACT,
    val libraryGrid: Boolean = false,
    val playbackIcon: PlaybackIcon = PlaybackIcon.ARROW,
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val performanceMode: Boolean = false,
    val liquidGlass: Boolean = false,
    val glassBlur: Int = 6,
    val glassLens: Int = 70,
    val glassTint: Int = 20,
    val glassVibrancy: Int = 80,
    val glassDispersion: Boolean = true,
    val glassNav: Boolean = true,
    val glassMini: Boolean = true,
    val glassPopups: Boolean = true,
    val pauseListenHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val disableScreenshot: Boolean = false,
    val blurPlayer: Boolean = true,
    val blurIntensity: Int = 72,
    val showFileInfo: Boolean = false,
    val compactNavigation: Boolean = false,
    val navCornerRadius: Int = 32,
    val showMixCard: Boolean = true,
    val artworkQualityWifi: ArtworkQuality = ArtworkQuality.MEDIUM,
    val artworkQualityMobile: ArtworkQuality = ArtworkQuality.MEDIUM,
    val imageCacheMb: Int = 24,
    val keepPlayingAfterClose: Boolean = true,
    val resumeOnHeadset: Boolean = false,
    val pauseOnHeadsetDisconnect: Boolean = true,
    val crossfade: CrossfadeDuration = CrossfadeDuration.OFF,
    val hiFiMode: Boolean = false,
    val hardwareOffload: Boolean = false,
    val rememberShuffle: Boolean = true,
    val showQueueHistory: Boolean = false,
    val autoplay: Boolean = true,
    val avoidRepeats: Boolean = true,
    val dedupeQueue: Boolean = true,
    val preloadNext: Boolean = true,
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val loudness: Int = 0,
    val hapticFeedback: Boolean = true,
    val autoOpenPlayer: Boolean = false,
    val artworkSwipe: Boolean = true,
    val keepScreenOn: Boolean = false,
    val doubleTapSearch: Boolean = true,
    val preferUnicode: Boolean = false,
    val showMapper: Boolean = true,
    val quickPicksSource: QuickPicksSource = QuickPicksSource.MIX,
    val quickPicksLayout: QuickPicksLayout = QuickPicksLayout.PIXEL,
    val yourMixStyle: YourMixStyle = YourMixStyle.PIXEL,
    val motionBlur: MotionBlurLevel = MotionBlurLevel.OFF,
    val mixSize: MixSize = MixSize.HUNDRED,
    val topSize: TopSize = TopSize.FIFTY,
    val proxy: ProxySettings = ProxySettings(),
    val autoSyncLibrary: Boolean = true,
    val downloadLimitMb: Int = 0,
    val autoCleanCache: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheckAt: Long = 0L,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val updateNotifications: Boolean = false,
    val lastNotifiedVersion: String = "",
    val scheduledBackup: Boolean = false,
    val backupSchedule: BackupSchedule = BackupSchedule.WEEKLY,
    val backupCustomDays: Int = 3,
    val backupDirectory: String = "",
    val backupOverwrite: Boolean = false,
    val lastScheduledBackupAt: Long = 0L,
    val driveAccount: String = "",
    val driveWifiOnly: Boolean = true,
    val lastDriveBackupAt: Long = 0L,
    val importSource: ImportSource = ImportSource.CATALOG_ONLY,
    val showQuickPicks: Boolean = true,
    val localAutoScan: Boolean = true,
    val localMinDurationSec: Int = 30,
    val lazerReplaceExisting: Boolean = false,
    val lazerAddToGame: Boolean = true,
) {
    val hasCredentials: Boolean
        get() = osuClientId.isNotBlank() && osuClientSecret.isNotBlank()

    val activeMirrors: List<Mirror>
        get() = Mirrors.active(customMirrors, disabledMirrors)
}

enum class BackupSchedule(val key: String) {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    CUSTOM("custom");

    fun intervalDays(custom: Int): Long =
        when (this) {
            DAILY -> 1L
            WEEKLY -> 7L
            MONTHLY -> 30L
            CUSTOM -> custom.coerceIn(1, 365).toLong()
        }

    companion object {
        fun fromKey(key: String?): BackupSchedule = entries.firstOrNull { it.key == key } ?: WEEKLY
    }
}

enum class ImportSource(val key: String) {
    CATALOG_ONLY("catalog"),
    LIBRARY_FIRST("library_first"),
    LIBRARY_ONLY("library");

    companion object {
        fun fromKey(key: String?): ImportSource =
            entries.firstOrNull { it.key == key } ?: CATALOG_ONLY
    }
}
