package vn.kozu.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import vn.kozu.R
import vn.kozu.data.news.NewsReadState
import vn.kozu.domain.model.OsuProfile
import vn.kozu.domain.model.ThemeMode
import vn.kozu.domain.model.ThemePreset

val LocalNavCollapse = compositionLocalOf<MutableState<Boolean>?> { null }
val LocalHeaderProfile = compositionLocalOf<OsuProfile?> { null }
val LocalOpenAccount = compositionLocalOf<(() -> Unit)?> { null }

@Stable
class HeaderCollapseState(private val navFlag: MutableState<Boolean>? = null) {
    var offsetPx by mutableFloatStateOf(0f)
    var heightPx: Float = 0f

    val connection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (heightPx > 0f) {
                    offsetPx = (offsetPx + available.y).coerceIn(-heightPx, 0f)
                }
                if (available.y < -6f) {
                    if (navFlag?.value == false) navFlag.value = true
                } else if (available.y > 6f) {
                    if (navFlag?.value == true) navFlag.value = false
                }
                return Offset.Zero
            }
        }
}

@Composable
fun rememberHeaderCollapse(): HeaderCollapseState {
    val navFlag = LocalNavCollapse.current
    return remember(navFlag) { HeaderCollapseState(navFlag) }
}

private fun Modifier.collapsingHeader(state: HeaderCollapseState): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        state.heightPx = placeable.height.toFloat()
        val offset = state.offsetPx.coerceIn(-placeable.height.toFloat(), 0f)
        val visible = (placeable.height + offset).roundToInt().coerceAtLeast(0)
        layout(placeable.width, visible) { placeable.placeRelative(0, offset.roundToInt()) }
    }
    .graphicsLayer {
        val height = state.heightPx
        alpha = if (height > 0f) (1f + state.offsetPx / height).coerceIn(0f, 1f) else 1f
    }

val HeaderControlSize: Dp = 52.dp

@Composable
fun headerTitleStyle(): TextStyle =
    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)

@Composable
fun ScreenHeader(
    modifier: Modifier = Modifier,
    collapse: HeaderCollapseState? = null,
    leading: @Composable (RowScope.() -> Unit),
    actions: @Composable (RowScope.() -> Unit),
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        glassOutline = false,
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .then(
                            if (collapse != null) Modifier.collapsingHeader(collapse) else Modifier,
                        )
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    leading()
                }
                actions()
            }
        }
    }
}

@Composable
fun CenteredHeader(
    title: String,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val compactWidth = LocalConfiguration.current.screenWidthDp < 360
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        glassOutline = false,
    ) {
        Row(
            modifier =
                Modifier.statusBarsPadding()
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(HeaderControlSize), contentAlignment = Alignment.Center) { leading() }
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style =
                    if (compactWidth) MaterialTheme.typography.headlineSmall
                    else headerTitleStyle(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.size(HeaderControlSize), contentAlignment = Alignment.Center) {
                trailing()
            }
        }
    }
}

@Composable
fun HeaderTitle(text: String) {
    Text(
        text = text,
        style = headerTitleStyle(),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
fun headerIndicatorColor(): Color {
    val appSettings = LocalAppSettings.current
    val isPlaying = LocalNowPlaying.current.isPlaying
    val context = LocalContext.current
    val dynamicPresetColor =
        if (!isPlaying && appSettings.themePreset == ThemePreset.DYNAMIC) {
            val dark =
                when (appSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
            remember(context, dark) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dark) dynamicDarkColorScheme(context).primary
                    else dynamicLightColorScheme(context).primary
                } else {
                    ThemePreset.DYNAMIC.seed
                }
            }
        } else {
            ThemePreset.DYNAMIC.seed
        }
    return when {
        isPlaying -> MaterialTheme.colorScheme.primary
        appSettings.themePreset == ThemePreset.CUSTOM -> appSettings.accent.color
        appSettings.themePreset == ThemePreset.DYNAMIC -> dynamicPresetColor
        else -> appSettings.themePreset.seed
    }
}

@Composable
fun HeaderAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    rotating: Boolean = false,
    startPadding: Dp = 4.dp,
    enabled: Boolean = true,
    showIndicator: Boolean = false,
    indicatorColor: Color = MaterialTheme.colorScheme.primary,
) {
    val rotation =
        if (rotating) {
            val transition = rememberInfiniteTransition(label = "header-refresh")
            val angle by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(850, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                    label = "header-refresh-rotation",
                )
            angle
        } else {
            0f
        }
    Surface(
        modifier =
            modifier
                .padding(start = startPadding)
                .size(HeaderControlSize)
                .then(if (enabled) Modifier.bounceClick(onClick = onClick) else Modifier)
                .glassSurface(CircleShape),
        shape = CircleShape,
        color = glassContainerColor(container),
        contentColor = content,
        glassOutline = false,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = rotation },
                tint = if (enabled) content else content.copy(alpha = 0.38f),
            )
            if (showIndicator) {
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(10.dp)
                        .background(indicatorColor, CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        }
    }
}

@Composable
fun SettingsAction(
    onClick: () -> Unit,
    startPadding: Dp = 4.dp,
) {
    HeaderAction(
        icon = Icons.Rounded.Settings,
        contentDescription = stringResource(R.string.settings),
        onClick = onClick,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = MaterialTheme.colorScheme.onSurface,
        startPadding = startPadding,
    )
}

@Composable
fun NewsAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = 4.dp,
) {
    val hasUnread = NewsReadState.hasUnread
    HeaderAction(
        icon = ImageVector.vectorResource(R.drawable.at_newspaper),
        contentDescription = stringResource(R.string.osu_updates),
        onClick = onClick,
        modifier = modifier,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = MaterialTheme.colorScheme.onSurface,
        startPadding = startPadding,
        showIndicator = hasUnread,
        indicatorColor =
            if (hasUnread) headerIndicatorColor() else MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun HeaderMenu(
    onOpenNews: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val hasUnread = NewsReadState.hasUnread
    Box(modifier) {
        HeaderAction(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = stringResource(R.string.more_options),
            onClick = { expanded = true },
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurface,
            showIndicator = hasUnread,
            indicatorColor =
                if (hasUnread) headerIndicatorColor() else MaterialTheme.colorScheme.primary,
        )
        val menuShape = RoundedCornerShape(24.dp)
        val chromeBackdrop = LocalChromeBackdrop.current
        val glassStyle = LocalGlassStyle.current
        val glassMenu = chromeBackdrop != null && glassStyle.popups && glassStyle.app
        val menuBackdrop = remember(expanded) { chromeBackdrop }
        CompositionLocalProvider(
            LocalGlassBackdrop provides menuBackdrop.takeIf { glassMenu },
            LocalGlassRich provides glassMenu,
        ) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = menuShape,
                containerColor =
                    if (glassMenu) Color.Transparent
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = if (glassMenu) 0.dp else MenuDefaults.ShadowElevation,
            ) {
                Surface(
                    modifier = if (glassMenu) Modifier.liquidGlass(menuShape) else Modifier,
                    shape = menuShape,
                    color = Color.Transparent,
                    border = if (glassMenu) glassRim() else null,
                ) {
                    Column {
                        val profile = LocalHeaderProfile.current
                        val openAccount = LocalOpenAccount.current ?: onOpenSettings
                        DropdownMenuItem(
                            modifier = MenuItemShape,
                            text = {
                                Text(
                                    text = profile?.username ?: stringResource(R.string.account),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            },
                            leadingIcon = {
                                if (profile != null && profile.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = profile.avatarUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(28.dp).clip(CircleShape),
                                    )
                                } else {
                                    Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                                }
                            },
                            onClick = {
                                expanded = false
                                openAccount()
                            },
                        )
                        HeaderMenuItem(
                            label = stringResource(R.string.osu_updates),
                            icon = ImageVector.vectorResource(R.drawable.at_newspaper),
                            badge = hasUnread,
                        ) {
                            expanded = false
                            onOpenNews()
                        }
                        HeaderMenuItem(
                            label = stringResource(R.string.settings),
                            icon = Icons.Rounded.Settings,
                        ) {
                            expanded = false
                            onOpenSettings()
                        }
                    }
                }
            }
        }
    }
}

private val MenuItemShape =
    Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(18.dp))

@Composable
private fun HeaderMenuItem(
    label: String,
    icon: ImageVector,
    badge: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        modifier = MenuItemShape,
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon =
            if (badge) {
                {
                    Box(
                        Modifier.size(8.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            } else {
                null
            },
        onClick = onClick,
    )
}