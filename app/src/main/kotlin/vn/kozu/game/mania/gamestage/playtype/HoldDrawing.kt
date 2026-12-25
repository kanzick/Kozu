package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.sqrt

internal fun DrawScope.drawFlatHold(
    painter: HoldPainter,
    left: Float,
    width: Float,
    head: Float,
    tail: Float,
    judge: Float,
    holding: Boolean,
    broken: Boolean,
    bodyPass: Boolean,
    headImage: Bitmap?,
    bodyImage: Bitmap?,
    tailImage: Bitmap?,
    stretch: Boolean,
    color: Color,
    defaultCapHeight: Float,
) {
    if (width <= 0f) return
    val pinned = pinHoldHead(holding, broken, head, judge)
    val drawnHead = if (pinned) judge else head
    val interval = painter.interval
    drawIntoCanvas { target ->
        val canvas = target.nativeCanvas
        val saved = canvas.save()
        canvas.clipRect(left, 0f, left + width, size.height)
        if (bodyPass) {
            if (interval.clip(tail, head, 0f, if (pinned) judge else size.height)) {
                painter.flatQuad(left, interval.start, left + width, interval.end)
                val sourceTop = bodyImage?.let {
                    holdBodySource(interval.sourceStart, head - tail, it.width, it.height, width, stretch)
                } ?: 0f
                val sourceBottom = bodyImage?.let {
                    holdBodySource(interval.sourceEnd, head - tail, it.width, it.height, width, stretch)
                } ?: 1f
                painter.draw(
                    canvas, bodyImage, color.copy(alpha = if (holding) 0.85f else 0.7f).toArgb(),
                    sourceTop, sourceBottom, broken, repeat = !stretch,
                )
            }
        } else {
            fun cap(image: Bitmap?, center: Float, flip: Boolean) {
                val capHeight = image?.let { skinHeight(width, it.width, it.height) } ?: defaultCapHeight
                if (capHeight <= 0f || center + capHeight / 2f <= 0f || center - capHeight / 2f >= size.height) return
                painter.flatQuad(left, center - capHeight / 2f, left + width, center + capHeight / 2f)
                if (image == null) {
                    painter.drawDefaultCap(canvas, color.toArgb(), broken)
                } else {
                    val bottom = image.height.toFloat()
                    painter.draw(canvas, image, color.toArgb(), if (flip) bottom else 0f, if (flip) 0f else bottom, broken)
                }
            }
            cap(tailImage, tail, true)
            cap(headImage, drawnHead, false)
        }
        canvas.restoreToCount(saved)
    }
}

internal fun DrawScope.drawPerspectiveHold(
    painter: HoldPainter,
    projection: LandscapeProjection,
    column: Int,
    head: Float,
    tail: Float,
    holding: Boolean,
    broken: Boolean,
    bodyPass: Boolean,
    headImage: Bitmap?,
    bodyImage: Bitmap?,
    tailImage: Bitmap?,
    stretch: Boolean,
    color: Color,
) {
    if (projection.noteWidth(1f) <= 0f) return
    val pinned = pinHoldHead(holding, broken, head, 1f)
    val drawnHead = if (pinned) 1f else head
    val interval = painter.interval
    val screenEnd = sqrt(projection.progressAtY(size.height))
    drawIntoCanvas { target ->
        val canvas = target.nativeCanvas
        val saved = canvas.save()
        canvas.clipRect(0f, projection.topY, size.width, size.height)
        if (bodyPass) {
            if (interval.clip(tail, head, 0f, if (pinned) minOf(1f, screenEnd) else screenEnd)) {
                val top = projection.yAt(interval.start * interval.start)
                val bottom = projection.yAt(interval.end * interval.end)
                perspectiveHoldQuad(painter, projection, column, top, bottom)
                val bodyLength = (head - tail) * (projection.yAt(1f) - projection.topY)
                val width = projection.noteWidth(1f)
                val sourceTop = bodyImage?.let {
                    holdBodySource(interval.sourceStart, bodyLength, it.width, it.height, width, stretch)
                } ?: 0f
                val sourceBottom = bodyImage?.let {
                    holdBodySource(interval.sourceEnd, bodyLength, it.width, it.height, width, stretch)
                } ?: 1f
                painter.draw(
                    canvas, bodyImage, color.copy(alpha = if (holding) 0.85f else 0.7f).toArgb(),
                    sourceTop, sourceBottom, broken, repeat = !stretch,
                )
            }
        } else {
            fun cap(image: Bitmap?, progress: Float, flip: Boolean) {
                if (progress < 0f) return
                val depth = progress * progress
                val center = projection.yAt(depth)
                val width = projection.noteWidth(depth)
                val capHeight =
                    image?.let { skinHeight(width, it.width, it.height) } ?: projection.noteHeight(depth)
                if (!interval.clip(center - capHeight / 2f, center + capHeight / 2f, projection.topY, size.height)) return
                perspectiveHoldQuad(painter, projection, column, interval.start, interval.end)
                val imageHeight = image?.height?.toFloat() ?: 1f
                val sourceTop = (if (flip) 1f - interval.sourceStart else interval.sourceStart) * imageHeight
                val sourceBottom = (if (flip) 1f - interval.sourceEnd else interval.sourceEnd) * imageHeight
                painter.draw(canvas, image, color.toArgb(), sourceTop, sourceBottom, broken)
            }
            cap(tailImage, tail, true)
            cap(headImage, drawnHead, false)
        }
        canvas.restoreToCount(saved)
    }
}

private fun perspectiveHoldQuad(
    painter: HoldPainter,
    projection: LandscapeProjection,
    column: Int,
    top: Float,
    bottom: Float,
) {
    val topProgress = projection.progressAtY(top)
    val bottomProgress = projection.progressAtY(bottom)
    val topLeft = projection.boundaryAt(column, topProgress)
    val topRight = projection.boundaryAt(column + 1, topProgress)
    val bottomLeft = projection.boundaryAt(column, bottomProgress)
    val bottomRight = projection.boundaryAt(column + 1, bottomProgress)
    val topInset = (topRight - topLeft) * 0.08f
    val bottomInset = (bottomRight - bottomLeft) * 0.08f
    val quad = painter.quad
    quad[0] = topLeft + topInset
    quad[1] = top
    quad[2] = topRight - topInset
    quad[3] = top
    quad[4] = bottomRight - bottomInset
    quad[5] = bottom
    quad[6] = bottomLeft + bottomInset
    quad[7] = bottom
}
