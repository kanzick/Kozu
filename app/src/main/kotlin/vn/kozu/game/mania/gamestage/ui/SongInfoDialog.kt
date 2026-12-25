package vn.kozu.game.mania.gamestage.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.game.mania.gamestage.GameStageModule
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.NoteScroll
import vn.kozu.game.mania.gamestage.media.BackgroundLoader
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.playtype.Landscape3DPerspective
import vn.kozu.game.mania.gamestage.playtype.LandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.Portrait
import vn.kozu.game.mania.gamestage.settings.GameSettings
import vn.kozu.game.mania.previewstage.model.DifficultyRecord
import vn.kozu.game.mania.previewstage.model.ScoreRecord
import vn.kozu.game.mania.previewstage.model.ScoringRule
import vn.kozu.game.mania.previewstage.model.SongEntry
import vn.kozu.ui.components.SelectChip
import vn.kozu.ui.components.Slider
import vn.kozu.ui.components.Surface
import vn.kozu.util.AppLocaleManager
import vn.kozu.util.AppStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongInfoDialog(
    game: GameStageModule,
    song: SongEntry,
    difficulty: DifficultyRecord,
    settings: GameSettings,
    settingsError: String?,
    refreshKey: Int,
    mods: GameMods,
    onSettingsChange: (GameSettings) -> Unit,
    onSettingsCommit: (GameSettings) -> Unit,
    onPlay: (ManiaChart) -> Unit,
    onDismiss: () -> Unit,
) {
    var chart by remember(song.songId, difficulty.osuFile) { mutableStateOf<ManiaChart?>(null) }
    var chartError by remember(song.songId, difficulty.osuFile) { mutableStateOf<String?>(null) }
    var best by
        remember(song.songId, difficulty.osuFile, refreshKey) { mutableStateOf<ScoreRecord?>(null) }
    var bestLoaded by
        remember(song.songId, difficulty.osuFile, refreshKey) { mutableStateOf(false) }
    var bestError by
        remember(song.songId, difficulty.osuFile, refreshKey) { mutableStateOf<String?>(null) }
    var scoringRule by
        remember(song.songId, difficulty.osuFile) { mutableStateOf(ScoringRule.MANIA_MOBILE_V2) }
    var header by
        remember(song.songId, difficulty.osuFile) {
            mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        }
    var showLeaderboard by remember { mutableStateOf(false) }

    LaunchedEffect(song.songId, difficulty.osuFile) {
        try {
            chart = game.loadChart(song, difficulty)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            chartError = e.message ?: e.javaClass.simpleName
        }
    }
    LaunchedEffect(song.songId, difficulty.osuFile) {
        header =
            withContext(Dispatchers.IO) {
                difficulty.backgroundFile(song.folder)?.let {
                    runCatching { BackgroundLoader.load(it, 720, 405) }.getOrNull()
                }
            }
    }
    LaunchedEffect(song.songId, difficulty.osuFile, refreshKey, settings.playerName, scoringRule, mods.storageKey) {
        bestLoaded = false
        best = null
        try {
            best =
                game.bestScore(
                    song,
                    difficulty,
                    scoringRule,
                    if (scoringRule == ScoringRule.REBUILD || scoringRule == ScoringRule.MANIA_MOBILE_V2) mods else GameMods(),
                )
            bestError = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            bestError = e.message ?: AppStrings.get(R.string.not_load_personal)
        }
        bestLoaded = true
    }

    Dialog(
        onDismissRequest = {
            onSettingsCommit(settings)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f).imePadding(),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(170.dp).background(Color(0xFF202020))) {
                        header?.let {
                            Image(
                                it,
                                null,
                                Modifier.matchParentSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Box(Modifier.matchParentSize().background(Color(0x99000000)))
                        IconButton(
                            onClick = {
                                onSettingsCommit(settings)
                                onDismiss()
                            },
                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = AppStrings.get(R.string.back),
                                tint = Color.White,
                            )
                        }
                        Text(
                            stringResource(R.string.player_name_label, settings.playerName),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier.align(Alignment.TopCenter)
                                    .padding(top = 14.dp, start = 56.dp, end = 56.dp),
                        )
                        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                            Text(
                                difficulty.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                difficulty.artist,
                                color = Color(0xFFE0E0E0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(
                                    R.string.difficulty_mapper_label,
                                    difficulty.version,
                                    difficulty.creator,
                                ),
                                color = Color(0xFFBDBDBD),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        val c = chart
                        val keys = c?.keys ?: difficulty.circleSize.toInt()
                        val stats = buildString {
                            append(
                                "${keys}K  ·  OD ${fmt1(difficulty.overallDifficulty)}  ·  HP ${fmt1(difficulty.hpDrainRate)}",
                            )
                            if (c != null) {
                                append(
                                    "  ·  ${c.bpm.roundToInt()} BPM  ·  ${c.totalNotes} notes (${c.holdCount} holds)  ·  ${formatTime(c.lastEventTimeMs)}",
                                )
                            }
                        }
                        Text(stats, style = MaterialTheme.typography.bodyMedium)
                        chartError?.let {
                            Text(
                                stringResource(R.string.could_not_read_chart, it),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScoringRule.entries.forEach { rule ->
                                SelectChip(
                                    label = when (rule) {
                                        ScoringRule.LEGACY -> stringResource(R.string.game_score_legacy)
                                        ScoringRule.LAZER -> stringResource(R.string.game_score_lazer)
                                        ScoringRule.REBUILD -> stringResource(R.string.game_score_rebuild)
                                        ScoringRule.MANIA_MOBILE_V2 -> "Mania mobile v2"
                                    },
                                    selected = scoringRule == rule,
                                    onClick = { scoringRule = rule },
                                )
                            }
                        }
                        val b = best
                        val currentBestError = bestError
                        Text(
                            when {
                                !bestLoaded -> stringResource(R.string.personal_best_loading)
                                currentBestError != null ->
                                    stringResource(
                                        R.string.personal_best_unavailable,
                                        currentBestError,
                                    )
                                b == null -> stringResource(R.string.personal_best_not_played)
                                else ->
                                    stringResource(
                                        R.string.personal_best_summary,
                                        b.score,
                                        b.accuracy,
                                        b.rank,
                                    )
                            },
                            fontWeight = FontWeight.SemiBold,
                            color =
                                b?.let { PlayColors.rank(it.rank) }
                                    ?: MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { showLeaderboard = true }) {
                            Text(stringResource(R.string.leaderboard))
                        }

                        Spacer(Modifier.height(16.dp))

                        SettingsPanel(settings, onSettingsChange, onSettingsCommit)
                        settingsError?.let {
                            Text(
                                stringResource(R.string.game_settings_error, it),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        chart?.let {
                            onSettingsCommit(settings)
                            onPlay(it)
                        }
                    },
                    enabled = chart != null,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                ) {
                    Text(
                        if (chart == null && chartError == null)
                            stringResource(R.string.loading_chart)
                        else stringResource(R.string.play),
                    )
                }
            }
        }
    }

    if (showLeaderboard) {
        LeaderboardDialog(
            game,
            song,
            difficulty,
            scoringRule,
            if (scoringRule == ScoringRule.REBUILD || scoringRule == ScoringRule.MANIA_MOBILE_V2) mods else GameMods(),
            onDismiss = { showLeaderboard = false },
        )
    }
}

@Composable
private fun SettingsPanel(
    s: GameSettings,
    onChange: (GameSettings) -> Unit,
    onCommit: (GameSettings) -> Unit,
) {
    Text(
        stringResource(R.string.game_settings),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )

    Text(
        stringResource(R.string.playfield_layout),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PlayTypeOption(
            selected = s.playType == Portrait,
            label = AppStrings.get(R.string.portrait),
        ) {
            val updated = s.copy(playType = Portrait)
            onChange(updated)
            onCommit(updated)
        }
        PlayTypeOption(
            selected = s.playType == LandscapeVerticalScrolling,
            label = AppStrings.get(R.string.landscape_vertical_scrolling),
        ) {
            val updated = s.copy(playType = LandscapeVerticalScrolling)
            onChange(updated)
            onCommit(updated)
        }
        PlayTypeOption(
            selected = s.playType == Landscape3DPerspective,
            label = AppStrings.get(R.string.landscape_3d_perspective),
        ) {
            val updated = s.copy(playType = Landscape3DPerspective)
            onChange(updated)
            onCommit(updated)
        }
    }

    Text(
        stringResource(R.string.audio),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
    SettingSlider(
        AppStrings.get(R.string.music),
        "${s.musicVolume}",
        s.musicVolume.toFloat(),
        0f..100f,
        99,
        onChange = { onChange(s.copy(musicVolume = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
    )
    SettingSlider(
        AppStrings.get(R.string.hitsound),
        "${s.hitsoundVolume}",
        s.hitsoundVolume.toFloat(),
        0f..100f,
        99,
        onChange = { onChange(s.copy(hitsoundVolume = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
    )

    SettingSlider(
        AppStrings.get(R.string.background_dim_0),
        "${s.backgroundDim}%",
        s.backgroundDim.toFloat(),
        0f..100f,
        99,
        onChange = { onChange(s.copy(backgroundDim = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
    )

    Text(
        stringResource(R.string.speed),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
    SettingSlider(
        AppStrings.get(R.string.note_speed),
        fmt1(s.speed),
        s.speed.toFloat(),
        NoteScroll.MIN_SPEED.toFloat()..NoteScroll.MAX_SPEED.toFloat(),
        148,
        onChange = { onChange(s.copy(speed = it.toDouble()).coerced()) },
        onFinished = { onCommit(s) },
        onStep = { dir -> onCommit(s.copy(speed = s.speed + dir * 0.1).coerced().also(onChange)) },
    )

    Text(
        stringResource(R.string.timing),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
    val language =
        AppLocaleManager.wrapContext(LocalContext.current).resources.configuration.locales[0].language
    SettingSlider(
        if (language == "vi") "Đồng bộ nhạc (trễ hơn)" else "Music sync (later)",
        "${s.nodeOffsetMs} ms",
        s.nodeOffsetMs.toFloat(),
        GameSettings.OFFSET_MIN.toFloat()..GameSettings.OFFSET_MAX.toFloat(),
        GameSettings.OFFSET_MAX - GameSettings.OFFSET_MIN - 1,
        onChange = { onChange(s.copy(nodeOffsetMs = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
        onStep = { dir ->
            onCommit(s.copy(nodeOffsetMs = s.nodeOffsetMs + dir).coerced().also(onChange))
        },
    )
    SettingSlider(
        if (language == "vi") "Độ lệch hình ảnh (trễ hơn)" else "Visual offset (later)",
        "${s.visualOffsetMs} ms",
        s.visualOffsetMs.toFloat(),
        GameSettings.OFFSET_MIN.toFloat()..GameSettings.OFFSET_MAX.toFloat(),
        GameSettings.OFFSET_MAX - GameSettings.OFFSET_MIN - 1,
        onChange = { onChange(s.copy(visualOffsetMs = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
        onStep = { dir ->
            onCommit(s.copy(visualOffsetMs = s.visualOffsetMs + dir).coerced().also(onChange))
        },
    )
    SettingSlider(
        AppStrings.get(R.string.judgment_offset_later),
        "${s.judgmentOffsetMs} ms",
        s.judgmentOffsetMs.toFloat(),
        GameSettings.OFFSET_MIN.toFloat()..GameSettings.OFFSET_MAX.toFloat(),
        GameSettings.OFFSET_MAX - GameSettings.OFFSET_MIN - 1,
        onChange = { onChange(s.copy(judgmentOffsetMs = it.roundToInt()).coerced()) },
        onFinished = { onCommit(s) },
        onStep = { dir ->
            onCommit(s.copy(judgmentOffsetMs = s.judgmentOffsetMs + dir).coerced().also(onChange))
        },
    )
}

@Composable
private fun PlayTypeOption(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val buttonModifier = Modifier.fillMaxWidth()
    if (selected) {
        Button(onClick = {}, modifier = buttonModifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = buttonModifier) { Text(label) }
    }
}

@Composable
private fun SettingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    onStep: ((Int) -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onStep != null) TextButton(onClick = { onStep(-1) }) { Text("−") }
            Text(
                valueText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(72.dp),
                maxLines = 1,
            )
            if (onStep != null) TextButton(onClick = { onStep(1) }) { Text("+") }
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            steps = steps,
            contentDescription = label,
        )
    }
}

private fun fmt1(v: Double) = "%.1f".format(java.util.Locale.ROOT, v)

private fun formatTime(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
