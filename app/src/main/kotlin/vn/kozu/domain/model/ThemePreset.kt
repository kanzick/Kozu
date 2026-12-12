package vn.kozu.domain.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import vn.kozu.R
import vn.kozu.util.AppStrings

enum class ThemePreset(
    val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
    val seed: Color,
    val secondary: Color? = null,
    val tertiary: Color? = null,
    val style: PaletteStyle = PaletteStyle.TONAL_SPOT,
) {
    OSU(
        "osu",
        R.string.theme_preset_osu,
        R.string.theme_preset_osu_desc,
        Color(0xFFFF66AA),
        Color(0xFF8C66FF),
        Color(0xFF3FA9F5),
    ),
    DYNAMIC(
        "dynamic",
        R.string.theme_preset_dynamic,
        R.string.theme_preset_dynamic_desc,
        Color(0xFF6750A4),
    ),
    SAGE_GREEN(
        "sage_green",
        R.string.theme_preset_sage_green,
        R.string.theme_preset_sage_green_desc,
        Color(0xFF6FCF97),
        Color(0xFF2F7D55),
        Color(0xFF6EC6D3),
    ),
    SUNSET_ORANGE(
        "sunset_orange",
        R.string.theme_preset_sunset_orange,
        R.string.theme_preset_sunset_orange_desc,
        Color(0xFFFF9E5E),
        Color(0xFFB5651D),
        Color(0xFFE8C07A),
    ),
    PURPLE_PINK(
        "purple_pink",
        R.string.theme_preset_purple_pink,
        R.string.theme_preset_purple_pink_desc,
        Color(0xFFD58CD6),
        Color(0xFF8E4A9E),
        Color(0xFFF29BB5),
    ),
    OCEAN_BLUE(
        "ocean_blue",
        R.string.theme_preset_ocean_blue,
        R.string.theme_preset_ocean_blue_desc,
        Color(0xFF5AA9F0),
        Color(0xFF1F5F9E),
        Color(0xFFB7A6E8),
    ),
    SUNNY_YELLOW(
        "sunny_yellow",
        R.string.theme_preset_sunny_yellow,
        R.string.theme_preset_sunny_yellow_desc,
        Color(0xFFE8BC2F),
        Color(0xFF8A6A00),
        Color(0xFF8FD3A4),
    ),
    DARK_GREY(
        "dark_grey",
        R.string.theme_preset_dark_grey,
        R.string.theme_preset_dark_grey_desc,
        Color(0xFF9E9EA6),
        style = PaletteStyle.MONOCHROME,
    ),
    CUSTOM(
        "custom",
        R.string.theme_preset_custom,
        R.string.theme_preset_custom_desc,
        Color(0xFFFF66AA),
    );

    val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): ThemePreset = entries.firstOrNull { it.key == key } ?: DYNAMIC
    }
}
