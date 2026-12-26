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

public class ScriptC_grad {
    private boolean[] mMask;
    private int[] mXPos1;
    private int[] mYPos1;
    private int[] mXPos2;
    private int[] mYPos2;
    private int[] mBrightness;
    private int[] mContrast;
    private int[] mSaturation;

    public ScriptC_grad(RenderScript rs) {}

    public void set_mask(boolean[] mask) {
        mMask = mask;
    }

    public void set_xPos1(int[] x) {
        mXPos1 = x;
    }

    public void set_yPos1(int[] y) {
        mYPos1 = y;
    }

    public void set_xPos2(int[] x) {
        mXPos2 = x;
    }

    public void set_yPos2(int[] y) {
        mYPos2 = y;
    }

    public void set_brightness(int[] brightness) {
        mBrightness = brightness;
    }

    public void set_contrast(int[] contrast) {
        mContrast = contrast;
    }

    public void set_saturation(int[] saturation) {
        mSaturation = saturation;
    }

    public void forEach_selectiveAdjust(Allocation in, Allocation out,
            Script.LaunchOptions options) {
        NativeEffects.grad(in.getPixels(), out.getPixels(), options.mStartY, options.mEndY,
                mMask, mXPos1, mYPos1, mXPos2, mYPos2, mBrightness, mContrast, mSaturation);
    }

    public void destroy() {}
}
