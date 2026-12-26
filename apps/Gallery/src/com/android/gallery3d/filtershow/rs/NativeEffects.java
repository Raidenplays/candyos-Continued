/*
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

package com.android.gallery3d.filtershow.rs;

import android.graphics.Bitmap;

/** Entry points of jni/filters/rs_effects.c. All bitmaps are ARGB_8888 and of equal size. */
final class NativeEffects {
    static {
        System.loadLibrary("candyos_gallery_filters");
    }

    private NativeEffects() {}

    static native void copy(Bitmap in, Bitmap out);

    static native void convolve3x3(Bitmap in, Bitmap out, float[] coefficients);

    /** Parameter arrays hold one entry per gradient, as in the editor's representation. */
    static native void grad(Bitmap in, Bitmap out, int startY, int endY, boolean[] mask,
            int[] x1, int[] y1, int[] x2, int[] y2,
            int[] brightness, int[] contrast, int[] saturation);

    /** saturation: master value, then one value per hue sextant. */
    static native void saturation(Bitmap in, Bitmap out, int startY, int endY, int[] saturation);

    static native void vignette(Bitmap in, Bitmap out, float centerX, float centerY,
            float radiusX, float radiusY, float strength, float bright, float saturation,
            float contrast, float subtract);
}
