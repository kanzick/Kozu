package vn.kozu.domain.model

import androidx.annotation.StringRes
import org.json.JSONObject
import vn.kozu.R
import vn.kozu.util.AppStrings

interface KeyedOption {
    val key: String
    val label: String
}

private fun <T : KeyedOption> List<T>.byKey(
    key: String?,
    fallback: T,
): T = firstOrNull { it.key == key } ?: fallback

enum class UiDensity(
    override val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
    val layoutScale: Float,
    val compactRows: Boolean,
) : KeyedOption {
    COMFORTABLE(
        "comfortable",
        R.string.ui_density_comfortable,
        R.string.ui_density_comfortable_desc,
        1f,
        false,
    ),
    COMPACT("compact", R.string.ui_density_compact, R.string.ui_density_compact_desc, 0.9f, true),
    DENSE("dense", R.string.ui_density_dense, R.string.ui_density_dense_desc, 0.8f, true);

    override val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): UiDensity = entries.byKey(key, COMFORTABLE)
    }
}

enum class MiniPlayerStyle(
    override val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
) : KeyedOption {
    FLOATING(
        "floating",
        R.string.mini_player_style_floating,
        R.string.mini_player_style_floating_desc,
    ),
    DOCKED("docked", R.string.mini_player_style_docked, R.string.mini_player_style_docked_desc),
    CARD("card", R.string.mini_player_style_card, R.string.mini_player_style_card_desc),
    MINIMAL("minimal", R.string.mini_player_style_minimal, R.string.mini_player_style_minimal_desc);

    override val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    companion object {
        fun fromKey(key: String?): MiniPlayerStyle = entries.byKey(key, FLOATING)
    }
}

enum class MiniPlayerColors(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    GRADIENT("gradient", R.string.mini_player_colors_gradient),
    TONAL("tonal", R.string.mini_player_colors_tonal),
    ACCENT("accent", R.string.mini_player_colors_accent),
    NEUTRAL("neutral", R.string.mini_player_colors_neutral);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): MiniPlayerColors = entries.byKey(key, GRADIENT)
    }
}

enum class MiniPlayerProgress(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    RING("ring", R.string.mini_player_progress_ring),
    LINE("line", R.string.mini_player_progress_line),
    WAVY("wavy", R.string.mini_player_progress_wavy),
    NONE("none", R.string.mini_player_progress_none);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): MiniPlayerProgress = entries.byKey(key, RING)
    }
}

enum class ArtworkShape(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    DEFAULT("default", R.string.artwork_shape_default),
    SOFT("soft", R.string.artwork_shape_soft),
    CIRCLE("circle", R.string.artwork_shape_circle),
    COOKIE("cookie", R.string.artwork_shape_cookie),
    FLOWER("flower", R.string.artwork_shape_flower),
    CLOVER("clover", R.string.artwork_shape_clover),
    SQUARE("square", R.string.artwork_shape_square);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): ArtworkShape = entries.byKey(key, DEFAULT)
    }
}

enum class SliderStyle(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    EXPRESSIVE("expressive", R.string.slider_style_expressive),
    WAVY("wavy", R.string.slider_style_wavy),
    CLASSIC("classic", R.string.slider_style_classic),
    FLAT("flat", R.string.slider_style_flat),
    LINE("line", R.string.slider_style_line);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): SliderStyle =
            when (key) {
                "thin" -> LINE

                else -> entries.byKey(key, EXPRESSIVE)
            }
    }
}

enum class TransportShape(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    PILL("pill", R.string.transport_shape_pill),
    ROUND("round", R.string.transport_shape_round),
    SQUARE("square", R.string.transport_shape_square);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): TransportShape = entries.byKey(key, PILL)
    }
}

enum class IconStyle(
    override val key: String,
    @param:StringRes private val labelRes: Int,
) : KeyedOption {
    ROUNDED("rounded", R.string.icon_style_rounded),
    OUTLINED("outlined", R.string.icon_style_outlined),
    SHARP("sharp", R.string.icon_style_sharp);

    override val label: String
        get() = AppStrings.get(labelRes)

    companion object {
        fun fromKey(key: String?): IconStyle = entries.byKey(key, ROUNDED)
    }
}

enum class PlayerLayoutStyle(
    override val key: String,
    @param:StringRes private val labelRes: Int,
    @param:StringRes private val descriptionRes: Int,
) : KeyedOption {
    CLASSIC(
        "classic",
        R.string.player_layout_style_classic,
        R.string.player_layout_style_classic_desc,
    ),
    MODERN("modern", R.string.player_layout_style_modern, R.string.player_layout_style_modern_desc),
    MINIMAL(
        "minimal",
        R.string.player_layout_style_minimal,
        R.string.player_layout_style_minimal_desc,
    ),
    CINEMATIC(
        "cinematic",
        R.string.player_layout_style_cinematic,
        R.string.player_layout_style_cinematic_desc,
    ),
    LITTLE("little", R.string.player_layout_style_little, R.string.player_layout_style_little_desc),
    EXPRESSIVE(
        "expressive",
        R.string.player_layout_style_expressive,
        R.string.player_layout_style_expressive_desc,
    ),
    IMMERSIVE(
        "immersive",
        R.string.player_layout_style_immersive,
        R.string.player_layout_style_immersive_desc,
    ),
    IMMERSIVE_EXTENDED(
        "immersive_extended",
        R.string.player_layout_style_immersive_extended,
        R.string.player_layout_style_immersive_extended_desc,
    ),
    MATERIAL_EXTENDED(
        "material_extended",
        R.string.player_layout_style_material_extended,
        R.string.player_layout_style_material_extended_desc,
    ),
    EDITORIAL(
        "editorial",
        R.string.player_layout_style_editorial,
        R.string.player_layout_style_editorial_desc,
    );

    override val label: String
        get() = AppStrings.get(labelRes)

    val description: String
        get() = AppStrings.get(descriptionRes)

    val supportsVolumeBar: Boolean
        get() = this == IMMERSIVE || this == IMMERSIVE_EXTENDED || this == MATERIAL_EXTENDED

    companion object {
        fun fromKey(key: String?): PlayerLayoutStyle =
            when (key) {
                "balanced" -> CLASSIC
                "compact" -> LITTLE
                else -> entries.byKey(key, CLASSIC)
            }
    }
}

data class AppearancePrefs(
    val density: UiDensity = UiDensity.COMFORTABLE,
    val textScale: Int = 100,
    val fontWeightShift: Int = 0,
    val fontWidth: Int = 100,
    val fontRoundness: Int = 100,
    val artworkShape: ArtworkShape = ArtworkShape.DEFAULT,
    val iconStyle: IconStyle = IconStyle.ROUNDED,
    val sliderStyle: SliderStyle = SliderStyle.EXPRESSIVE,
    val miniStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING,
    val miniColors: MiniPlayerColors = MiniPlayerColors.GRADIENT,
    val miniProgress: MiniPlayerProgress = MiniPlayerProgress.RING,
    val miniArtShape: ArtworkShape = ArtworkShape.CIRCLE,
    val miniCorner: Int = 32,
    val miniShowControls: Boolean = true,
    val miniShowArtist: Boolean = true,
    val miniSpinArtwork: Boolean = true,
    val miniSwipeToSkip: Boolean = true,
    val playerLayoutStyle: PlayerLayoutStyle = PlayerLayoutStyle.CLASSIC,
    val playerArtShape: ArtworkShape = ArtworkShape.DEFAULT,
    val transportShape: TransportShape = TransportShape.PILL,
    val showToggleRow: Boolean = true,
    val showVolumeBar: Boolean = true,
) {
    fun toJson(): String =
        JSONObject()
            .put("density", density.key)
            .put("textScale", textScale)
            .put("fontWeightShift", fontWeightShift)
            .put("fontWidth", fontWidth)
            .put("fontRoundness", fontRoundness)
            .put("artworkShape", artworkShape.key)
            .put("iconStyle", iconStyle.key)
            .put("sliderStyle", sliderStyle.key)
            .put("miniStyle", miniStyle.key)
            .put("miniColors", miniColors.key)
            .put("miniProgress", miniProgress.key)
            .put("miniArtShape", miniArtShape.key)
            .put("miniCorner", miniCorner.coerceIn(0, MINI_CORNER_MAX))
            .put("miniShowControls", miniShowControls)
            .put("miniShowArtist", miniShowArtist)
            .put("miniSpinArtwork", miniSpinArtwork)
            .put("miniSwipeToSkip", miniSwipeToSkip)
            .put("playerLayoutStyle", playerLayoutStyle.key)
            .put("playerArtShape", playerArtShape.key)
            .put("transportShape", transportShape.key)
            .put("showToggleRow", showToggleRow)
            .put("showVolumeBar", showVolumeBar)
            .toString()

    companion object {
        const val TEXT_SCALE_MIN = 80
        const val TEXT_SCALE_MAX = 150
        const val WEIGHT_SHIFT_MIN = -200
        const val WEIGHT_SHIFT_MAX = 300
        const val WIDTH_MIN = 75
        const val WIDTH_MAX = 125
        const val MINI_CORNER_MAX = 40

        private fun parseSliderStyle(
            o: JSONObject,
            defaults: AppearancePrefs,
        ): SliderStyle {
            val globalKey = o.optString("sliderStyle").takeIf { it.isNotBlank() }
            val legacySeekKey = o.optString("seekStyle").takeIf { it.isNotBlank() }
            val globalStyle = globalKey?.let(SliderStyle::fromKey)
            val legacySeekStyle = legacySeekKey?.let(SliderStyle::fromKey)

            return when {
                globalKey == null -> legacySeekStyle ?: defaults.sliderStyle

                globalStyle == SliderStyle.EXPRESSIVE &&
                    legacySeekStyle != null &&
                    legacySeekStyle != SliderStyle.WAVY -> legacySeekStyle

                else -> globalStyle ?: defaults.sliderStyle
            }
        }

        fun fromJson(json: String?): AppearancePrefs {
            if (json.isNullOrBlank()) return AppearancePrefs()
            return try {
                val o = JSONObject(json)
                val d = AppearancePrefs()
                AppearancePrefs(
                    density = UiDensity.fromKey(o.optString("density")),
                    textScale =
                        o.optInt("textScale", d.textScale).coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX),
                    fontWeightShift =
                        o.optInt("fontWeightShift", d.fontWeightShift)
                            .coerceIn(WEIGHT_SHIFT_MIN, WEIGHT_SHIFT_MAX),
                    fontWidth = o.optInt("fontWidth", d.fontWidth).coerceIn(WIDTH_MIN, WIDTH_MAX),
                    fontRoundness = o.optInt("fontRoundness", d.fontRoundness).coerceIn(0, 100),
                    artworkShape = ArtworkShape.fromKey(o.optString("artworkShape")),
                    iconStyle = IconStyle.fromKey(o.optString("iconStyle")),
                    sliderStyle = parseSliderStyle(o, d),
                    miniStyle = MiniPlayerStyle.fromKey(o.optString("miniStyle")),
                    miniColors = MiniPlayerColors.fromKey(o.optString("miniColors")),
                    miniProgress = MiniPlayerProgress.fromKey(o.optString("miniProgress")),
                    miniArtShape =
                        o.optString("miniArtShape").let { key ->
                            if (key.isBlank()) d.miniArtShape else ArtworkShape.fromKey(key)
                        },
                    miniCorner = o.optInt("miniCorner", d.miniCorner).coerceIn(0, MINI_CORNER_MAX),
                    miniShowControls = o.optBoolean("miniShowControls", d.miniShowControls),
                    miniShowArtist = o.optBoolean("miniShowArtist", d.miniShowArtist),
                    miniSpinArtwork = o.optBoolean("miniSpinArtwork", d.miniSpinArtwork),
                    miniSwipeToSkip = o.optBoolean("miniSwipeToSkip", d.miniSwipeToSkip),
                    playerLayoutStyle = PlayerLayoutStyle.fromKey(o.optString("playerLayoutStyle")),
                    playerArtShape = ArtworkShape.fromKey(o.optString("playerArtShape")),
                    transportShape = TransportShape.fromKey(o.optString("transportShape")),
                    showToggleRow = o.optBoolean("showToggleRow", d.showToggleRow),
                    showVolumeBar = o.optBoolean("showVolumeBar", d.showVolumeBar),
                )
            } catch (e: Exception) {
                AppearancePrefs()
            }
        }
    }
}
