package vn.kozu.game.mania.gamestage.render.perspective

import android.opengl.GLES30
import vn.kozu.game.mania.gamestage.mods.GameMods

internal class GlesNoteLayer(val width: Int, val height: Int, byteLimit: Long, restoreFramebuffer: Int = 0) {
    private val framebuffer = IntArray(1)
    private val texture = IntArray(1)
    private var released = false
    val unmasked = PerspectiveVisibility.create(GameMods(), 0, 0f, height.toFloat(), false)
    val textureId: Int get() { check(!released); return texture[0] }

    init {
        require(width > 0 && height > 0 && byteLimit > 0 && restoreFramebuffer >= 0)
        require(width.toLong() <= byteLimit / 4L / height) { "Note mask buffer exceeds memory budget" }
        val maxSize = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxSize, 0)
        require(width <= maxSize[0] && height <= maxSize[0]) { "Note mask buffer exceeds GL texture limit" }
        var complete = false
        try {
            GLES30.glGenTextures(1, texture, 0)
            GLES30.glGenFramebuffers(1, framebuffer, 0)
            check(texture[0] != 0 && framebuffer[0] != 0) { "Unable to allocate note mask buffer" }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture[0], 0)
            check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                "Note mask framebuffer is incomplete"
            }
            check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "Unable to initialize note mask framebuffer" }
            complete = true
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, restoreFramebuffer)
            if (!complete) releaseObjects()
        }
    }

    fun begin() {
        check(!released)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
    }

    fun bindTarget(target: Int) {
        require(target >= 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target)
        GLES30.glViewport(0, 0, width, height)
    }

    fun release() {
        if (released) return
        releaseObjects()
        released = true
    }

    private fun releaseObjects() {
        if (framebuffer[0] != 0) GLES30.glDeleteFramebuffers(1, framebuffer, 0)
        if (texture[0] != 0) GLES30.glDeleteTextures(1, texture, 0)
        framebuffer[0] = 0
        texture[0] = 0
    }
}
