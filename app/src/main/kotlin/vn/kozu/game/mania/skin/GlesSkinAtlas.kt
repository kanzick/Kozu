package vn.kozu.game.mania.skin

import android.opengl.GLES30
import android.opengl.GLUtils

internal data class PreparedSkinAtlas(
    val generation: Long,
    val textureIds: IntArray,
    val regions: Map<String, SkinAtlasRegion>,
)

internal class GlesSkinAtlas(private val generation: Long) {
    private var prepared: PreparedSkinAtlas? = null
    private var released = false

    fun prepare(atlas: SkinBitmapAtlas): PreparedSkinAtlas {
        check(!released)
        if (prepared != null) return prepared!!
        val textures = IntArray(atlas.pages.size)
        GLES30.glGenTextures(textures.size, textures, 0)
        try {
            for (page in atlas.pages) {
                val texture = textures[page.index]
                check(texture != 0) { "Unable to allocate skin atlas texture" }
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, page.bitmap, 0)
                check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "Skin atlas texture upload failed" }
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            val result = PreparedSkinAtlas(generation, textures.copyOf(), atlas.layout.regions)
            prepared = result
            return result
        } catch (error: Throwable) {
            GLES30.glDeleteTextures(textures.size, textures, 0)
            throw error
        }
    }

    fun release() {
        if (released) return
        prepared?.let {
            GLES30.glDeleteTextures(it.textureIds.size, it.textureIds, 0)
        }
        prepared = null
        released = true
    }
}
