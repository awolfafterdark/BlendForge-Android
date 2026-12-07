#include "blendforge_core.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <vector>

namespace blendforge {

namespace {

inline float clampf(float v, float lo, float hi) {
    return std::max(lo, std::min(hi, v));
}

inline int32_t clampi(int32_t v, int32_t lo, int32_t hi) {
    return std::max(lo, std::min(hi, v));
}

inline uint8_t floatToByte(float v) {
    return static_cast<uint8_t>(clampf(v + 0.5f, 0.0f, 255.0f));
}

inline float hash21(float x, float y, uint32_t seed) {
    uint32_t h = static_cast<uint32_t>(std::floor(x) * 374761393.0f) ^
                 static_cast<uint32_t>(std::floor(y) * 668265263.0f) ^
                 (seed * 1442695041u);
    h = (h ^ (h >> 13)) * 1274126177u;
    h = h ^ (h >> 16);
    return static_cast<float>(h & 0x00FFFFFFu) / static_cast<float>(0x01000000u);
}

float evaluateTipAlpha(float lx, float ly, float softness, int32_t tipType, uint32_t seed) {
    float r = std::sqrt(lx * lx + ly * ly);
    if (r >= 1.0f) return 0.0f;

    float edgeStart = clampf(1.0f - softness, 0.0f, 0.98f);
    float radialFalloff = (r <= edgeStart)
        ? 1.0f
        : clampf(1.0f - (r - edgeStart) / std::max(0.02f, 1.0f - edgeStart), 0.0f, 1.0f);
    radialFalloff = radialFalloff * radialFalloff * (3.0f - 2.0f * radialFalloff);

    switch (tipType) {
        case BRUSH_HARD_CIRCLE: {
            float hardStart = 0.85f;
            return (r <= hardStart) ? 1.0f : clampf((1.0f - r) / 0.15f, 0.0f, 1.0f);
        }
        case BRUSH_SOFT_CIRCLE:
            return radialFalloff;

        case BRUSH_SHORT_FUR: {
            float phase = hash21(7.0f, 13.0f, seed);
            float strandCoord = (ly + 1.0f) * 14.0f + phase;
            float strandIdx = std::floor(strandCoord);
            float strandFrac = strandCoord - strandIdx;
            float strandSeed = hash21(strandIdx, 1.0f, seed);
            float strandLen = 0.45f + 0.55f * strandSeed;
            float along = std::fabs(lx) / strandLen;
            if (along > 1.0f) return 0.0f;
            float strandProfile = std::sin(strandFrac * 3.14159265f);
            float taper = 1.0f - along * along;
            return clampf(strandProfile * taper * radialFalloff * 1.4f, 0.0f, 1.0f);
        }

        case BRUSH_WISPY_FUR: {
            float bend = 0.18f * std::sin(lx * 3.14159265f + static_cast<float>(seed % 17));
            float strandCoord = (ly + bend + 1.0f) * 9.0f;
            float strandIdx = std::floor(strandCoord);
            float strandFrac = strandCoord - strandIdx;
            float w = hash21(strandIdx, 3.0f, seed);
            if (w < 0.25f) return 0.0f;
            float width = 0.35f + 0.35f * w;
            float d = std::fabs(strandFrac - 0.5f) / width;
            if (d >= 1.0f) return 0.0f;
            float tipTaper = clampf(1.0f - std::fabs(lx), 0.0f, 1.0f);
            return clampf((1.0f - d * d) * tipTaper * radialFalloff * 1.6f, 0.0f, 1.0f);
        }

        case BRUSH_CLUMPED_TUFT: {
            float angle = std::atan2(ly, lx);
            float tuftWave = 0.5f + 0.5f * std::cos(angle * 7.0f + static_cast<float>(seed % 11));
            float fineWave = 0.5f + 0.5f * std::sin((ly + 1.0f) * 26.0f + lx * 4.0f);
            float combined = tuftWave * (0.45f + 0.55f * fineWave);
            float mask = clampf((combined - 0.22f) / 0.78f, 0.0f, 1.0f);
            return mask * radialFalloff;
        }

        case BRUSH_FINE_SCATTER: {
            float gx = (lx + 1.0f) * 10.0f;
            float gy = (ly + 1.0f) * 10.0f;
            float h = hash21(gx, gy, seed);
            if (h < 0.62f) return 0.0f;
            float fx = (gx - std::floor(gx)) - 0.5f;
            float fy = (gy - std::floor(gy)) - 0.5f;
            float dotR = std::sqrt(fx * fx + fy * fy) * 2.4f;
            return clampf(1.0f - dotR, 0.0f, 1.0f) * radialFalloff;
        }

        default:
            return radialFalloff;
    }
}

} // namespace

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
) {
    if (!maskData || width <= 0 || height <= 0 || radius < 0.5f) return;

    float dx = x1 - x0;
    float dy = y1 - y0;
    float dist = std::sqrt(dx * dx + dy * dy);
    float angle = (dist > 0.5f) ? std::atan2(dy, dx) : 0.0f;
    float cosA = std::cos(-angle);
    float sinA = std::sin(-angle);

    float spacing = std::max(1.0f, radius * (tipType >= BRUSH_SHORT_FUR ? 0.28f : 0.22f));
    int32_t steps = std::max(1, static_cast<int32_t>(std::ceil(dist / spacing)));

    for (int32_t s = 0; s <= steps; ++s) {
        float t = (steps == 0) ? 0.0f : static_cast<float>(s) / static_cast<float>(steps);
        float cx = x0 + dx * t;
        float cy = y0 + dy * t;

        uint32_t stepSeed = seed + static_cast<uint32_t>(s) * 2654435761u;
        float rScale = (tipType >= BRUSH_SHORT_FUR)
            ? (0.90f + 0.20f * hash21(cx, cy, stepSeed))
            : 1.0f;
        float effRadius = radius * rScale;

        int32_t minX = clampi(static_cast<int32_t>(std::floor(cx - effRadius)), 0, width - 1);
        int32_t maxX = clampi(static_cast<int32_t>(std::ceil(cx + effRadius)), 0, width - 1);
        int32_t minY = clampi(static_cast<int32_t>(std::floor(cy - effRadius)), 0, height - 1);
        int32_t maxY = clampi(static_cast<int32_t>(std::ceil(cy + effRadius)), 0, height - 1);

        float refR = 0.0f, refG = 0.0f, refB = 0.0f;
        bool useEdgeSnap = edgeSnap && (sourceRgba != nullptr);
        if (useEdgeSnap) {
            int32_t rcx = clampi(static_cast<int32_t>(cx), 0, width - 1);
            int32_t rcy = clampi(static_cast<int32_t>(cy), 0, height - 1);
            const uint8_t* p = sourceRgba + (rcy * width + rcx) * 4;
            refR = p[0];
            refG = p[1];
            refB = p[2];
        }

        float invR = 1.0f / std::max(1.0f, effRadius);
        for (int32_t py = minY; py <= maxY; ++py) {
            float ry = (static_cast<float>(py) - cy) * invR;
            for (int32_t px = minX; px <= maxX; ++px) {
                float rx = (static_cast<float>(px) - cx) * invR;
                float lx = rx * cosA - ry * sinA;
                float ly = rx * sinA + ry * cosA;

                float tipAlpha = evaluateTipAlpha(lx, ly, softness, tipType, stepSeed);
                if (tipAlpha <= 0.001f) continue;

                float weight = tipAlpha * opacity;

                if (useEdgeSnap) {
                    const uint8_t* sp = sourceRgba + (py * width + px) * 4;
                    float dr = static_cast<float>(sp[0]) - refR;
                    float dg = static_cast<float>(sp[1]) - refG;
                    float db = static_cast<float>(sp[2]) - refB;
                    float colorDistSq = (dr * dr + dg * dg + db * db) / (255.0f * 255.0f * 3.0f);
                    float edgeWeight = std::exp(-colorDistSq / 0.025f);
                    weight *= edgeWeight;
                }

                int32_t idx = py * width + px;
                float cur = static_cast<float>(maskData[idx]) / 255.0f;
                float next = eraseMode
                    ? cur * (1.0f - weight)
                    : cur + (1.0f - cur) * weight;
                maskData[idx] = floatToByte(next * 255.0f);
            }
        }
    }
}

void applyMaskSmudge(
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float strength
) {
    if (!maskData || width <= 0 || height <= 0 || radius < 1.0f) return;

    float dx = x1 - x0;
    float dy = y1 - y0;
    float dist = std::sqrt(dx * dx + dy * dy);
    if (dist < 0.5f) return;

    float ux = dx / dist;
    float uy = dy / dist;
    float pull = std::min(dist, radius * 0.65f);

    int32_t minX = clampi(static_cast<int32_t>(std::floor(std::min(x0, x1) - radius)), 0, width - 1);
    int32_t maxX = clampi(static_cast<int32_t>(std::ceil(std::max(x0, x1) + radius)), 0, width - 1);
    int32_t minY = clampi(static_cast<int32_t>(std::floor(std::min(y0, y1) - radius)), 0, height - 1);
    int32_t maxY = clampi(static_cast<int32_t>(std::ceil(std::max(y0, y1) + radius)), 0, height - 1);

    int32_t bw = maxX - minX + 1;
    int32_t bh = maxY - minY + 1;
    std::vector<uint8_t> snapshot(static_cast<size_t>(bw * bh));
    for (int32_t y = 0; y < bh; ++y) {
        std::memcpy(
            snapshot.data() + y * bw,
            maskData + (minY + y) * width + minX,
            static_cast<size_t>(bw)
        );
    }

    float invR = 1.0f / radius;
    for (int32_t py = minY; py <= maxY; ++py) {
        for (int32_t px = minX; px <= maxX; ++px) {
            float ddx = static_cast<float>(px) - x1;
            float ddy = static_cast<float>(py) - y1;
            float r = std::sqrt(ddx * ddx + ddy * ddy) * invR;
            if (r >= 1.0f) continue;

            float falloff = (1.0f - r * r);
            falloff *= falloff;
            float sx = clampf(static_cast<float>(px) - ux * pull * falloff, static_cast<float>(minX), static_cast<float>(maxX));
            float sy = clampf(static_cast<float>(py) - uy * pull * falloff, static_cast<float>(minY), static_cast<float>(maxY));

            int32_t ix = clampi(static_cast<int32_t>(sx) - minX, 0, bw - 1);
            int32_t iy = clampi(static_cast<int32_t>(sy) - minY, 0, bh - 1);
            float sampled = static_cast<float>(snapshot[iy * bw + ix]);
            float cur = static_cast<float>(maskData[py * width + px]);
            float w = clampf(strength * falloff, 0.0f, 0.95f);
            maskData[py * width + px] = floatToByte(cur * (1.0f - w) + sampled * w);
        }
    }
}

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
) {
    if (!shadeRgba || width <= 0 || height <= 0 || radius < 1.0f) return;

    float dx = x1 - x0;
    float dy = y1 - y0;
    float dist = std::sqrt(dx * dx + dy * dy);
    int32_t steps = std::max(1, static_cast<int32_t>(std::ceil(dist / std::max(1.0f, radius * 0.25f))));

    float targetR = isHighlight ? (220.0f + 35.0f * clampf(warmth, -1.0f, 1.0f)) : (30.0f + 15.0f * warmth);
    float targetG = isHighlight ? 215.0f : 30.0f;
    float targetB = isHighlight ? (220.0f - 35.0f * clampf(warmth, -1.0f, 1.0f)) : (35.0f - 15.0f * warmth);

    for (int32_t s = 0; s <= steps; ++s) {
        float t = (steps == 0) ? 0.0f : static_cast<float>(s) / static_cast<float>(steps);
        float cx = x0 + dx * t;
        float cy = y0 + dy * t;

        int32_t minX = clampi(static_cast<int32_t>(std::floor(cx - radius)), 0, width - 1);
        int32_t maxX = clampi(static_cast<int32_t>(std::ceil(cx + radius)), 0, width - 1);
        int32_t minY = clampi(static_cast<int32_t>(std::floor(cy - radius)), 0, height - 1);
        int32_t maxY = clampi(static_cast<int32_t>(std::ceil(cy + radius)), 0, height - 1);

        float invR = 1.0f / radius;
        for (int32_t py = minY; py <= maxY; ++py) {
            float ry = (static_cast<float>(py) - cy) * invR;
            for (int32_t px = minX; px <= maxX; ++px) {
                float rx = (static_cast<float>(px) - cx) * invR;
                float r = std::sqrt(rx * rx + ry * ry);
                if (r >= 1.0f) continue;

                float falloff = 1.0f - r;
                falloff = falloff * falloff * (3.0f - 2.0f * falloff);
                float w = clampf(falloff * opacity * 0.35f, 0.0f, 0.8f);

                uint8_t* p = shadeRgba + (py * width + px) * 4;
                p[0] = floatToByte(p[0] * (1.0f - w) + targetR * w);
                p[1] = floatToByte(p[1] * (1.0f - w) + targetG * w);
                p[2] = floatToByte(p[2] * (1.0f - w) + targetB * w);
                p[3] = floatToByte(std::min(255.0f, p[3] + w * 255.0f));
            }
        }
    }
}

void applyEdgeDefringe(
    uint8_t* rgbaData,
    const uint8_t* maskData,
    int32_t width,
    int32_t height,
    float strength,
    int32_t radius
) {
    if (!rgbaData || !maskData || width <= 0 || height <= 0 || strength <= 0.001f) return;

    int32_t r = clampi(radius, 2, 16);
    std::vector<uint8_t> srcCopy(rgbaData, rgbaData + static_cast<size_t>(width) * height * 4);

    for (int32_t y = 0; y < height; ++y) {
        for (int32_t x = 0; x < width; ++x) {
            uint8_t a = maskData[y * width + x];
            if (a == 0 || a >= 242) continue;

            float sumR = 0.0f, sumG = 0.0f, sumB = 0.0f, sumW = 0.0f;
            int32_t y0 = std::max(0, y - r);
            int32_t y1 = std::min(height - 1, y + r);
            int32_t x0 = std::max(0, x - r);
            int32_t x1 = std::min(width - 1, x + r);

            int32_t step = (r > 6) ? 2 : 1;
            for (int32_t ny = y0; ny <= y1; ny += step) {
                for (int32_t nx = x0; nx <= x1; nx += step) {
                    uint8_t na = maskData[ny * width + nx];
                    if (na < 238) continue;
                    float d2 = static_cast<float>((nx - x) * (nx - x) + (ny - y) * (ny - y));
                    float w = 1.0f / (1.0f + d2 * 0.25f);
                    const uint8_t* np = srcCopy.data() + (ny * width + nx) * 4;
                    sumR += np[0] * w;
                    sumG += np[1] * w;
                    sumB += np[2] * w;
                    sumW += w;
                }
            }

            if (sumW > 0.001f) {
                float intR = sumR / sumW;
                float intG = sumG / sumW;
                float intB = sumB / sumW;

                uint8_t* p = rgbaData + (y * width + x) * 4;
                float origLum = 0.299f * p[0] + 0.587f * p[1] + 0.114f * p[2];
                float intLum = std::max(1.0f, 0.299f * intR + 0.587f * intG + 0.114f * intB);
                float lumScale = clampf(origLum / intLum, 0.55f, 1.45f);

                float cleanR = clampf(intR * lumScale, 0.0f, 255.0f);
                float cleanG = clampf(intG * lumScale, 0.0f, 255.0f);
                float cleanB = clampf(intB * lumScale, 0.0f, 255.0f);

                float edgeFactor = (242.0f - static_cast<float>(a)) / 242.0f;
                float blend = clampf(strength * (0.35f + 0.65f * edgeFactor), 0.0f, 1.0f);

                p[0] = floatToByte(p[0] * (1.0f - blend) + cleanR * blend);
                p[1] = floatToByte(p[1] * (1.0f - blend) + cleanG * blend);
                p[2] = floatToByte(p[2] * (1.0f - blend) + cleanB * blend);
            }
        }
    }
}

PatchMatchResult computePatchColorMatch(
    const uint8_t* bgRgba, int32_t bgW, int32_t bgH,
    float bgCx, float bgCy, float bgRadius,
    const uint8_t* fgRgba, const uint8_t* fgMask, int32_t fgW, int32_t fgH,
    float fgCx, float fgCy, float fgRadius
) {
    PatchMatchResult res{0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
    if (!bgRgba || !fgRgba || bgW <= 0 || bgH <= 0 || fgW <= 0 || fgH <= 0) return res;

    struct Stats {
        float meanL = 0.5f, stdL = 0.2f;
        float meanTemp = 0.0f, meanTint = 0.0f, meanSat = 0.3f;
        int32_t count = 0;
    };

    auto measurePatch = [](const uint8_t* rgba, const uint8_t* mask, int32_t w, int32_t h,
                           float cx, float cy, float r) -> Stats {
        Stats st;
        int32_t x0 = clampi(static_cast<int32_t>(cx - r), 0, w - 1);
        int32_t x1 = clampi(static_cast<int32_t>(cx + r), 0, w - 1);
        int32_t y0 = clampi(static_cast<int32_t>(cy - r), 0, h - 1);
        int32_t y1 = clampi(static_cast<int32_t>(cy + r), 0, h - 1);
        float r2 = r * r;

        double sumL = 0, sumL2 = 0, sumTemp = 0, sumTint = 0, sumSat = 0;
        int32_t n = 0;
        for (int32_t y = y0; y <= y1; ++y) {
            for (int32_t x = x0; x <= x1; ++x) {
                float dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy > r2) continue;
                if (mask && mask[y * w + x] < 128) continue;

                const uint8_t* p = rgba + (y * w + x) * 4;
                float rf = p[0] / 255.0f;
                float gf = p[1] / 255.0f;
                float bf = p[2] / 255.0f;

                float lum = 0.299f * rf + 0.587f * gf + 0.114f * bf;
                float mx = std::max(rf, std::max(gf, bf));
                float mn = std::min(rf, std::min(gf, bf));
                float sat = (mx > 0.001f) ? (mx - mn) / mx : 0.0f;

                sumL += lum;
                sumL2 += lum * lum;
                sumTemp += (rf - bf);
                sumTint += (gf - 0.5f * (rf + bf));
                sumSat += sat;
                ++n;
            }
        }
        if (n > 0) {
            st.count = n;
            st.meanL = static_cast<float>(sumL / n);
            double var = std::max(0.0001, (sumL2 / n) - st.meanL * st.meanL);
            st.stdL = static_cast<float>(std::sqrt(var));
            st.meanTemp = static_cast<float>(sumTemp / n);
            st.meanTint = static_cast<float>(sumTint / n);
            st.meanSat = static_cast<float>(sumSat / n);
        }
        return st;
    };

    Stats bg = measurePatch(bgRgba, nullptr, bgW, bgH, bgCx, bgCy, std::max(4.0f, bgRadius));
    Stats fg = measurePatch(fgRgba, fgMask, fgW, fgH, fgCx, fgCy, std::max(4.0f, fgRadius));
    if (bg.count == 0 || fg.count == 0) return res;

    res.brightnessDelta = clampf((bg.meanL - fg.meanL) * 1.15f, -0.6f, 0.6f);
    res.contrastDelta = clampf((bg.stdL / std::max(0.05f, fg.stdL)) - 1.0f, -0.5f, 0.5f);
    res.colorTempDelta = clampf((bg.meanTemp - fg.meanTemp) * 1.4f, -0.7f, 0.7f);
    res.tintDelta = clampf((bg.meanTint - fg.meanTint) * 1.4f, -0.6f, 0.6f);
    res.saturationDelta = clampf((bg.meanSat - fg.meanSat) * 1.2f, -0.6f, 0.6f);
    return res;
}

float estimateGrainLevel(
    const uint8_t* rgbaData,
    int32_t width,
    int32_t height
) {
    if (!rgbaData || width < 8 || height < 8) return 0.0f;

    int32_t strideX = std::max(2, width / 96);
    int32_t strideY = std::max(2, height / 96);
    double sumAbsLap = 0.0;
    int32_t count = 0;

    auto lumAt = [&](int32_t x, int32_t y) -> float {
        const uint8_t* p = rgbaData + (y * width + x) * 4;
        return (0.299f * p[0] + 0.587f * p[1] + 0.114f * p[2]) / 255.0f;
    };

    for (int32_t y = 2; y < height - 2; y += strideY) {
        for (int32_t x = 2; x < width - 2; x += strideX) {
            float lap = 4.0f * lumAt(x, y)
                      - lumAt(x - 1, y) - lumAt(x + 1, y)
                      - lumAt(x, y - 1) - lumAt(x, y + 1);
            float absLap = std::fabs(lap);
            if (absLap < 0.25f) {
                sumAbsLap += absLap;
                ++count;
            }
        }
    }
    if (count == 0) return 0.0f;
    float avgNoise = static_cast<float>(sumAbsLap / count);
    return clampf((avgNoise - 0.006f) / 0.075f, 0.0f, 1.0f);
}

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
) {
    if (!rgbaData || !maskData || width <= 0 || height <= 0 || radius < 2.0f) return;

    float dx = dstX1 - dstX0;
    float dy = dstY1 - dstY0;
    float dist = std::sqrt(dx * dx + dy * dy);
    float angle = (dist > 0.5f) ? std::atan2(dy, dx) : -1.5708f;
    float cosA = std::cos(-angle);
    float sinA = std::sin(-angle);

    int32_t sr = clampi(static_cast<int32_t>(radius * 0.7f), 4, 32);
    float srcLowR = 0, srcLowG = 0, srcLowB = 0;
    int32_t srcN = 0;
    for (int32_t sy = clampi(static_cast<int32_t>(srcY) - sr, 0, height - 1);
         sy <= clampi(static_cast<int32_t>(srcY) + sr, 0, height - 1); sy += 2) {
        for (int32_t sx = clampi(static_cast<int32_t>(srcX) - sr, 0, width - 1);
             sx <= clampi(static_cast<int32_t>(srcX) + sr, 0, width - 1); sx += 2) {
            const uint8_t* p = rgbaData + (sy * width + sx) * 4;
            srcLowR += p[0]; srcLowG += p[1]; srcLowB += p[2];
            ++srcN;
        }
    }
    if (srcN == 0) return;
    srcLowR /= srcN; srcLowG /= srcN; srcLowB /= srcN;

    int32_t steps = std::max(1, static_cast<int32_t>(std::ceil(dist / std::max(1.5f, radius * 0.3f))));
    for (int32_t s = 0; s <= steps; ++s) {
        float t = (steps == 0) ? 0.0f : static_cast<float>(s) / static_cast<float>(steps);
        float cx = dstX0 + dx * t;
        float cy = dstY0 + dy * t;
        uint32_t stepSeed = seed + static_cast<uint32_t>(s) * 747796405u;

        float jitterX = (hash21(cx, cy, stepSeed) - 0.5f) * radius * 0.9f;
        float jitterY = (hash21(cy, cx, stepSeed + 17u) - 0.5f) * radius * 0.9f;

        int32_t minX = clampi(static_cast<int32_t>(std::floor(cx - radius)), 0, width - 1);
        int32_t maxX = clampi(static_cast<int32_t>(std::ceil(cx + radius)), 0, width - 1);
        int32_t minY = clampi(static_cast<int32_t>(std::floor(cy - radius)), 0, height - 1);
        int32_t maxY = clampi(static_cast<int32_t>(std::ceil(cy + radius)), 0, height - 1);

        float invR = 1.0f / radius;
        for (int32_t py = minY; py <= maxY; ++py) {
            float ry = (static_cast<float>(py) - cy) * invR;
            for (int32_t px = minX; px <= maxX; ++px) {
                float rx = (static_cast<float>(px) - cx) * invR;
                float lx = rx * cosA - ry * sinA;
                float ly = rx * sinA + ry * cosA;

                float strandAlpha = evaluateTipAlpha(lx, ly, 0.55f, BRUSH_SHORT_FUR, stepSeed);
                if (strandAlpha <= 0.01f) continue;

                int32_t sampleX = clampi(static_cast<int32_t>(srcX + jitterX + (px - cx)), 0, width - 1);
                int32_t sampleY = clampi(static_cast<int32_t>(srcY + jitterY + (py - cy)), 0, height - 1);
                const uint8_t* sp = rgbaData + (sampleY * width + sampleX) * 4;

                float hfR = static_cast<float>(sp[0]) - srcLowR;
                float hfG = static_cast<float>(sp[1]) - srcLowG;
                float hfB = static_cast<float>(sp[2]) - srcLowB;

                uint8_t* dp = rgbaData + (py * width + px) * 4;
                uint8_t& dm = maskData[py * width + px];

                float w = clampf(strandAlpha * opacity, 0.0f, 1.0f);
                float baseR = (dm > 128) ? (dp[0] * 0.65f + srcLowR * 0.35f) : srcLowR;
                float baseG = (dm > 128) ? (dp[1] * 0.65f + srcLowG * 0.35f) : srcLowG;
                float baseB = (dm > 128) ? (dp[2] * 0.65f + srcLowB * 0.35f) : srcLowB;

                float outR = clampf(baseR + hfR * 1.15f, 0.0f, 255.0f);
                float outG = clampf(baseG + hfG * 1.15f, 0.0f, 255.0f);
                float outB = clampf(baseB + hfB * 1.15f, 0.0f, 255.0f);

                dp[0] = floatToByte(dp[0] * (1.0f - w) + outR * w);
                dp[1] = floatToByte(dp[1] * (1.0f - w) + outG * w);
                dp[2] = floatToByte(dp[2] * (1.0f - w) + outB * w);
                dm = floatToByte(std::min(255.0f, static_cast<float>(dm) + w * 255.0f));
            }
        }
    }
}

void applyBackgroundHeal(
    uint8_t* bgRgba,
    const uint8_t* healMask,
    int32_t width,
    int32_t height,
    int32_t iterations
) {
    if (!bgRgba || !healMask || width < 4 || height < 4) return;

    int32_t minX = width, minY = height, maxX = -1, maxY = -1;
    for (int32_t y = 1; y < height - 1; ++y) {
        for (int32_t x = 1; x < width - 1; ++x) {
            if (healMask[y * width + x] > 128) {
                minX = std::min(minX, x);
                maxX = std::max(maxX, x);
                minY = std::min(minY, y);
                maxY = std::max(maxY, y);
            }
        }
    }
    if (maxX < minX || maxY < minY) return;

    int32_t iters = clampi(iterations, 8, 80);
    std::vector<float> bufR(static_cast<size_t>(width) * height);
    std::vector<float> bufG(static_cast<size_t>(width) * height);
    std::vector<float> bufB(static_cast<size_t>(width) * height);

    int32_t padMinX = std::max(0, minX - 2);
    int32_t padMaxX = std::min(width - 1, maxX + 2);
    int32_t padMinY = std::max(0, minY - 2);
    int32_t padMaxY = std::min(height - 1, maxY + 2);

    for (int32_t y = padMinY; y <= padMaxY; ++y) {
        for (int32_t x = padMinX; x <= padMaxX; ++x) {
            int32_t idx = y * width + x;
            bufR[idx] = bgRgba[idx * 4 + 0];
            bufG[idx] = bgRgba[idx * 4 + 1];
            bufB[idx] = bgRgba[idx * 4 + 2];
        }
    }

    const float omega = 1.65f;
    for (int32_t it = 0; it < iters; ++it) {
        for (int32_t y = minY; y <= maxY; ++y) {
            for (int32_t x = minX; x <= maxX; ++x) {
                int32_t idx = y * width + x;
                if (healMask[idx] <= 128) continue;

                float avgR = 0.25f * (bufR[idx - 1] + bufR[idx + 1] + bufR[idx - width] + bufR[idx + width]);
                float avgG = 0.25f * (bufG[idx - 1] + bufG[idx + 1] + bufG[idx - width] + bufG[idx + width]);
                float avgB = 0.25f * (bufB[idx - 1] + bufB[idx + 1] + bufB[idx - width] + bufB[idx + width]);

                bufR[idx] = bufR[idx] + omega * (avgR - bufR[idx]);
                bufG[idx] = bufG[idx] + omega * (avgG - bufG[idx]);
                bufB[idx] = bufB[idx] + omega * (avgB - bufB[idx]);
            }
        }
    }

    for (int32_t y = minY; y <= maxY; ++y) {
        for (int32_t x = minX; x <= maxX; ++x) {
            int32_t idx = y * width + x;
            if (healMask[idx] <= 128) continue;
            float n = (hash21(static_cast<float>(x), static_cast<float>(y), 9137u) - 0.5f) * 6.0f;
            bgRgba[idx * 4 + 0] = floatToByte(bufR[idx] + n);
            bgRgba[idx * 4 + 1] = floatToByte(bufG[idx] + n);
            bgRgba[idx * 4 + 2] = floatToByte(bufB[idx] + n);
        }
    }
}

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
) {
    if (!fgRgba || !fgMask || !bgRgba || width <= 0 || height <= 0 || radius < 2.0f) return;

    int32_t minX = clampi(static_cast<int32_t>(std::floor(std::min(x0, x1) - radius)), 0, width - 1);
    int32_t maxX = clampi(static_cast<int32_t>(std::ceil(std::max(x0, x1) + radius)), 0, width - 1);
    int32_t minY = clampi(static_cast<int32_t>(std::floor(std::min(y0, y1) - radius)), 0, height - 1);
    int32_t maxY = clampi(static_cast<int32_t>(std::ceil(std::max(y0, y1) + radius)), 0, height - 1);

    float fgMeanR = 0, fgMeanG = 0, fgMeanB = 0;
    float bgMeanR = 0, bgMeanG = 0, bgMeanB = 0;
    int32_t n = 0;

    for (int32_t y = minY; y <= maxY; y += 2) {
        for (int32_t x = minX; x <= maxX; x += 2) {
            int32_t idx = y * width + x;
            if (fgMask[idx] < 64) continue;
            fgMeanR += fgRgba[idx * 4 + 0];
            fgMeanG += fgRgba[idx * 4 + 1];
            fgMeanB += fgRgba[idx * 4 + 2];
            bgMeanR += bgRgba[idx * 4 + 0];
            bgMeanG += bgRgba[idx * 4 + 1];
            bgMeanB += bgRgba[idx * 4 + 2];
            ++n;
        }
    }
    if (n < 4) return;
    float dR = (bgMeanR - fgMeanR) / n;
    float dG = (bgMeanG - fgMeanG) / n;
    float dB = (bgMeanB - fgMeanB) / n;

    float invR = 1.0f / radius;
    for (int32_t y = minY; y <= maxY; ++y) {
        for (int32_t x = minX; x <= maxX; ++x) {
            float ddx = static_cast<float>(x) - x1;
            float ddy = static_cast<float>(y) - y1;
            float r = std::sqrt(ddx * ddx + ddy * ddy) * invR;
            if (r >= 1.0f) continue;

            int32_t idx = y * width + x;
            if (fgMask[idx] == 0) continue;

            float falloff = (1.0f - r);
            falloff = falloff * falloff * (3.0f - 2.0f * falloff);
            float w = clampf(strength * falloff * 0.45f, 0.0f, 0.75f);

            uint8_t* p = fgRgba + idx * 4;
            p[0] = floatToByte(p[0] + dR * w);
            p[1] = floatToByte(p[1] + dG * w);
            p[2] = floatToByte(p[2] + dB * w);
        }
    }
}

} // namespace blendforge
