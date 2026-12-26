package vn.kozu.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.io.File
import vn.kozu.R
import vn.kozu.domain.model.AppFont

private class ResolvedFont(
    val family: FontFamily,
    val minWeight: Int,
    val maxWeight: Int,
    val bodyBias: Int,
)

private const val WEIGHT_STEP = 50

@OptIn(ExperimentalTextApi::class)
private fun variableFont(
    resId: Int,
    minWeight: Int,
    maxWeight: Int,
    bodyBias: Int,
    settingsFor: (Int) -> FontVariation.Settings,
): ResolvedFont {
    val first = ((minWeight + WEIGHT_STEP - 1) / WEIGHT_STEP) * WEIGHT_STEP
    val last = (maxWeight / WEIGHT_STEP) * WEIGHT_STEP
    val fonts =
        (first..last step WEIGHT_STEP).map { weight ->
            Font(
                resId = resId,
                weight = FontWeight(weight),
                variationSettings = settingsFor(weight),
            )
        }
    return ResolvedFont(FontFamily(fonts), first, last, bodyBias)
}

@OptIn(ExperimentalTextApi::class)
private fun customFont(file: File?): ResolvedFont {
    if (file == null) return ResolvedFont(FontFamily.Default, 100, 900, 0)
    if (!CustomFont.isVariable(file)) {
        return ResolvedFont(FontFamily(Font(file, FontWeight.Normal)), 300, 700, 0)
    }
    val fonts =
        (100..900 step WEIGHT_STEP).map { weight ->
            Font(
                file = file,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        }
    return ResolvedFont(FontFamily(fonts), 100, 900, 0)
}

@OptIn(ExperimentalTextApi::class)
private fun resolveFont(font: AppFont, customFile: File?): ResolvedFont =
    when (font) {
        AppFont.CUSTOM -> customFont(customFile)

        AppFont.GOOGLE_SANS_FLEX -> {
            variableFont(R.font.google_sans_flex, 100, 1000, 0) { weight ->
                FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(100f),
                    FontVariation.Setting("ROND", 100f),
                )
            }
        }

        AppFont.GOOGLE_SANS -> {
            variableFont(R.font.google_sans, 400, 700, 0) { weight ->
                FontVariation.Settings(FontVariation.weight(weight))
            }
        }

        AppFont.COMFORTAA -> {
            ResolvedFont(FontFamily(Font(R.font.comfortaa, FontWeight.Normal)), 300, 700, 0)
        }

        AppFont.SYSTEM -> {
            ResolvedFont(FontFamily.Default, 100, 900, 0)
        }
    }

private fun style(
    resolved: ResolvedFont,
    baseWeight: Int,
    size: Float,
    line: Float,
    spacing: Float = 0f,
    isBody: Boolean = false,
): TextStyle {
    val wanted = baseWeight + if (isBody) resolved.bodyBias else 0
    val snapped = (wanted.toFloat() / WEIGHT_STEP).let { Math.round(it) * WEIGHT_STEP }
    val weight = snapped.coerceIn(resolved.minWeight, resolved.maxWeight)
    return TextStyle(
        fontFamily = resolved.family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = spacing.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
}

fun typographyFor(font: AppFont, customFile: File? = null): Typography {
    val f = resolveFont(font, customFile)
    return Typography(
        displayLarge = style(f, 700, 48f, 56f, -0.25f),
        displayMedium = style(f, 700, 40f, 48f),
        displaySmall = style(f, 700, 32f, 40f),
        headlineLarge = style(f, 650, 30f, 38f),
        headlineMedium = style(f, 650, 26f, 34f),
        headlineSmall = style(f, 600, 22f, 30f),
        titleLarge = style(f, 600, 20f, 26f),
        titleMedium = style(f, 600, 16f, 22f, 0.1f),
        titleSmall = style(f, 600, 14f, 19f, 0.1f),
        bodyLarge = style(f, 400, 16f, 23f, 0.3f, isBody = true),
        bodyMedium = style(f, 400, 14f, 20f, 0.2f, isBody = true),
        bodySmall = style(f, 400, 12f, 17f, 0.3f, isBody = true),
        labelLarge = style(f, 600, 14f, 19f, 0.1f),
        labelMedium = style(f, 600, 12f, 17f, 0.3f),
        labelSmall = style(f, 600, 11f, 15f, 0.4f),
    )
}
