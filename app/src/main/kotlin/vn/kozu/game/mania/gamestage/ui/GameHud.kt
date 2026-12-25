package vn.kozu.game.mania.gamestage.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.kozu.R
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.session.GameSession
import vn.kozu.util.AppStrings

@Composable
internal fun GameHud(session: GameSession) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                "%07d".format(session.score),
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "%.2f%%".format(session.accuracy * 100),
                color = Color(0xFFDDDDDD),
                fontSize = 18.sp,
            )
            LinearProgressIndicator(
                progress = { session.accuracy.toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.width(120.dp).height(4.dp),
                color = Color(0xFF80E4A1),
                trackColor = Color.White.copy(alpha = 0.3f),
            )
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
                val skin = session.skin
                val image =
                    skin?.judgements?.get(j)?.let {
                        skin.frame(it, (1f - flash.value) * 500.0, fps = 20)
                    }
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = j.label,
                        modifier =
                            Modifier.width(148.dp)
                                .aspectRatio(image.width.toFloat() / image.height),
                    )
                } else {
                    Text(
                        j.label,
                        color = PlayColors.judgement(j),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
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
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.5f).padding(bottom = 18.dp),
        )
    }
}

@Composable
private fun ErrorHitMeter(session: GameSession, modifier: Modifier = Modifier) {
    val windows = session.core.engine.windows
    val labelsColor = Color.White.copy(alpha = 0.8f)
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                AppStrings.get(R.string.early),
                color = labelsColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text("0 ms", color = labelsColor, fontSize = 9.sp, textAlign = TextAlign.Center)
            Text(
                AppStrings.get(R.string.late),
                color = labelsColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Canvas(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
            val miss = windows.miss.coerceAtLeast(1.0)
            fun xAt(errorMs: Double) =
                ((errorMs.coerceIn(-miss, miss) + miss) / (miss * 2.0) * size.width).toFloat()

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
                    Triple(windows.ok, windows.meh, Judgement.MEH),
                    Triple(windows.meh, miss, Judgement.MISS),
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
                    (0.25f + 0.75f * (index + 1f) / session.hitErrorSamples.size).coerceIn(
                        0.25f,
                        1f,
                    )
                val x = xAt(sample.errorMs)
                drawLine(
                    color = PlayColors.judgement(sample.judgement).copy(alpha = ageAlpha),
                    start = Offset(x, 1.dp.toPx()),
                    end = Offset(x, size.height - 1.dp.toPx()),
                    strokeWidth =
                        if (index == session.hitErrorSamples.lastIndex) 3.dp.toPx()
                        else 1.5.dp.toPx(),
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
