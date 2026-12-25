package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Shader
import java.util.IdentityHashMap

internal class HoldPainter {
    val interval = HoldInterval()
    val quad = FloatArray(8)
    private val source = FloatArray(8)
    private val matrix = Matrix()
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimFilter = PorterDuffColorFilter(Color.rgb(85, 85, 85), PorterDuff.Mode.MULTIPLY)
    private val clampedShaders = IdentityHashMap<Bitmap, BitmapShader>()
    private val repeatedShaders = IdentityHashMap<Bitmap, BitmapShader>()

    fun flatQuad(left: Float, top: Float, right: Float, bottom: Float) {
        quad[0] = left
        quad[1] = top
        quad[2] = right
        quad[3] = top
        quad[4] = right
        quad[5] = bottom
        quad[6] = left
        quad[7] = bottom
    }

    fun drawDefaultCap(canvas: Canvas, color: Int, broken: Boolean) {
        paint.shader = null
        paint.color = color
        paint.colorFilter = if (broken) dimFilter else null
        val radius = minOf(quad[2] - quad[0], quad[5] - quad[1]) * 0.45f
        canvas.drawRoundRect(quad[0], quad[1], quad[4], quad[5], radius, radius, paint)
    }

    fun draw(
        canvas: Canvas,
        bitmap: Bitmap?,
        color: Int,
        sourceTop: Float,
        sourceBottom: Float,
        broken: Boolean,
        repeat: Boolean = false,
    ) {
        if (sourceTop == sourceBottom) return
        paint.colorFilter = if (broken) dimFilter else null
        if (bitmap == null) {
            paint.shader = null
            paint.color = color
            path.rewind()
            path.moveTo(quad[0], quad[1])
            path.lineTo(quad[2], quad[3])
            path.lineTo(quad[4], quad[5])
            path.lineTo(quad[6], quad[7])
            path.close()
            canvas.drawPath(path, paint)
            return
        }

        source[0] = 0f
        source[1] = sourceTop
        source[2] = bitmap.width.toFloat()
        source[3] = sourceTop
        source[4] = bitmap.width.toFloat()
        source[5] = sourceBottom
        source[6] = 0f
        source[7] = sourceBottom
        if (!matrix.setPolyToPoly(source, 0, quad, 0, 4)) return
        paint.color = Color.WHITE
        val shaders = if (repeat) repeatedShaders else clampedShaders
        paint.shader = shaders.getOrPut(bitmap) {
            BitmapShader(bitmap, Shader.TileMode.CLAMP, if (repeat) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP)
        }
        val saved = canvas.save()
        canvas.concat(matrix)
        canvas.drawRect(0f, minOf(sourceTop, sourceBottom), bitmap.width.toFloat(), maxOf(sourceTop, sourceBottom), paint)
        canvas.restoreToCount(saved)
        paint.shader = null
    }
}
