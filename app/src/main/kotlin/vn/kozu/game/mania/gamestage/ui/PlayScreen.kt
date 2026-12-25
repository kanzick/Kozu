package vn.kozu.game.mania.gamestage.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.game.mania.gamestage.media.BackgroundLoader
import vn.kozu.game.mania.gamestage.playtype.Landscape3DPerspective
import vn.kozu.game.mania.gamestage.playtype.LandscapeProjection
import vn.kozu.game.mania.gamestage.playtype.LandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.Portrait
import vn.kozu.game.mania.gamestage.playtype.SkinDrawingCache
import vn.kozu.game.mania.gamestage.playtype.drawLandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.drawPerspectivePlayfield
import vn.kozu.game.mania.gamestage.playtype.drawPortraitPlayfield
import vn.kozu.game.mania.gamestage.render.RenderSnapshotPublisher
import vn.kozu.game.mania.gamestage.scoring.GameResult
import vn.kozu.game.mania.gamestage.session.GameSession
import vn.kozu.util.AppLocaleManager
import vn.kozu.util.AppStrings

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
@Composable
fun PlayScreen(
    session: GameSession,
    onQuit: () -> Unit,
    onRestart: () -> Unit,
    onFinished: (GameResult) -> Unit,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val touchRouter = remember(session) { arrayOfNulls<MotionEventRouter>(1) }
    fun pauseGameplay() {
        session.pause()
        touchRouter[0]?.reset()
    }
    fun resumeGameplay() {
        touchRouter[0]?.reset()
        session.resume()
    }
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
            session.release()
        }
    }

    BackHandler {
        if (session.phase == GameSession.Phase.PAUSED) {
            resumeGameplay()
        } else if (session.phase == GameSession.Phase.PLAYING) {
            pauseGameplay()
        } else {
            session.abort()
            onQuit()
        }
    }

    LaunchedEffect(session) { session.prepare() }

    val phase = session.phase
    LaunchedEffect(phase) {
        if (phase == GameSession.Phase.FINISHED) session.result?.let(onFinished)
    }

    val frameTick = remember(session) { mutableLongStateOf(0L) }
    val renderPublisher = remember(session) { RenderSnapshotPublisher(session.chart) }
    val skinDrawingCache = remember(session) { SkinDrawingCache() }
    val renderLayout = remember(session) { arrayOfNulls<PlayfieldLayout>(1) }
    val renderProjection = remember(session) { arrayOfNulls<LandscapeProjection>(1) }
    val renderFrame = remember(session) {
        arrayOf(renderPublisher.capture(session.core.engine, 0.0, session.core.travelMs, 0))
    }
    LaunchedEffect(session, phase) {
        if (phase != GameSession.Phase.PLAYING) return@LaunchedEffect
        while (isActive && session.phase == GameSession.Phase.PLAYING) {
            withFrameNanos { frameNanos ->
                session.frame()
                renderFrame[0] = renderPublisher.capture(
                    session.core.engine, session.core.chartTimeAt(frameNanos),
                    session.core.travelMs, session.combo,
                )
                frameTick.longValue = frameNanos
            }
        }
    }

    val chart = session.chart
    val travelMs = session.core.travelMs
    val playType = session.settings.playType
    val notePrimary = Color(0xFF80C8FF)
    val noteSecondary = Color(0xFFFFDB7A)
    val laneLine = Color.White
    val laneBackground = Color(0xFF181C24)
    var backgroundSize by remember(session) { mutableStateOf(IntSize.Zero) }
    var background by
        remember(session) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(session, backgroundSize) {
        if (backgroundSize.width <= 0 || backgroundSize.height <= 0) return@LaunchedEffect
        val file = session.difficulty.backgroundFile(session.song.folder) ?: return@LaunchedEffect
        background =
            withContext(Dispatchers.IO) {
                try {
                    BackgroundLoader.load(file, backgroundSize.width, backgroundSize.height).also {
                        if (it == null)
                            Log.w("PlayScreen", "Cannot decode beatmap background: ${file.path}")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("PlayScreen", "Cannot load beatmap background: ${file.path}", e)
                    null
                }
            }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF080B10)).onSizeChanged { backgroundSize = it },
    ) {
        background?.let {
            Image(
                it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = session.settings.backgroundDim.coerceIn(0, 100) / 100f,
                        ),
                    ),
            )
        }
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { size ->
                    if (touchRouter[0]?.hasPointers == true) {
                        pauseGameplay()
                    }
                    val layout =
                        PlayfieldLayout(size.width.toFloat(), size.height.toFloat(), chart.keys)
                    val projection =
                        if (playType == Landscape3DPerspective) {
                            LandscapeProjection(layout, size.width.toFloat())
                        } else {
                            null
                        }
                    renderLayout[0] = layout
                    renderProjection[0] = projection
                    touchRouter[0] =
                        MotionEventRouter(
                            TouchInputRouter(
                                keys = chart.keys,
                                left = projection?.baseLeft ?: layout.left,
                                columnWidth = projection?.baseColumnWidth ?: layout.columnWidth,
                                top = (layout.judgeY - size.height * 0.22f).coerceAtLeast(0f),
                                bottom = size.height.toFloat(),
                            ),
                        )
                }
                .pointerInteropFilter { event ->
                    val router = touchRouter[0] ?: return@pointerInteropFilter false
                    if (session.phase != GameSession.Phase.PLAYING) {
                        return@pointerInteropFilter true
                    }
                    val valid =
                        router.dispatch(event, { column, pressed, time ->
                            if (pressed) session.press(column, time) else session.release(column, time)
                        }, ::pauseGameplay)
                    if (!valid) {
                        router.reset()
                        session.rejectTouchSequence()
                    }
                    true
                },
        ) {
            frameTick.longValue
            val snapshot = renderFrame[0]
            val t = snapshot.timeMs
            val layout = renderLayout[0] ?: return@Canvas

            when (playType) {
                Portrait -> {
                    drawPortraitPlayfield(
                        chart = chart,
                        snapshot = snapshot,
                        layout = layout,
                        nowMs = t,
                        travelMs = travelMs,
                        primary = notePrimary,
                        tertiary = noteSecondary,
                        onSurface = laneLine,
                        surface = laneBackground,
                        judgementLineHeight = 4.dp.toPx(),
                        skin = session.skin,
                        skinDrawingCache = skinDrawingCache,
                        mods = session.mods,
                        combo = snapshot.combo,
                    )
                }

                LandscapeVerticalScrolling -> {
                    drawLandscapeVerticalScrolling(
                        chart,
                        snapshot,
                        layout,
                        t,
                        travelMs,
                        notePrimary,
                        noteSecondary,
                        laneLine,
                        laneBackground,
                        4.dp.toPx(),
                        session.skin,
                        skinDrawingCache,
                        session.mods,
                        snapshot.combo,
                    )
                }

                Landscape3DPerspective -> {
                    drawPerspectivePlayfield(
                        chart,
                        snapshot,
                        layout,
                        renderProjection[0] ?: return@Canvas,
                        t,
                        travelMs,
                        notePrimary,
                        noteSecondary,
                        laneLine,
                        laneBackground,
                        4.dp.toPx(),
                        session.skin,
                        skinDrawingCache,
                        session.mods,
                        snapshot.combo,
                    )
                }
            }
        }

        if (phase == GameSession.Phase.PLAYING) {
            GameHud(session)
            if (session.synchronizingAudio) {
                val language =
                    AppLocaleManager.wrapContext(context)
                        .resources.configuration.locales[0].language
                Text(
                    if (language == "vi") "Đang đồng bộ âm thanh…" else "Synchronizing audio…",
                    modifier =
                        Modifier.align(Alignment.TopCenter).padding(top = 42.dp)
                            .background(Color.Black.copy(alpha = 0.75f), MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White,
                )
            }
            LinearProgressIndicator(
                progress = { session.health.toFloat() },
                modifier =
                    Modifier.align(Alignment.TopCenter).padding(top = 16.dp).fillMaxWidth(0.45f),
                color = if (session.health < 0.25) Color(0xFFFF6464) else Color(0xFF80E4A1),
                trackColor = Color(0xAA333333),
            )
            IconButton(
                onClick = ::pauseGameplay,
                modifier =
                    Modifier.align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
            ) {
                Icon(
                    Icons.Rounded.Pause,
                    contentDescription = stringResource(R.string.pause_game),
                    tint = Color.White,
                )
            }
        }

        if (phase == GameSession.Phase.PAUSED) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).padding(24.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                    tonalElevation = 12.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            stringResource(R.string.game_paused),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(20.dp))
                        if (session.interruptedByAudio) {
                            val language =
                                AppLocaleManager.wrapContext(context)
                                    .resources.configuration.locales[0].language
                            Text(
                                if (language == "vi")
                                    "Âm thanh bị gián đoạn. Hãy tiếp tục khi có thể."
                                else "Audio was interrupted. Resume when available.",
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (session.pauseRequiresRestart) {
                            val language =
                                AppLocaleManager.wrapContext(context)
                                    .resources.configuration.locales[0].language
                            Text(
                                if (language == "vi")
                                    "Cần chơi lại vì thao tác giữ hoặc đầu vào bị gián đoạn."
                                else "Restart is required because a hold or input was interrupted.",
                            )
                        } else {
                            Button(onClick = ::resumeGameplay, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.resume))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.restart))
                        }
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                session.abort()
                                onQuit()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.quit))
                        }
                    }
                }
            }
        }

        when (phase) {
            GameSession.Phase.LOADING,
            GameSession.Phase.READY -> {
                PreparationPanel(
                    session = session,
                    ready = phase == GameSession.Phase.READY,
                    onStart = session::start,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            GameSession.Phase.FAILED -> {
                if (session.failedHealth) {
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            stringResource(R.string.game_health_failed),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Button(onClick = onRestart) { Text(stringResource(R.string.retry)) }
                        TextButton(onClick = onQuit) { Text(stringResource(R.string.back)) }
                    }
                }
                session.error?.let { msg ->
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            stringResource(R.string.unable_start_chart),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            msg,
                            color = Color(0xFFFFB4B4),
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                        Button(onClick = onQuit) { Text(stringResource(R.string.back)) }
                    }
                }
            }

            else -> {}
        }
    }
}

@Composable
private fun PreparationPanel(
    session: GameSession,
    ready: Boolean,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text =
                        if (ready) stringResource(R.string.ready_to_play)
                        else stringResource(R.string.preparing_chart),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${session.difficulty.artist} — ${session.difficulty.title}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${session.difficulty.version} • ${session.chart.keys}K • ${session.chart.notes.size} notes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.preparation_log),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                session.preparationLog.forEach { entry ->
                    Text(
                        "›  $entry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
            if (ready) {
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.game_back_to_pause),
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                    Text(AppStrings.get(R.string.start_2), fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
