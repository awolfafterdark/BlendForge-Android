package com.blendforge.engine

import android.graphics.Bitmap

data class PatchMatchDeltas(
    val brightnessDelta: Float,
    val contrastDelta: Float,
    val saturationDelta: Float,
    val colorTempDelta: Float,
    val tintDelta: Float
)

object NativeBridge {
    init {
        System.loadLibrary("blendforge_native")
    }

    private external fun nativeApplyBrushStroke(
        maskArray: ByteArray,
        sourceBitmap: Bitmap?,
        width: Int,
        height: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        softness: Float,
        opacity: Float,
        tipType: Int,
        eraseMode: Boolean,
        edgeSnap: Boolean,
        seed: Int
    )

    private external fun nativeApplyMaskSmudge(
        maskArray: ByteArray,
        width: Int,
        height: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    )

    private external fun nativeApplyShadeStroke(
        shadeBitmap: Bitmap,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        opacity: Float,
        isHighlight: Boolean,
        warmth: Float
    )

    private external fun nativeApplyEdgeDefringe(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        strength: Float,
        radius: Int
    )

    private external fun nativeComputePatchColorMatch(
        bgBitmap: Bitmap,
        bgCx: Float,
        bgCy: Float,
        bgRadius: Float,
        fgBitmap: Bitmap,
        fgMaskArray: ByteArray?,
        fgCx: Float,
        fgCy: Float,
        fgRadius: Float
    ): FloatArray

    private external fun nativeEstimateGrainLevel(bitmap: Bitmap): Float

    private external fun nativeApplyFurExtend(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        srcX: Float,
        srcY: Float,
        dstX0: Float,
        dstY0: Float,
        dstX1: Float,
        dstY1: Float,
        radius: Float,
        opacity: Float,
        seed: Int
    )

    private external fun nativeApplyBackgroundHeal(
        bgBitmap: Bitmap,
        healMaskArray: ByteArray,
        iterations: Int
    )

    private external fun nativeApplySeamMelt(
        fgBitmap: Bitmap,
        fgMaskArray: ByteArray,
        bgBitmap: Bitmap,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    )

    private external fun nativeApplyLiquifyPush(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray?,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    )

    private external fun nativeApplyMaskMorphology(
        maskArray: ByteArray,
        width: Int,
        height: Int,
        expandRadius: Int,
        featherRadius: Int
    )

    private external fun nativeApplyFlowFurSynthesis(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        gapMaskArray: ByteArray,
        flowDx: Float,
        flowDy: Float,
        seed: Int
    )

    fun applyBrushStroke(
        maskArray: ByteArray,
        sourceBitmap: Bitmap?,
        width: Int,
        height: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        softness: Float,
        opacity: Float,
        tipType: Int,
        eraseMode: Boolean,
        edgeSnap: Boolean,
        seed: Int
    ) = nativeApplyBrushStroke(
        maskArray, sourceBitmap, width, height,
        x0, y0, x1, y1, radius, softness, opacity,
        tipType, eraseMode, edgeSnap, seed
    )

    fun applyMaskSmudge(
        maskArray: ByteArray,
        width: Int,
        height: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    ) = nativeApplyMaskSmudge(maskArray, width, height, x0, y0, x1, y1, radius, strength)

    fun applyShadeStroke(
        shadeBitmap: Bitmap,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        opacity: Float,
        isHighlight: Boolean,
        warmth: Float
    ) = nativeApplyShadeStroke(shadeBitmap, x0, y0, x1, y1, radius, opacity, isHighlight, warmth)

    fun applyEdgeDefringe(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        strength: Float,
        radius: Int = 8
    ) = nativeApplyEdgeDefringe(rgbaBitmap, maskArray, strength, radius)

    fun computePatchColorMatch(
        bgBitmap: Bitmap,
        bgCx: Float,
        bgCy: Float,
        bgRadius: Float,
        fgBitmap: Bitmap,
        fgMaskArray: ByteArray?,
        fgCx: Float,
        fgCy: Float,
        fgRadius: Float
    ): PatchMatchDeltas {
        val raw = nativeComputePatchColorMatch(
            bgBitmap, bgCx, bgCy, bgRadius,
            fgBitmap, fgMaskArray, fgCx, fgCy, fgRadius
        )
        return PatchMatchDeltas(
            brightnessDelta = raw.getOrElse(0) { 0f },
            contrastDelta = raw.getOrElse(1) { 0f },
            saturationDelta = raw.getOrElse(2) { 0f },
            colorTempDelta = raw.getOrElse(3) { 0f },
            tintDelta = raw.getOrElse(4) { 0f }
        )
    }

    fun estimateGrainLevel(bitmap: Bitmap): Float = nativeEstimateGrainLevel(bitmap)

    fun applyFurExtend(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        srcX: Float,
        srcY: Float,
        dstX0: Float,
        dstY0: Float,
        dstX1: Float,
        dstY1: Float,
        radius: Float,
        opacity: Float,
        seed: Int
    ) = nativeApplyFurExtend(
        rgbaBitmap, maskArray, srcX, srcY, dstX0, dstY0, dstX1, dstY1, radius, opacity, seed
    )

    fun applyBackgroundHeal(
        bgBitmap: Bitmap,
        healMaskArray: ByteArray,
        iterations: Int = 36
    ) = nativeApplyBackgroundHeal(bgBitmap, healMaskArray, iterations)

    fun applySeamMelt(
        fgBitmap: Bitmap,
        fgMaskArray: ByteArray,
        bgBitmap: Bitmap,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    ) = nativeApplySeamMelt(fgBitmap, fgMaskArray, bgBitmap, x0, y0, x1, y1, radius, strength)

    fun applyLiquifyPush(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray?,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        strength: Float
    ) = nativeApplyLiquifyPush(rgbaBitmap, maskArray, x0, y0, x1, y1, radius, strength)

    fun applyMaskMorphology(
        maskArray: ByteArray,
        width: Int,
        height: Int,
        expandRadius: Int,
        featherRadius: Int
    ) = nativeApplyMaskMorphology(maskArray, width, height, expandRadius, featherRadius)

    fun applyFlowFurSynthesis(
        rgbaBitmap: Bitmap,
        maskArray: ByteArray,
        gapMaskArray: ByteArray,
        flowDx: Float,
        flowDy: Float,
        seed: Int
    ) = nativeApplyFlowFurSynthesis(rgbaBitmap, maskArray, gapMaskArray, flowDx, flowDy, seed)
}
