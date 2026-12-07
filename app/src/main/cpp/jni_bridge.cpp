#include <jni.h>
#include <android/bitmap.h>
#include "blendforge_core.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyBrushStroke(
    JNIEnv* env, jobject,
    jbyteArray maskArray,
    jobject sourceBitmap,
    jint width, jint height,
    jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloat radius, jfloat softness, jfloat opacity,
    jint tipType, jboolean eraseMode, jboolean edgeSnap, jint seed
) {
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);
    if (!maskPtr) return;

    void* srcPixels = nullptr;
    if (sourceBitmap != nullptr && edgeSnap) {
        AndroidBitmap_lockPixels(env, sourceBitmap, &srcPixels);
    }

    blendforge::applyBrushStroke(
        reinterpret_cast<uint8_t*>(maskPtr),
        reinterpret_cast<const uint8_t*>(srcPixels),
        width, height,
        x0, y0, x1, y1,
        radius, softness, opacity,
        tipType, eraseMode == JNI_TRUE, edgeSnap == JNI_TRUE,
        static_cast<uint32_t>(seed)
    );

    if (srcPixels != nullptr) {
        AndroidBitmap_unlockPixels(env, sourceBitmap);
    }
    env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyMaskSmudge(
    JNIEnv* env, jobject,
    jbyteArray maskArray,
    jint width, jint height,
    jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloat radius, jfloat strength
) {
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);
    if (!maskPtr) return;

    blendforge::applyMaskSmudge(
        reinterpret_cast<uint8_t*>(maskPtr),
        width, height, x0, y0, x1, y1, radius, strength
    );

    env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyShadeStroke(
    JNIEnv* env, jobject,
    jobject shadeBitmap,
    jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloat radius, jfloat opacity, jboolean isHighlight, jfloat warmth
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, shadeBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, shadeBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    blendforge::applyShadeStroke(
        reinterpret_cast<uint8_t*>(pixels),
        static_cast<int32_t>(info.width),
        static_cast<int32_t>(info.height),
        x0, y0, x1, y1, radius, opacity, isHighlight == JNI_TRUE, warmth
    );

    AndroidBitmap_unlockPixels(env, shadeBitmap);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyEdgeDefringe(
    JNIEnv* env, jobject,
    jobject rgbaBitmap,
    jbyteArray maskArray,
    jfloat strength,
    jint radius
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, rgbaBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, rgbaBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);

    if (maskPtr) {
        blendforge::applyEdgeDefringe(
            reinterpret_cast<uint8_t*>(pixels),
            reinterpret_cast<const uint8_t*>(maskPtr),
            static_cast<int32_t>(info.width),
            static_cast<int32_t>(info.height),
            strength, radius
        );
        env->ReleaseByteArrayElements(maskArray, maskPtr, JNI_ABORT);
    }
    AndroidBitmap_unlockPixels(env, rgbaBitmap);
}

JNIEXPORT jfloatArray JNICALL
Java_com_blendforge_engine_NativeBridge_nativeComputePatchColorMatch(
    JNIEnv* env, jobject,
    jobject bgBitmap, jfloat bgCx, jfloat bgCy, jfloat bgRadius,
    jobject fgBitmap, jbyteArray fgMaskArray, jfloat fgCx, jfloat fgCy, jfloat fgRadius
) {
    jfloatArray out = env->NewFloatArray(5);
    float zeros[5] = {0, 0, 0, 0, 0};

    AndroidBitmapInfo bgInfo, fgInfo;
    if (AndroidBitmap_getInfo(env, bgBitmap, &bgInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, fgBitmap, &fgInfo) != ANDROID_BITMAP_RESULT_SUCCESS) {
        env->SetFloatArrayRegion(out, 0, 5, zeros);
        return out;
    }

    void* bgPixels = nullptr;
    void* fgPixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bgBitmap, &bgPixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        env->SetFloatArrayRegion(out, 0, 5, zeros);
        return out;
    }
    if (AndroidBitmap_lockPixels(env, fgBitmap, &fgPixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, bgBitmap);
        env->SetFloatArrayRegion(out, 0, 5, zeros);
        return out;
    }

    jbyte* maskPtr = fgMaskArray ? env->GetByteArrayElements(fgMaskArray, nullptr) : nullptr;

    blendforge::PatchMatchResult r = blendforge::computePatchColorMatch(
        reinterpret_cast<const uint8_t*>(bgPixels), static_cast<int32_t>(bgInfo.width), static_cast<int32_t>(bgInfo.height),
        bgCx, bgCy, bgRadius,
        reinterpret_cast<const uint8_t*>(fgPixels), reinterpret_cast<const uint8_t*>(maskPtr),
        static_cast<int32_t>(fgInfo.width), static_cast<int32_t>(fgInfo.height),
        fgCx, fgCy, fgRadius
    );

    if (maskPtr) env->ReleaseByteArrayElements(fgMaskArray, maskPtr, JNI_ABORT);
    AndroidBitmap_unlockPixels(env, fgBitmap);
    AndroidBitmap_unlockPixels(env, bgBitmap);

    float vals[5] = {r.brightnessDelta, r.contrastDelta, r.saturationDelta, r.colorTempDelta, r.tintDelta};
    env->SetFloatArrayRegion(out, 0, 5, vals);
    return out;
}

JNIEXPORT jfloat JNICALL
Java_com_blendforge_engine_NativeBridge_nativeEstimateGrainLevel(
    JNIEnv* env, jobject,
    jobject bitmap
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return 0.0f;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return 0.0f;

    float g = blendforge::estimateGrainLevel(
        reinterpret_cast<const uint8_t*>(pixels),
        static_cast<int32_t>(info.width),
        static_cast<int32_t>(info.height)
    );
    AndroidBitmap_unlockPixels(env, bitmap);
    return g;
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyFurExtend(
    JNIEnv* env, jobject,
    jobject rgbaBitmap,
    jbyteArray maskArray,
    jfloat srcX, jfloat srcY,
    jfloat dstX0, jfloat dstY0, jfloat dstX1, jfloat dstY1,
    jfloat radius, jfloat opacity, jint seed
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, rgbaBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, rgbaBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);

    if (maskPtr) {
        blendforge::applyFrequencySeparatedFurExtend(
            reinterpret_cast<uint8_t*>(pixels),
            reinterpret_cast<uint8_t*>(maskPtr),
            static_cast<int32_t>(info.width),
            static_cast<int32_t>(info.height),
            srcX, srcY, dstX0, dstY0, dstX1, dstY1,
            radius, opacity, static_cast<uint32_t>(seed)
        );
        env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
    }
    AndroidBitmap_unlockPixels(env, rgbaBitmap);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyBackgroundHeal(
    JNIEnv* env, jobject,
    jobject bgBitmap,
    jbyteArray healMaskArray,
    jint iterations
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bgBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bgBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    jbyte* maskPtr = env->GetByteArrayElements(healMaskArray, nullptr);

    if (maskPtr) {
        blendforge::applyBackgroundHeal(
            reinterpret_cast<uint8_t*>(pixels),
            reinterpret_cast<const uint8_t*>(maskPtr),
            static_cast<int32_t>(info.width),
            static_cast<int32_t>(info.height),
            iterations
        );
        env->ReleaseByteArrayElements(healMaskArray, maskPtr, JNI_ABORT);
    }
    AndroidBitmap_unlockPixels(env, bgBitmap);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplySeamMelt(
    JNIEnv* env, jobject,
    jobject fgBitmap,
    jbyteArray fgMaskArray,
    jobject bgBitmap,
    jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloat radius, jfloat strength
) {
    AndroidBitmapInfo fgInfo, bgInfo;
    if (AndroidBitmap_getInfo(env, fgBitmap, &fgInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, bgBitmap, &bgInfo) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    if (fgInfo.width != bgInfo.width || fgInfo.height != bgInfo.height) return;

    void* fgPixels = nullptr;
    void* bgPixels = nullptr;
    if (AndroidBitmap_lockPixels(env, fgBitmap, &fgPixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    if (AndroidBitmap_lockPixels(env, bgBitmap, &bgPixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, fgBitmap);
        return;
    }
    jbyte* maskPtr = env->GetByteArrayElements(fgMaskArray, nullptr);

    if (maskPtr) {
        blendforge::applySeamMelt(
            reinterpret_cast<uint8_t*>(fgPixels),
            reinterpret_cast<const uint8_t*>(maskPtr),
            reinterpret_cast<const uint8_t*>(bgPixels),
            static_cast<int32_t>(fgInfo.width),
            static_cast<int32_t>(fgInfo.height),
            x0, y0, x1, y1, radius, strength
        );
        env->ReleaseByteArrayElements(fgMaskArray, maskPtr, JNI_ABORT);
    }

    AndroidBitmap_unlockPixels(env, bgBitmap);
    AndroidBitmap_unlockPixels(env, fgBitmap);
}

} // extern "C"

extern "C" {

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyLiquifyPush(
    JNIEnv* env, jobject,
    jobject rgbaBitmap,
    jbyteArray maskArray,
    jfloat x0, jfloat y0, jfloat x1, jfloat y1,
    jfloat radius, jfloat strength
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, rgbaBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, rgbaBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    jbyte* maskPtr = maskArray ? env->GetByteArrayElements(maskArray, nullptr) : nullptr;

    blendforge::applyLiquifyPush(
        reinterpret_cast<uint8_t*>(pixels),
        reinterpret_cast<uint8_t*>(maskPtr),
        static_cast<int32_t>(info.width),
        static_cast<int32_t>(info.height),
        x0, y0, x1, y1, radius, strength
    );

    if (maskPtr) env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
    AndroidBitmap_unlockPixels(env, rgbaBitmap);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyMaskMorphology(
    JNIEnv* env, jobject,
    jbyteArray maskArray,
    jint width, jint height,
    jint expandRadius, jint featherRadius
) {
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);
    if (!maskPtr) return;
    blendforge::applyMaskMorphology(
        reinterpret_cast<uint8_t*>(maskPtr),
        width, height, expandRadius, featherRadius
    );
    env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
}

JNIEXPORT void JNICALL
Java_com_blendforge_engine_NativeBridge_nativeApplyFlowFurSynthesis(
    JNIEnv* env, jobject,
    jobject rgbaBitmap,
    jbyteArray maskArray,
    jbyteArray gapMaskArray,
    jfloat flowDx, jfloat flowDy, jint seed
) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, rgbaBitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, rgbaBitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    jbyte* maskPtr = env->GetByteArrayElements(maskArray, nullptr);
    jbyte* gapPtr = env->GetByteArrayElements(gapMaskArray, nullptr);

    if (maskPtr && gapPtr) {
        blendforge::applyFlowGuidedFurSynthesis(
            reinterpret_cast<uint8_t*>(pixels),
            reinterpret_cast<uint8_t*>(maskPtr),
            reinterpret_cast<const uint8_t*>(gapPtr),
            static_cast<int32_t>(info.width),
            static_cast<int32_t>(info.height),
            flowDx, flowDy, static_cast<uint32_t>(seed)
        );
    }
    if (gapPtr) env->ReleaseByteArrayElements(gapMaskArray, gapPtr, JNI_ABORT);
    if (maskPtr) env->ReleaseByteArrayElements(maskArray, maskPtr, 0);
    AndroidBitmap_unlockPixels(env, rgbaBitmap);
}

} // extern "C"
