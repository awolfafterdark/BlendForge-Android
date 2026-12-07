package com.blendforge.engine

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.blendforge.model.BlendModeType
import com.blendforge.model.LayerData
import com.blendforge.model.LayerTransform
import com.blendforge.model.ViewOverlayMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

data class LayerRuntimeBuffers(
    val layerId: String,
    var sourceBitmap: Bitmap,
    var maskBytes: ByteArray?,
    var shadeBitmap: Bitmap?,
    var sourceDirty: Boolean = true,
    var maskDirty: Boolean = true,
    var shadeDirty: Boolean = true
)

class CanvasRenderer : GLSurfaceView.Renderer {

    private var programId: Int = 0
    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1

    @Volatile
    var canvasWidth: Int = 1080
    @Volatile
    var canvasHeight: Int = 1080

    @Volatile
    var viewPanX: Float = 0f
    @Volatile
    var viewPanY: Float = 0f
    @Volatile
    var viewZoom: Float = 1f

    @Volatile
    var viewOverlayMode: ViewOverlayMode = ViewOverlayMode.NORMAL
    @Volatile
    var transparentViewOpacity: Float = 0.65f
    @Volatile
    var dimOutOfBounds: Boolean = false
    @Volatile
    var activeLayerId: String? = null

    @Volatile
    var layers: List<LayerData> = emptyList()

    private val runtimeBuffers = ConcurrentHashMap<String, LayerRuntimeBuffers>()

    private data class GlLayerTextures(
        var sourceTex: Int = 0,
        var maskTex: Int = 0,
        var shadeTex: Int = 0
    )

    private val glTextures = HashMap<String, GlLayerTextures>()
    private val indexBuffer: ShortBuffer = buildWarpGridIndices()

    fun setLayerBuffer(buffer: LayerRuntimeBuffers) {
        runtimeBuffers[buffer.layerId] = buffer
    }

    fun getLayerBuffer(layerId: String): LayerRuntimeBuffers? = runtimeBuffers[layerId]

    fun clearAllBuffers() {
        runtimeBuffers.clear()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.11f, 0.13f, 0.14f, 1.0f)
        GLES30.glEnable(GLES30.GL_BLEND)
        programId = ShaderPrograms.compileProgram(
            ShaderPrograms.LAYER_VERTEX_SHADER,
            ShaderPrograms.LAYER_FRAGMENT_SHADER
        )
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (programId == 0) return

        GLES30.glUseProgram(programId)

        val proj = FloatArray(16)
        val view = FloatArray(16)
        val vp = FloatArray(16)

        val viewAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val canvasAspect = canvasWidth.toFloat() / canvasHeight.coerceAtLeast(1).toFloat()

        val halfW: Float
        val halfH: Float
        if (viewAspect > canvasAspect) {
            halfH = 1.08f
            halfW = halfH * viewAspect
        } else {
            halfW = 1.08f * canvasAspect
            halfH = halfW / viewAspect
        }

        Matrix.orthoM(proj, 0, -halfW, halfW, -halfH, halfH, -10f, 10f)
        Matrix.setIdentityM(view, 0)
        Matrix.translateM(view, 0, viewPanX, -viewPanY, 0f)
        Matrix.scaleM(view, 0, viewZoom, viewZoom, 1f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        val currentLayers = layers
        for (layer in currentLayers) {
            if (!layer.visible) continue
            val buf = runtimeBuffers[layer.id] ?: continue
            val tex = ensureTexturesUploaded(buf)
            drawLayer(layer, buf, tex, vp, canvasAspect)
        }
    }

    private fun ensureTexturesUploaded(buf: LayerRuntimeBuffers): GlLayerTextures {
        val tex = glTextures.getOrPut(buf.layerId) { GlLayerTextures() }

        if (tex.sourceTex == 0) {
            tex.sourceTex = createTexture()
            buf.sourceDirty = true
        }
        if (buf.sourceDirty && !buf.sourceBitmap.isRecycled) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.sourceTex)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, buf.sourceBitmap, 0)
            buf.sourceDirty = false
        }

        val mask = buf.maskBytes
        if (mask != null) {
            if (tex.maskTex == 0) {
                tex.maskTex = createTexture()
                buf.maskDirty = true
            }
            if (buf.maskDirty) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.maskTex)
                GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
                val bb = ByteBuffer.wrap(mask)
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D,
                    0,
                    GLES30.GL_R8,
                    buf.sourceBitmap.width,
                    buf.sourceBitmap.height,
                    0,
                    GLES30.GL_RED,
                    GLES30.GL_UNSIGNED_BYTE,
                    bb
                )
                buf.maskDirty = false
            }
        }

        val shade = buf.shadeBitmap
        if (shade != null && !shade.isRecycled) {
            if (tex.shadeTex == 0) {
                tex.shadeTex = createTexture()
                buf.shadeDirty = true
            }
            if (buf.shadeDirty) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.shadeTex)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, shade, 0)
                buf.shadeDirty = false
            }
        }

        return tex
    }

    private fun drawLayer(
        layer: LayerData,
        buf: LayerRuntimeBuffers,
        tex: GlLayerTextures,
        vpMatrix: FloatArray,
        canvasAspect: Float
    ) {
        applyBlendMode(if (layer.isBackground) BlendModeType.NORMAL else layer.adjustments.blendMode)

        val layerAspect = buf.sourceBitmap.width.toFloat() / buf.sourceBitmap.height.coerceAtLeast(1).toFloat()
        val quadHalfW = if (layer.isBackground) canvasAspect else layerAspect
        val quadHalfH = 1.0f

        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        if (!layer.isBackground) {
            val t = layer.transform
            Matrix.translateM(model, 0, t.offsetX * canvasAspect, -t.offsetY, 0f)
            if (t.anchorPinActive) {
                val px = (t.anchorPinX - 0.5f) * 2f * quadHalfW
                val py = (0.5f - t.anchorPinY) * 2f * quadHalfH
                Matrix.translateM(model, 0, px, py, 0f)
                Matrix.rotateM(model, 0, -t.rotationDeg, 0f, 0f, 1f)
                val sx = if (t.flipHorizontal) -t.scale else t.scale
                val sy = if (t.flipVertical) -t.scale else t.scale
                Matrix.scaleM(model, 0, sx, sy, 1f)
                Matrix.translateM(model, 0, -px, -py, 0f)
            } else {
                Matrix.rotateM(model, 0, -t.rotationDeg, 0f, 0f, 1f)
                val sx = if (t.flipHorizontal) -t.scale else t.scale
                val sy = if (t.flipVertical) -t.scale else t.scale
                Matrix.scaleM(model, 0, sx, sy, 1f)
            }
        }

        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        val vertexBuffer = buildWarpMeshVertices(
            quadHalfW = quadHalfW,
            quadHalfH = quadHalfH,
            transform = if (layer.isBackground) LayerTransform() else layer.transform
        )

        GLES30.glUniformMatrix4fv(loc("uMvpMatrix"), 1, false, mvp, 0)
        GLES30.glUniform2f(loc("uCanvasHalfSize"), canvasAspect, 1.0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.sourceTex)
        GLES30.glUniform1i(loc("uSourceTex"), 0)

        val hasMask = if (!layer.isBackground && buf.maskBytes != null && tex.maskTex != 0) 1 else 0
        GLES30.glUniform1i(loc("uHasMask"), hasMask)
        if (hasMask == 1) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.maskTex)
            GLES30.glUniform1i(loc("uMaskTex"), 1)
        }

        val hasShade = if (!layer.isBackground && buf.shadeBitmap != null && tex.shadeTex != 0) 1 else 0
        GLES30.glUniform1i(loc("uHasShade"), hasShade)
        if (hasShade == 1) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.shadeTex)
            GLES30.glUniform1i(loc("uShadeTex"), 2)
        }

        val isActiveTop = !layer.isBackground && layer.id == activeLayerId
        val modeInt = if (isActiveTop) viewOverlayMode.ordinal else 0
        GLES30.glUniform1i(loc("uViewMode"), modeInt)
        GLES30.glUniform1f(loc("uViewOpacity"), transparentViewOpacity)
        GLES30.glUniform1i(loc("uDimOutOfBounds"), if (dimOutOfBounds) 1 else 0)
        GLES30.glUniform1i(loc("uIsBackground"), if (layer.isBackground) 1 else 0)

        val adj = layer.adjustments
        GLES30.glUniform1f(loc("uOpacity"), adj.opacity)
        GLES30.glUniform1f(loc("uBrightness"), adj.brightness)
        GLES30.glUniform1f(loc("uContrast"), adj.contrast)
        GLES30.glUniform1f(loc("uShadowRecovery"), adj.shadowRecovery)
        GLES30.glUniform1f(loc("uSaturation"), adj.saturation)
        GLES30.glUniform1f(loc("uColorTemp"), adj.colorTemp)
        GLES30.glUniform1f(loc("uTint"), adj.tint)
        GLES30.glUniform1f(loc("uHueShift"), adj.hueShift)
        GLES30.glUniform1f(loc("uShadowWarmth"), adj.shadowWarmth)
        GLES30.glUniform1f(loc("uMidtoneWarmth"), adj.midtoneWarmth)
        GLES30.glUniform1f(loc("uHighlightWarmth"), adj.highlightWarmth)
        GLES30.glUniform1f(loc("uGrain"), adj.grain)
        GLES30.glUniform1f(loc("uSoftness"), adj.softness)
        GLES30.glUniform2f(
            loc("uTexelSize"),
            1f / buf.sourceBitmap.width.coerceAtLeast(1),
            1f / buf.sourceBitmap.height.coerceAtLeast(1)
        )

        val stride = 4 * 4
        vertexBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, vertexBuffer)

        indexBuffer.position(0)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, 54, GLES30.GL_UNSIGNED_SHORT, indexBuffer)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun applyBlendMode(mode: BlendModeType) {
        when (mode) {
            BlendModeType.MULTIPLY -> GLES30.glBlendFunc(GLES30.GL_DST_COLOR, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            BlendModeType.SCREEN -> GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_COLOR)
            BlendModeType.LIGHTEN -> {
                GLES30.glBlendEquation(GLES30.GL_MAX)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
            BlendModeType.DARKEN -> {
                GLES30.glBlendEquation(GLES30.GL_MIN)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
            else -> {
                GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
        }
    }

    private fun loc(name: String): Int = GLES30.glGetUniformLocation(programId, name)

    private fun createTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun screenToLayerPixel(
        screenX: Float,
        screenY: Float,
        viewW: Int,
        viewH: Int,
        layer: LayerData,
        layerW: Int,
        layerH: Int
    ): Pair<Float, Float> {
        val viewAspect = viewW.toFloat() / viewH.coerceAtLeast(1).toFloat()
        val canvasAspect = canvasWidth.toFloat() / canvasHeight.coerceAtLeast(1).toFloat()
        val halfW: Float
        val halfH: Float
        if (viewAspect > canvasAspect) {
            halfH = 1.08f
            halfW = halfH * viewAspect
        } else {
            halfW = 1.08f * canvasAspect
            halfH = halfW / viewAspect
        }

        val ndcX = (screenX / viewW.coerceAtLeast(1).toFloat()) * 2f - 1f
        val ndcY = 1f - (screenY / viewH.coerceAtLeast(1).toFloat()) * 2f

        val worldX = (ndcX * halfW - viewPanX) / viewZoom.coerceAtLeast(0.05f)
        val worldY = (ndcY * halfH + viewPanY) / viewZoom.coerceAtLeast(0.05f)

        val layerAspect = layerW.toFloat() / layerH.coerceAtLeast(1).toFloat()
        if (layer.isBackground) {
            val u = (worldX / canvasAspect + 1f) * 0.5f
            val v = (1f - worldY) * 0.5f
            return (u * layerW) to (v * layerH)
        }

        val t = layer.transform
        val dx = worldX - t.offsetX * canvasAspect
        val dy = worldY + t.offsetY

        val rad = Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val rx = dx * cosR - dy * sinR
        val ry = dx * sinR + dy * cosR

        val sx = if (t.flipHorizontal) -t.scale else t.scale
        val sy = if (t.flipVertical) -t.scale else t.scale
        val lx = rx / sx.coerceAtLeast(0.05f)
        val ly = ry / sy.coerceAtLeast(0.05f)

        val u = (lx / layerAspect + 1f) * 0.5f
        val v = (1f - ly) * 0.5f
        return (u * layerW) to (v * layerH)
    }

    private fun buildWarpMeshVertices(
        quadHalfW: Float,
        quadHalfH: Float,
        transform: LayerTransform
    ): FloatBuffer {
        val grid = if (transform.warpGrid.size == 16) transform.warpGrid else LayerTransform.defaultWarpGrid()
        val data = FloatArray(16 * 4)
        var idx = 0
        for (row in 0..3) {
            for (col in 0..3) {
                val pt = grid[row * 4 + col]
                var vx = (pt.x * 2f - 1f) * quadHalfW
                var vy = (1f - pt.y * 2f) * quadHalfH

                val yawFactor = 1f + (pt.x - 0.5f) * transform.tiltYaw * 1.4f
                val pitchFactor = 1f + (0.5f - pt.y) * transform.tiltPitch * 1.4f
                vy *= yawFactor
                vx *= pitchFactor

                val u = col / 3f
                val v = row / 3f
                data[idx++] = vx
                data[idx++] = vy
                data[idx++] = u
                data[idx++] = v
            }
        }
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
            .apply { position(0) }
    }

    private fun buildWarpGridIndices(): ShortBuffer {
        val indices = ShortArray(9 * 6)
        var k = 0
        for (r in 0..2) {
            for (c in 0..2) {
                val i0 = (r * 4 + c).toShort()
                val i1 = (r * 4 + c + 1).toShort()
                val i2 = ((r + 1) * 4 + c).toShort()
                val i3 = ((r + 1) * 4 + c + 1).toShort()
                indices[k++] = i0
                indices[k++] = i2
                indices[k++] = i1
                indices[k++] = i1
                indices[k++] = i2
                indices[k++] = i3
            }
        }
        return ByteBuffer.allocateDirect(indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .put(indices)
            .apply { position(0) }
    }
}
