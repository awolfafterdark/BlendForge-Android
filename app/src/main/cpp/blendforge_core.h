#ifndef BLENDFORGE_CORE_H
#define BLENDFORGE_CORE_H

#include <cstdint>

namespace blendforge {

enum BrushTipType : int32_t {
    BRUSH_HARD_CIRCLE = 0,
    BRUSH_SOFT_CIRCLE = 1,
    BRUSH_SHORT_FUR = 2,
    BRUSH_WISPY_FUR = 3,
    BRUSH_CLUMPED_TUFT = 4,
    BRUSH_FINE_SCATTER = 5
};

struct PatchMatchResult {
    float brightnessDelta;
    float contrastDelta;
    float saturationDelta;
    float colorTempDelta;
    float tintDelta;
};

void applyBrushStroke(
    uint8_t* maskData,
    const uint8_t* sourceRgba,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float softness,
    float opacity,
    int32_t tipType,
    bool eraseMode,
    bool edgeSnap,
    uint32_t seed
);

void applyMaskSmudge(
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float strength
);

void applyShadeStroke(
    uint8_t* shadeRgba,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float opacity,
    bool isHighlight,
    float warmth
);

void applyEdgeDefringe(
    uint8_t* rgbaData,
    const uint8_t* maskData,
    int32_t width,
    int32_t height,
    float strength,
    int32_t radius
);

PatchMatchResult computePatchColorMatch(
    const uint8_t* bgRgba, int32_t bgW, int32_t bgH,
    float bgCx, float bgCy, float bgRadius,
    const uint8_t* fgRgba, const uint8_t* fgMask, int32_t fgW, int32_t fgH,
    float fgCx, float fgCy, float fgRadius
);

float estimateGrainLevel(
    const uint8_t* rgbaData,
    int32_t width,
    int32_t height
);

void applyFrequencySeparatedFurExtend(
    uint8_t* rgbaData,
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    float srcX, float srcY,
    float dstX0, float dstY0,
    float dstX1, float dstY1,
    float radius,
    float opacity,
    uint32_t seed
);

void applyBackgroundHeal(
    uint8_t* bgRgba,
    const uint8_t* healMask,
    int32_t width,
    int32_t height,
    int32_t iterations
);

void applySeamMelt(
    uint8_t* fgRgba,
    const uint8_t* fgMask,
    const uint8_t* bgRgba,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float strength
);

// --- Phase 2/3 Advanced Organic & Hybrid Tools ---

void applyLiquifyPush(
    uint8_t* rgbaData,
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float strength
);

void applyMaskMorphology(
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    int32_t expandRadius,   // >0 dilates (expands), <0 erodes (contracts)
    int32_t featherRadius   // >=0 separable Gaussian-like feather blur
);

void applyFlowGuidedFurSynthesis(
    uint8_t* rgbaData,
    uint8_t* maskData,
    const uint8_t* gapMask,
    int32_t width,
    int32_t height,
    float flowDx,
    float flowDy,
    uint32_t seed
);

} // namespace blendforge

#endif // BLENDFORGE_CORE_H
