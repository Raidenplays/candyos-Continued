/*
 * Copyright (C) 2012 The Android Open Source Project
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

/*
 * C versions of the photo editor's RenderScript effects: convolve3x3.rs, grad.rs,
 * saturation.rs and vignette.rs from android-4.4.4_r1. The math is the original's.
 */

#include <math.h>
#include <stdint.h>
#include "filters.h"

#define JNIFUNC_RS(name, vars...) \
    JNICALL Java_com_android_gallery3d_filtershow_rs_NativeEffects_ ## name( \
            JNIEnv* env, jclass clazz, vars)

#define MAX_POINTS 16
#define MAX_CHANNELS 7
#define MAX_HUE 4096

static const float Rf = 0.2999f;
static const float Gf = 0.587f;
static const float Bf = 0.114f;

typedef struct {
    uint8_t* in;
    uint8_t* out;
    int width;
    int height;
    int stride;
} Image;

typedef struct {
    float m[3][3];  // [output channel][input channel]
} ColorMatrix;

static int lockImage(JNIEnv* env, jobject in, jobject out, Image* image) {
    AndroidBitmapInfo inInfo, outInfo;
    if (AndroidBitmap_getInfo(env, in, &inInfo) < 0
            || AndroidBitmap_getInfo(env, out, &outInfo) < 0
            || inInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888
            || outInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888
            || inInfo.width != outInfo.width || inInfo.height != outInfo.height
            || inInfo.stride != outInfo.stride) {
        LOG("rs_effects: bitmaps do not match");
        return 0;
    }
    if (AndroidBitmap_lockPixels(env, in, (void**) &image->in) < 0) {
        return 0;
    }
    if (AndroidBitmap_lockPixels(env, out, (void**) &image->out) < 0) {
        AndroidBitmap_unlockPixels(env, in);
        return 0;
    }
    image->width = inInfo.width;
    image->height = inInfo.height;
    image->stride = inInfo.stride;
    return 1;
}

static void unlockImage(JNIEnv* env, jobject in, jobject out) {
    AndroidBitmap_unlockPixels(env, out);
    AndroidBitmap_unlockPixels(env, in);
}

static inline float clampf(float v, float low, float high) {
    return v < low ? low : (v > high ? high : v);
}

static inline int clampi(int v, int low, int high) {
    return v < low ? low : (v > high ? high : v);
}

static inline uint8_t pack(float v) {
    return (uint8_t) (clampf(v, 0.f, 1.f) * 255.f + 0.5f);
}

static void packPixel(uint8_t* out, const float* rgb) {
    out[0] = pack(rgb[0]);
    out[1] = pack(rgb[1]);
    out[2] = pack(rgb[2]);
    out[3] = 255;
}

static inline void unpackPixel(const uint8_t* in, float* rgb) {
    rgb[0] = in[0] / 255.f;
    rgb[1] = in[1] / 255.f;
    rgb[2] = in[2] / 255.f;
}

// Saturation S and gain b in one matrix.
static void setColorMatrix(ColorMatrix* matrix, float S, float b) {
    const float MS = 1 - S;
    const float luma[3] = { Rf * MS, Gf * MS, Bf * MS };
    for (int row = 0; row < 3; row++) {
        for (int col = 0; col < 3; col++) {
            matrix->m[row][col] = b * (luma[col] + (row == col ? S : 0.f));
        }
    }
}

static inline void multiply(const ColorMatrix* matrix, const float* in, float* out) {
    for (int row = 0; row < 3; row++) {
        out[row] = matrix->m[row][0] * in[0] + matrix->m[row][1] * in[1]
                + matrix->m[row][2] * in[2];
    }
}

JNIEXPORT void JNIFUNC_RS(copy, jobject in, jobject out) {
    Image image;
    if (!lockImage(env, in, out, &image)) return;
    memcpy(image.out, image.in, (size_t) image.stride * image.height);
    unlockImage(env, in, out);
}

JNIEXPORT void JNIFUNC_RS(convolve3x3, jobject in, jobject out, jfloatArray coefficients) {
    float c[9];
    Image image;
    (*env)->GetFloatArrayRegion(env, coefficients, 0, 9, c);
    if ((*env)->ExceptionCheck(env) || !lockImage(env, in, out, &image)) return;
    for (int y = 0; y < image.height; y++) {
        const uint8_t* rows[3] = {
            image.in + (size_t) image.stride * MIN(y + 1, image.height - 1),
            image.in + (size_t) image.stride * y,
            image.in + (size_t) image.stride * MAX(y - 1, 0),
        };
        uint8_t* dst = image.out + (size_t) image.stride * y;
        for (int x = 0; x < image.width; x++, dst += 4) {
            const int cols[3] = { 4 * MIN(x + 1, image.width - 1), 4 * x, 4 * MAX(x - 1, 0) };
            float rgb[3];
            for (int channel = 0; channel < 3; channel++) {
                float sum = 0;
                for (int i = 0; i < 9; i++) {
                    sum += c[i] * rows[i / 3][cols[i % 3] + channel];
                }
                rgb[channel] = sum / 255.f;
            }
            packPixel(dst, rgb);
        }
    }
    unlockImage(env, in, out);
}

JNIEXPORT void JNIFUNC_RS(grad, jobject in, jobject out, jint startY, jint endY,
        jbooleanArray mask, jintArray x1, jintArray y1, jintArray x2, jintArray y2,
        jintArray brightness, jintArray contrast, jintArray saturation) {
    struct {
        ColorMatrix colorMatrix;
        float rgbOff, dx, dy, off;
    } grads[MAX_POINTS];
    jboolean maskValues[MAX_POINTS];
    jintArray arrays[7] = { x1, y1, x2, y2, brightness, contrast, saturation };
    jint values[7][MAX_POINTS];
    Image image;
    int lines = 0;

    const int count = MIN((*env)->GetArrayLength(env, mask), MAX_POINTS);
    (*env)->GetBooleanArrayRegion(env, mask, 0, count, maskValues);
    for (int i = 0; i < 7 && !(*env)->ExceptionCheck(env); i++) {
        (*env)->GetIntArrayRegion(env, arrays[i], 0, count, values[i]);
    }
    if ((*env)->ExceptionCheck(env)) return;

    for (int i = 0; i < count; i++) {
        if (!maskValues[i]) continue;
        const float px1 = values[0][i], py1 = values[1][i];
        const float px2 = values[2][i], py2 = values[3][i];
        const float denom = (px2 - px1) * (px2 - px1) + (py2 - py1) * (py2 - py1);
        if (denom == 0) continue;
        grads[lines].dy = (py1 - py2) / denom;
        grads[lines].dx = (px1 - px2) / denom;
        grads[lines].off = (py2 * py2 + px2 * px2 - px1 * px2 - py1 * py2) / denom;

        const float c = 1 + values[5][i] / 100.f;
        const float b = (1 + values[4][i] / 100.f) * c;
        grads[lines].rgbOff = .5f - c / 2.f;
        // The original stored the matrix at [i], so deleting a gradient that was
        // not the last one left the others with the wrong colors.
        setColorMatrix(&grads[lines].colorMatrix, 1 + values[6][i] / 100.f, b);
        lines++;
    }

    if (!lockImage(env, in, out, &image)) return;
    startY = clampi(startY, 0, image.height);
    endY = clampi(endY, startY, image.height);
    for (int y = startY; y < endY; y++) {
        const uint8_t* src = image.in + (size_t) image.stride * y;
        uint8_t* dst = image.out + (size_t) image.stride * y;
        for (int x = 0; x < image.width; x++, src += 4, dst += 4) {
            float rgb[3], adjusted[3];
            unpackPixel(src, rgb);
            for (int i = 0; i < lines; i++) {
                const float t = clampf(x * grads[i].dx + y * grads[i].dy + grads[i].off,
                        0.f, 1.f);
                multiply(&grads[i].colorMatrix, rgb, adjusted);
                for (int k = 0; k < 3; k++) {
                    rgb[k] = rgb[k] * (1 - t) + t * (adjusted[k] + grads[i].rgbOff);
                }
            }
            packPixel(dst, rgb);
        }
    }
    unlockImage(env, in, out);
}

// Hue in 0..MAX_HUE-1.
static int rgb2hue(const uint8_t* rgb) {
    const int k1 = 255 << 4;
    const int k2 = 256 << 4;
    const int r = rgb[0], g = rgb[1], b = rgb[2];
    const int max = MAX(MAX(r, g), b);
    const int min = MIN(MIN(r, g), b);
    const int chroma = max - min;
    if (max == 0 || k1 * chroma / max == 0) {
        return 0;
    }
    if (r == max) {
        const int hue = k2 * (6 * chroma + g - b) / (6 * chroma);
        return hue >= k2 ? hue - k2 : hue;
    }
    if (g == max) {
        return k2 * (2 * chroma + b - r) / (6 * chroma);
    }
    return k2 * (4 * chroma + r - g) / (6 * chroma);
}

JNIEXPORT void JNIFUNC_RS(saturation, jobject in, jobject out, jint startY, jint endY,
        jintArray saturation) {
    jint sat[MAX_CHANNELS];
    float satLut[MAX_HUE];
    ColorMatrix minMatrix, maxMatrix;
    Image image;

    (*env)->GetIntArrayRegion(env, saturation, 0, MAX_CHANNELS, sat);
    if ((*env)->ExceptionCheck(env)) return;

    int max = sat[0] + sat[1];
    int min = max;
    for (int i = 1; i < MAX_CHANNELS; i++) {
        const int v = sat[0] + sat[i];
        max = MAX(max, v);
        min = MIN(min, v);
    }
    min -= 1;
    for (int i = 0; i < MAX_HUE; i++) {
        const float p = i * 6 / (float) MAX_HUE;
        const int sextant = ((int) (p + .5f)) % 6;
        satLut[i] = (sat[0] + sat[sextant + 1] - min) / (float) (max - min);
    }
    setColorMatrix(&maxMatrix, 1 + max / 100.f, 1.f);
    setColorMatrix(&minMatrix, 1 + min / 100.f, 1.f);

    if (!lockImage(env, in, out, &image)) return;
    startY = clampi(startY, 0, image.height);
    endY = clampi(endY, startY, image.height);
    for (int y = startY; y < endY; y++) {
        const uint8_t* src = image.in + (size_t) image.stride * y;
        uint8_t* dst = image.out + (size_t) image.stride * y;
        for (int x = 0; x < image.width; x++, src += 4, dst += 4) {
            float rgb[3], low[3], high[3];
            const float t = satLut[rgb2hue(src)];
            unpackPixel(src, rgb);
            multiply(&minMatrix, rgb, low);
            multiply(&maxMatrix, rgb, high);
            for (int k = 0; k < 3; k++) {
                rgb[k] = low[k] * (1 - t) + t * high[k];
            }
            packPixel(dst, rgb);
        }
    }
    unlockImage(env, in, out);
}

JNIEXPORT void JNIFUNC_RS(vignette, jobject in, jobject out, jfloat centerX, jfloat centerY,
        jfloat radiusX, jfloat radiusY, jfloat strength, jfloat bright, jfloat saturation,
        jfloat contrast, jfloat subtract) {
    ColorMatrix colorMatrix;
    Image image;
    const float scaleX = 1.f / radiusX;
    const float scaleY = 1.f / radiusY;
    const float c = 1 + contrast / 100.f;
    const float offset = .5f - c / 2.f - subtract / 100.f;
    setColorMatrix(&colorMatrix, 1 + saturation / 100.f, (1 + bright / 100.f) * c);

    if (!lockImage(env, in, out, &image)) return;
    for (int y = 0; y < image.height; y++) {
        const uint8_t* src = image.in + (size_t) image.stride * y;
        uint8_t* dst = image.out + (size_t) image.stride * y;
        const float radY = (y - centerY) * scaleY;
        for (int x = 0; x < image.width; x++, src += 4, dst += 4) {
            const float radX = (x - centerX) * scaleX;
            const float dist = strength * (sqrtf(radX * radX + radY * radY) - 1.f);
            const float t = (1.f + dist / sqrtf(1.f + dist * dist)) * .5f;
            float rgb[3], adjusted[3];
            unpackPixel(src, rgb);
            multiply(&colorMatrix, rgb, adjusted);
            for (int k = 0; k < 3; k++) {
                rgb[k] = rgb[k] * (1 - t) + t * (adjusted[k] + offset);
            }
            packPixel(dst, rgb);
        }
    }
    unlockImage(env, in, out);
}
