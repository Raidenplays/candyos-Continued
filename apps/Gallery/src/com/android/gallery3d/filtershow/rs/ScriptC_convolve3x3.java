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

public class ScriptC_convolve3x3 {
    private float[] mCoefficients;

    public ScriptC_convolve3x3(RenderScript rs) {}

    public void set_gCoeffs(float[] coefficients) {
        mCoefficients = coefficients;
    }

    public void forEach_root(Allocation in, Allocation out) {
        NativeEffects.convolve3x3(in.getPixels(), out.getPixels(), mCoefficients);
    }

    public void destroy() {}
}
