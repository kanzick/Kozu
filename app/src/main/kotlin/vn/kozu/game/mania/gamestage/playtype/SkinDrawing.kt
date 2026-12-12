package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

internal fun DrawScope.drawSkinBitmap(
    bitmap: Bitmap,
    topLeft: Offset,
    topRight: Offset,
    bottomRight: Offset,
    bottomLeft: Offset,
    alpha: Float = 1f,
    flipY: Boolean = false,
    sourceBounds: android.graphics.Rect = android.graphics.Rect(0, 0, bitmap.width, bitmap.height),
) {
    val top = if (flipY) sourceBounds.bottom.toFloat() else sourceBounds.top.toFloat()
    val bottom = if (flipY) sourceBounds.top.toFloat() else sourceBounds.bottom.toFloat()
    val left = sourceBounds.left.toFloat()
    val right = sourceBounds.right.toFloat()
    val source = floatArrayOf(left, top, right, top, right, bottom, left, bottom)
    val target =
        floatArrayOf(
            topLeft.x,
            topLeft.y,
            topRight.x,
            topRight.y,
            bottomRight.x,
            bottomRight.y,
            bottomLeft.x,
            bottomLeft.y,
        )
    val matrix = Matrix()
    if (!matrix.setPolyToPoly(source, 0, target, 0, 4)) return
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        }
    drawIntoCanvas { canvas -> canvas.nativeCanvas.drawBitmap(bitmap, matrix, paint) }
}

internal fun DrawScope.drawSkinKey(bitmap: Bitmap, source: android.graphics.Rect, bounds: Rect) {
    clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
        drawSkinBitmap(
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
    bitmap: Bitmap,
    bounds: Rect,
    alpha: Float = 1f,
    flipY: Boolean = false,
) {
    val circle = Path().apply { addOval(bounds) }
    clipPath(circle) {
        drawSkinRect(bitmap, bounds.left, bounds.top, bounds.right, bounds.bottom, alpha, flipY)
    }
}

internal fun skinHeight(width: Float, imageWidth: Int, imageHeight: Int): Float =
    width * imageHeight.toFloat() / imageWidth

internal fun DrawScope.drawPerspectiveSkin(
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
        drawSkinBitmap(bitmap, upperLeft, upperRight, lowerRight, lowerLeft, alpha, flipY)
    } else {
        val clip =
            Path().apply {
                moveTo(upperLeft.x, upperLeft.y)
                lineTo(upperRight.x, upperRight.y)
                lineTo(lowerRight.x, lowerRight.y)
                lineTo(lowerLeft.x, lowerLeft.y)
                close()
            }
        clipPath(clip) {
            drawSkinBitmap(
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
