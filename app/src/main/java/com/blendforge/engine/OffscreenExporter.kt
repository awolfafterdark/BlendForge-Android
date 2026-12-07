package com.blendforge.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.blendforge.model.BlendModeType
import com.blendforge.model.LayerAdjustments
import com.blendforge.model.LayerData
import com.blendforge.model.ProjectState
import kotlin.math.roundToInt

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
        if (mask != null && mask.size == w * h) {
            val pixels = IntArray(w * h)
            out.getPixels(pixels, 0, w, 0, 0, w, h)
            for (i in pixels.indices) {
                val origA = (pixels[i] ushr 24) and 0xFF
                val maskA = mask[i].toInt() and 0xFF
                val combinedA = ((origA * maskA) / 255)
                pixels[i] = (combinedA shl 24) or (pixels[i] and 0x00FFFFFF)
            }
            out.setPixels(pixels, 0, w, 0, 0, w, h)
        }
        return out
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
                BlendModeType.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
                BlendModeType.DARKEN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
                BlendModeType.LIGHTEN -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
                else -> null
            }
        }

        val m = Matrix()
        if (layer.isBackground) {
            m.setScale(outW.toFloat() / layerBitmap.width, outH.toFloat() / layerBitmap.height)
            canvas.drawBitmap(layerBitmap, m, paint)
            return
        }

        val baseFitScale = outH.toFloat() / layerBitmap.height.coerceAtLeast(1)
        val t = layer.transform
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
        canvas.drawBitmap(layerBitmap, m, paint)
    }

    private fun buildAdjustmentMatrix(adj: LayerAdjustments): ColorMatrix {
        val cm = ColorMatrix()
        val sat = ColorMatrix().apply { setSaturation((1f + adj.saturation).coerceIn(0f, 2.5f)) }
        cm.postConcat(sat)

        val c = 1f + adj.contrast * 0.85f
        val b = adj.brightness * 128f + (1f - c) * 128f + adj.shadowRecovery * 24f
        val tempShift = adj.colorTemp * 40f
        val tintShift = adj.tint * 35f

        val tone = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, b + tempShift - tintShift * 0.5f,
                0f, c, 0f, 0f, b + tintShift,
                0f, 0f, c, 0f, b - tempShift - tintShift * 0.5f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(tone)
        return cm
    }
}
