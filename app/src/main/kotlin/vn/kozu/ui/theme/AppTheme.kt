package vn.kozu.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import vn.kozu.domain.model.AppFont
import vn.kozu.domain.model.AppStyle
import vn.kozu.domain.model.AppearancePrefs
import vn.kozu.domain.model.DefaultGlassTint
import vn.kozu.domain.model.PaletteStyle
import vn.kozu.ui.components.glassTintFactor

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(
    seed: Color,
    darkTheme: Boolean,
    amoled: Boolean,
    appStyle: AppStyle = AppStyle.EXPRESSIVE,
    appFont: AppFont = AppFont.GOOGLE_SANS,
    customFontStamp: Long = 0L,
    appearance: AppearancePrefs = AppearancePrefs(),
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    secondarySeed: Color? = null,
    tertiarySeed: Color? = null,
    useSystemDynamic: Boolean = false,
    glass: Boolean = false,
    glassTint: Int = DefaultGlassTint,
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
            glassTint,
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
            if (glass) scheme.translucent(darkTheme, glassTintFactor(glassTint)) else scheme
        }
    val typography =
        remember(appFont, customFontStamp) {
            typographyFor(
                appFont,
                if (appFont == AppFont.CUSTOM) CustomFont.existing(context) else null,
            )
        }

    val expressive = appStyle == AppStyle.EXPRESSIVE
    val motionScheme =
        remember(expressive) {
            if (expressive) MotionScheme.expressive() else MotionScheme.standard()
        }
    val shapes = remember(expressive) { if (expressive) AppShapes else Shapes() }
    val scheme = animatedScheme(target, darkTheme, amoled)

    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = motionScheme,
        shapes = shapes,
        typography = typography,
    ) {
        ProvideDensity(appearance, content)
    }
}

@Composable
private fun animatedScheme(target: ColorScheme, dark: Boolean, amoled: Boolean): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var structure by remember { mutableStateOf(dark to amoled) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        val changed = structure != (dark to amoled)
        structure = dark to amoled
        if (changed) {
            from = target
            to = target
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        from = lerpScheme(from, to, progress.value)
        to = target
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        )
    }

    return if (progress.value >= 1f) to else lerpScheme(from, to, progress.value)
}

private fun lerpScheme(
    start: ColorScheme,
    end: ColorScheme,
    fraction: Float,
): ColorScheme =
    start.copy(
        primary = lerp(start.primary, end.primary, fraction),
        onPrimary = lerp(start.onPrimary, end.onPrimary, fraction),
        primaryContainer = lerp(start.primaryContainer, end.primaryContainer, fraction),
        onPrimaryContainer = lerp(start.onPrimaryContainer, end.onPrimaryContainer, fraction),
        inversePrimary = lerp(start.inversePrimary, end.inversePrimary, fraction),
        secondary = lerp(start.secondary, end.secondary, fraction),
        onSecondary = lerp(start.onSecondary, end.onSecondary, fraction),
        secondaryContainer = lerp(start.secondaryContainer, end.secondaryContainer, fraction),
        onSecondaryContainer = lerp(start.onSecondaryContainer, end.onSecondaryContainer, fraction),
        tertiary = lerp(start.tertiary, end.tertiary, fraction),
        onTertiary = lerp(start.onTertiary, end.onTertiary, fraction),
        tertiaryContainer = lerp(start.tertiaryContainer, end.tertiaryContainer, fraction),
        onTertiaryContainer = lerp(start.onTertiaryContainer, end.onTertiaryContainer, fraction),
        background = lerp(start.background, end.background, fraction),
        onBackground = lerp(start.onBackground, end.onBackground, fraction),
        surface = lerp(start.surface, end.surface, fraction),
        onSurface = lerp(start.onSurface, end.onSurface, fraction),
        surfaceVariant = lerp(start.surfaceVariant, end.surfaceVariant, fraction),
        onSurfaceVariant = lerp(start.onSurfaceVariant, end.onSurfaceVariant, fraction),
        surfaceTint = lerp(start.surfaceTint, end.surfaceTint, fraction),
        inverseSurface = lerp(start.inverseSurface, end.inverseSurface, fraction),
        inverseOnSurface = lerp(start.inverseOnSurface, end.inverseOnSurface, fraction),
        error = lerp(start.error, end.error, fraction),
        onError = lerp(start.onError, end.onError, fraction),
        errorContainer = lerp(start.errorContainer, end.errorContainer, fraction),
        onErrorContainer = lerp(start.onErrorContainer, end.onErrorContainer, fraction),
        outline = lerp(start.outline, end.outline, fraction),
        outlineVariant = lerp(start.outlineVariant, end.outlineVariant, fraction),
        scrim = lerp(start.scrim, end.scrim, fraction),
        surfaceBright = lerp(start.surfaceBright, end.surfaceBright, fraction),
        surfaceDim = lerp(start.surfaceDim, end.surfaceDim, fraction),
        surfaceContainer = lerp(start.surfaceContainer, end.surfaceContainer, fraction),
        surfaceContainerLow = lerp(start.surfaceContainerLow, end.surfaceContainerLow, fraction),
        surfaceContainerLowest =
            lerp(start.surfaceContainerLowest, end.surfaceContainerLowest, fraction),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, end.surfaceContainerHigh, fraction),
        surfaceContainerHighest =
            lerp(start.surfaceContainerHighest, end.surfaceContainerHighest, fraction),
    )

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun systemDynamicScheme(
    context: Context,
    dark: Boolean,
    amoled: Boolean,
): ColorScheme {
    if (!dark) return dynamicLightColorScheme(context)
    val scheme = dynamicDarkColorScheme(context)
    if (!amoled) return scheme.liftedDark()
    return scheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF080808),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF212121),
    )
}

private fun ColorScheme.liftedDark(): ColorScheme {
    fun up(color: Color, amount: Float) = lerp(color, Color.White, amount)
    return copy(
        background = up(background, 0.035f),
        surface = up(surface, 0.035f),
        surfaceDim = up(surfaceDim, 0.02f),
        surfaceContainerLowest = up(surfaceContainerLowest, 0.02f),
        surfaceContainerLow = up(surfaceContainerLow, 0.045f),
        surfaceContainer = up(surfaceContainer, 0.055f),
        surfaceContainerHigh = up(surfaceContainerHigh, 0.06f),
        surfaceContainerHighest = up(surfaceContainerHighest, 0.065f),
        surfaceBright = up(surfaceBright, 0.05f),
    )
}

private fun ColorScheme.translucent(dark: Boolean, factor: Float): ColorScheme {
    fun Color.glass(alpha: Float) = copy(alpha = (alpha * factor).coerceAtMost(0.96f))
    val tonal = if (dark) 0.3f else 0.55f
    return copy(
        surfaceContainerLow = surface.glass(0.9f),
        surfaceContainer = surfaceContainer.glass(if (dark) 0.34f else 0.5f),
        surfaceContainerHigh = surfaceContainerHigh.glass(if (dark) 0.42f else 0.58f),
        surfaceContainerHighest = surfaceContainerHighest.glass(if (dark) 0.5f else 0.66f),
        primaryContainer = primaryContainer.glass(tonal + 0.1f),
        secondaryContainer = secondaryContainer.glass(tonal),
        tertiaryContainer = tertiaryContainer.glass(tonal + 0.05f),
        errorContainer = errorContainer.glass(tonal + 0.1f),
    )
}
