package vn.kozu.game.mania.gamestage.render.perspective

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import vn.kozu.game.mania.skin.SkinBlendMode

internal class GlesSpriteBatch(private val capacity: Int) {
    private val vertices: java.nio.FloatBuffer
    private val vao = IntArray(1)
    private val vbo = IntArray(1)
    private val ibo = IntArray(1)
    private var program = 0
    private var quadCount = 0
    private var texture = 0
    private var drawing = false
    private var released = false
    private var visibility: PerspectiveVisibility? = null
    private var blend = SkinBlendMode.NORMAL
    private var maskModeUniform = -1
    private var maskBoundsUniform = -1
    private var viewportHeightUniform = -1
    private var screenLinearVUniform = -1
    private var screenLinearV = false
    var drawCalls = 0
        private set
    var capacityFlushes = 0
        private set
    var textureFlushes = 0
        private set
    var maskFlushes = 0
        private set
    var blendFlushes = 0
        private set
    var uvModeFlushes = 0
        private set
    var vertexCount = 0L
        private set
    var indexCount = 0L
        private set

    init {
        require(capacity in 1..16383)
        vertices = ByteBuffer.allocateDirect(capacity * 4 * STRIDE_BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        var initialized = false
        try {
            program = createProgram()
            GLES30.glGenVertexArrays(1, vao, 0)
            GLES30.glGenBuffers(1, vbo, 0)
            GLES30.glGenBuffers(1, ibo, 0)
            check(vao[0] != 0 && vbo[0] != 0 && ibo[0] != 0) { "Unable to allocate GL batch buffers" }
            GLES30.glBindVertexArray(vao[0])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capacity * 4 * STRIDE_BYTES, null, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, STRIDE_BYTES, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, STRIDE_BYTES, 16)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, STRIDE_BYTES, 24)
            val indices = ByteBuffer.allocateDirect(capacity * 6 * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer()
            for (i in 0 until capacity) {
                val base = i * 4
                indices.put(base.toShort()).put((base + 1).toShort()).put((base + 2).toShort())
                indices.put(base.toShort()).put((base + 2).toShort()).put((base + 3).toShort())
            }
            indices.position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, capacity * 6 * 2, indices, GLES30.GL_STATIC_DRAW)
            GLES30.glBindVertexArray(0)
            check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "Unable to initialize GLES sprite batch" }
            initialized = true
        } finally {
            if (!initialized) releaseObjects()
        }
    }

    fun begin() {
        check(!released && !drawing)
        drawing = true
        drawCalls = 0
        capacityFlushes = 0
        textureFlushes = 0
        maskFlushes = 0
        blendFlushes = 0
        uvModeFlushes = 0
        vertexCount = 0L
        indexCount = 0L
        texture = 0
        visibility = null
        blend = SkinBlendMode.NORMAL
        screenLinearV = false
        quadCount = 0
        vertices.clear()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(program)
        GLES30.glUniform1i(maskModeUniform, PerspectiveVisibility.NONE)
        GLES30.glUniform1i(screenLinearVUniform, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindVertexArray(vao[0])
    }

    fun setVisibility(value: PerspectiveVisibility) {
        check(drawing && !released)
        if (visibility == value) return
        val hadQuads = quadCount > 0
        flush()
        if (hadQuads) maskFlushes++
        GLES30.glUniform1i(maskModeUniform, value.mode)
        GLES30.glUniform4f(maskBoundsUniform, value.start, value.innerStart, value.innerEnd, value.end)
        GLES30.glUniform1f(viewportHeightUniform, value.viewportHeight)
        visibility = value
    }

    fun setBlend(value: SkinBlendMode) {
        check(drawing && !released)
        if (blend == value) return
        val hadQuads = quadCount > 0
        flush()
        if (hadQuads) blendFlushes++
        if (value == SkinBlendMode.ADDITIVE) {
            GLES30.glBlendFuncSeparate(
                GLES30.GL_ONE, GLES30.GL_ONE, GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA,
            )
        } else {
            GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        blend = value
    }

    fun setScreenLinearV(value: Boolean) {
        check(drawing && !released)
        if (screenLinearV == value) return
        val hadQuads = quadCount > 0
        flush()
        if (hadQuads) uvModeFlushes++
        GLES30.glUniform1i(screenLinearVUniform, if (value) 1 else 0)
        screenLinearV = value
    }

    fun quad(
        textureId: Int,
        clip: FloatArray,
        uv: FloatArray,
        red: Float,
        green: Float,
        blue: Float,
        alpha: Float,
    ) {
        check(drawing && !released)
        require(textureId > 0 && clip.size >= 16 && uv.size >= 8)
        require(red.isFinite() && green.isFinite() && blue.isFinite() && alpha.isFinite())
        require(red in 0f..1f && green in 0f..1f && blue in 0f..1f && alpha in 0f..1f)
        for (i in 0..3) {
            require(clip[i * 4].isFinite() && clip[i * 4 + 1].isFinite())
            require(clip[i * 4 + 2].isFinite() && clip[i * 4 + 3].isFinite() && clip[i * 4 + 3] > 0f)
            require(uv[i * 2].isFinite() && uv[i * 2 + 1].isFinite())
        }
        if (quadCount > 0 && texture != textureId) {
            flush()
            textureFlushes++
        } else if (quadCount == capacity) {
            flush()
            capacityFlushes++
        }
        texture = textureId
        for (i in 0..3) {
            vertices.put(clip, i * 4, 4)
            vertices.put(uv, i * 2, 2)
            vertices.put(red).put(green).put(blue).put(alpha)
        }
        quadCount++
        vertexCount += 4
        indexCount += 6
    }

    fun end() {
        check(drawing && !released)
        flush()
        GLES30.glBindVertexArray(0)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        drawing = false
    }

    fun abort() {
        check(drawing && !released)
        quadCount = 0
        vertices.clear()
        GLES30.glBindVertexArray(0)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        drawing = false
    }

    fun release() {
        if (released) return
        if (drawing) {
            GLES30.glBindVertexArray(0)
            drawing = false
            quadCount = 0
        }
        releaseObjects()
        released = true
    }

    private fun flush() {
        if (quadCount == 0) return
        vertices.flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertices.remaining() * 4, vertices)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, quadCount * 6, GLES30.GL_UNSIGNED_SHORT, 0)
        drawCalls++
        quadCount = 0
        vertices.clear()
    }

    private fun releaseObjects() {
        if (ibo[0] != 0) GLES30.glDeleteBuffers(1, ibo, 0)
        if (vbo[0] != 0) GLES30.glDeleteBuffers(1, vbo, 0)
        if (vao[0] != 0) GLES30.glDeleteVertexArrays(1, vao, 0)
        if (program != 0) GLES30.glDeleteProgram(program)
        ibo[0] = 0
        vbo[0] = 0
        vao[0] = 0
        program = 0
    }

    private fun createProgram(): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES30.glCreateShader(type)
            check(shader != 0) { "Unable to allocate GL shader" }
            GLES30.glShaderSource(shader, source)
            GLES30.glCompileShader(shader)
            val status = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val message = GLES30.glGetShaderInfoLog(shader)
                GLES30.glDeleteShader(shader)
                error("GL shader compilation failed: $message")
            }
            return shader
        }
        val vertex = compile(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        var fragment = 0
        var result = 0
        var linked = false
        try {
            fragment = compile(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            result = GLES30.glCreateProgram()
            check(result != 0) { "Unable to allocate GL program" }
            GLES30.glAttachShader(result, vertex)
            GLES30.glAttachShader(result, fragment)
            GLES30.glLinkProgram(result)
            val status = IntArray(1)
            GLES30.glGetProgramiv(result, GLES30.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { "GL program link failed: ${GLES30.glGetProgramInfoLog(result)}" }
            GLES30.glUseProgram(result)
            val sampler = GLES30.glGetUniformLocation(result, "image")
            check(sampler >= 0) { "GL texture uniform missing" }
            GLES30.glUniform1i(sampler, 0)
            maskModeUniform = GLES30.glGetUniformLocation(result, "maskMode")
            maskBoundsUniform = GLES30.glGetUniformLocation(result, "maskBounds")
            viewportHeightUniform = GLES30.glGetUniformLocation(result, "viewportHeight")
            screenLinearVUniform = GLES30.glGetUniformLocation(result, "screenLinearV")
            check(maskModeUniform >= 0 && maskBoundsUniform >= 0 && viewportHeightUniform >= 0 &&
                screenLinearVUniform >= 0) { "GL sprite uniforms missing" }
            linked = true
            return result
        } finally {
            GLES30.glDeleteShader(vertex)
            if (fragment != 0) GLES30.glDeleteShader(fragment)
            if (!linked && result != 0) GLES30.glDeleteProgram(result)
        }
    }

    private companion object {
        const val STRIDE_BYTES = 40
        val VERTEX_SHADER = """
            #version 300 es
            layout(location = 0) in vec4 position;
            layout(location = 1) in vec2 texcoord;
            layout(location = 2) in vec4 tint;
            out vec2 uv;
            out vec4 color;
            out float weightedV;
            out float uvWeight;
            void main() {
                gl_Position = position;
                uv = texcoord;
                color = tint;
                weightedV = texcoord.y * position.w;
                uvWeight = position.w;
            }
        """.trimIndent()
        val FRAGMENT_SHADER = """
            #version 300 es
            precision highp float;
            in vec2 uv;
            in vec4 color;
            in float weightedV;
            in float uvWeight;
            uniform sampler2D image;
            uniform int maskMode;
            uniform vec4 maskBounds;
            uniform float viewportHeight;
            uniform int screenLinearV;
            out vec4 outputColor;
            void main() {
                vec2 sampleUv = vec2(uv.x, screenLinearV == 0 ? uv.y : weightedV / uvWeight);
                vec4 pixel = texture(image, sampleUv);
                float y = viewportHeight - gl_FragCoord.y;
                float mask = 1.0;
                if (maskMode == 1) {
                    mask = 1.0 - clamp((y - maskBounds.x) / (maskBounds.w - maskBounds.x), 0.0, 1.0);
                } else if (maskMode == 2) {
                    mask = min(clamp((y - maskBounds.x) / (maskBounds.y - maskBounds.x), 0.0, 1.0),
                               clamp((maskBounds.w - y) / (maskBounds.w - maskBounds.z), 0.0, 1.0));
                }
                outputColor = vec4(pixel.rgb * color.rgb * color.a, pixel.a * color.a) * mask;
            }
        """.trimIndent()
    }
}
