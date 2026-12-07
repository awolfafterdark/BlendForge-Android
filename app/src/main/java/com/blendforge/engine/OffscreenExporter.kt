package com.blendforge.engine

import android.graphics.BlurMaskFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import com.blendforge.model.BlendModeType
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.LayerData
import com.blendforge.model.LayerTransform
import com.blendforge.model.ProjectState
import kotlin.math.roundToInt

/**
 * High-fidelity off-screen compositor baking in color adjustments, Shade layer,
 * 4x4 Mesh Warp + 2.5D Tilt, Drop Shadow, and Blend Modes at full native resolution.
 */
object OffscreenExporter {

    fun renderComposite(
        project: ProjectState,
        buffers: Map<String, LayerRuntimeBuffers>,
        maxDimension: Int = 4096
    ): Bitmap {
        val bg = project.backgroundLayer
        val bgBuf = bg?.let { buffers[it.id] }
        val rawW = bgBuf?.sourceBitmap?.width ?: project.canvasWidth.coerceAtLeast(512)
        val rawH = bgBuf?.sourceBitmap?.height ?: project.canvasHeight.coerceAtLeast(512)

        val scaleDown = if (maxOf(rawW, rawH) > maxDimension) {
            maxDimension.toFloat() / maxOf(rawW, rawH).toFloat()
        } else 1f

        val outW = (rawW * scaleDown).roundToInt().coerceAtLeast(1)
        val outH = (rawH * scaleDown).roundToInt().coerceAtLeast(1)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.TRANSPARENT)

        for (layer in project.layers) {
            if (!layer.visible) continue
            val buf = buffers[layer.id] ?: continue
            val prepared = prepareLayerBitmap(buf, layer.adjustments)
            drawLayerOntoCanvas(canvas, outW, outH, layer, prepared)
            if (prepared !== buf.sourceBitmap) prepared.recycle()
        }
        return output
    }

    fun exportLayerAsTransparentPng(
        layer: LayerData,
        buf: LayerRuntimeBuffers
    ): Bitmap = prepareLayerBitmap(buf, layer.adjustments)

    private fun prepareLayerBitmap(
        buf: LayerRuntimeBuffers,
        adj: LayerAdjustments
    ): Bitmap {
        val src = buf.sourceBitmap
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(buildAdjustmentMatrix(adj))
        c.drawBitmap(src, 0f, 0f, paint)

        val mask = buf.maskBytes
        val shade = buf.shadeBitmap
        val hasMask = mask != null && mask.size == w * h
        val hasShade = shade != null && !shade.isRecycled && shade.width == w && shade.height == h

        if (hasMask || hasShade) {
            val pixels = IntArray(w * h)
            out.getPixels(pixels, 0, w, 0, 0, w, h)
            val shadePx = if (hasShade) IntArray(w * h).also {
                shade!!.getPixels(it, 0, w, 0, 0, w, h)
            } else null

            for (i in pixels.indices) {
                var r = (pixels[i] ushr 16) and 0xFF
                var g = (pixels[i] ushr 8) and 0xFF
                var b = pixels[i] and 0xFF
                var a = (pixels[i] ushr 24) and 0xFF

                if (shadePx != null) {
                    val sa = (shadePx[i] ushr 24) and 0xFF
                    if (sa > 0) {
                        val sr = ((shadePx[i] ushr 16) and 0xFF) - 128
                        val sg = ((shadePx[i] ushr 8) and 0xFF) - 128
                        val sb = (shadePx[i] and 0xFF) - 128
                        r = applyShadeChannel(r, sr)
                        g = applyShadeChannel(g, sg)
                        b = applyShadeChannel(b, sb)
                    }
                }

                if (hasMask) {
                    val maskA = mask!![i].toInt() and 0xFF
                    a = (a * maskA) / 255
                }
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(pixels, 0, w, 0, 0, w, h)
        }
        return out
    }

    private fun applyShadeChannel(base: Int, delta: Int): Int {
        return if (delta < 0) {
            val factor = (1f + delta / 128f).coerceIn(0.15f, 1f)
            (base * factor).roundToInt().coerceIn(0, 255)
        } else {
            (base + delta * 1.15f).roundToInt().coerceIn(0, 255)
        }
    }

    private fun drawLayerOntoCanvas(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        layer: LayerData,
        layerBitmap: Bitmap
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (layer.adjustments.opacity * 255f).roundToInt().coerceIn(0, 255)
            xfermode = when (layer.adjustments.blendMode) {
                BlendModeType.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                BlendModeType.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                BlendModeType.OVERLAY, BlendModeType.SOFT_LIGHT, BlendModeType.HARD_LIGHT ->
                    PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
                BlendModeType.DARKEN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
                BlendModeType.LIGHTEN -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
                else -> null
            }
        }

        if (layer.isBackground) {
            val m = Matrix().apply {
                setScale(outW.toFloat() / layerBitmap.width, outH.toFloat() / layerBitmap.height)
            }
            canvas.drawBitmap(layerBitmap, m, paint)
            return
        }

        val t = layer.transform
        val baseFitScale = outH.toFloat() / layerBitmap.height.coerceAtLeast(1)
        val m = Matrix()
        val cx = layerBitmap.width * 0.5f
        val cy = layerBitmap.height * 0.5f

        m.postTranslate(-cx, -cy)
        val sx = (if (t.flipHorizontal) -1f else 1f) * t.scale * baseFitScale
        val sy = (if (t.flipVertical) -1f else 1f) * t.scale * baseFitScale
        m.postScale(sx, sy)
        m.postRotate(t.rotationDeg)
        m.postTranslate(
            outW * 0.5f + t.offsetX * (outW * 0.5f),
            outH * 0.5f + t.offsetY * (outH * 0.5f)
        )

        // Optional Drop / Contact Shadow behind layer
        val adj = layer.adjustments
        if (adj.dropShadowOpacity > 0.01f) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (adj.dropShadowOpacity * 220f).roundToInt().coerceIn(0, 255)
                colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
                val blurPx = (adj.dropShadowBlur * maxOf(outW, outH) * 0.03f).coerceAtLeast(1f)
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
            val sm = Matrix(m)
            sm.postTranslate(adj.dropShadowOffsetX * outW, adj.dropShadowOffsetY * outH)
            canvas.drawBitmap(layerBitmap, sm, shadowPaint)
        }

        val isWarped = t.tiltYaw != 0f || t.tiltPitch != 0f || t.warpGrid != LayerTransform.defaultWarpGrid()
        if (isWarped && t.warpGrid.size == 16) {
            canvas.save()
            canvas.concat(m)
            val verts = FloatArray(16 * 2)
            var idx = 0
            for (r in 0..3) {
                for (c in 0..3) {
                    val pt = t.warpGrid[r * 4 + c]
                    val yawF = 1f + (pt.x - 0.5f) * t.tiltYaw * 1.4f
                    val pitchF = 1f + (0.5f - pt.y) * t.tiltPitch * 1.4f
                    val wx = ((pt.x - 0.5f) * pitchF + 0.5f) * layerBitmap.width
                    val wy = ((pt.y - 0.5f) * yawF + 0.5f) * layerBitmap.height
                    verts[idx++] = wx
                    verts[idx++] = wy
                }
            }
            canvas.drawBitmapMesh(layerBitmap, 3, 3, verts, 0, null, 0, paint)
            canvas.restore()
        } else {
            canvas.drawBitmap(layerBitmap, m, paint)
        }
    }

    private fun buildAdjustmentMatrix(adj: LayerAdjustments): ColorMatrix {
        val cm = ColorMatrix()
        val sat = ColorMatrix().apply { setSaturation((1f + adj.saturation).coerceIn(0f, 2.5f)) }
        cm.postConcat(sat)

        val c = 1f + adj.contrast * 0.85f
        val b = adj.brightness * 128f + (1f - c) * 128f + adj.shadowRecovery * 24f
        val warmth = (adj.colorTemp + (adj.shadowWarmth + adj.midtoneWarmth + adj.highlightWarmth) * 0.25f) * 40f
        val tintShift = adj.tint * 35f

        val tone = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, b + warmth - tintShift * 0.5f,
                0f, c, 0f, 0f, b + tintShift,
                0f, 0f, c, 0f, b - warmth - tintShift * 0.5f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(tone)
        return cm
    }
}
