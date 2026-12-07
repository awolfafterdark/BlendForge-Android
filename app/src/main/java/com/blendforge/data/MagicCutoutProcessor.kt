package com.blendforge.data

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

object MagicCutoutProcessor {

    suspend fun extractForegroundMask(
        bitmap: Bitmap,
        cropRectNormalized: RectF? = null,
        softnessBoost: Float = 0.15f
    ): ByteArray = withContext(Dispatchers.Default) {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()

        val segmenter = SubjectSegmentation.getClient(options)
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width
        val h = bitmap.height
        val mask = ByteArray(w * h)

        try {
            val result = segmenter.process(inputImage).await()
            val confBuffer = result.foregroundConfidenceMask
            if (confBuffer != null) {
                confBuffer.rewind()
                for (y in 0 until h) {
                    val ny = y.toFloat() / h.coerceAtLeast(1)
                    for (x in 0 until w) {
                        val conf = confBuffer.get()
                        val nx = x.toFloat() / w.coerceAtLeast(1)
                        val insideCrop = cropRectNormalized == null ||
                            (nx >= cropRectNormalized.left && nx <= cropRectNormalized.right &&
                             ny >= cropRectNormalized.top && ny <= cropRectNormalized.bottom)

                        val shaped = if (!insideCrop) {
                            0f
                        } else {
                            val lo = 0.12f * (1f - softnessBoost)
                            val hi = 0.86f
                            ((conf - lo) / (hi - lo)).coerceIn(0f, 1f)
                        }
                        mask[y * w + x] = (shaped * 255f).roundToInt().coerceIn(0, 255).toByte()
                    }
                }
            } else {
                mask.fill(0xFF.toByte())
            }
        } catch (_: Exception) {
            for (y in 0 until h) {
                val ny = y.toFloat() / h.coerceAtLeast(1)
                for (x in 0 until w) {
                    val nx = x.toFloat() / w.coerceAtLeast(1)
                    val inside = cropRectNormalized == null ||
                        (nx >= cropRectNormalized.left && nx <= cropRectNormalized.right &&
                         ny >= cropRectNormalized.top && ny <= cropRectNormalized.bottom)
                    mask[y * w + x] = if (inside) 0xFF.toByte() else 0x00.toByte()
                }
            }
        } finally {
            segmenter.close()
        }
        mask
    }
}
