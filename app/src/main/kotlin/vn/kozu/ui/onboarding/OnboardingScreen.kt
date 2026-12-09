package vn.kozu.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.localmusic.LocalMusicLibrary
import vn.kozu.data.update.UpdateChecker
import vn.kozu.di.AppContainer
import vn.kozu.ui.components.tonalBackdrop
import vn.kozu.util.AppStrings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalReplayOnboarding = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }

private const val STEP_COUNT = 4

@Composable
fun OnboardingScreen(
    container: AppContainer,
    onFinish: () -> Unit,
) {
    OnboardingContent(container = container, onFinish = onFinish)
}

@Composable
private fun OnboardingContent(
    container: AppContainer,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }

    val finish = {
        container.settings.onboardingCompleted = true
        onFinish()
    }

    val nextEnabled = true

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .tonalBackdrop(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val forward = targetState > initialState
                        val enter =
                            slideInHorizontally(
                                animationSpec = tween(360, easing = FastOutSlowInEasing),
                            ) { width -> if (forward) width / 6 else -width / 6 } +
                                fadeIn(tween(250))
                        val exit =
                            slideOutHorizontally(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                            ) { width -> if (forward) -width / 8 else width / 8 } +
                                fadeOut(tween(190))
                        enter togetherWith exit
                    },
                    label = "pixelStyleSetupPager",
                ) { current ->
                    when (current) {
                        0 -> {
                            WelcomeStep()
                        }

                        1 -> {
                            NotificationsStep(next = { step++ })
                        }

                        2 -> {
                            MusicAccessStep(container = container, next = { step++ })
                        }

                        3 -> {
                            BatteryStep(next = { step++ })
                        }

                        else -> {
                            DoneStep()
                        }
                    }
                }
            }
            BottomBar(
                step = step,
                enabled = nextEnabled,
                onNext = {
                    if (step >= STEP_COUNT) finish() else step++
                },
            )
        }
    }
}

@Composable
private fun BottomBar(
    step: Int,
    enabled: Boolean,
    onNext: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isWelcome = step == 0
    val isLast = step >= STEP_COUNT
    val shapeIndex = step % 3
    val targetCorners =
        when (shapeIndex) {
            0 -> listOf(50f, 50f, 50f, 50f)
            1 -> listOf(26f, 26f, 26f, 26f)
            else -> listOf(18f, 50f, 18f, 50f)
        }
    val topStart by animateDpAsState(targetCorners[0].dp, tween(600, easing = FastOutSlowInEasing), label = "wizardFabTopStart")
    val topEnd by animateDpAsState(targetCorners[1].dp, tween(600, easing = FastOutSlowInEasing), label = "wizardFabTopEnd")
    val bottomStart by animateDpAsState(targetCorners[2].dp, tween(600, easing = FastOutSlowInEasing), label = "wizardFabBottomStart")
    val bottomEnd by animateDpAsState(targetCorners[3].dp, tween(600, easing = FastOutSlowInEasing), label = "wizardFabBottomEnd")
    val rotation by animateFloatAsState(
        targetValue = step * 360f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "wizardFabRotation",
    )
    val actionEnabled = enabled || isLast || isWelcome
    val buttonColor = if (actionEnabled) colors.primaryContainer else colors.surfaceContainerHighest
    val iconColor = if (actionEnabled) colors.onPrimaryContainer else colors.onSurfaceVariant.copy(alpha = 0.65f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        color = colors.surfaceContainer,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 28.dp, end = 18.dp, top = 18.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isWelcome) stringResource(R.string.lets_go) else stringResource(R.string.step_of_total, step, STEP_COUNT),
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                style = if (isWelcome) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                fontWeight = if (isWelcome) FontWeight.Bold else FontWeight.Medium,
                color = if (isWelcome) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
            )

            FloatingActionButton(
                onClick = { if (actionEnabled) onNext() },
                shape =
                    RoundedCornerShape(
                        topStart = topStart,
                        topEnd = topEnd,
                        bottomStart = bottomStart,
                        bottomEnd = bottomEnd,
                    ),
                elevation = FloatingActionButtonDefaults.elevation(0.dp),
                containerColor = buttonColor,
                contentColor = iconColor,
                modifier =
                    Modifier
                        .size(88.dp)
                        .rotate(rotation)
                        .then(if (actionEnabled) Modifier else Modifier.semantics { disabled() }),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.rotate(-rotation)) {
                    AnimatedContent(
                        targetState = !isLast,
                        transitionSpec = {
                            (fadeIn(tween(220, delayMillis = 70)) + scaleIn(initialScale = 0.9f, animationSpec = tween(220, delayMillis = 70))) togetherWith
                                (fadeOut(tween(90)) + scaleOut(targetScale = 0.9f, animationSpec = tween(90)))
                        },
                        label = "wizardFabIcon",
                    ) { hasNext ->
                        Icon(
                            imageVector = if (hasNext) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Check,
                            contentDescription = if (hasNext) AppStrings.get(R.string.s_next_step) else AppStrings.get(R.string.s_finish_setup),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupHeading(
    title: String,
    subtitle: String? = null,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    Column(
        horizontalAlignment = alignment,
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 32.sp, lineHeight = 38.sp),
            fontWeight = FontWeight.Bold,
            textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PermissionCollage(
    icons: List<ImageVector>,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 220.dp,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(height),
        contentAlignment = Alignment.Center,
    ) {
        val unit = minOf(200.dp, maxHeight)
        val centerSize = unit * 0.8f

        Surface(
            modifier = Modifier.size(centerSize).rotate(-15f),
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icons.getOrElse(0) { Icons.Rounded.MusicNote },
                    contentDescription = null,
                    tint = colors.secondary,
                    modifier = Modifier.size(centerSize * 0.46f),
                )
            }
        }

        if (icons.size > 1) {
            FloatingIcon(
                icon = icons[1],
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = maxWidth * 0.05f, y = maxHeight * 0.05f)
                        .size(unit * 0.4f),
                background = colors.surfaceContainerHigh,
                tint = colors.onSurface.copy(alpha = 0.8f),
                rotation = 15f,
                shape = CircleShape,
            )
        }
        if (icons.size > 2) {
            FloatingIcon(
                icon = icons[2],
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = -(maxWidth * 0.05f), y = -(maxHeight * 0.05f))
                        .size(unit * 0.4f),
                background = colors.surfaceContainerHigh,
                tint = colors.primary,
                rotation = 5f,
                shape = CircleShape,
            )
        }
        if (icons.size > 3) {
            FloatingIcon(
                icon = icons[3],
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = -(maxWidth * 0.10f), y = maxHeight * 0.10f)
                        .size(unit * 0.5f),
                background = colors.surfaceContainerHigh,
                tint = colors.onSurface.copy(alpha = 0.5f),
                rotation = -20f,
                shape = RoundedCornerShape(20.dp),
            )
        }
        if (icons.size > 4) {
            FloatingIcon(
                icon = icons[4],
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = maxWidth * 0.10f, y = -(maxHeight * 0.10f))
                        .size(unit * 0.35f),
                background = colors.surfaceContainerHigh,
                tint = colors.tertiary,
                rotation = 10f,
                shape = RoundedStarShape,
            )
        }
    }
}

private val RoundedStarShape =
    GenericShape { size, _ ->
        val count = 16
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val outerRadius = minOf(size.width, size.height) / 2f
        val innerRadius = outerRadius * 0.45f
        val vertices =
            (0 until count).map { index ->
                val angle = -Math.PI.toFloat() / 2f + index * Math.PI.toFloat() / 8f
                val radius = if (index % 2 == 0) outerRadius else innerRadius
                androidx.compose.ui.geometry.Offset(
                    x = centerX + kotlin.math.cos(angle) * radius,
                    y = centerY + kotlin.math.sin(angle) * radius,
                )
            }
        val smooth = 0.18f

        fun toward(
            from: androidx.compose.ui.geometry.Offset,
            to: androidx.compose.ui.geometry.Offset,
        ) = androidx.compose.ui.geometry.Offset(
            from.x + (to.x - from.x) * smooth,
            from.y + (to.y - from.y) * smooth,
        )
        val firstEntry = toward(vertices[0], vertices[count - 1])
        moveTo(firstEntry.x, firstEntry.y)
        vertices.forEachIndexed { index, vertex ->
            val next = vertices[(index + 1) % count]
            val exit = toward(vertex, next)
            val nextEntry = toward(next, vertex)
            quadraticTo(vertex.x, vertex.y, exit.x, exit.y)
            lineTo(nextEntry.x, nextEntry.y)
        }
        close()
    }

@Composable
private fun FloatingIcon(
    icon: ImageVector,
    modifier: Modifier,
    background: Color,
    tint: Color,
    rotation: Float,
    shape: Shape,
) {
    Surface(modifier = modifier.rotate(rotation), shape = shape, color = background) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(16.dp).fillMaxSize())
        }
    }
}

@Composable
private fun PermissionStepLayout(
    title: String,
    description: String,
    icons: List<ImageVector>,
    actionText: String,
    actionEnabled: Boolean = true,
    granted: Boolean = false,
    onAction: () -> Unit,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            SetupHeading(title, description)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PermissionCollage(icons = icons, height = 230.dp)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            content()
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAction,
                enabled = actionEnabled,
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(horizontal = 30.dp, vertical = 15.dp),
                shape = CircleShape,
            ) {
                if (granted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Text(actionText, style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    Text(actionText, style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WelcomeStep() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val version = remember { UpdateChecker.installedVersion(context) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 34.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.welcome_to),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 44.sp),
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(24.dp))

        WelcomeMusicArtwork(
            modifier = Modifier.fillMaxWidth().height(280.dp),
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.kozu),
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 58.sp, lineHeight = 66.sp),
            fontWeight = FontWeight.ExtraBold,
            color = colors.primary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = version,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp),
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(42.dp))

        Text(
            text = stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun WelcomeMusicArtwork(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val tileSize = minOf(88.dp, maxHeight * 0.34f)
        val discSize = minOf(224.dp, maxHeight * 0.82f)

        Canvas(Modifier.size(discSize)) {
            val path =
                androidx.compose.ui.graphics
                    .Path()
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val radius = size.minDimension * 0.48f
            val steps = 120
            for (index in 0..steps) {
                val angle = (index.toFloat() / steps) * (2f * Math.PI.toFloat())
                val ripple = 0.93f + 0.07f * kotlin.math.cos(angle * 7f + 0.35f)
                val x = centerX + radius * ripple * kotlin.math.cos(angle)
                val y = centerY + radius * ripple * kotlin.math.sin(angle)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, colors.surfaceContainerHigh)
        }

        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(72.dp),
        )

        Surface(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = maxWidth * 0.07f, y = maxHeight * 0.13f)
                    .size(tileSize)
                    .rotate(-10f),
            shape = RoundedCornerShape(27.dp),
            color = colors.secondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Headphones, null, tint = colors.onSecondaryContainer, modifier = Modifier.size(tileSize * 0.48f))
            }
        }

        Surface(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = -(maxWidth * 0.07f), y = -(maxHeight * 0.12f))
                    .size(tileSize)
                    .rotate(9f),
            shape = RoundedCornerShape(27.dp),
            color = colors.tertiaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Album, null, tint = colors.onTertiaryContainer, modifier = Modifier.size(tileSize * 0.48f))
            }
        }
    }
}

private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Composable
private fun NotificationsStep(next: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(notificationsGranted(context)) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
            granted = result || notificationsGranted(context)
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = notificationsGranted(context) }

    PermissionStepLayout(
        title = AppStrings.get(R.string.s_notifications),
        description = AppStrings.get(R.string.s_enable_notifications_to_control_kozu_f),
        icons = listOf(Icons.Rounded.Notifications, Icons.Rounded.MusicNote, Icons.Rounded.LibraryMusic, Icons.Rounded.Album, Icons.Rounded.Headphones),
        actionText = if (granted) AppStrings.get(R.string.s_permission_granted) else AppStrings.get(R.string.s_enable_notifications),
        granted = granted,
        actionEnabled = !granted,
        onAction = { if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
    ) {
        if (granted) {
            Text(stringResource(R.string.notifications_enabled), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            TextButton(onClick = next) { Text(stringResource(R.string.skip_for_now)) }
        }
    }
}

private fun musicAccessGranted(context: Context): Boolean = LocalMusicLibrary.hasAudioPermission(context)

@Composable
private fun MusicAccessStep(
    container: AppContainer,
    next: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(musicAccessGranted(context)) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
            granted = result || musicAccessGranted(context)
            if (granted) container.localMusic.launchRescan()
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = musicAccessGranted(context) }

    PermissionStepLayout(
        title = stringResource(R.string.music_access),
        description = stringResource(R.string.music_access_description),
        icons = listOf(Icons.Rounded.LibraryMusic, Icons.Rounded.MusicNote, Icons.Rounded.PhoneAndroid, Icons.Rounded.Album, Icons.Rounded.Headphones),
        actionText = if (granted) stringResource(R.string.s_permission_granted) else stringResource(R.string.allow_music_access),
        granted = granted,
        actionEnabled = !granted,
        onAction = { if (!granted) launcher.launch(LocalMusicLibrary.audioPermission()) },
    ) {
        if (granted) {
            Text(stringResource(R.string.music_access_enabled), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            TextButton(onClick = next) { Text(stringResource(R.string.skip_for_now)) }
        }
    }
}

private fun batteryUnrestricted(context: Context): Boolean =
    runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)

@Composable
private fun BatteryStep(next: () -> Unit) {
    val context = LocalContext.current
    var unrestricted by remember { mutableStateOf(batteryUnrestricted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { unrestricted = batteryUnrestricted(context) }
    PermissionStepLayout(
        title = AppStrings.get(R.string.s_battery_optimization),
        description = AppStrings.get(R.string.s_some_android_devices_restrict_backgrou),
        icons = listOf(Icons.Rounded.BatteryChargingFull, Icons.Rounded.MusicNote, Icons.Rounded.Headphones, Icons.Rounded.Check, Icons.Rounded.Album),
        actionText = if (unrestricted) AppStrings.get(R.string.s_optimization_disabled) else AppStrings.get(R.string.s_open_battery_settings),
        granted = unrestricted,
        actionEnabled = !unrestricted,
        onAction = {
            val intents =
                listOf(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            for (intent in intents) if (runCatching { context.startActivity(intent) }.isSuccess) break
        },
    ) {
        if (unrestricted) {
            Text(stringResource(R.string.kozu_unrestricted), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            TextButton(onClick = next) { Text(stringResource(R.string.skip_for_now)) }
        }
    }
}

@Composable
private fun DoneStep() {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SetupHeading(AppStrings.get(R.string.s_all_set), AppStrings.get(R.string.s_you_re_ready_to_explore_kozu_and_enjoy))
        Spacer(Modifier.height(24.dp))
        PermissionCollage(
            icons = listOf(Icons.Rounded.Check, Icons.Rounded.Headphones, Icons.Rounded.MusicNote, Icons.Rounded.Album, Icons.Rounded.LibraryMusic),
            height = 230.dp,
        )
    }
}
