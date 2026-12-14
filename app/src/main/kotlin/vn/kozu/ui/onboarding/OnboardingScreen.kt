package vn.kozu.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.localmusic.LocalMusicLibrary
import vn.kozu.data.update.UpdateChecker
import vn.kozu.di.AppContainer
import vn.kozu.domain.model.AppLanguage
import vn.kozu.domain.model.AppSettings
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.rememberKozuSheetState
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.util.AppLocaleManager

val LocalReplayOnboarding = compositionLocalOf<(() -> Unit)?> { null }

private const val LAST_STEP = 3
private const val GITHUB_URL = "https://github.com/kanzick/Kozu"
private const val ISSUES_URL = "https://github.com/kanzick/Kozu/issues"
private const val RELEASES_URL = "https://github.com/kanzick/Kozu/releases"

@Composable
fun OnboardingScreen(container: AppContainer, onFinish: () -> Unit) {
    OnboardingContent(container = container, onFinish = onFinish)
}

@Composable
private fun OnboardingContent(container: AppContainer, onFinish: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (step == 0) WelcomeBackdrop(Modifier.fillMaxSize())

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    IconButton(onClick = { step-- }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                }
            }

            if (step > 0) {
                SetupProgress(step = step)
            } else {
                Spacer(Modifier.height(8.dp))
            }

            AnimatedContent(
                targetState = step,
                modifier = Modifier.fillMaxWidth().weight(1f),
                transitionSpec = {
                    val forward = targetState > initialState
                    val enter =
                        slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { width ->
                            if (forward) width else -width
                        } + fadeIn(tween(260))
                    val exit =
                        slideOutHorizontally(tween(360, easing = FastOutSlowInEasing)) { width ->
                            if (forward) -width / 3 else width / 3
                        } + fadeOut(tween(180))
                    enter togetherWith exit
                },
                label = "kozuOnboardingSteps",
            ) { currentStep ->
                when (currentStep) {
                    0 -> WelcomeStep(onNext = { step = 1 })
                    1 -> PermissionsStep(container = container, onNext = { step = 2 })
                    2 -> CommunityStep(onNext = { step = LAST_STEP })
                    else ->
                        DoneStep(
                            onFinish = {
                                container.settings.onboardingCompleted = true
                                onFinish()
                            }
                        )
                }
            }
        }
    }
}

@Composable
private fun SetupProgress(step: Int) {
    val progress by
        animateFloatAsState(
            targetValue = (step / LAST_STEP.toFloat()).coerceIn(0f, 1f),
            animationSpec = tween(420, easing = FastOutSlowInEasing),
            label = "kozuOnboardingProgress",
        )
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Box(
            modifier =
                Modifier.fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun WelcomeBackdrop(modifier: Modifier = Modifier) {
    val motion = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            motion.animateTo(1f, tween(3_200, easing = FastOutSlowInEasing))
            motion.animateTo(0f, tween(3_200, easing = FastOutSlowInEasing))
        }
    }

    val lineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
    Canvas(modifier = modifier) {
        val scale = if (size.width > size.height) size.height / 390f else size.width / 390f
        val phase = motion.value
        val bounceOffset = 34f * scale * phase
        val topWave =
            buildWavyPath(
                cx = size.width - 65f * scale,
                cy = 106f * scale - bounceOffset,
                radius = 160f * scale,
                amplitude = (8f + 3f * phase) * scale,
                ripples = 12,
                phase = phase * 0.16f,
            )
        val lowerWave =
            buildWavyPath(
                cx = 139f * scale,
                cy = size.height - 215f * scale + bounceOffset,
                radius = 276f * scale,
                amplitude = (12f + 4f * phase) * scale,
                ripples = 14,
                startAngle = Math.PI.toFloat(),
                sweepAngle = Math.PI.toFloat(),
                closed = false,
                phase = phase * 0.14f,
            )
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(topWave, lineColor, style = stroke)
        drawPath(lowerWave, lineColor, style = stroke)
    }
}

private fun buildWavyPath(
    cx: Float,
    cy: Float,
    radius: Float,
    amplitude: Float,
    ripples: Int,
    startAngle: Float = 0f,
    sweepAngle: Float = (2.0 * Math.PI).toFloat(),
    closed: Boolean = true,
    phase: Float = 0f,
): Path {
    val path = Path()
    val steps = (sweepAngle * 48f).toInt().coerceAtLeast(48)
    for (index in 0..steps) {
        val fraction = index.toFloat() / steps
        val angle = startAngle + fraction * sweepAngle
        val radial = radius + amplitude * kotlin.math.sin(ripples * angle + phase)
        val x = cx + radial * kotlin.math.cos(angle)
        val y = cy + radial * kotlin.math.sin(angle)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (closed) path.close()
    return path
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun WelcomeStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val languageRevision by AppLocaleManager.revision.collectAsStateWithLifecycle()
    val language =
        remember(languageRevision) {
            AppLanguage.fromTag(AppLocaleManager.currentLanguageTag(context))
        }
    var languageSheetExpanded by rememberSaveable { mutableStateOf(false) }
    val version = remember(context) { UpdateChecker.installedVersion(context) }
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minimumHeight = maxHeight
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = minimumHeight),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.setup_welcome_hi_there),
                    color = colors.primary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text =
                        buildAnnotatedString {
                            append(stringResource(R.string.setup_welcome_title))
                            append("\n")
                            withStyle(SpanStyle(color = colors.primary)) {
                                append(stringResource(R.string.kozu))
                            }
                        },
                    color = colors.onSurface,
                    fontSize = 48.sp,
                    lineHeight = 54.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.setup_welcome_tagline),
                    color = colors.onSurfaceVariant,
                    fontSize = 17.sp,
                    lineHeight = 25.sp,
                )
                Spacer(Modifier.height(28.dp))

                Box {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            onClick = { languageSheetExpanded = true },
                            shape =
                                RoundedCornerShape(
                                    topStart = 28.dp,
                                    bottomStart = 28.dp,
                                    topEnd = 6.dp,
                                    bottomEnd = 6.dp,
                                ),
                            color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ) {
                            Box(
                                modifier = Modifier.size(width = 66.dp, height = 56.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription =
                                        stringResource(R.string.settings_language_title),
                                )
                            }
                        }
                        Surface(
                            onClick = { languageSheetExpanded = true },
                            shape =
                                RoundedCornerShape(
                                    topStart = 6.dp,
                                    bottomStart = 6.dp,
                                    topEnd = 28.dp,
                                    bottomEnd = 28.dp,
                                ),
                            color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ) {
                            Box(
                                modifier = Modifier.height(56.dp).padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(language.labelRes),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoChip(
                        label = stringResource(R.string.setup_version_label, version),
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    )
                    InfoChip(
                        label = stringResource(R.string.open_source),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.height(24.dp))
                SetupActionButton(
                    text = stringResource(R.string.setup_btn_get_started),
                    onClick = onNext,
                )
                Spacer(Modifier.height(24.dp))
            }
        }

        if (languageSheetExpanded) {
            GlassModalBottomSheet(
                onDismissRequest = { languageSheetExpanded = false },
                dragHandle = { SheetHandle() },
                sheetState = rememberKozuSheetState(),
                containerColor = colors.surfaceContainerLow,
            ) {
                Column(
                    modifier =
                        Modifier.navigationBarsPadding()
                            .sheetContentMaxHeight(0.65f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_language_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    AppLanguage.entries.forEach { option ->
                        val selected = language == option
                        Surface(
                            onClick = {
                                languageSheetExpanded = false
                                if (!selected) AppLocaleManager.applyLanguage(context, option.tag)
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            shape = RoundedCornerShape(20.dp),
                            color =
                                if (selected) {
                                    colors.primaryContainer
                                } else {
                                    colors.surfaceContainerHigh
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(option.labelRes),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium,
                                    color =
                                        if (selected) {
                                            colors.onPrimaryContainer
                                        } else {
                                            colors.onSurface
                                        },
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription =
                                            stringResource(R.string.language_selected),
                                        tint = colors.onPrimaryContainer,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoChip(label: String, color: Color, contentColor: Color) {
    Surface(shape = RoundedCornerShape(14.dp), color = color, contentColor = contentColor) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun PermissionsStep(container: AppContainer, onNext: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val settings by
        container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var notificationsEnabled by remember(context) { mutableStateOf(notificationsGranted(context)) }
    var installAllowed by remember(context) { mutableStateOf(unknownAppsAllowed(context)) }
    var audioGranted by
        remember(context) { mutableStateOf(LocalMusicLibrary.hasAudioPermission(context)) }
    val audioLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            audioGranted = granted || LocalMusicLibrary.hasAudioPermission(context)
            if (audioGranted) {
                scope.launch { container.settings.setLocalAutoScan(true) }
                container.localMusic.launchRescan()
            }
        }
    val notificationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsEnabled = granted || notificationsGranted(context)
        }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsEnabled = notificationsGranted(context)
        installAllowed = unknownAppsAllowed(context)
        audioGranted = LocalMusicLibrary.hasAudioPermission(context)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sizeScale = minOf(maxHeight.value / 700f, maxWidth.value / 360f).coerceIn(0.58f, 1f)
        val textScale = (sizeScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
        val showRowDescriptions = maxHeight >= 700.dp && maxWidth >= 340.dp
        val showIntroDescription = maxHeight >= 640.dp && maxWidth >= 340.dp
        val cardHeight = (maxHeight * 0.6f).coerceAtMost(440.dp)

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(24.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_permissions_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 36.sp * textScale,
                lineHeight = 40.sp * textScale,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.height(2.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_permissions_highlight),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 48.sp * textScale,
                lineHeight = 50.sp * textScale,
                fontWeight = FontWeight.Medium,
            )
            if (showIntroDescription) {
                Spacer(Modifier.height(10.dp * sizeScale))
                Text(
                    text = stringResource(R.string.setup_permissions_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 17.sp * textScale,
                    lineHeight = 25.sp * textScale,
                )
                Spacer(Modifier.height(20.dp * sizeScale))
            } else {
                Spacer(Modifier.height(18.dp * sizeScale))
            }

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(cardHeight)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    PermissionRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.s_notifications),
                        description = stringResource(R.string.setup_notifications_desc),
                        icon = Icons.Rounded.Notifications,
                        checked = notificationsEnabled,
                        compactScale = sizeScale,
                        showDescription = showRowDescriptions,
                        onClick = {
                            if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !notificationsEnabled
                            ) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                context.openAppNotificationSettings()
                            }
                        },
                    )
                    RowDivider()
                    PermissionRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_permission_audio_title),
                        description = stringResource(R.string.setup_permission_audio_desc),
                        icon = Icons.Rounded.LibraryMusic,
                        checked = audioGranted,
                        compactScale = sizeScale,
                        showDescription = showRowDescriptions,
                        onClick = {
                            if (!audioGranted) {
                                audioLauncher.launch(LocalMusicLibrary.audioPermission())
                            } else {
                                context.openAppDetailsSettings()
                            }
                        },
                    )
                    RowDivider()
                    PermissionRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_permission_install_title),
                        description = stringResource(R.string.setup_permission_install_desc),
                        icon = Icons.Rounded.PhoneAndroid,
                        checked = installAllowed,
                        compactScale = sizeScale,
                        showDescription = showRowDescriptions,
                        onClick = { context.openInstallPermissionSettings() },
                    )
                    RowDivider()
                    PermissionRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.check_for_updates),
                        description = stringResource(R.string.setup_auto_update_desc),
                        icon = Icons.Rounded.SystemUpdate,
                        checked = settings.autoUpdateCheck,
                        compactScale = sizeScale,
                        showDescription = showRowDescriptions,
                        onClick = {
                            scope.launch {
                                container.settings.setAutoUpdateCheck(!settings.autoUpdateCheck)
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SetupActionButton(text = stringResource(R.string.setup_btn_continue), onClick = onNext)
            Spacer(Modifier.height(24.dp * sizeScale))
        }
    }
}

@Composable
private fun PermissionRow(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    compactScale: Float,
    showDescription: Boolean,
    onClick: () -> Unit,
) {
    val textScale = (compactScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = (18.dp * compactScale).coerceAtLeast(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size((28.dp * textScale).coerceAtLeast(22.dp)),
        )
        Spacer(Modifier.width((18.dp * textScale).coerceAtLeast(12.dp)))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp * textScale,
                lineHeight = 23.sp * textScale,
                fontWeight = FontWeight.SemiBold,
            )
            if (showDescription) {
                Spacer(Modifier.height(4.dp * compactScale))
                Text(
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp * textScale,
                    lineHeight = 21.sp * textScale,
                )
            }
        }
        Spacer(Modifier.width((12.dp * compactScale).coerceAtLeast(8.dp)))
        Switch(checked = checked, onCheckedChange = { _ -> onClick() })
    }
}

@Composable
private fun RowDivider() {
    Box(
        Modifier.fillMaxWidth()
            .height(1.dp)
            .padding(horizontal = 1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f))
    )
}

private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

private fun unknownAppsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

private fun Context.openAppNotificationSettings() {
    val intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }.fold(onSuccess = {}, onFailure = {})
}

private fun Context.openAppDetailsSettings() {
    val intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .fold(onSuccess = {}, onFailure = {})
}

private fun Context.openInstallPermissionSettings() {
    val intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        }
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .fold(onSuccess = {}, onFailure = {})
}

@Composable
private fun CommunityStep(onNext: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sizeScale = minOf(maxHeight.value / 640f, maxWidth.value / 360f).coerceIn(0.58f, 1f)
        val textScale = (sizeScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
        val cardHeight = (maxHeight * 0.445f).coerceAtMost(340.dp)

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(24.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_community_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 40.sp * textScale,
                lineHeight = 44.sp * textScale,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_community_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp * textScale,
                lineHeight = 22.sp * textScale,
            )
            Spacer(Modifier.height(20.dp * sizeScale))
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(cardHeight)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    CommunityLinkRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_community_github_title),
                        description = stringResource(R.string.setup_community_github_desc),
                        icon = Icons.Rounded.Code,
                        compactScale = sizeScale,
                        onClick = {
                            runCatching { uriHandler.openUri(GITHUB_URL) }
                                .fold(onSuccess = {}, onFailure = {})
                        },
                    )
                    RowDivider()
                    CommunityLinkRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_community_issues_title),
                        description = stringResource(R.string.setup_community_issues_desc),
                        icon = Icons.Rounded.BugReport,
                        compactScale = sizeScale,
                        onClick = {
                            runCatching { uriHandler.openUri(ISSUES_URL) }
                                .fold(onSuccess = {}, onFailure = {})
                        },
                    )
                    RowDivider()
                    CommunityLinkRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_community_releases_title),
                        description = stringResource(R.string.setup_community_releases_desc),
                        icon = Icons.Rounded.CloudDownload,
                        compactScale = sizeScale,
                        onClick = {
                            runCatching { uriHandler.openUri(RELEASES_URL) }
                                .fold(onSuccess = {}, onFailure = {})
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            SetupActionButton(text = stringResource(R.string.setup_btn_continue), onClick = onNext)
            Spacer(Modifier.height(24.dp * sizeScale))
        }
    }
}

@Composable
private fun CommunityLinkRow(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    compactScale: Float,
    onClick: () -> Unit,
) {
    val textScale = (compactScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = (14.dp * compactScale).coerceAtLeast(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size((28.dp * textScale).coerceAtLeast(22.dp)),
        )
        Spacer(Modifier.width((18.dp * compactScale).coerceAtLeast(12.dp)))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp * textScale,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(3.dp * compactScale))
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp * textScale,
                lineHeight = 18.sp * textScale,
            )
        }
        Spacer(Modifier.width((10.dp * compactScale).coerceAtLeast(8.dp)))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = stringResource(R.string.setup_open_link),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size((24.dp * textScale).coerceAtLeast(20.dp)),
        )
    }
}

@Composable
private fun DoneStep(onFinish: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sizeScale = minOf(maxHeight.value / 700f, maxWidth.value / 360f).coerceIn(0.58f, 1f)
        val textScale = (sizeScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
        val showFeatureDescriptions = maxHeight >= 520.dp && maxWidth >= 340.dp
        val cardHeight = (maxHeight * 0.445f).coerceAtMost(340.dp)

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(16.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_all_set_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 40.sp * textScale,
                lineHeight = 46.sp * textScale,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp * sizeScale))
            Text(
                text = stringResource(R.string.setup_all_set_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp * textScale,
                lineHeight = 22.sp * textScale,
            )
            Spacer(Modifier.height(20.dp * sizeScale))
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(cardHeight)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    FeatureRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_feature_streaming_title),
                        description = stringResource(R.string.setup_feature_streaming_desc),
                        icon = Icons.Rounded.MusicNote,
                        compactScale = sizeScale,
                        showDescription = showFeatureDescriptions,
                    )
                    RowDivider()
                    FeatureRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_feature_library_title),
                        description = stringResource(R.string.setup_feature_library_desc),
                        icon = Icons.Rounded.LibraryMusic,
                        compactScale = sizeScale,
                        showDescription = showFeatureDescriptions,
                    )
                    RowDivider()
                    FeatureRow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.setup_feature_offline_title),
                        description = stringResource(R.string.setup_feature_offline_desc),
                        icon = Icons.Rounded.CloudDownload,
                        compactScale = sizeScale,
                        showDescription = showFeatureDescriptions,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            SetupActionButton(
                text = stringResource(R.string.setup_btn_start_listening),
                onClick = onFinish,
            )
            Spacer(Modifier.height(24.dp * sizeScale))
        }
    }
}

@Composable
private fun FeatureRow(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    compactScale: Float,
    showDescription: Boolean,
) {
    val textScale = (compactScale / LocalDensity.current.fontScale).coerceIn(0.68f, 1f)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = (14.dp * compactScale).coerceAtLeast(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size((26.dp * textScale).coerceAtLeast(22.dp)),
        )
        Spacer(Modifier.width((14.dp * compactScale).coerceAtLeast(10.dp)))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp * textScale,
                fontWeight = FontWeight.SemiBold,
            )
            if (showDescription) {
                Spacer(Modifier.height(3.dp * compactScale))
                Text(
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp * textScale,
                    lineHeight = 18.sp * textScale,
                )
            }
        }
    }
}

@Composable
private fun SetupActionButton(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(96.dp),
        shape = CircleShape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ),
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(start = 32.dp, end = 16.dp),
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier.size(64.dp).clip(CookieShape).background(colors.onPrimaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = colors.primaryContainer,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

private val CookieShape: Shape = GenericShape { size, _ ->
    val count = 18
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val outerRadius = minOf(size.width, size.height) / 2f
    val innerRadius = outerRadius * 0.84f
    val vertices =
        (0 until count).map { index ->
            val angle = -Math.PI.toFloat() / 2f + index * Math.PI.toFloat() / 9f
            val radius = if (index % 2 == 0) outerRadius else innerRadius
            androidx.compose.ui.geometry.Offset(
                x = centerX + kotlin.math.cos(angle) * radius,
                y = centerY + kotlin.math.sin(angle) * radius,
            )
        }
    val smooth = 0.22f
    fun toward(from: androidx.compose.ui.geometry.Offset, to: androidx.compose.ui.geometry.Offset) =
        androidx.compose.ui.geometry.Offset(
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
