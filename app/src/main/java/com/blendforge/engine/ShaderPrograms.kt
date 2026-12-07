package com.blendforge.engine

import android.opengl.GLES30
import android.util.Log

object ShaderPrograms {
    private const val TAG = "BlendForgeShaders"

    const val LAYER_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aTexCoord;

uniform mat4 uMvpMatrix;
uniform vec2 uCanvasHalfSize;

out vec2 vTexCoord;
out vec2 vCanvasCoord;

void main() {
    vec4 pos = uMvpMatrix * vec4(aPosition, 0.0, 1.0);
    gl_Position = pos;
    vTexCoord = aTexCoord;
    vCanvasCoord = aPosition / max(uCanvasHalfSize, vec2(0.0001));
}
"""

    const val LAYER_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec2 vTexCoord;
in vec2 vCanvasCoord;

uniform sampler2D uSourceTex;
uniform sampler2D uMaskTex;
uniform sampler2D uShadeTex;

uniform int uHasMask;
uniform int uHasShade;
uniform int uViewMode;
uniform float uViewOpacity;
uniform int uDimOutOfBounds;
uniform int uIsBackground;

uniform float uOpacity;
uniform float uBrightness;
uniform float uContrast;
uniform float uShadowRecovery;
uniform float uSaturation;
uniform float uColorTemp;
uniform float uTint;
uniform float uHueShift;
uniform float uShadowWarmth;
uniform float uMidtoneWarmth;
uniform float uHighlightWarmth;
uniform float uGrain;
uniform float uSoftness;
uniform vec2 uTexelSize;

out vec4 fragColor;

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float hashGrain(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z) - 0.5;
}

void main() {
    vec4 src = texture(uSourceTex, vTexCoord);

    if (uSoftness > 0.01) {
        vec2 off = uTexelSize * (1.0 + uSoftness * 2.5);
        vec4 blur = (
            texture(uSourceTex, vTexCoord + vec2(off.x, 0.0)) +
            texture(uSourceTex, vTexCoord - vec2(off.x, 0.0)) +
            texture(uSourceTex, vTexCoord + vec2(0.0, off.y)) +
            texture(uSourceTex, vTexCoord - vec2(0.0, off.y)) +
            src
        ) * 0.2;
        src.rgb = mix(src.rgb, blur.rgb, clamp(uSoftness, 0.0, 1.0));
    }

    vec3 rgb = src.rgb;

    if (uShadowRecovery > 0.001) {
        float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
        float shadowWeight = pow(1.0 - clamp(lum, 0.0, 1.0), 2.0);
        rgb += vec3(shadowWeight * uShadowRecovery * 0.45);
    }

    rgb += vec3(uBrightness * 0.5);
    float cFactor = 1.0 + uContrast * 0.85;
    rgb = (rgb - 0.5) * cFactor + 0.5;

    rgb.r += uColorTemp * 0.16;
    rgb.b -= uColorTemp * 0.16;
    rgb.g += uTint * 0.14;
    rgb.r -= uTint * 0.07;
    rgb.b -= uTint * 0.07;

    float lum3 = clamp(dot(rgb, vec3(0.299, 0.587, 0.114)), 0.0, 1.0);
    float wShadow = pow(1.0 - lum3, 2.0);
    float wHigh = pow(lum3, 2.0);
    float wMid = clamp(1.0 - wShadow - wHigh, 0.0, 1.0);
    float warmthShift = (wShadow * uShadowWarmth + wMid * uMidtoneWarmth + wHigh * uHighlightWarmth) * 0.15;
    rgb.r += warmthShift;
    rgb.b -= warmthShift;

    if (abs(uSaturation) > 0.001 || abs(uHueShift) > 0.001) {
        vec3 hsv = rgb2hsv(clamp(rgb, 0.0, 1.0));
        hsv.x = fract(hsv.x + uHueShift * 0.5);
        hsv.y = clamp(hsv.y * (1.0 + uSaturation), 0.0, 1.0);
        rgb = hsv2rgb(hsv);
    }

    if (uHasShade == 1) {
        vec4 shade = texture(uShadeTex, vTexCoord);
        vec3 delta = (shade.rgb - vec3(0.5)) * 2.0;
        vec3 darkened = rgb * clamp(vec3(1.0) + min(delta, vec3(0.0)), vec3(0.15), vec3(1.0));
        rgb = darkened + max(delta, vec3(0.0)) * 0.65;
    }

    if (uGrain > 0.005) {
        float g = hashGrain(vTexCoord * 1024.0) * uGrain * 0.22;
        rgb += vec3(g);
    }

    rgb = clamp(rgb, 0.0, 1.0);

    float maskAlpha = (uHasMask == 1) ? texture(uMaskTex, vTexCoord).r : 1.0;
    float finalAlpha = src.a * maskAlpha * uOpacity;

    if (uIsBackground == 0 && uDimOutOfBounds == 1) {
        bool outside = abs(vCanvasCoord.x) > 1.0 || abs(vCanvasCoord.y) > 1.0;
        if (outside) {
            rgb *= 0.42;
            finalAlpha *= 0.65;
        }
    }

    if (uIsBackground == 0) {
        if (uViewMode == 1) {
            finalAlpha = max(finalAlpha, src.a * 0.28) * uViewOpacity;
        } else if (uViewMode == 2) {
            float erased = (1.0 - maskAlpha) * src.a;
            if (erased > 0.02) {
                vec3 ruby = mix(rgb, vec3(0.92, 0.12, 0.16), 0.72);
                rgb = mix(rgb, ruby, erased);
                finalAlpha = max(finalAlpha, erased * 0.58);
            }
        }
    }

    fragColor = vec4(rgb, clamp(finalAlpha, 0.0, 1.0));
}
"""

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vShader == 0 || fShader == 0) return 0

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vShader)
        GLES30.glAttachShader(program, fShader)
        GLES30.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return 0
        }
        GLES30.glDeleteShader(vShader)
        GLES30.glDeleteShader(fShader)
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
