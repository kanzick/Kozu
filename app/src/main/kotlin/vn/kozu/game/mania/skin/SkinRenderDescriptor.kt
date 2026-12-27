package vn.kozu.game.mania.skin

internal const val PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION = 0.3f

internal enum class SkinComponent {
    FIELD,
    LANE,
    PRESSED_LANE,
    SEPARATOR,
    JUDGE_LINE,
    TAP,
    HOLD_HEAD,
    HOLD_BODY,
    HOLD_TAIL,
    KEY,
    KEY_DOWN,
    STAGE_BOTTOM,
    STAGE_HINT,
    BARLINE,
    RECEPTOR,
    JUDGEMENT,
}

internal enum class SkinSizingPolicy {
    PLANE,
    BILLBOARD,
    SCREEN,
}

internal enum class SkinBodyMode {
    STRETCH,
    TILE,
}

internal enum class SkinBlendMode {
    NORMAL,
    ADDITIVE,
}

internal enum class SkinAnimationClock {
    CHART_TIME,
    EVENT_TIME,
}

internal data class SkinUvRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f)
        require(right >= left && bottom >= top)
    }
}

internal data class SkinSlice(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f)
        require(right >= left && bottom >= top)
        require(top == 0f && bottom == 1f) { "Only horizontal three-slice borders are supported" }
    }
}

internal data class SkinFrameDescriptor(
    val regionId: String,
    val pixelWidth: Int,
    val pixelHeight: Int,
)

internal data class SkinRenderDescriptor(
    val component: SkinComponent,
    val lane: Int,
    val state: String,
    val frames: List<SkinFrameDescriptor>,
    val fps: Int,
    val clock: SkinAnimationClock,
    val sizing: SkinSizingPolicy,
    val bodyMode: SkinBodyMode = SkinBodyMode.STRETCH,
    val slice: SkinSlice? = null,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    val opacity: Float = 1f,
    val tintRed: Float = 1f,
    val tintGreen: Float = 1f,
    val tintBlue: Float = 1f,
    val blend: SkinBlendMode = SkinBlendMode.NORMAL,
    val fallbackRegionId: String? = null,
    val flipY: Boolean = false,
    val receptorHeightFraction: Float = 0f,
) {
    init {
        require(lane >= 0 && state.isNotBlank())
        require(frames.isNotEmpty())
        require(fps > 0)
        require(pivotX in 0f..1f && pivotY in 0f..1f)
        require(opacity in 0f..1f)
        require(tintRed in 0f..1f && tintGreen in 0f..1f && tintBlue in 0f..1f)
        require(frames.all { it.pixelWidth > 0 && it.pixelHeight > 0 && it.regionId.isNotBlank() })
        require(receptorHeightFraction in 0f..1f)
        require(receptorHeightFraction == 0f ||
            ((component == SkinComponent.KEY || component == SkinComponent.KEY_DOWN) && sizing == SkinSizingPolicy.PLANE))
    }
}

internal data class SkinRenderDescriptorSet(
    val skinGeneration: Long,
    val descriptors: Map<String, SkinRenderDescriptor>,
)

internal data class SkinResourceBudget(
    val decodedPixelLimit: Long,
    val decodedByteLimit: Long,
    val gpuAtlasByteLimit: Long,
    val maxAnimationFrames: Int,
    val maxAtlasDimension: Int,
) {
    companion object {
        fun forMemoryClass(memoryClassMiB: Int): SkinResourceBudget {
            require(memoryClassMiB >= 0)
            val pixelLimit =
                when {
                    memoryClassMiB < 128 -> 24L * 1024L * 1024L
                    memoryClassMiB < 256 -> 48L * 1024L * 1024L
                    memoryClassMiB < 512 -> 96L * 1024L * 1024L
                    else -> 128L * 1024L * 1024L
                }
            val atlasLimit = pixelLimit
            val dimension =
                when {
                    memoryClassMiB < 128 -> 2048
                    memoryClassMiB < 512 -> 4096
                    else -> 8192
                }
            return SkinResourceBudget(
                decodedPixelLimit = pixelLimit,
                decodedByteLimit = pixelLimit * 4L,
                gpuAtlasByteLimit = atlasLimit * 4L,
                maxAnimationFrames = 512,
                maxAtlasDimension = dimension,
            )
        }
    }
}

