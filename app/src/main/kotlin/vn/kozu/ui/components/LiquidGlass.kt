@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package vn.kozu.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.RectangleShape
import vn.kozu.ui.backdrop.backdrops.layerBackdrop
import vn.kozu.ui.backdrop.backdrops.rememberLayerBackdrop
import vn.kozu.ui.backdrop.shadow.Shadow
import vn.kozu.domain.model.Beatmap
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import vn.kozu.ui.backdrop.Backdrop
import vn.kozu.ui.backdrop.backdrops.LayerBackdrop
import vn.kozu.ui.backdrop.drawBackdrop
import vn.kozu.ui.backdrop.effects.blur
import vn.kozu.ui.backdrop.effects.lens
import vn.kozu.ui.backdrop.effects.vibrancy

@Immutable
data class GlassStyle(
    val blur: Int = 6,
    val lens: Int = 70,
    val tint: Int = 20,
    val vibrancy: Int = 80,
    val dispersion: Boolean = true,
    val nav: Boolean = true,
    val mini: Boolean = true,
    val popups: Boolean = true,
)

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

val LocalGlassRich = staticCompositionLocalOf { false }

val LocalGlassSurfaceBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle() }

@Composable fun isGlassActive(): Boolean = LocalGlassBackdrop.current != null

@Composable
private fun isDarkGlass(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
fun GlassScope(enabled: Boolean, content: @Composable () -> Unit) {
    if (enabled || LocalGlassBackdrop.current == null) {
        content()
    } else {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalGlassSurfaceBackdrop provides null,
            content = content,
        )
    }
}

@Composable
fun glassContainerColor(color: Color): Color = if (isGlassActive()) Color.Transparent else color

@Composable
fun glassContentColor(color: Color): Color =
    if (isGlassActive()) MaterialTheme.colorScheme.onSurface else color

val LocalGlassNested = staticCompositionLocalOf { false }

@Composable fun Modifier.glassCard(shape: Shape): Modifier = glassSurface(shape)

@Composable
fun glassFill(color: Color): Color =
    when {
        !isGlassActive() -> color
        isDarkGlass() -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.7f)
    }

@Composable
private fun rememberCrossWindowBlur(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val context = LocalContext.current
    return context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
}

@Composable
fun popupContainerColor(): Color {
    val colors = MaterialTheme.colorScheme
    val style = LocalGlassStyle.current
    if (!isGlassActive() || !style.popups) return colors.surfaceContainerHigh
    return if (rememberCrossWindowBlur()) {
        colors.surfaceContainerHigh.copy(alpha = 0.74f)
    } else {
        colors.surfaceContainerHigh
    }
}

@Composable
private fun glassPopupColor(color: Color): Color {
    val style = LocalGlassStyle.current
    val glass = isGlassActive() && style.popups && rememberCrossWindowBlur()
    return if (glass) color.copy(alpha = 0.74f) else color
}

@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    properties: DialogProperties = DialogProperties(),
) {
    val glass = isGlassActive() && LocalGlassStyle.current.popups && rememberCrossWindowBlur()
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            if (glass) GlassWindowBlur()
            confirmButton()
        },
        modifier = modifier,
        dismissButton = dismissButton,
        title = title,
        text = text,
        shape = shape,
        containerColor = glassPopupColor(containerColor),
        properties = properties,
    )
}

@Composable
fun GlassWindowBlur(radius: Dp = 28.dp) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val px = with(LocalDensity.current) { radius.roundToPx() }
    SideEffect {
        runCatching {
                val root = view.rootView
                val params = root.layoutParams as? WindowManager.LayoutParams
                if (params != null && root.isAttachedToWindow && params.blurBehindRadius != px) {
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    params.blurBehindRadius = px
                    root.context
                        .getSystemService(WindowManager::class.java)
                        ?.updateViewLayout(root, params)
                }
            }
            .fold(onSuccess = {}, onFailure = {})
    }
}

@Composable
fun GlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    containerColor: Color,
    dragHandle: @Composable (() -> Unit)?,
    modifier: Modifier = Modifier,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    tonalElevation: Dp = BottomSheetDefaults.Elevation,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalGlassStyle.current
    val glass = isGlassActive() && style.popups && rememberCrossWindowBlur()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val handleSpace = if (dragHandle != null) SheetHandleSpace else 0.dp
    val maxContentHeight =
        minOf(screenHeight * SheetMaxScreenFraction, screenHeight - topInset - SheetTopMargin) -
            handleSpace
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = glassPopupColor(containerColor),
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
    ) {
        Column(Modifier.heightIn(max = maxContentHeight)) {
            if (glass) GlassWindowBlur(radius = (style.blur * 4).coerceIn(12, 48).dp)
            content()
        }
    }
}

private const val SheetMaxScreenFraction = 0.9f
private val SheetHandleSpace = 36.dp
private val SheetTopMargin = 48.dp

@Composable
private fun Modifier.glassBackdrop(
    backdrop: Backdrop,
    shape: Shape,
    strength: Float,
    rich: Boolean = true,
): Modifier {
    val style = LocalGlassStyle.current
    val dark = isDarkGlass()
    val lensScale = style.lens / 70f * strength
    val lensHeight = (16f * lensScale).coerceIn(0f, 20f)
    val lensAmount = (32f * lensScale).coerceIn(0f, 48f)
    val blurDp = style.blur * strength
    val opacity = style.tint / 100f
    val base = if (dark) Color(0xFF1C1C1E) else Color(0xFFFAFAFA)
    val top = base.copy(alpha = (opacity * 1.2f).coerceIn(0f, 1f))
    val bottom = base.copy(alpha = (opacity * 0.8f).coerceIn(0f, 1f))
    val context = LocalContext.current
    val resolutionScale = remember(blurDp, context) { glassResolutionScale(context, blurDp) }
    val useVibrancy = rich && style.vibrancy >= 30
    val useLens = rich && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lensAmount > 0f
    val dispersion = style.dispersion
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (useVibrancy) vibrancy()
            if (blurDp > 0f) blur(blurDp.dp.toPx() * resolutionScale)
            if (useLens) {
                lens(
                    refractionHeight = lensHeight.dp.toPx() * resolutionScale,
                    refractionAmount = lensAmount.dp.toPx() * resolutionScale,
                    depthEffect = dispersion,
                    chromaticAberration = dispersion,
                )
            }
        },
        onDrawSurface = { drawRect(brush = Brush.verticalGradient(listOf(top, bottom))) },
        shadow = if (rich) DefaultGlassShadow else null,
        backdropScale = resolutionScale,
    )
}

private val DefaultGlassShadow: () -> Shadow? = { Shadow.Default }

private const val MIN_GLASS_SCALE = 0.33f
private const val FULL_QUALITY_BLUR_DP = 8f

private fun glassResolutionScale(context: Context, blurDp: Float): Float {
    val t = (blurDp / FULL_QUALITY_BLUR_DP).coerceIn(0f, 1f)
    val scale = 1f - t * (1f - MIN_GLASS_SCALE)
    val saving = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    return if (saving) (scale * 0.75f).coerceAtLeast(0.25f) else scale
}

@Composable
fun Modifier.liquidGlass(shape: Shape): Modifier {
    val backdrop = LocalGlassBackdrop.current ?: return this
    return glassBackdrop(backdrop, shape, 1f)
}

@Composable
fun Modifier.glassSurface(shape: Shape): Modifier {
    if (!isGlassActive()) return this
    val backdrop = LocalGlassSurfaceBackdrop.current
    if (backdrop != null) return glassBackdrop(backdrop, shape, 1f, LocalGlassRich.current)
    val dark = isDarkGlass()
    val tint = LocalGlassStyle.current.tint
    val fill = remember(dark, tint) { glassPanelBrush(dark, tint) }
    return background(fill, shape).border(GlassEdgeWidth, GlassSheen, shape)
}

@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    if (!isGlassActive()) return this
    return border(GlassEdgeWidth, GlassSheen, shape)
}

private val GlassEdgeWidth = 0.8.dp

private val GlassSheen =
    Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.5f),
            Color.White.copy(alpha = 0.06f),
            Color.White.copy(alpha = 0.28f),
        ),
    )

private fun glassPanelBrush(dark: Boolean, tint: Int): Brush {
    val k = (tint / 20f).coerceIn(0.35f, 3f)
    return if (dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (0.15f * k).coerceAtMost(0.5f)),
                Color.White.copy(alpha = (0.08f * k).coerceAtMost(0.35f)),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (0.7f * k).coerceAtMost(0.95f)),
                Color.White.copy(alpha = (0.46f * k).coerceAtMost(0.85f)),
            ),
        )
    }
}

@Composable
fun sheetBaseColor(): Color =
    if (isGlassActive()) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow

@Composable
fun sheetCardColor(): Color =
    if (isGlassActive()) MaterialTheme.colorScheme.surfaceContainerHigh
    else MaterialTheme.colorScheme.surfaceContainerHighest

@Composable
fun sheetCardBorder(): BorderStroke? =
    if (isGlassActive()) {
        BorderStroke(1.dp, Color.White.copy(alpha = if (isDarkGlass()) 0.12f else 0.3f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

@Composable
fun GlassArtScope(beatmap: Beatmap, content: @Composable () -> Unit) {
    if (!isGlassActive()) {
        content()
        return
    }
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            BeatmapArt(
                beatmap = beatmap,
                modifier = Modifier.fillMaxSize().blur(48.dp),
                shape = RectangleShape,
                large = true,
                followGlobalShape = false,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        }
        CompositionLocalProvider(
            LocalGlassSurfaceBackdrop provides backdrop,
            LocalGlassRich provides true,
        ) {
            content()
        }
    }
}
