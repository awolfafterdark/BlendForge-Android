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

} // namespace

void applyLiquifyPush(
    uint8_t* rgbaData,
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    float x0, float y0,
    float x1, float y1,
    float radius,
    float strength
) {
    if (!rgbaData || width <= 0 || height <= 0 || radius < 2.0f) return;

    float dx = x1 - x0;
    float dy = y1 - y0;
    float dist = std::sqrt(dx * dx + dy * dy);
    if (dist < 0.4f) return;

    float maxShift = std::min(dist, radius * 0.55f) * clampf(strength, 0.05f, 1.0f);
    float ux = dx / dist;
    float uy = dy / dist;

    int32_t minX = clampi(static_cast<int32_t>(std::floor(std::min(x0, x1) - radius)), 0, width - 1);
    int32_t maxX = clampi(static_cast<int32_t>(std::ceil(std::max(x0, x1) + radius)), 0, width - 1);
    int32_t minY = clampi(static_cast<int32_t>(std::floor(std::min(y0, y1) - radius)), 0, height - 1);
    int32_t maxY = clampi(static_cast<int32_t>(std::ceil(std::max(y0, y1) + radius)), 0, height - 1);

    int32_t bw = maxX - minX + 1;
    int32_t bh = maxY - minY + 1;

    std::vector<uint8_t> rgbaCopy(static_cast<size_t>(bw) * bh * 4);
    std::vector<uint8_t> maskCopy;
    if (maskData) maskCopy.resize(static_cast<size_t>(bw) * bh);

    for (int32_t y = 0; y < bh; ++y) {
        std::memcpy(
            rgbaCopy.data() + static_cast<size_t>(y) * bw * 4,
            rgbaData + (static_cast<size_t>(minY + y) * width + minX) * 4,
            static_cast<size_t>(bw) * 4
        );
        if (maskData) {
            std::memcpy(
                maskCopy.data() + static_cast<size_t>(y) * bw,
                maskData + static_cast<size_t>(minY + y) * width + minX,
                static_cast<size_t>(bw)
            );
        }
    }

    float invR = 1.0f / radius;
    for (int32_t py = minY; py <= maxY; ++py) {
        for (int32_t px = minX; px <= maxX; ++px) {
            float rx = (static_cast<float>(px) - x1) * invR;
            float ry = (static_cast<float>(py) - y1) * invR;
            float r2 = rx * rx + ry * ry;
            if (r2 >= 1.0f) continue;

            float falloff = (1.0f - r2);
            falloff *= falloff;

            float sx = clampf(static_cast<float>(px) - ux * maxShift * falloff, static_cast<float>(minX), static_cast<float>(maxX));
            float sy = clampf(static_cast<float>(py) - uy * maxShift * falloff, static_cast<float>(minY), static_cast<float>(maxY));

            float lx = sx - static_cast<float>(minX);
            float ly = sy - static_cast<float>(minY);
            int32_t xA = clampi(static_cast<int32_t>(std::floor(lx)), 0, bw - 1);
            int32_t yA = clampi(static_cast<int32_t>(std::floor(ly)), 0, bh - 1);
            int32_t xB = clampi(xA + 1, 0, bw - 1);
            int32_t yB = clampi(yA + 1, 0, bh - 1);
            float fx = lx - static_cast<float>(xA);
            float fy = ly - static_cast<float>(yA);

            const uint8_t* p00 = rgbaCopy.data() + (yA * bw + xA) * 4;
            const uint8_t* p10 = rgbaCopy.data() + (yA * bw + xB) * 4;
            const uint8_t* p01 = rgbaCopy.data() + (yB * bw + xA) * 4;
            const uint8_t* p11 = rgbaCopy.data() + (yB * bw + xB) * 4;

            uint8_t* dst = rgbaData + (static_cast<size_t>(py) * width + px) * 4;
            for (int c = 0; c < 4; ++c) {
                float top = p00[c] * (1.0f - fx) + p10[c] * fx;
                float bot = p01[c] * (1.0f - fx) + p11[c] * fx;
                dst[c] = floatToByte(top * (1.0f - fy) + bot * fy);
            }

            if (maskData) {
                float m00 = maskCopy[yA * bw + xA];
                float m10 = maskCopy[yA * bw + xB];
                float m01 = maskCopy[yB * bw + xA];
                float m11 = maskCopy[yB * bw + xB];
                float mTop = m00 * (1.0f - fx) + m10 * fx;
                float mBot = m01 * (1.0f - fx) + m11 * fx;
                maskData[py * width + px] = floatToByte(mTop * (1.0f - fy) + mBot * fy);
            }
        }
    }
}

void applyMaskMorphology(
    uint8_t* maskData,
    int32_t width,
    int32_t height,
    int32_t expandRadius,
    int32_t featherRadius
) {
    if (!maskData || width <= 0 || height <= 0) return;

    const size_t total = static_cast<size_t>(width) * height;
    std::vector<uint8_t> tmp(total);

    if (expandRadius != 0) {
        bool dilate = expandRadius > 0;
        int32_t r = clampi(std::abs(expandRadius), 1, 24);

        for (int32_t y = 0; y < height; ++y) {
            for (int32_t x = 0; x < width; ++x) {
                uint8_t best = dilate ? 0 : 255;
                int32_t x0 = std::max(0, x - r);
                int32_t x1 = std::min(width - 1, x + r);
                for (int32_t nx = x0; nx <= x1; ++nx) {
                    uint8_t v = maskData[y * width + nx];
                    best = dilate ? std::max(best, v) : std::min(best, v);
                }
                tmp[y * width + x] = best;
            }
        }
        for (int32_t y = 0; y < height; ++y) {
            int32_t y0 = std::max(0, y - r);
            int32_t y1 = std::min(height - 1, y + r);
            for (int32_t x = 0; x < width; ++x) {
                uint8_t best = dilate ? 0 : 255;
                for (int32_t ny = y0; ny <= y1; ++ny) {
                    uint8_t v = tmp[ny * width + x];
                    best = dilate ? std::max(best, v) : std::min(best, v);
                }
                maskData[y * width + x] = best;
            }
        }
    }

    if (featherRadius > 0) {
        int32_t r = clampi(featherRadius, 1, 24);
        for (int pass = 0; pass < 2; ++pass) {
            for (int32_t y = 0; y < height; ++y) {
                int32_t sum = 0;
                int32_t count = 0;
                for (int32_t x = 0; x <= std::min(width - 1, r); ++x) {
                    sum += maskData[y * width + x];
                    ++count;
                }
                for (int32_t x = 0; x < width; ++x) {
                    tmp[y * width + x] = static_cast<uint8_t>(sum / std::max(1, count));
                    if (x + r + 1 < width) {
                        sum += maskData[y * width + (x + r + 1)];
                        ++count;
                    }
                    if (x - r >= 0) {
                        sum -= maskData[y * width + (x - r)];
                        --count;
                    }
                }
            }
            for (int32_t x = 0; x < width; ++x) {
                int32_t sum = 0;
                int32_t count = 0;
                for (int32_t y = 0; y <= std::min(height - 1, r); ++y) {
                    sum += tmp[y * width + x];
                    ++count;
                }
                for (int32_t y = 0; y < height; ++y) {
                    maskData[y * width + x] = static_cast<uint8_t>(sum / std::max(1, count));
                    if (y + r + 1 < height) {
                        sum += tmp[(y + r + 1) * width + x];
                        ++count;
                    }
                    if (y - r >= 0) {
                        sum -= tmp[(y - r) * width + x];
                        --count;
                    }
                }
            }
        }
    }
}

void applyFlowGuidedFurSynthesis(
    uint8_t* rgbaData,
    uint8_t* maskData,
    const uint8_t* gapMask,
    int32_t width,
    int32_t height,
    float flowDx,
    float flowDy,
    uint32_t seed
) {
    if (!rgbaData || !maskData || !gapMask || width < 8 || height < 8) return;

    struct Pt { int32_t x, y; };
    std::vector<Pt> donors;
    donors.reserve(4096);
    int32_t stride = std::max(2, std::min(width, height) / 64);
    for (int32_t y = 8; y < height - 8; y += stride) {
        for (int32_t x = 8; x < width - 8; x += stride) {
            int32_t idx = y * width + x;
            if (maskData[idx] >= 220 && gapMask[idx] < 64) {
                donors.push_back({x, y});
            }
        }
    }
    if (donors.empty()) return;

    float flowLen = std::sqrt(flowDx * flowDx + flowDy * flowDy);
    float ux = (flowLen > 0.01f) ? (flowDx / flowLen) : 0.0f;
    float uy = (flowLen > 0.01f) ? (flowDy / flowLen) : -1.0f;

    std::vector<uint8_t> srcCopy(rgbaData, rgbaData + static_cast<size_t>(width) * height * 4);

    int32_t patchR = clampi(std::min(width, height) / 28, 6, 18);
    int32_t step = std::max(3, patchR / 2);

    for (int32_t y = 0; y < height; y += step) {
        for (int32_t x = 0; x < width; x += step) {
            if (gapMask[y * width + x] < 96) continue;

            float targetX = static_cast<float>(x) - ux * static_cast<float>(patchR * 3);
            float targetY = static_cast<float>(y) - uy * static_cast<float>(patchR * 3);
            uint32_t h = static_cast<uint32_t>(x * 73856093 ^ y * 19349663) ^ seed;

            const Pt* bestDonor = &donors[h % donors.size()];
            float bestScore = 1e18f;
            int32_t trials = std::min<int32_t>(24, static_cast<int32_t>(donors.size()));
            for (int32_t t = 0; t < trials; ++t) {
                const Pt& cand = donors[(h + static_cast<uint32_t>(t) * 2654435761u) % donors.size()];
                float ddx = static_cast<float>(cand.x) - targetX;
                float ddy = static_cast<float>(cand.y) - targetY;
                float score = ddx * ddx + ddy * ddy;
                if (score < bestScore) {
                    bestScore = score;
                    bestDonor = &cand;
                }
            }

            int32_t y0 = std::max(0, y - patchR);
            int32_t y1 = std::min(height - 1, y + patchR);
            int32_t x0 = std::max(0, x - patchR);
            int32_t x1 = std::min(width - 1, x + patchR);

            float invR = 1.0f / static_cast<float>(patchR);
            for (int32_t py = y0; py <= y1; ++py) {
                for (int32_t px = x0; px <= x1; ++px) {
                    uint8_t ga = gapMask[py * width + px];
                    if (ga < 16) continue;

                    float rx = (px - x) * invR;
                    float ry = (py - y) * invR;
                    float r = std::sqrt(rx * rx + ry * ry);
                    if (r >= 1.0f) continue;

                    float w = (1.0f - r) * (1.0f - r) * (static_cast<float>(ga) / 255.0f);
                    int32_t sx = clampi(bestDonor->x + (px - x), 0, width - 1);
                    int32_t sy = clampi(bestDonor->y + (py - y), 0, height - 1);

                    const uint8_t* sp = srcCopy.data() + (sy * width + sx) * 4;
                    uint8_t* dp = rgbaData + (py * width + px) * 4;
                    uint8_t& dm = maskData[py * width + px];

                    float blend = (dm < 64) ? 1.0f : clampf(w * 0.85f, 0.0f, 1.0f);
                    dp[0] = floatToByte(dp[0] * (1.0f - blend) + sp[0] * blend);
                    dp[1] = floatToByte(dp[1] * (1.0f - blend) + sp[1] * blend);
                    dp[2] = floatToByte(dp[2] * (1.0f - blend) + sp[2] * blend);
                    dp[3] = 255;
                    dm = floatToByte(std::max(static_cast<float>(dm), static_cast<float>(ga)));
                }
            }
        }
    }
}

} // namespace blendforge
