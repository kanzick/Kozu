package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

internal class SkinDrawingCache {
    val holds = HoldPainter()
    val source = FloatArray(8)
    val target = FloatArray(8)
    val matrix = Matrix()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val additive = PorterDuffXfermode(PorterDuff.Mode.ADD)
    val path = Path()
}

internal fun DrawScope.drawSkinBitmap(
    cache: SkinDrawingCache,
    bitmap: Bitmap,
    topLeft: Offset,
    topRight: Offset,
    bottomRight: Offset,
    bottomLeft: Offset,
    alpha: Float = 1f,
    flipY: Boolean = false,
    sourceBounds: android.graphics.Rect? = null,
) {
    val sourceTop = sourceBounds?.top?.toFloat() ?: 0f
    val sourceBottom = sourceBounds?.bottom?.toFloat() ?: bitmap.height.toFloat()
    val top = if (flipY) sourceBottom else sourceTop
    val bottom = if (flipY) sourceTop else sourceBottom
    val left = sourceBounds?.left?.toFloat() ?: 0f
    val right = sourceBounds?.right?.toFloat() ?: bitmap.width.toFloat()
    val source = cache.source
    source[0] = left
    source[1] = top
    source[2] = right
    source[3] = top
    source[4] = right
    source[5] = bottom
    source[6] = left
    source[7] = bottom
    val target = cache.target
    target[0] = topLeft.x
    target[1] = topLeft.y
    target[2] = topRight.x
    target[3] = topRight.y
    target[4] = bottomRight.x
    target[5] = bottomRight.y
    target[6] = bottomLeft.x
    target[7] = bottomLeft.y
    if (!cache.matrix.setPolyToPoly(source, 0, target, 0, 4)) return
    cache.paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
    drawIntoCanvas { canvas -> canvas.nativeCanvas.drawBitmap(bitmap, cache.matrix, cache.paint) }
}

internal fun DrawScope.drawSkinKey(
    cache: SkinDrawingCache,
    bitmap: Bitmap,
    source: android.graphics.Rect,
    bounds: Rect,
) {
    clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
        drawSkinBitmap(
            cache,
            bitmap,
            Offset(bounds.left, bounds.top),
            Offset(bounds.right, bounds.top),
            Offset(bounds.right, bounds.bottom),
            Offset(bounds.left, bounds.bottom),
            sourceBounds = source,
        )
    }
}

internal fun DrawScope.drawSkinRect(
    cache: SkinDrawingCache,
    bitmap: Bitmap,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    alpha: Float = 1f,
    flipY: Boolean = false,
) {
    if (bottom <= top || right <= left) return
    drawSkinBitmap(
        cache,
        bitmap,
        Offset(left, top),
        Offset(right, top),
        Offset(right, bottom),
        Offset(left, bottom),
        alpha,
        flipY,
    )
}

internal fun DrawScope.drawCircularSkin(
    cache: SkinDrawingCache,
    bitmap: Bitmap,
    bounds: Rect,
    alpha: Float = 1f,
    flipY: Boolean = false,
) {
    cache.path.reset()
    cache.path.addOval(bounds)
    clipPath(cache.path) {
        drawSkinRect(cache, bitmap, bounds.left, bounds.top, bounds.right, bounds.bottom, alpha, flipY)
    }
}

internal fun skinHeight(width: Float, imageWidth: Int, imageHeight: Int): Float =
    width * imageHeight.toFloat() / imageWidth

internal fun DrawScope.drawPerspectiveSkin(
    cache: SkinDrawingCache,
    bitmap: Bitmap,
    projection: LandscapeProjection,
    column: Int,
    top: Float,
    bottom: Float,
    inset: Float,
    alpha: Float = 1f,
    flipY: Boolean = false,
    sourceBounds: android.graphics.Rect? = null,
) {
    if (bottom <= top) return
    val topProgress = projection.progressAtY(top)
    val bottomProgress = projection.progressAtY(bottom)
    val topLeft = projection.boundaryAt(column, topProgress)
    val topRight = projection.boundaryAt(column + 1, topProgress)
    val bottomLeft = projection.boundaryAt(column, bottomProgress)
    val bottomRight = projection.boundaryAt(column + 1, bottomProgress)
    val topInset = (topRight - topLeft) * inset
    val bottomInset = (bottomRight - bottomLeft) * inset
    val upperLeft = Offset(topLeft + topInset, projection.yAt(topProgress))
    val upperRight = Offset(topRight - topInset, projection.yAt(topProgress))
    val lowerRight = Offset(bottomRight - bottomInset, projection.yAt(bottomProgress))
    val lowerLeft = Offset(bottomLeft + bottomInset, projection.yAt(bottomProgress))
    if (sourceBounds == null) {
        drawSkinBitmap(cache, bitmap, upperLeft, upperRight, lowerRight, lowerLeft, alpha, flipY)
    } else {
        val clip =
            cache.path.apply {
                reset()
                moveTo(upperLeft.x, upperLeft.y)
                lineTo(upperRight.x, upperRight.y)
                lineTo(lowerRight.x, lowerRight.y)
                lineTo(lowerLeft.x, lowerLeft.y)
                close()
            }
        clipPath(clip) {
            drawSkinBitmap(
                cache,
                bitmap,
                upperLeft,
                upperRight,
                lowerRight,
                lowerLeft,
                alpha,
                flipY,
                sourceBounds,
            )
        }
    }
}