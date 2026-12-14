package vn.kozu.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vn.kozu.domain.model.NavigationStyle
import vn.kozu.ui.components.FitText
import vn.kozu.ui.components.bounceClick
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassEdge
import vn.kozu.ui.components.glassFill
import vn.kozu.ui.components.isGlassActive
import vn.kozu.ui.components.liquidGlass
import vn.kozu.ui.components.loopingMarquee
import vn.kozu.ui.theme.KozuMotion

@Composable
fun FloatingNavBar(
    selected: NavigationTab,
    style: NavigationStyle,
    onSelect: (NavigationTab) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    cornerRadius: Int = 32,
) {
    when (style) {
        NavigationStyle.FLOATING -> {
            PillNavBar(
                selected = selected,
                compact = compact,
                cornerRadius = cornerRadius,
                onSelect = onSelect,
                modifier = modifier,
            )
        }

        NavigationStyle.DOCK -> {
            DockNavBar(
                selected = selected,
                compact = compact,
                onSelect = onSelect,
                modifier = modifier,
            )
        }

        NavigationStyle.MINIMAL -> {
            MinimalNavBar(selected = selected, onSelect = onSelect, modifier = modifier)
        }

        NavigationStyle.CLASSIC -> {
            ClassicNavBar(selected = selected, onSelect = onSelect, modifier = modifier)
        }
    }
}

@Composable
private fun DockNavBar(
    selected: NavigationTab,
    compact: Boolean,
    onSelect: (NavigationTab) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dockHeight by
        animateDpAsState(
            targetValue = if (compact) 54.dp else 64.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "dockHeight",
        )
    Box(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.height(dockHeight).liquidGlass(CircleShape),
            shape = CircleShape,
            color = glassContainerColor(colors.surfaceContainerHigh),
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavigationTab.entries.forEach { tab ->
                    DockItem(
                        tab = tab,
                        isSelected = selected == tab,
                        size = dockHeight - 16.dp,
                        onClick = { onSelect(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    tab: NavigationTab,
    isSelected: Boolean,
    size: Dp,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by
        animateColorAsState(
            targetValue = if (isSelected) glassFill(colors.primary) else Color.Transparent,
            animationSpec = tween(200),
            label = "dockItemContainer",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (isSelected) (if (isGlassActive()) colors.primary else colors.onPrimary)
                else colors.onSurfaceVariant,
            animationSpec = tween(200),
            label = "dockItemContent",
        )
    val scale by
        animateFloatAsState(
            targetValue = if (isSelected) 1f else 0.92f,
            animationSpec = KozuMotion.spatial(),
            label = "dockItemScale",
        )
    val title = stringResource(tab.titleRes)
    Box(
        modifier =
            Modifier.size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .bounceClick(pressedScale = 0.9f, onClick = onClick)
                .clip(CircleShape)
                .background(container)
                .then(if (isSelected) Modifier.glassEdge(CircleShape) else Modifier)
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = isSelected
                    contentDescription = title
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isSelected) tab.icon else tab.outlinedIcon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun MinimalNavBar(
    selected: NavigationTab,
    onSelect: (NavigationTab) -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Surface(
        modifier = modifier.fillMaxWidth().liquidGlass(shape),
        shape = shape,
        color = glassContainerColor(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavigationTab.entries.forEach { tab ->
                MinimalItem(
                    tab = tab,
                    isSelected = selected == tab,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(tab) },
                )
            }
        }
    }
}

@Composable
private fun MinimalItem(
    tab: NavigationTab,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint by
        animateColorAsState(
            targetValue = if (isSelected) colors.primary else colors.onSurfaceVariant,
            animationSpec = tween(180),
            label = "minimalNavContent",
        )
    val indicatorWidth by
        animateDpAsState(
            targetValue = if (isSelected) 28.dp else 0.dp,
            animationSpec = KozuMotion.spatial(),
            label = "minimalNavIndicator",
        )
    Column(
        modifier =
            modifier
                .bounceClick(pressedScale = 0.95f, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = isSelected
                }
                .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.width(indicatorWidth)
                .height(3.dp)
                .clip(CircleShape)
                .background(colors.primary),
        )
        Icon(
            imageVector = if (isSelected) tab.icon else tab.outlinedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        FitText(
            text = stringResource(tab.titleRes),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            minScale = 0.7f,
        )
    }
}

@Composable
private fun PillNavBar(
    selected: NavigationTab,
    compact: Boolean,
    cornerRadius: Int,
    onSelect: (NavigationTab) -> Unit,
    modifier: Modifier,
) {
    val tabs = NavigationTab.entries.filter { it.inPill }
    val barHeight by
        animateDpAsState(
            targetValue = if (compact) 56.dp else 64.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "navBarHeight",
        )

    val radius by
        animateFloatAsState(
            targetValue = cornerRadius.coerceIn(0, 32).toFloat(),
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "navBarRadius",
        )
    val searchSize by
        animateDpAsState(
            targetValue = if (compact) 48.dp else 56.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "navSearchSize",
        )
    val barShape = RoundedCornerShape((barHeight.value * radius / 64f).dp)
    val itemShape = RoundedCornerShape(((barHeight.value - 18f) * radius / 64f).dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        key(barShape) {
            Surface(
                modifier = Modifier.weight(1f).height(barHeight).liquidGlass(barShape),
                shape = barShape,
                color = glassContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        PillItem(
                            tab = tab,
                            isSelected = selected == tab,
                            compact = compact,
                            itemHeight = barHeight - 18.dp,
                            shape = itemShape,
                            onClick = { onSelect(tab) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        SearchButton(
            isSelected = selected == NavigationTab.SEARCH,
            size = searchSize,
            shape = RoundedCornerShape((searchSize.value * radius / 64f).dp),
            onClick = { onSelect(NavigationTab.SEARCH) },
        )
    }
}

@Composable
private fun RowScope.PillItem(
    tab: NavigationTab,
    isSelected: Boolean,
    compact: Boolean,
    itemHeight: Dp,
    shape: Shape,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val weight by
        animateFloatAsState(
            targetValue = if (isSelected && !compact) 2.4f else 1f,
            animationSpec = KozuMotion.spatial(),
            label = "navItemWeight",
        )
    val container by
        animateColorAsState(
            targetValue = if (isSelected) glassFill(colors.primary) else Color.Transparent,
            animationSpec = tween(200),
            label = "navItemContainer",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (isSelected) (if (isGlassActive()) colors.primary else colors.onPrimary)
                else colors.primary,
            animationSpec = tween(200),
            label = "navItemContent",
        )
    val title = stringResource(tab.titleRes)

    Box(
        modifier =
            Modifier.weight(weight.coerceAtLeast(0.2f))
                .height(itemHeight)
                .bounceClick(pressedScale = 0.95f, onClick = onClick)
                .clip(shape)
                .background(container)
                .then(if (isSelected) Modifier.glassEdge(shape) else Modifier)
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = isSelected
                    contentDescription = title
                },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isSelected) tab.icon else tab.outlinedIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(24.dp),
            )
            AnimatedVisibility(
                visible = isSelected && !compact,
                enter = fadeIn(tween(160)) + expandHorizontally(KozuMotion.spatial()),
                exit = fadeOut(tween(90)) + shrinkHorizontally(tween(160)),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 8.dp).loopingMarquee(),
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun SearchButton(
    isSelected: Boolean,
    size: Dp,
    shape: Shape,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by
        animateColorAsState(
            targetValue =
                if (isSelected) glassFill(colors.primary)
                else glassContainerColor(colors.surfaceContainerHigh),
            animationSpec = tween(200),
            label = "searchContainer",
        )
    val content by
        animateColorAsState(
            targetValue =
                if (isSelected) (if (isGlassActive()) colors.primary else colors.onPrimary)
                else colors.primary,
            animationSpec = tween(200),
            label = "searchContent",
        )
    val searchTitle = stringResource(NavigationTab.SEARCH.titleRes)
    Box(
        modifier =
            Modifier.size(size)
                .bounceClick(pressedScale = 0.92f, onClick = onClick)
                .liquidGlass(shape)
                .clip(shape)
                .background(container)
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = isSelected
                    contentDescription = searchTitle
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector =
                if (isSelected) NavigationTab.SEARCH.icon else NavigationTab.SEARCH.outlinedIcon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun ClassicNavBar(
    selected: NavigationTab,
    onSelect: (NavigationTab) -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RectangleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavigationTab.entries.forEach { tab ->
                ClassicItem(
                    tab = tab,
                    isSelected = selected == tab,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(tab) },
                )
            }
        }
    }
}

@Composable
private fun ClassicItem(
    tab: NavigationTab,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tint by
        animateColorAsState(
            targetValue =
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = tween(180),
            label = "classicNavContent",
        )
    Column(
        modifier =
            modifier
                .bounceClick(pressedScale = 0.96f, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = isSelected
                }
                .padding(horizontal = 2.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = if (isSelected) tab.icon else tab.outlinedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        FitText(
            text = stringResource(tab.titleRes),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            minScale = 0.7f,
        )
    }
}
