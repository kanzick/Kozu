@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package vn.kozu.ui.components

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.isSimple
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import android.view.Window
import android.view.View
import android.content.ContextWrapper
import android.app.Activity
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.blur
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
import vn.kozu.ui.backdrop.drawBackdrop
import vn.kozu.ui.backdrop.effects.blur
import vn.kozu.ui.backdrop.effects.lens
import vn.kozu.ui.backdrop.effects.colorControls
import vn.kozu.ui.backdrop.highlight.Highlight
import vn.kozu.domain.model.DefaultGlassTint

fun glassTintFactor(tint: Int): Float = 0.6f + tint / 125f

@Immutable
data class GlassStyle(
    val blur: Int = 24,
    val lens: Int = 70,
    val tint: Int = DefaultGlassTint,
    val vibrancy: Int = 80,
    val nav: Boolean = true,
    val mini: Boolean = true,
    val popups: Boolean = true,
    val app: Boolean = false,
)

/** Backdrop used by every glass surface below it; null turns glass off for that subtree. */
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** The app level backdrop, always present while liquid glass is on, even if the rest of the app is flat. */
val LocalChromeBackdrop = compositionLocalOf<Backdrop?> { null }

val LocalGlassRich = staticCompositionLocalOf { false }

val LocalGlassSurfaceBackdrop = staticCompositionLocalOf<Backdrop?> { null }

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle() }

@Composable fun isGlassActive(): Boolean = LocalGlassBackdrop.current != null

@Composable
private fun isDarkGlass(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * Glass for navigation, the mini player and sheets. When [enabled] they sample the app backdrop even
 * if whole-app glass is off; when disabled everything below renders flat.
 */
@Composable
fun GlassChrome(enabled: Boolean, content: @Composable () -> Unit) {
    val chrome = LocalChromeBackdrop.current
    if (enabled && chrome != null) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides chrome,
            LocalGlassRich provides true,
            content = content,
        )
    } else {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalGlassSurfaceBackdrop provides null,
            LocalGlassRich provides false,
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
        isDarkGlass() ->
            Color.White.copy(alpha = 0.22f * glassTintFactor(LocalGlassStyle.current.tint))
        else ->
            Color.White.copy(
                alpha = (0.7f * glassTintFactor(LocalGlassStyle.current.tint)).coerceAtMost(1f),
            )
    }

@Composable
private fun rememberCrossWindowBlur(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val context = LocalContext.current
    return context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
}

@Composable
private fun popupGlassActive(): Boolean =
    LocalChromeBackdrop.current != null && LocalGlassStyle.current.popups

@Composable
fun popupContainerColor(): Color {
    val colors = MaterialTheme.colorScheme
    if (!popupGlassActive()) return colors.surfaceContainerHigh
    return if (rememberCrossWindowBlur()) {
        colors.surfaceContainerHigh.copy(
            alpha = 0.74f * glassTintFactor(LocalGlassStyle.current.tint),
        )
    } else {
        colors.surfaceContainerHigh
    }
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
    imeAnchorTop: Boolean = false,
) {
    val chrome = LocalChromeBackdrop.current
    val style = LocalGlassStyle.current
    if (chrome == null || !style.popups) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            properties = properties,
        )
        return
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = properties.dismissOnBackPress,
                dismissOnClickOutside = properties.dismissOnClickOutside,
                securePolicy = properties.securePolicy,
                usePlatformDefaultWidth = false,
            ),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier.fillMaxSize()
                    .then(
                        if (properties.dismissOnClickOutside) {
                            Modifier.pointerInput(Unit) { detectTapGestures { onDismissRequest() } }
                        } else {
                            Modifier
                        },
                    )
                    .padding(24.dp)
                    .imePadding()
                    .navigationBarsPadding(),
            contentAlignment =
                if (imeAnchorTop && WindowInsets.ime.getBottom(LocalDensity.current) > 0) {
                    Alignment.TopCenter
                }
                else Alignment.Center,
        ) {
            GlassWindowBlur(radius = style.blur.dp)
            CompositionLocalProvider(
                LocalGlassBackdrop provides chrome,
                LocalGlassSurfaceBackdrop provides chrome,
                LocalGlassRich provides true,
            ) {
                Surface(
                    modifier =
                        modifier
                            .widthIn(max = 560.dp)
                            .heightIn(max = maxHeight)
                            .pointerInput(Unit) { detectTapGestures {} }
                            .liquidGlass(shape),
                    shape = shape,
                    color = Color.Transparent,
                    border = glassRim(),
                    tonalElevation = 0.dp,
                ) {
                    Column(Modifier.padding(24.dp)) {
                        if (title != null) {
                            CompositionLocalProvider(
                                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                            ) {
                                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        if (text != null) {
                            Box(Modifier.weight(1f, fill = false)) {
                                CompositionLocalProvider(
                                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                                ) {
                                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            dismissButton?.invoke()
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var ctx: Context? = view.context
    while (ctx != null) {
        if (ctx is DialogWindowProvider) return ctx.window
        if (ctx is Activity) return ctx.window
        ctx = (ctx as? ContextWrapper)?.baseContext
    }
    var parent: Any? = view.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) return parent.window
        if (parent !is View) break
        val c = parent.context
        if (c is DialogWindowProvider) return c.window
        if (c is Activity) return c.window
        parent = parent.parent
    }
    return null
}

/** Blurs whatever sits behind the current dialog or sheet window, exactly like sekai-tune. */
@Composable
fun GlassWindowBlur(radius: Dp, enabled: Boolean = true) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val blurPx = with(LocalDensity.current) { radius.toPx().toInt() }
    LaunchedEffect(enabled, blurPx, view) {
        val window = findDialogWindow(view) ?: return@LaunchedEffect
        if (enabled && blurPx > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = blurPx }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }
}

/**
 * Bottom sheet that samples the app backdrop like sekai-tune: the handle lives inside the glass
 * surface, the rim is uniform, and [fullScreen] lets the sheet cover the whole screen.
 */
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
    fullScreen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalGlassStyle.current
    val chrome = LocalChromeBackdrop.current
    val glass = chrome != null && style.popups
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val handleSpace = if (dragHandle != null) SheetHandleSpace else 0.dp
    val maxContentHeight =
        minOf(screenHeight * SheetMaxScreenFraction, screenHeight - topInset - SheetTopMargin) -
            handleSpace
    val sheetInsets: @Composable () -> WindowInsets = {
        if (fullScreen) WindowInsets(0) else BottomSheetDefaults.modalWindowInsets
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = if (glass) Color.Transparent else containerColor,
        tonalElevation = if (glass) 0.dp else tonalElevation,
        scrimColor = if (glass) Color.Black.copy(alpha = 0.25f) else scrimColor,
        dragHandle = null,
        contentWindowInsets = sheetInsets,
    ) {
        GlassWindowBlur(radius = style.blur.dp, enabled = glass)
        val body: @Composable ColumnScope.() -> Unit = {
            if (fullScreen) Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            if (dragHandle != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { dragHandle() }
            }
            content()
        }
        val sized =
            Modifier.fillMaxWidth()
                .then(
                    if (fullScreen) Modifier.fillMaxHeight()
                    else Modifier.heightIn(max = maxContentHeight + handleSpace),
                )
        if (glass) {
            CompositionLocalProvider(
                LocalGlassBackdrop provides chrome,
                LocalGlassSurfaceBackdrop provides chrome,
                LocalGlassRich provides true,
            ) {
                Column(
                    modifier = sized.liquidGlass(shape).border(glassRim(), shape),
                    content = body,
                )
            }
        } else {
            Column(modifier = sized, content = body)
        }
    }
}

private const val SheetMaxScreenFraction = 0.9f
private val SheetHandleSpace = 36.dp
private const val CARD_SCALE = 0.75f
private const val MIN_RESOLUTION_SCALE = 0.25f
private const val MIN_BLUR_FOR_DOWNSCALE = 4f
private val SheetTopMargin = 48.dp

@Composable
private fun Modifier.glassBackdrop(
    backdrop: Backdrop,
    shape: Shape,
    rich: Boolean = true,
    opacityOverride: Float? = null,
    tintOverride: Color? = null,
    blurOverride: Float? = null,
    dispersion: Boolean = true,
): Modifier {
    val style = LocalGlassStyle.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val blurDp = blurOverride ?: style.blur.toFloat()
    val baseScale = remember(blurDp, context) { glassResolutionScale(context, blurDp) }
    val resolutionScale =
        if (!dispersion && blurDp >= MIN_BLUR_FOR_DOWNSCALE) {
            (baseScale * CARD_SCALE).coerceAtLeast(MIN_RESOLUTION_SCALE)
        } else {
            baseScale
        }
    val blurPx = with(density) { blurDp.dp.toPx() } * resolutionScale
    val saturation = 1f + 0.5f * (style.vibrancy / 100f).coerceIn(0f, 1f)
    val lensPx =
        with(density) { ((style.lens / 100f).coerceIn(0f, 1f) * LENS_MAX_DP).dp.toPx() } *
            resolutionScale
    val opacity = opacityOverride ?: (style.tint / 100f).coerceIn(0f, 1f)
    val tint = tintOverride ?: if (isDarkGlass()) Color(0xFF121212) else Color(0xFFFAFAFA)
    // The lens shader only understands rounded rectangles; any other shape would throw.
    val lensShape = shape is CornerBasedShape || shape is AbsoluteRoundedCornerShape
    val useLens =
        rich && lensShape && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lensPx > 0f
    val glass =
        remember(backdrop, shape, rich, saturation, blurPx, lensPx, useLens, opacity, tint, resolutionScale, dispersion) {
            Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        if (saturation != 1f) colorControls(saturation = saturation)
                        if (blurPx > 0f) blur(blurPx)
                        if (useLens) {
                            lens(
                                refractionHeight = lensPx,
                                refractionAmount = lensPx,
                                depthEffect = true,
                                chromaticAberration = dispersion,
                            )
                        }
                    },
                    highlight = if (rich) DefaultGlassHighlight else null,
                    shadow = null,
                    onDrawSurface = { if (opacity > 0f) drawRect(color = tint.copy(alpha = opacity)) },
                    backdropScale = resolutionScale,
                )
        }
    return then(unevenCornerClip(shape)).then(glass)
}

private fun unevenCornerClip(shape: Shape): Modifier =
    if (shape !is CornerBasedShape) {
        Modifier
    } else {
        Modifier.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val round = (outline as? Outline.Rounded)?.roundRect
            if (round == null || round.isSimple) {
                onDrawWithContent { drawContent() }
            } else {
                val path = Path().apply { addOutline(outline) }
                onDrawWithContent { clipPath(path) { this@onDrawWithContent.drawContent() } }
            }
        }
    }

private val DefaultGlassHighlight: () -> Highlight? = { Highlight.Default }
private const val LENS_MAX_DP = 24f

private const val MIN_GLASS_SCALE = 0.33f
private const val FULL_QUALITY_BLUR_DP = 8f

private fun glassResolutionScale(context: Context, blurDp: Float): Float {
    val t = (blurDp / FULL_QUALITY_BLUR_DP).coerceIn(0f, 1f)
    val scale = 1f - t * (1f - MIN_GLASS_SCALE)
    val saving = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    return if (saving) (scale * 0.75f).coerceAtLeast(0.25f) else scale
}

@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    opacity: Float? = null,
    tint: Color? = null,
    blurDp: Float? = null,
): Modifier {
    val backdrop = LocalGlassBackdrop.current ?: return this
    return glassBackdrop(
        backdrop,
        shape,
        opacityOverride = opacity,
        tintOverride = tint,
        blurOverride = blurDp,
    )
}

@Composable
fun Modifier.glassSurface(shape: Shape, outline: Boolean = true): Modifier {
    if (!isGlassActive()) return this
    val backdrop = LocalGlassSurfaceBackdrop.current
    val surfaceModifier =
        if (LocalGlassRich.current && backdrop != null) {
            glassBackdrop(backdrop, shape, dispersion = false)
        } else {
            this
        }
    return if (outline) surfaceModifier.border(glassRim(), shape) else surfaceModifier
}

@Composable
fun glassRim(): BorderStroke =
    BorderStroke(1.dp, Color.White.copy(alpha = if (isDarkGlass()) 0.12f else 0.30f))

@Composable
fun glassPillRim(): BorderStroke =
    BorderStroke(1.dp, Color.White.copy(alpha = if (isDarkGlass()) 0.14f else 0.35f))

@Composable
fun sheetBaseColor(): Color =
    when {
        popupGlassActive() -> Color.Transparent
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

@Composable
fun sheetCardColor(): Color =
    MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
fun sheetCardBorder(): BorderStroke? = if (isGlassActive()) glassPillRim() else null

/** Container for a selectable row in a glass sheet: transparent while glass is active. */
@Composable
fun sheetRowContainer(selected: Boolean, normal: Color, selectedNormal: Color = normal): Color =
    when {
        !isGlassActive() -> if (selected) selectedNormal else normal
        else -> Color.Transparent
    }

@Composable
fun sheetRowContent(selected: Boolean, normal: Color, selectedNormal: Color = normal): Color =
    if (isGlassActive()) MaterialTheme.colorScheme.onSurface
    else if (selected) selectedNormal
    else normal

/** Per-row liquid glass with a rim, as in sheet popups. */
@Composable
fun Modifier.sheetRowGlass(shape: Shape, selected: Boolean): Modifier {
    if (!isGlassActive()) return this
    val rim =
        if (selected) BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
        else glassPillRim()
    return liquidGlass(shape).border(rim, shape)
}

/**
 * Card inside glass sheets and the queue. It stays clear while glass is active.
 */
@Composable
fun SheetCardSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    color: Color = sheetCardColor(),
    active: Boolean = false,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = sheetCardBorder(),
    content: @Composable () -> Unit,
) {
    if (isGlassActive()) {
        androidx.compose.material3.Surface(
            modifier = modifier.liquidGlass(shape),
            shape = shape,
            color = Color.Transparent,
            contentColor = contentColor,
            border =
                if (active) BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                else glassPillRim(),
            content = content,
        )
    } else {
        androidx.compose.material3.Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            shadowElevation = shadowElevation,
            border = border,
            content = content,
        )
    }
}
