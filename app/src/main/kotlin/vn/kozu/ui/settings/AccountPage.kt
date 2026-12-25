@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package vn.kozu.ui.settings

import androidx.compose.material.icons.rounded.Edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.remember
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import vn.kozu.ui.components.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import vn.kozu.R
import vn.kozu.data.remote.osu.OsuAuth
import vn.kozu.domain.model.OsuProfile
import vn.kozu.ui.components.GlassAlertDialog
import vn.kozu.ui.components.InlineLoading
import vn.kozu.ui.components.glassCard
import vn.kozu.ui.components.glassContainerColor
import vn.kozu.ui.components.glassSurface
import vn.kozu.ui.components.popupContainerColor
import vn.kozu.ui.components.rememberSyncedTextFieldState
import vn.kozu.ui.components.transformTextInput
import vn.kozu.util.AppStrings

@Composable
fun AccountPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val loggedIn by viewModel.loggedIn.collectAsStateWithLifecycle()
    val loading by viewModel.profileLoading.collectAsStateWithLifecycle()
    val verify by viewModel.verify.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var showCredentialsDialog by rememberSaveable { mutableStateOf(false) }
    var continueLoginAfterVerify by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(verify, continueLoginAfterVerify) {
        if (continueLoginAfterVerify) {
            when (verify) {
                VerifyState.Success -> {
                    continueLoginAfterVerify = false
                    showCredentialsDialog = false
                    viewModel.login { url -> uriHandler.openUri(url) }
                }

                is VerifyState.Failure -> {
                    continueLoginAfterVerify = false
                    showCredentialsDialog = true
                }

                else -> {}
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        if (viewModel.loginIncomplete.value) {
            viewModel.consumeIncompleteLogin()
            showCredentialsDialog = true
        }
        onPauseOrDispose {}
    }
    val loginIncomplete by viewModel.loginIncomplete.collectAsStateWithLifecycle()
    var leftForBrowser by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftForBrowser = true }
    LaunchedEffect(loginIncomplete) {
        if (loginIncomplete && leftForBrowser) {
            delay(500)
            if (viewModel.loginIncomplete.value) {
                viewModel.consumeIncompleteLogin()
                showCredentialsDialog = true
            }
        }
    }

    val editAppLabel = stringResource(R.string.edit_oauth_app)
    val editAppDesc = stringResource(R.string.edit_oauth_app_desc)
    val signOutLabel = stringResource(R.string.sign_out)
    val signedInLabel = stringResource(R.string.signed_in)
    val profileLoadingDesc =
        stringResource(R.string.osu_profile_loading)
    val signInLabel = stringResource(R.string.sign_in_with_osu)
    val signInAction =
        if (verify == VerifyState.Checking) {
            stringResource(R.string.checking_oauth_application)
        } else {
            stringResource(R.string.sign_in_with_osu)
        }
    val connectDesc = stringResource(R.string.connect_osu_profile)
    val credentialsNote =
        stringResource(R.string.oauth_application_details)
    val startLogin: () -> Unit = {
        if (verify != VerifyState.Checking) {
            continueLoginAfterVerify = true
            if (settings.hasCredentials) {
                viewModel.saveAndVerify(settings.osuClientId, settings.osuClientSecret)
            } else {
                showCredentialsDialog = true
            }
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.account),
        onBack = onBack,
        onRefresh = {
            viewModel.refreshProfile()
            delay(150)
            val _ = viewModel.profileLoading.first { !it }
        },
    ) {
        val current = profile
        if (loggedIn && current != null) {
            Box(Modifier.padding(horizontal = 14.dp)) { ProfileHeader(current) }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.padding(horizontal = 14.dp)) { ProfileStats(current) }
            Spacer(Modifier.height(16.dp))
            SettingsSection(title = null) {
                entry(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    title = signOutLabel,
                    onClick = { viewModel.logout() },
                )
            }
        } else if (loggedIn) {
            SettingsSection(title = null) {
                entry(
                    icon = Icons.Rounded.AccountCircle,
                    title = signedInLabel,
                    description = profileLoadingDesc,
                    content =
                        if (loading) {
                            {
                                Spacer(Modifier.height(10.dp))
                                InlineLoading()
                            }
                        } else {
                            null
                        },
                )
                entry(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    title = signOutLabel,
                    onClick = { viewModel.logout() },
                )
            }
        } else {
            SettingsSection(title = null) {
                entry(
                    icon = Icons.AutoMirrored.Rounded.Login,
                    title = signInLabel,
                    description = connectDesc,
                    onClick = startLogin,
                    pill = signInAction,
                    pillEnabled = verify != VerifyState.Checking,
                    content =
                        if (!settings.hasCredentials) {
                            {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = credentialsNote,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            null
                        },
                )
                if (settings.hasCredentials) {
                    entry(
                        icon = Icons.Rounded.Edit,
                        title = editAppLabel,
                        description = editAppDesc,
                        onClick = { showCredentialsDialog = true },
                    )
                }
            }
        }
    }

    if (showCredentialsDialog) {
        OAuthCredentialsDialog(
            initialClientId = settings.osuClientId,
            initialClientSecret = settings.osuClientSecret,
            hasCredentials = settings.hasCredentials,
            verify = verify,
            onDismiss = {
                showCredentialsDialog = false
                continueLoginAfterVerify = false
            },
            onSave = { clientId, clientSecret ->
                continueLoginAfterVerify = true
                viewModel.saveAndVerify(clientId, clientSecret)
            },
            onClear = viewModel::clearCredentials,
            onOpenOsuSettings = {
                uriHandler.openUri("https://osu.ppy.sh/home/account/edit#oauth")
            },
        )
    }
}

@Composable
private fun OAuthCredentialsDialog(
    initialClientId: String,
    initialClientSecret: String,
    hasCredentials: Boolean,
    verify: VerifyState,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onClear: () -> Unit,
    onOpenOsuSettings: () -> Unit,
) {
    val context = LocalContext.current
    var clientId by rememberSaveable { mutableStateOf(initialClientId) }
    var clientSecret by rememberSaveable { mutableStateOf(initialClientSecret) }
    val clientIdState = rememberSyncedTextFieldState(clientId) { clientId = it }
    val clientSecretState = rememberSyncedTextFieldState(clientSecret) { clientSecret = it }
    val canSave =
        clientId.isNotBlank() && clientSecret.isNotBlank() && verify != VerifyState.Checking

    GlassAlertDialog(
        containerColor = popupContainerColor(),
        onDismissRequest = onDismiss,
        imeAnchorTop = true,
        title = { Text(text = stringResource(R.string.connect_your_osu_account)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.enter_client_id,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenOsuSettings) {
                    Text(text = stringResource(R.string.open_osu_oauth_settings))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.callback_url),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = OsuAuth.REDIRECT_URI,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    IconButton(
                        onClick = {
                            val manager =
                                context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as ClipboardManager
                            manager.setPrimaryClip(
                                ClipData.newPlainText("callback", OsuAuth.REDIRECT_URI),
                            )
                        },
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.copy_callback_url),
                        )
                    }
                }
                OutlinedTextField(
                    state = clientIdState,
                    inputTransformation = transformTextInput { it.filter(Char::isDigit).take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = RoundedCornerShape(20.dp),
                    label = { Text(text = stringResource(R.string.client_id)) },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                )
                OutlinedSecureTextField(
                    state = clientSecretState,
                    inputTransformation = transformTextInput { it.trim() },
                    modifier = Modifier.fillMaxWidth(),
                    textObfuscationMode = TextObfuscationMode.Hidden,
                    shape = RoundedCornerShape(20.dp),
                    label = { Text(text = stringResource(R.string.client_secret)) },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    onKeyboardAction = { if (canSave) onSave(clientId, clientSecret) },
                )
                when (val current = verify) {
                    VerifyState.Checking -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            InlineLoading()
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.checking),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    VerifyState.Success -> {
                        Text(
                            text = stringResource(R.string.oauth_application_verified),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    is VerifyState.Failure -> {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    VerifyState.Idle -> {}
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(clientId, clientSecret) }, enabled = canSave) {
                Text(
                    text =
                        if (verify == VerifyState.Checking) AppStrings.get(R.string.checking_2)
                        else AppStrings.get(R.string.save_continue),
                )
            }
        },
        dismissButton = {
            Row {
                if (hasCredentials) {
                    TextButton(
                        onClick = {
                            onClear()
                            onDismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.remove))
                    }
                }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun ProfileHeader(profile: OsuProfile) {
    Surface(
        modifier = Modifier.fillMaxWidth().glassCard(RoundedCornerShape(36.dp)),
        shape = RoundedCornerShape(36.dp),
        color = glassContainerColor(MaterialTheme.colorScheme.surfaceContainer),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(150.dp)) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(150.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                ),
                            ),
                        ),
                )
                if (profile.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = profile.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp),
                    )
                }
                Box(
                    Modifier.fillMaxWidth()
                        .height(150.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)),
                            ),
                        ),
                )
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = profile.username,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier.align(Alignment.BottomStart)
                            .offset(x = 20.dp, y = 36.dp)
                            .size(88.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                            .padding(4.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHighest,
                                CircleShape,
                            )
                            .clip(CircleShape),
                )
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 46.dp, bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.username,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile.flag.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text(text = profile.flag, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileChip(profile.mode.replaceFirstChar { it.uppercase() })
                    if (profile.countryName.isNotBlank()) ProfileChip(profile.countryName)
                    if (profile.isSupporter) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.supporter),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                if (profile.joinDate.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text =
                            stringResource(
                                R.string.joined_followers,
                                profile.joinDate,
                                formatInt(profile.followers),
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ProfileStats(profile: OsuProfile) {
    val rank = if (profile.globalRank > 0) "#${formatInt(profile.globalRank)}" else "—"
    val countryRank = if (profile.countryRank > 0) "#${formatInt(profile.countryRank)}" else "—"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                AppStrings.get(R.string.global_rank),
                rank,
                Modifier.weight(1f),
                highlight = true,
            )
            StatTile(AppStrings.get(R.string.country_rank), countryRank, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                AppStrings.get(R.string.performance),
                "${formatInt(profile.pp.toLong())} pp",
                Modifier.weight(1f),
            )
            StatTile(
                AppStrings.get(R.string.accuracy),
                "%.2f%%".format(profile.accuracy),
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                AppStrings.get(R.string.play_count_2),
                formatInt(profile.playCount),
                Modifier.weight(1f),
            )
            StatTile(
                AppStrings.get(R.string.play_time),
                formatDurationLong(profile.playTimeSeconds),
                Modifier.weight(1f),
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth().glassCard(RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = glassContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.level, profile.level.toInt()),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.ranked_score,
                                formatCompact(profile.rankedScore),
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = {
                        (profile.level - profile.level.toInt()).toFloat().coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            GradeTile(
                "SS",
                (profile.gradeSS - profile.gradeSSH).coerceAtLeast(0),
                Color(0xFFFFC247),
                Modifier.weight(1f),
            )
            GradeTile("SSH", profile.gradeSSH, Color(0xFFE83E9B), Modifier.weight(1f))
            GradeTile(
                "S",
                (profile.gradeS - profile.gradeSH).coerceAtLeast(0),
                Color(0xFF20B8D7),
                Modifier.weight(1f),
            )
            GradeTile("SH", profile.gradeSH, Color(0xFFFF9852), Modifier.weight(1f))
            GradeTile("A", profile.gradeA, Color(0xFF83C94E), Modifier.weight(1f))
        }
    }
}

@Composable
private fun GradeTile(label: String, count: Int, color: Color, modifier: Modifier) {
    androidx.compose.material3.Surface(
        modifier = modifier.glassSurface(RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = color.copy(alpha = 0.22f),
    ) {
        Column(
            Modifier.padding(vertical = 9.dp, horizontal = 1.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
            )
            Text(text = formatInt(count), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
