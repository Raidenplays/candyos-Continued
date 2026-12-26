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

public class ScriptC_vignette {
    private float mCenterx;
    private float mCentery;
    private float mRadiusx;
    private float mRadiusy;
    private float mStrength;
    private float mFinalBright;
    private float mFinalSaturation;
    private float mFinalContrast;
    private float mFinalSubtract;

    public ScriptC_vignette(RenderScript rs) {}

    public void set_centerx(float value) {
        mCenterx = value;
    }

    public void set_centery(float value) {
        mCentery = value;
    }

    public void set_radiusx(float value) {
        mRadiusx = value;
    }

    public void set_radiusy(float value) {
        mRadiusy = value;
    }

    public void set_strength(float value) {
        mStrength = value;
    }

    public void set_finalBright(float value) {
        mFinalBright = value;
    }

    public void set_finalSaturation(float value) {
        mFinalSaturation = value;
    }

    public void set_finalContrast(float value) {
        mFinalContrast = value;
    }

    public void set_finalSubtract(float value) {
        mFinalSubtract = value;
    }

    public void forEach_vignette(Allocation in, Allocation out) {
        NativeEffects.vignette(in.getPixels(), out.getPixels(), mCenterx, mCentery,
                mRadiusx, mRadiusy, mStrength, mFinalBright, mFinalSaturation,
                mFinalContrast, mFinalSubtract);
    }

    public void destroy() {}
}
