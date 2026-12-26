package vn.kozu.game.mania.skin

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

internal data class SkinBitmapAtlasEntry(
    val regionId: String,
    val bitmap: Bitmap,
)

internal data class SkinBitmapAtlasPage(
    val index: Int,
    val bitmap: Bitmap,
)

internal data class SkinBitmapAtlas(
    val layout: SkinAtlasLayout,
    val pages: List<SkinBitmapAtlasPage>,
)

internal object SkinBitmapAtlasBuilder {
    fun build(
        entries: List<SkinBitmapAtlasEntry>,
        budget: SkinResourceBudget,
    ): SkinBitmapAtlas {
        require(entries.isNotEmpty())
        var decodedPixels = 0L
        val prepared = mutableMapOf<String, Bitmap>()
        val specs = mutableListOf<SkinAtlasEntrySpec>()
        val pages = mutableListOf<SkinBitmapAtlasPage>()
        var complete = false
        try {
            val gutter = SkinAtlasLayoutBuilder.DEFAULT_GUTTER
            val maxContentDimension = budget.maxAtlasDimension - gutter * 2
            require(maxContentDimension > 0) { "Skin atlas dimension is too small for gutters" }
            for (entry in entries) {
                require(entry.regionId.isNotBlank())
                check(!entry.bitmap.isRecycled) { "Cannot atlas a recycled skin bitmap" }
                val originalWidth = entry.bitmap.width
                val originalHeight = entry.bitmap.height
                require(originalWidth > 0 && originalHeight > 0)
                val scale =
                    min(
                        1.0,
                        min(
                            maxContentDimension.toDouble() / originalWidth,
                            maxContentDimension.toDouble() / originalHeight,
                        ),
                    )
                val width = max(1, min(maxContentDimension, (originalWidth * scale).toInt()))
                val height = max(1, min(maxContentDimension, (originalHeight * scale).toInt()))
                decodedPixels += width.toLong() * height.toLong()
                if (decodedPixels > budget.decodedPixelLimit)
                    throw IOException("Skin decoded pixel budget exceeded")
                val normalized =
                    if (width == originalWidth && height == originalHeight &&
                        entry.bitmap.config == Bitmap.Config.ARGB_8888
                    ) {
                        entry.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                            ?: throw IOException("Cannot normalize skin bitmap")
                    } else {
                        val scaled = Bitmap.createScaledBitmap(entry.bitmap, width, height, true)
                        try {
                            scaled.copy(Bitmap.Config.ARGB_8888, false)
                                ?: throw IOException("Cannot normalize skin bitmap")
                        } finally {
                            if (scaled !== entry.bitmap && !scaled.isRecycled) scaled.recycle()
                        }
                    }
                if (!normalized.isPremultiplied) normalized.setPremultiplied(true)
                if (prepared.putIfAbsent(entry.regionId, normalized) != null) {
                    normalized.recycle()
                    throw IOException("Duplicate skin atlas region: ${entry.regionId}")
                }
                specs += SkinAtlasEntrySpec(entry.regionId, width, height)
            }
            val layout = SkinAtlasLayoutBuilder.build(specs, budget.maxAtlasDimension)
            for (pageSpec in layout.pages) {
                val page = Bitmap.createBitmap(pageSpec.width, pageSpec.height, Bitmap.Config.ARGB_8888)
                pages += SkinBitmapAtlasPage(pageSpec.index, page)
                page.setPremultiplied(true)
                val canvas = Canvas(page)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                for ((regionId, region) in layout.regions) {
                    if (region.pageIndex != pageSpec.index) continue
                    val source = prepared.getValue(regionId)
                    val sourceRect = Rect(0, 0, source.width, source.height)
                    val destRect = Rect(region.x, region.y, region.x + region.width, region.y + region.height)
                    canvas.drawBitmap(source, sourceRect, destRect, paint)
                    repeat(gutter) { offset ->
                        val outer = offset + 1
                        canvas.drawBitmap(
                            source,
                            Rect(0, 0, 1, source.height),
                            Rect(region.x - outer, region.y, region.x - outer + 1, region.y + region.height),
                            paint,
                        )
                        canvas.drawBitmap(
                            source,
                            Rect(source.width - 1, 0, source.width, source.height),
                            Rect(region.x + region.width + offset, region.y, region.x + region.width + outer, region.y + region.height),
                            paint,
                        )
                        canvas.drawBitmap(
                            source,
                            Rect(0, 0, source.width, 1),
                            Rect(region.x, region.y - outer, region.x + region.width, region.y - outer + 1),
                            paint,
                        )
                        canvas.drawBitmap(
                            source,
                            Rect(0, source.height - 1, source.width, source.height),
                            Rect(region.x, region.y + region.height + offset, region.x + region.width, region.y + region.height + outer),
                            paint,
                        )
                    }
                }
            }
            val gpuBytes = pages.sumOf { it.bitmap.width.toLong() * it.bitmap.height.toLong() * 4L }
            if (gpuBytes > budget.gpuAtlasByteLimit)
                throw IOException("Skin GPU atlas budget exceeded")
            complete = true
            return SkinBitmapAtlas(layout, pages)
        } finally {
            prepared.values.forEach { if (!it.isRecycled) it.recycle() }
            if (!complete) pages.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }
    }
}
