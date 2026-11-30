package vn.kozu.game.mania.gamestage.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.isActive
import vn.kozu.R
import vn.kozu.game.mania.gamestage.playtype.Landscape3DPerspective
import vn.kozu.game.mania.gamestage.playtype.LandscapeProjection
import vn.kozu.game.mania.gamestage.playtype.LandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.Portrait
import vn.kozu.game.mania.gamestage.playtype.drawLandscapeVerticalScrolling
import vn.kozu.game.mania.gamestage.playtype.drawPerspectivePlayfield
import vn.kozu.game.mania.gamestage.playtype.drawPortraitPlayfield
import vn.kozu.game.mania.gamestage.scoring.GameResult
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.session.GameSession
import vn.kozu.util.AppStrings
import kotlin.coroutines.resume
import kotlin.math.max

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
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
            session.resume()
        } else if (session.phase == GameSession.Phase.PLAYING) {
            session.pause()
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
    val drawTime = remember(session) { doubleArrayOf(0.0) }
    LaunchedEffect(session, phase) {
        if (phase != GameSession.Phase.PLAYING) return@LaunchedEffect
        while (isActive && session.phase == GameSession.Phase.PLAYING) {
            withFrameNanos { frameNanos ->
                session.frame()
                drawTime[0] = session.core.chartTimeAt(frameNanos)
                frameTick.longValue = frameNanos
            }
        }
    }

    val chart = session.chart
    val engine = session.core.engine
    val travelMs = session.core.travelMs
    val playType = session.settings.playType
    val dimAlpha = session.settings.backgroundDim / 100f
    val colors = MaterialTheme.colorScheme
    val firstVisible = remember(session) { IntArray(chart.keys) }
    val touchRouter = remember(session) { arrayOfNulls<TouchInputRouter>(1) }
    val touchRadiusPx = with(LocalDensity.current) { 24.dp.toPx() }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    val timestamp = SystemClock.uptimeMillis()
                    touchRouter[0]?.releaseAll()?.released?.forEach { column ->
                        session.release(column, timestamp)
                    }
                    val layout = PlayfieldLayout(size.width.toFloat(), size.height.toFloat(), chart.keys)
                    val projection =
                        if (playType == Landscape3DPerspective) {
                            LandscapeProjection(layout, size.width.toFloat())
                        } else {
                            null
                        }
                    touchRouter[0] =
                        TouchInputRouter(
                            keys = chart.keys,
                            left = projection?.baseLeft ?: layout.left,
                            columnWidth = projection?.baseColumnWidth ?: layout.columnWidth,
                            touchRadius = touchRadiusPx,
                        )
                }.pointerInteropFilter { event ->
                    val router = touchRouter[0] ?: return@pointerInteropFilter false
                    val eventTime = event.eventTime
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                            val index = event.actionIndex
                            router
                                .press(event.getPointerId(index).toLong(), event.getX(index))
                                ?.pressed
                                ?.forEach { column -> session.press(column, eventTime) }
                        }

                        MotionEvent.ACTION_MOVE -> {
                            for (index in 0 until event.pointerCount) {
                                val changes =
                                    router.move(
                                        event.getPointerId(index).toLong(),
                                        event.getX(index),
                                    )
                                changes.released.forEach { column -> session.release(column, eventTime) }
                                changes.pressed.forEach { column -> session.press(column, eventTime) }
                            }
                        }

                        MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                            val index = event.actionIndex
                            router
                                .release(event.getPointerId(index).toLong())
                                .released
                                .forEach { column -> session.release(column, eventTime) }
                        }

                        MotionEvent.ACTION_CANCEL -> {
                            router
                                .releaseAll()
                                .released
                                .forEach { column -> session.release(column, eventTime) }
                        }
                    }
                    true
                },
        ) {
            frameTick.longValue
            val w = size.width
            val h = size.height
            val t = drawTime[0]
            val layout = PlayfieldLayout(w, h, chart.keys)

            val bg = session.background
            if (bg != null) {
                val scale = max(w / bg.width, h / bg.height)
                val srcW = (w / scale).toInt().coerceIn(1, bg.width)
                val srcH = (h / scale).toInt().coerceIn(1, bg.height)
                drawImage(
                    image = bg,
                    srcOffset = IntOffset((bg.width - srcW) / 2, (bg.height - srcH) / 2),
                    srcSize = IntSize(srcW, srcH),
                    dstSize = IntSize(w.toInt(), h.toInt()),
                )
            }
            drawRect(Color.Black.copy(alpha = if (bg == null) 0.82f else dimAlpha))

            when (playType) {
                Portrait -> {
                    drawPortraitPlayfield(
                        chart = chart,
                        engine = engine,
                        layout = layout,
                        nowMs = t,
                        travelMs = travelMs,
                        firstVisible = firstVisible,
                        primary = colors.primary,
                        tertiary = colors.tertiary,
                        onSurface = colors.onSurface,
                        surface = colors.surface,
                        judgementLineHeight = 4.dp.toPx(),
                    )
                }

                LandscapeVerticalScrolling -> {
                    drawLandscapeVerticalScrolling(
                        chart,
                        engine,
                        layout,
                        t,
                        travelMs,
                        firstVisible,
                        colors.primary,
                        colors.tertiary,
                        colors.onSurface,
                        colors.surface,
                        4.dp.toPx(),
                    )
                }

                Landscape3DPerspective -> {
                    drawPerspectivePlayfield(
                        chart,
                        engine,
                        layout,
                        t,
                        travelMs,
                        firstVisible,
                        colors.primary,
                        colors.tertiary,
                        colors.onSurface,
                        colors.surface,
                        4.dp.toPx(),
                    )
                }
            }

            val progress = (t / max(1.0, chart.lastEventTimeMs.toDouble())).coerceIn(0.0, 1.0).toFloat()
            drawRect(colors.onSurface.copy(alpha = 0.28f), Offset(0f, 0f), Size(w, 4.dp.toPx()))
            drawRect(colors.primary, Offset(0f, 0f), Size(w * progress, 4.dp.toPx()))
        }

        if (phase == GameSession.Phase.PLAYING || phase == GameSession.Phase.FINISHED) {
            Hud(session)
        }

        if (phase == GameSession.Phase.PLAYING) {
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            ) {
                IconButton(onClick = session::pause) {
                    Icon(
                        Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.pause_game),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        if (phase == GameSession.Phase.PAUSED) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f)),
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
                        Text(stringResource(R.string.game_paused), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = session::resume, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.resume))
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
            GameSession.Phase.LOADING, GameSession.Phase.READY -> {
                PreparationPanel(
                    session = session,
                    ready = phase == GameSession.Phase.READY,
                    onStart = session::start,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            GameSession.Phase.FAILED -> {
                session.error?.let { msg ->
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.unable_to_start_this_chart), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(msg, color = Color(0xFFFFB4B4), modifier = Modifier.padding(vertical = 12.dp))
                        Button(onClick = onQuit) { Text(stringResource(R.string.back)) }
                    }
                }
            }

            else -> {
                Unit
            }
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
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = if (ready) stringResource(R.string.ready_to_play) else stringResource(R.string.preparing_chart),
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
            if (ready) {
                Spacer(Modifier.height(20.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                    Text(AppStrings.get(R.string.s_start), fontWeight = FontWeight.Bold)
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

@Composable
private fun Hud(session: GameSession) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalAlignment = Alignment.End) {
            Text("%07d".format(session.score), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("%.2f%%".format(session.accuracy * 100), color = Color(0xFFDDDDDD), fontSize = 18.sp)
        }

        val flash = remember(session) { Animatable(0f) }
        LaunchedEffect(session.judgementSeq) {
            if (session.judgementSeq > 0) {
                flash.snapTo(1f)
                flash.animateTo(0f, tween(500))
            }
        }
        Column(
            Modifier.align(Alignment.Center).alpha(flash.value),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            session.lastJudgement?.let { j ->
                Text(j.label, color = PlayColors.judgement(j), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (session.combo > 1) {
            Text(
                "${session.combo}",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).padding(top = 120.dp),
            )
        }

        ErrorHitMeter(
            session = session,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.5f)
                    .padding(bottom = 18.dp),
        )
    }
}

@Composable
private fun ErrorHitMeter(
    session: GameSession,
    modifier: Modifier = Modifier,
) {
    val windows = session.core.engine.windows
    val labelsColor = Color.White.copy(alpha = 0.8f)
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(AppStrings.get(R.string.s_early), color = labelsColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Text("0 ms", color = labelsColor, fontSize = 9.sp, textAlign = TextAlign.Center)
            Text(AppStrings.get(R.string.s_late), color = labelsColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            val miss = windows.miss.coerceAtLeast(1.0)

            fun xAt(errorMs: Double) = ((errorMs.coerceIn(-miss, miss) + miss) / (miss * 2.0) * size.width).toFloat()

            drawRect(Color.Black.copy(alpha = 0.52f))
            val zones =
                listOf(
                    Triple(-miss, -windows.meh, Judgement.MISS),
                    Triple(-windows.meh, -windows.ok, Judgement.MEH),
                    Triple(-windows.ok, -windows.good, Judgement.OK),
                    Triple(-windows.good, -windows.great, Judgement.GOOD),
                    Triple(-windows.great, -windows.perfect, Judgement.GREAT),
                    Triple(-windows.perfect, 0.0, Judgement.PERFECT),
                    Triple(0.0, windows.perfect, Judgement.PERFECT),
                    Triple(windows.perfect, windows.great, Judgement.GREAT),
                    Triple(windows.great, windows.good, Judgement.GOOD),
                    Triple(windows.good, windows.ok, Judgement.OK),
                    Triple(windows.ok, miss, Judgement.MISS),
                )
            zones.forEach { (start, end, judgement) ->
                val left = xAt(start)
                val right = xAt(end)
                if (right > left) {
                    drawRect(
                        color = PlayColors.judgement(judgement).copy(alpha = 0.3f),
                        topLeft = Offset(left, 0f),
                        size = Size(right - left, size.height),
                    )
                }
            }

            session.hitErrorSamples.forEachIndexed { index, sample ->
                val ageAlpha =
                    (0.25f + 0.75f * (index + 1f) / session.hitErrorSamples.size)
                        .coerceIn(0.25f, 1f)
                val x = xAt(sample.errorMs)
                drawLine(
                    color = PlayColors.judgement(sample.judgement).copy(alpha = ageAlpha),
                    start = Offset(x, 1.dp.toPx()),
                    end = Offset(x, size.height - 1.dp.toPx()),
                    strokeWidth = if (index == session.hitErrorSamples.lastIndex) 3.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val centerX = xAt(0.0)
            drawLine(
                color = Color.White.copy(alpha = 0.9f),
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}
