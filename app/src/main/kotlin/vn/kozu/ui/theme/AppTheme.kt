package vn.kozu.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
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
fun AppTheme(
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
    animateColors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicAvailable = useSystemDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val target =
        remember(
            seed,
            darkTheme,
            amoled,
            paletteStyle,
            secondarySeed,
            tertiarySeed,
            dynamicAvailable,
            glass,
        ) {
            val scheme =
                if (dynamicAvailable) {
                    systemDynamicScheme(context, darkTheme, amoled)
                } else {
                    appColorScheme(
                        seed,
                        darkTheme,
                        amoled,
                        paletteStyle,
                        secondarySeed,
                        tertiarySeed,
                    )
                }
            if (glass) scheme.translucent(darkTheme) else scheme
        }
    val typography =
        remember(
            appFont,
            appearance.fontWeightShift,
            appearance.fontWidth,
            appearance.fontRoundness,
        ) {
            typographyFor(appFont, appearance)
        }

    val expressive = appStyle == AppStyle.EXPRESSIVE
    val motionScheme =
        remember(expressive) {
            if (expressive) MotionScheme.expressive() else MotionScheme.standard()
        }
    val shapes = remember(expressive) { if (expressive) KozuShapes else Shapes() }
    val scheme =
        if (animateColors) {
            animatedScheme(target, motionScheme.defaultEffectsSpec())
        } else {
            target
        }

    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = motionScheme,
        shapes = shapes,
        typography = typography,
    ) {
        ProvideKozuDensity(appearance, content)
    }
}

@Composable
private fun animatedColor(
    target: Color,
    spec: FiniteAnimationSpec<Color>,
): Color = animateColorAsState(target, spec, label = "schemeColor").value

@Composable
private fun animatedScheme(
    target: ColorScheme,
    spec: FiniteAnimationSpec<Color>,
): ColorScheme =
    target.copy(
        primary = animatedColor(target.primary, spec),
        onPrimary = animatedColor(target.onPrimary, spec),
        primaryContainer = animatedColor(target.primaryContainer, spec),
        onPrimaryContainer = animatedColor(target.onPrimaryContainer, spec),
        inversePrimary = animatedColor(target.inversePrimary, spec),
        secondary = animatedColor(target.secondary, spec),
        onSecondary = animatedColor(target.onSecondary, spec),
        secondaryContainer = animatedColor(target.secondaryContainer, spec),
        onSecondaryContainer = animatedColor(target.onSecondaryContainer, spec),
        tertiary = animatedColor(target.tertiary, spec),
        onTertiary = animatedColor(target.onTertiary, spec),
        tertiaryContainer = animatedColor(target.tertiaryContainer, spec),
        onTertiaryContainer = animatedColor(target.onTertiaryContainer, spec),
        background = animatedColor(target.background, spec),
        onBackground = animatedColor(target.onBackground, spec),
        surface = animatedColor(target.surface, spec),
        onSurface = animatedColor(target.onSurface, spec),
        surfaceVariant = animatedColor(target.surfaceVariant, spec),
        onSurfaceVariant = animatedColor(target.onSurfaceVariant, spec),
        surfaceTint = animatedColor(target.surfaceTint, spec),
        inverseSurface = animatedColor(target.inverseSurface, spec),
        inverseOnSurface = animatedColor(target.inverseOnSurface, spec),
        error = animatedColor(target.error, spec),
        onError = animatedColor(target.onError, spec),
        errorContainer = animatedColor(target.errorContainer, spec),
        onErrorContainer = animatedColor(target.onErrorContainer, spec),
        outline = animatedColor(target.outline, spec),
        outlineVariant = animatedColor(target.outlineVariant, spec),
        scrim = animatedColor(target.scrim, spec),
        surfaceBright = animatedColor(target.surfaceBright, spec),
        surfaceDim = animatedColor(target.surfaceDim, spec),
        surfaceContainer = animatedColor(target.surfaceContainer, spec),
        surfaceContainerLow = animatedColor(target.surfaceContainerLow, spec),
        surfaceContainerLowest = animatedColor(target.surfaceContainerLowest, spec),
        surfaceContainerHigh = animatedColor(target.surfaceContainerHigh, spec),
        surfaceContainerHighest = animatedColor(target.surfaceContainerHighest, spec),
    )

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
