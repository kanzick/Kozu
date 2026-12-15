@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package vn.kozu.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import vn.kozu.R
import vn.kozu.data.update.RecentCommit
import vn.kozu.data.update.RecentCommitsResult
import vn.kozu.data.update.UpdateChecker
import vn.kozu.data.update.UpdateInstaller
import vn.kozu.data.update.UpdateNotifier
import vn.kozu.data.update.UpdateResult
import vn.kozu.domain.model.UpdateChannel
import vn.kozu.ui.components.GlassModalBottomSheet
import vn.kozu.ui.components.KozuInlineLoading
import vn.kozu.ui.components.LocalPerformanceMode
import vn.kozu.ui.components.SheetHandle
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassContentColor
import vn.kozu.ui.components.sheetContentMaxHeight
import vn.kozu.ui.theme.KozuMotion
import vn.kozu.ui.theme.MorphShape
import vn.kozu.util.AppStrings

private enum class UpdateStatus {
    UNCHECKED,
    CURRENT,
    AVAILABLE,
}

@Composable
fun UpdatesPage(viewModel: SettingsViewModel, onOpenChangelog: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = viewModel.appContainer
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val known by container.updates.available.collectAsStateWithLifecycle()
    val version = remember { UpdateChecker.installedVersion(context) }
    val channel = settings.updateChannel
    val reveal = rememberHubRevealState()

    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<UpdateResult.Available?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadBytes by remember { mutableLongStateOf(0L) }
    var downloadTotal by remember { mutableLongStateOf(-1L) }
    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var channelSheet by remember { mutableStateOf(false) }
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.save { setUpdateNotifications(true) }
        }
    var commitsExpanded by rememberSaveable { mutableStateOf(true) }
    var commitPage by rememberSaveable { mutableIntStateOf(1) }
    var commits by remember {
        mutableStateOf(RecentCommitsResult(UpdateChecker.DEFAULT_BRANCH, emptyList()))
    }
    var loadingCommits by remember { mutableStateOf(true) }

    val permissionMessage = stringResource(R.string.update_install_permission)
    val readyMessage = stringResource(R.string.update_download_ready)
    val failedMessage = stringResource(R.string.update_download_failed)
    val notChecked = stringResource(R.string.not_checked)

    val status =
        when {
            known != null -> UpdateStatus.AVAILABLE
            settings.lastUpdateCheckAt > 0L -> UpdateStatus.CURRENT
            else -> UpdateStatus.UNCHECKED
        }
    val checkedLabel =
        settings.lastUpdateCheckAt.takeIf { it > 0L }?.let(::formatDateTime) ?: notChecked

    LaunchedEffect(commitPage) {
        loadingCommits = true
        commits = container.updates.recentCommits(channel, commitPage)
        if (commits.page != commitPage) commitPage = commits.page
        loadingCommits = false
    }

    fun launchInstaller(apk: File) {
        try {
            when (UpdateInstaller.install(context, apk)) {
                UpdateInstaller.Result.PERMISSION_REQUIRED -> {
                    downloadStatus = permissionMessage
                }

                UpdateInstaller.Result.INSTALLER_OPENED -> {
                    downloadStatus = readyMessage
                    available = null
                }
            }
        } catch (error: Exception) {
            downloadStatus = error.message?.takeIf(String::isNotBlank) ?: failedMessage
        }
    }

    fun downloadAndInstall(update: UpdateResult.Available) {
        val existingApk = downloadedApk?.takeIf { it.isFile }
        if (existingApk != null) {
            launchInstaller(existingApk)
            return
        }
        val downloadUrl = update.downloadUrl ?: return
        if (downloading) return

        scope.launch {
            downloading = true
            downloadStatus = null
            downloadProgress = null
            downloadBytes = 0L
            downloadTotal = -1L
            try {
                val destination = File(context.cacheDir, "updates/kozu-update.apk")
                val file =
                    container.updates.downloadApk(downloadUrl, destination) { downloaded, total ->
                        scope.launch {
                            downloadBytes = downloaded
                            downloadTotal = total
                            downloadProgress =
                                total
                                    .takeIf { it > 0L }
                                    ?.let { (downloaded.toFloat() / it).coerceIn(0f, 1f) }
                        }
                    }
                downloadedApk = file
                launchInstaller(file)
            } catch (error: Exception) {
                downloadStatus = error.message?.takeIf(String::isNotBlank) ?: failedMessage
            } finally {
                downloading = false
            }
        }
    }

    suspend fun runUpdateCheck(target: UpdateChannel, silent: Boolean) {
        if (checking) return
        checking = true
        if (!silent) message = null
        try {
            when (val result = container.updates.check(target)) {
                is UpdateResult.Available -> {
                    downloadStatus = null
                    downloadedApk = null
                    message = null
                    if (!silent) available = result
                    viewModel.save { setLastUpdateCheck(System.currentTimeMillis()) }
                }

                is UpdateResult.UpToDate -> {
                    if (!silent)
                        message = context.getString(R.string.up_to_date_version, result.version)
                    viewModel.save { setLastUpdateCheck(System.currentTimeMillis()) }
                }

                is UpdateResult.Failed -> {
                    if (!silent) message = result.message
                }
            }
        } finally {
            checking = false
        }
    }

    LaunchedEffect(channel) { if (settings.autoUpdateCheck) runUpdateCheck(channel, silent = true) }

    val autoLabel = stringResource(R.string.automatic_checks)
    val autoHint = stringResource(R.string.once_a_day_on_launch)
    val prefsTitle = stringResource(R.string.hub_update_preferences)
    val historyCount = stringResource(R.string.recent_commits_count, commits.commits.size)
    val loadingLabel = stringResource(R.string.loading_history)
    val emptyLabel = stringResource(R.string.no_commits_found)
    val arrowRotation by
        animateFloatAsState(
            targetValue = if (commitsExpanded) 180f else 0f,
            animationSpec = tween(220),
            label = "recentCommitsArrow",
        )

    HubScaffold(
        title = stringResource(R.string.updates),
        large = true,
        onBack = onBack,
        onRefresh = { runUpdateCheck(channel, silent = false) },
    ) {
        item(key = "hero") {
            UpdateHero(
                status = status,
                currentVersion = version,
                latestVersion = known?.version,
                checkedLabel = checkedLabel,
                checking = checking,
                message = message,
                channel = channel,
                onPrimary = {
                    val ready = known
                    if (status == UpdateStatus.AVAILABLE && ready != null) {
                        available = ready
                    } else {
                        scope.launch { runUpdateCheck(channel, silent = false) }
                    }
                },
                onChannelClick = { channelSheet = true },
                onChangelog = onOpenChangelog,
                modifier = Modifier.hubReveal(reveal, "hero", 0),
            )
        }
        item(key = "prefs_header") {
            HubSectionHeader(
                title = prefsTitle,
                modifier = Modifier.hubReveal(reveal, "prefs_header", 1),
            )
        }
        item(key = "pref_auto") {
            SettingRow(
                title = autoLabel,
                subtitle = autoHint,
                icon = Icons.Rounded.Sync,
                checked = settings.autoUpdateCheck,
                index = 0,
                count = 2,
                setting = Setting.AUTO_UPDATE_CHECK,
                onClick = { viewModel.save { setAutoUpdateCheck(!settings.autoUpdateCheck) } },
                modifier = Modifier.hubReveal(reveal, "pref_auto", 2),
            )
        }
        item(key = "pref_notify") {
            SettingRow(
                title = stringResource(R.string.update_notifications),
                subtitle = stringResource(R.string.update_notifications_desc),
                icon = Icons.Rounded.Notifications,
                checked = settings.updateNotifications,
                index = 1,
                count = 2,
                onClick = {
                    val value = !settings.updateNotifications
                    if (value && !UpdateNotifier.canNotify(context)) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.save { setUpdateNotifications(value) }
                    }
                },
                modifier = Modifier.hubReveal(reveal, "pref_notify", 3),
            )
        }
        item(key = "early_access") {
            EarlyAccessCard(
                joined = channel == UpdateChannel.DEV,
                onToggle = {
                    message = null
                    viewModel.save {
                        setUpdateChannel(
                            if (channel == UpdateChannel.DEV) UpdateChannel.STABLE
                            else UpdateChannel.DEV,
                        )
                    }
                },
                modifier = Modifier.padding(top = 16.dp).hubReveal(reveal, "early_access", 4),
            )
        }
        item(key = "history_header") {
            CommitHistoryHeader(
                branch = commits.branch,
                count = historyCount,
                expanded = commitsExpanded,
                rotation = arrowRotation,
                onToggle = { commitsExpanded = !commitsExpanded },
                modifier =
                    Modifier.padding(top = 22.dp, bottom = 10.dp)
                        .hubReveal(reveal, "history_header", 5),
            )
        }
        if (commitsExpanded) {
            if (loadingCommits) {
                item(key = "history_loading") { SettingsNote(groupShape(0, 1), loadingLabel) }
            } else {
                commits.note?.let { note ->
                    item(key = "history_note") { SettingsNote(groupShape(0, 1), note) }
                }
                if (commits.commits.isEmpty()) {
                    item(key = "history_empty") { SettingsNote(groupShape(0, 1), emptyLabel) }
                } else {
                    val groups = commits.commits.groupBy { it.date.take(10) }.toList()
                    items(
                        groups,
                        key = { entry -> "day_${entry.first}_${entry.second.first().sha}" },
                    ) { entry ->
                        CommitDayCard(
                            day = entry.first,
                            commits = entry.second,
                            onOpen = { url -> context.openLink(url) },
                        )
                    }
                    if (commits.totalPages > 1) {
                        item(key = "history_pages") {
                            Column {
                                Spacer(Modifier.height(8.dp))
                                CommitPagination(
                                    shape = groupShape(0, 1),
                                    currentPage = commits.page,
                                    totalPages = commits.totalPages,
                                    enabled = !loadingCommits,
                                    onSelect = { page ->
                                        if (page != commits.page) commitPage = page
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (channelSheet) {
        OptionSheet(
            title = stringResource(R.string.hub_update_channel),
            options = UpdateChannel.entries,
            selected = channel,
            label = { it.label },
            onSelect = { target ->
                if (target != channel) {
                    message = null
                    viewModel.save { setUpdateChannel(target) }
                }
            },
            onDismiss = { channelSheet = false },
        )
    }

    available?.let { update ->
        UpdateAvailableSheet(
            update = update,
            downloading = downloading,
            progress = downloadProgress,
            downloadedBytes = downloadBytes,
            downloadTotal = downloadTotal,
            status =
                downloadStatus
                    ?: if (update.downloadUrl == null)
                        stringResource(R.string.update_apk_unavailable)
                    else null,
            alreadyDownloaded = downloadedApk?.isFile == true,
            onDismiss = { if (!downloading) available = null },
            onConfirm = { downloadAndInstall(update) },
        )
    }
}

@Composable
private fun UpdateHero(
    status: UpdateStatus,
    currentVersion: String,
    latestVersion: String?,
    checkedLabel: String,
    checking: Boolean,
    message: String?,
    channel: UpdateChannel,
    onPrimary: () -> Unit,
    onChannelClick: () -> Unit,
    onChangelog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val available = status == UpdateStatus.AVAILABLE
    val bring = remember { BringIntoViewRequester() }
    val flash = rememberHubFlash(Setting.CHECK_UPDATES, bring)
    val containerColor by
        animateColorAsState(
            targetValue = if (available) colors.primaryContainer else colors.surfaceContainerLow,
            animationSpec = KozuMotion.effects(),
            label = "updateHeroContainer",
        )
    val contentColor by
        animateColorAsState(
            targetValue = if (available) colors.onPrimaryContainer else colors.onSurface,
            animationSpec = KozuMotion.effects(),
            label = "updateHeroContent",
        )
    val supportingColor by
        animateColorAsState(
            targetValue = if (available) colors.onPrimaryContainer else colors.onSurfaceVariant,
            animationSpec = KozuMotion.effects(),
            label = "updateHeroSupporting",
        )

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bring)
                .glassCard(RoundedCornerShape(32.dp)),
        shape = RoundedCornerShape(32.dp),
        color = glassContainerColor(lerp(containerColor, colors.tertiaryContainer, flash)),
        contentColor = glassContentColor(contentColor),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            UpdateStatusBadge(status = status)
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 3 })
                },
                modifier = Modifier.fillMaxWidth(),
                label = "updateHeroStatus",
            ) { target ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text =
                            stringResource(
                                when (target) {
                                    UpdateStatus.UNCHECKED -> R.string.hub_update_unchecked_title
                                    UpdateStatus.CURRENT -> R.string.hub_update_current_title
                                    UpdateStatus.AVAILABLE -> R.string.update_available_title
                                },
                            ),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text =
                            stringResource(
                                when (target) {
                                    UpdateStatus.UNCHECKED -> R.string.hub_update_unchecked_desc
                                    UpdateStatus.CURRENT -> R.string.hub_update_current_desc
                                    UpdateStatus.AVAILABLE -> R.string.hub_update_available_desc
                                },
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = supportingColor,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UpdateVersionTile(
                    label = stringResource(R.string.hub_update_installed),
                    version = currentVersion,
                    emphasized = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = supportingColor,
                    modifier = Modifier.size(22.dp),
                )
                UpdateVersionTile(
                    label = stringResource(R.string.hub_update_latest),
                    version = latestVersion ?: stringResource(R.string.hub_update_unknown),
                    emphasized = available,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }

            Button(
                onClick = onPrimary,
                enabled = !checking,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors =
                    if (available) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        )
                    },
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                } else {
                    Icon(
                        imageVector = if (available) Icons.Rounded.Download else Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text =
                            stringResource(
                                if (available) R.string.hub_update_get
                                else R.string.hub_update_check,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FilledTonalButton(
                onClick = onChangelog,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Newspaper,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.view_changelog))
            }

            if (!message.isNullOrBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (available) colors.onPrimaryContainer else colors.primary,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.hub_update_channel),
                    style = MaterialTheme.typography.labelMedium,
                    color = supportingColor,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = onChannelClick,
                        shape = CircleShape,
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = channel.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = channel.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = supportingColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text =
                        stringResource(
                            R.string.update_version_checked,
                            currentVersion,
                            checkedLabel,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = supportingColor,
                )
            }
        }
    }
}

@Composable
private fun UpdateStatusBadge(status: UpdateStatus) {
    val colors = MaterialTheme.colorScheme
    val performance = LocalPerformanceMode.current
    val available = status == UpdateStatus.AVAILABLE
    val morph = remember { Morph(HubGlyphs.Appearance, HubGlyphs.Burst) }
    val morphProgress by
        animateFloatAsState(
            targetValue = if (available) 1f else 0f,
            animationSpec = KozuMotion.spatial(),
            label = "updateBadgeMorph",
        )
    val badgeColor by
        animateColorAsState(
            targetValue =
                when (status) {
                    UpdateStatus.AVAILABLE -> colors.primary
                    UpdateStatus.CURRENT -> colors.secondaryContainer
                    UpdateStatus.UNCHECKED -> colors.tertiaryContainer
                },
            animationSpec = KozuMotion.effects(),
            label = "updateBadgeColor",
        )
    val iconColor by
        animateColorAsState(
            targetValue =
                when (status) {
                    UpdateStatus.AVAILABLE -> colors.onPrimary
                    UpdateStatus.CURRENT -> colors.onSecondaryContainer
                    UpdateStatus.UNCHECKED -> colors.onTertiaryContainer
                },
            animationSpec = KozuMotion.effects(),
            label = "updateBadgeIcon",
        )
    val spin by
        rememberInfiniteTransition(label = "updateBadgeSpin")
            .animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec =
                    infiniteRepeatable(tween(durationMillis = 18_000, easing = LinearEasing)),
                label = "updateBadgeRotation",
            )

    Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier.matchParentSize()
                    .graphicsLayer { rotationZ = if (available && !performance) spin else 0f }
                    .background(badgeColor, MorphShape(morph, morphProgress)),
        )
        AnimatedContent(
            targetState = status,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.5f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.5f))
            },
            label = "updateBadgeContent",
        ) { target ->
            Icon(
                imageVector =
                    when (target) {
                        UpdateStatus.AVAILABLE -> Icons.Rounded.Download
                        UpdateStatus.CURRENT -> Icons.Rounded.Check
                        UpdateStatus.UNCHECKED -> Icons.Rounded.SystemUpdate
                    },
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun UpdateVersionTile(
    label: String,
    version: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val containerColor by
        animateColorAsState(
            targetValue = if (emphasized) colors.primary else colors.surfaceContainerLowest,
            animationSpec = KozuMotion.effects(),
            label = "updateTileContainer",
        )
    val contentColor by
        animateColorAsState(
            targetValue = if (emphasized) colors.onPrimary else colors.onSurface,
            animationSpec = KozuMotion.effects(),
            label = "updateTileContent",
        )
    val labelColor by
        animateColorAsState(
            targetValue = if (emphasized) colors.onPrimary else colors.onSurfaceVariant,
            animationSpec = KozuMotion.effects(),
            label = "updateTileLabel",
        )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = version,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateAvailableSheet(
    update: UpdateResult.Available,
    downloading: Boolean,
    progress: Float?,
    downloadedBytes: Long,
    downloadTotal: Long,
    status: String?,
    alreadyDownloaded: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val canDownload = update.downloadUrl != null
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        dragHandle = { SheetHandle() },
        sheetGesturesEnabled = !downloading,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.update_available_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        update.version,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (cleanReleaseNotes(update.notes).isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.update_release_notes),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .sheetContentMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                        ) {
                            ReleaseNotesMarkdown(cleanReleaseNotes(update.notes).take(4_000))
                        }
                    }
                }
            }
            TextButton(
                onClick = { context.openLink(update.url) },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.full_changelog))
            }

            if (downloading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (progress == null) {
                        KozuInlineLoading()
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val progressLabel =
                        progress?.let {
                            stringResource(R.string.update_download_progress, (it * 100).toInt())
                        } ?: stringResource(R.string.downloading)
                    Text(
                        progressLabel +
                            if (downloadTotal > 0L)
                                " · ${formatBytes(downloadedBytes)} / ${formatBytes(downloadTotal)}"
                            else " · ${formatBytes(downloadedBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!status.isNullOrBlank()) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, enabled = !downloading) {
                    Text(stringResource(R.string.later))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onConfirm, enabled = canDownload && !downloading) {
                    if (downloading) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector =
                                if (alreadyDownloaded) Icons.Rounded.SystemUpdate
                                else Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (alreadyDownloaded) R.string.install_update
                                else R.string.download_and_install,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EarlyAccessCard(joined: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            GlyphBadge(
                icon = Icons.Rounded.Science,
                glyph = HubGlyphs.Flower,
                container = colors.tertiary.copy(alpha = 0.18f),
                content = colors.onTertiaryContainer,
                size = 56.dp,
                iconSize = 26.dp,
            )
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.early_access_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.early_access_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(
                    onClick = onToggle,
                    colors =
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.tertiary.copy(alpha = 0.14f),
                            contentColor = colors.onTertiaryContainer,
                        ),
                ) {
                    Icon(
                        imageVector = if (joined) Icons.Rounded.Close else Icons.Rounded.Science,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(
                        stringResource(
                            if (joined) R.string.early_access_leave else R.string.early_access_join,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommitHistoryHeader(
    branch: String,
    count: String,
    expanded: Boolean,
    rotation: Float,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.commit_branch_label, branch),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.recent_commits),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = count,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Surface(
            onClick = onToggle,
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription =
                        stringResource(if (expanded) R.string.collapse else R.string.expand),
                    modifier = Modifier.rotate(rotation),
                )
            }
        }
    }
}

@Composable
private fun CommitDayCard(
    day: String,
    commits: List<RecentCommit>,
    onOpen: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Surface(shape = CircleShape, color = colors.surfaceContainerHighest) {
                Text(
                    text = dayLabel(day),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            commits.forEachIndexed { index, commit ->
                CommitTimelineRow(
                    commit = commit,
                    first = index == 0,
                    last = index == commits.lastIndex,
                    onClick = { onOpen(commit.url) },
                )
            }
        }
    }
}

@Composable
private fun CommitTimelineRow(
    commit: RecentCommit,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    val time =
        remember(commit.date) {
            runCatching {
                    java.time.Instant.parse(commit.date)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                }
                .getOrDefault("")
        }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .drawBehind {
                    val x = 26.dp.toPx()
                    val avatarTop = 10.dp.toPx()
                    val avatarBottom = avatarTop + 40.dp.toPx()
                    if (!first) {
                        drawLine(
                            line,
                            Offset(x, 0f),
                            Offset(x, avatarTop),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                    if (!last) {
                        drawLine(
                            line,
                            Offset(x, avatarBottom),
                            Offset(x, size.height),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
                .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (!commit.avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = commit.avatarUrl,
                contentDescription = stringResource(R.string.avatar_for, commit.author),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
        } else {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Code, contentDescription = null)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = commit.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceContainerHighest,
                ) {
                    Text(
                        text = commit.sha.take(7),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (time.isEmpty()) commit.author else "${commit.author} · $time",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun dayLabel(day: String): String = runCatching {
    val date = java.time.LocalDate.parse(day)
    val today = java.time.LocalDate.now()
    when (date) {
        today -> {
            AppStrings.get(R.string.today)
        }

        today.minusDays(1) -> {
            AppStrings.get(R.string.game_yesterday)
        }

        else -> {
            date.format(
                java.time.format.DateTimeFormatter.ofPattern(
                    "d MMM yyyy",
                    java.util.Locale.getDefault(),
                ),
            )
        }
    }
}
    .getOrDefault(day)

@Composable
private fun CommitPagination(
    shape: androidx.compose.ui.graphics.Shape,
    currentPage: Int,
    totalPages: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    SettingCard(setting = null, shape = shape, onClick = null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onSelect(currentPage - 1) },
                enabled = enabled && currentPage > 1,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.previous_page),
                )
            }
            Text(
                stringResource(R.string.page_of, currentPage, totalPages),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            IconButton(
                onClick = { onSelect(currentPage + 1) },
                enabled = enabled && currentPage < totalPages,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.next_page),
                )
            }
        }
    }
}

@Composable
private fun SettingsNote(shape: androidx.compose.ui.graphics.Shape, message: String) {
    SettingCard(setting = null, shape = shape, onClick = null) {
        Text(
            message,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
