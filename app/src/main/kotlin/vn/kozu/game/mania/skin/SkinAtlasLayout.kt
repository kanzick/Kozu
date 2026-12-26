package vn.kozu.game.mania.skin

internal data class SkinAtlasEntrySpec(
    val regionId: String,
    val width: Int,
    val height: Int,
)

internal data class SkinAtlasRegion(
    val pageIndex: Int,
    val pageWidth: Int,
    val pageHeight: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val uv: SkinUvRect =
        SkinUvRect(
            x.toFloat() / pageWidth,
            y.toFloat() / pageHeight,
            (x + width).toFloat() / pageWidth,
            (y + height).toFloat() / pageHeight,
        )
}

internal data class SkinAtlasPageSpec(
    val index: Int,
    val width: Int,
    val height: Int,
)

internal data class SkinAtlasLayout(
    val pages: List<SkinAtlasPageSpec>,
    val regions: Map<String, SkinAtlasRegion>,
)

internal object SkinAtlasLayoutBuilder {
    const val DEFAULT_GUTTER = 2

    fun build(
        entries: List<SkinAtlasEntrySpec>,
        maxDimension: Int,
        gutter: Int = DEFAULT_GUTTER,
    ): SkinAtlasLayout {
        require(maxDimension >= 1 && gutter >= 0 && gutter <= 4)
        require(maxDimension > gutter * 2)
        require(entries.isNotEmpty())
        val unique = LinkedHashMap<String, SkinAtlasEntrySpec>()
        entries.forEach {
            require(it.regionId.isNotBlank())
            require(it.width > 0 && it.height > 0)
            require(it.width <= maxDimension - gutter * 2 && it.height <= maxDimension - gutter * 2) {
                "Skin atlas entry exceeds max dimension including gutters: ${it.regionId}"
            }
            check(unique.putIfAbsent(it.regionId, it) == null) { "Duplicate skin atlas region: ${it.regionId}" }
        }
        val remaining = unique.values.sortedWith(compareByDescending<SkinAtlasEntrySpec> { it.height }.thenByDescending { it.width }).toMutableList()
        val pages = mutableListOf<SkinAtlasPageSpec>()
        val regions = mutableMapOf<String, SkinAtlasRegion>()
        var pageIndex = 0
        while (remaining.isNotEmpty()) {
            val pageWidth = maxDimension
            val pageHeight = maxDimension
            var cursorX = 0
            var cursorY = 0
            var shelfHeight = 0
            val pageRegions = mutableMapOf<String, SkinAtlasRegion>()
            val consumed = mutableSetOf<String>()
            var maxUsedY = 0
            for (entry in remaining) {
                val paddedWidth = entry.width + gutter * 2
                val paddedHeight = entry.height + gutter * 2
                if (cursorX + paddedWidth > pageWidth) {
                    cursorX = 0
                    cursorY += shelfHeight
                    shelfHeight = 0
                }
                if (cursorY + paddedHeight > pageHeight) continue
                val contentX = cursorX + gutter
                val contentY = cursorY + gutter
                pageRegions[entry.regionId] = SkinAtlasRegion(
                    pageIndex,
                    pageWidth,
                    pageHeight,
                    contentX,
                    contentY,
                    entry.width,
                    entry.height,
                )
                consumed += entry.regionId
                cursorX += paddedWidth
                shelfHeight = maxOf(shelfHeight, paddedHeight)
                maxUsedY = maxOf(maxUsedY, contentY + entry.height + gutter)
            }
            check(consumed.isNotEmpty()) { "Skin atlas entry exceeds max dimension" }
            pages += SkinAtlasPageSpec(pageIndex, pageWidth, maxUsedY)
            for ((id, region) in pageRegions) {
                regions[id] = region.copy(pageHeight = maxUsedY)
            }
            remaining.filterNot { consumed.contains(it.regionId) }.toMutableList().let { remaining.clear(); remaining.addAll(it) }
            pageIndex++
        }
        return SkinAtlasLayout(pages, regions)
    }
}
