package vn.kozu.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import vn.kozu.domain.model.AppFont
import vn.kozu.domain.model.AppStyle
import vn.kozu.domain.model.AppearancePrefs
import vn.kozu.domain.model.PaletteStyle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KozuTheme(
    seed: Color,
    darkTheme: Boolean,
    amoled: Boolean,
    appStyle: AppStyle = AppStyle.EXPRESSIVE,
    appFont: AppFont = AppFont.GOOGLE_SANS_FLEX,
    appearance: AppearancePrefs = AppearancePrefs(),
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    secondarySeed: Color? = null,
    tertiarySeed: Color? = null,
    useSystemDynamic: Boolean = false,
    glass: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicAvailable = useSystemDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val target =
        remember(seed, darkTheme, amoled, paletteStyle, secondarySeed, tertiarySeed, dynamicAvailable, glass) {
            val scheme =
                if (dynamicAvailable) {
                    systemDynamicScheme(context, darkTheme, amoled)
                } else {
                    kozuColorScheme(seed, darkTheme, amoled, paletteStyle, secondarySeed, tertiarySeed)
                }
            if (glass) scheme.translucent(darkTheme) else scheme
        }
    val typography =
        remember(appFont, appearance.fontWeightShift, appearance.fontWidth, appearance.fontRoundness) {
            typographyFor(appFont, appearance)
        }

    if (appStyle == AppStyle.EXPRESSIVE) {
        MaterialExpressiveTheme(
            colorScheme = target,
            shapes = KozuShapes,
            typography = typography,
        ) {
            ProvideKozuDensity(appearance, content)
        }
    } else {
        MaterialTheme(
            colorScheme = target,
            shapes = Shapes(),
            typography = typography,
        ) {
            ProvideKozuDensity(appearance, content)
        }
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun systemDynamicScheme(
    context: Context,
    dark: Boolean,
    amoled: Boolean,
): ColorScheme {
    if (!dark) return dynamicLightColorScheme(context)
    val scheme = dynamicDarkColorScheme(context)
    if (!amoled) return scheme
    return scheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF121212),
        surfaceContainerHigh = Color(0xFF1B1B1B),
        surfaceContainerHighest = Color(0xFF242424),
    )
}

private fun ColorScheme.translucent(dark: Boolean): ColorScheme {
    val tonal = if (dark) 0.3f else 0.55f
    return copy(
        surfaceContainerLow = surface.copy(alpha = 0.9f),
        surfaceContainer = surfaceContainer.copy(alpha = if (dark) 0.34f else 0.5f),
        surfaceContainerHigh = surfaceContainerHigh.copy(alpha = if (dark) 0.42f else 0.58f),
        surfaceContainerHighest = surfaceContainerHighest.copy(alpha = if (dark) 0.5f else 0.66f),
        primaryContainer = primaryContainer.copy(alpha = tonal + 0.1f),
        secondaryContainer = secondaryContainer.copy(alpha = tonal),
        tertiaryContainer = tertiaryContainer.copy(alpha = tonal + 0.05f),
        errorContainer = errorContainer.copy(alpha = tonal + 0.1f),
    )
}
