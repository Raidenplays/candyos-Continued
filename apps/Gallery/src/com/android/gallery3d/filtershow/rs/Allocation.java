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

/** Pixel buffer handed to the effects. Like the original, it copies from and to bitmaps. */
public class Allocation {
    public static final int USAGE_SCRIPT = 0x0001;
    public static final int USAGE_GRAPHICS_TEXTURE = 0x0002;
    public static final int USAGE_SHARED = 0x0080;

    public enum MipmapControl { MIPMAP_NONE }

    private final Type mType;
    private Bitmap mBitmap;

    private Allocation(Type type) {
        mType = type;
        mBitmap = Bitmap.createBitmap(type.getX(), type.getY(), Bitmap.Config.ARGB_8888);
    }

    public static Allocation createFromBitmap(RenderScript rs, Bitmap bitmap,
            MipmapControl mips, int usage) {
        Allocation allocation = new Allocation(new Type(bitmap.getWidth(), bitmap.getHeight()));
        allocation.copyFrom(bitmap);
        return allocation;
    }

    public static Allocation createTyped(RenderScript rs, Type type) {
        return new Allocation(type);
    }

    public Type getType() {
        return mType;
    }

    Bitmap getPixels() {
        if (mBitmap == null) {
            throw new RSRuntimeException("allocation was destroyed");
        }
        return mBitmap;
    }

    public void copyFrom(Bitmap bitmap) {
        copy(bitmap, getPixels());
    }

    public void copyFrom(Allocation allocation) {
        copy(allocation.getPixels(), getPixels());
    }

    public void copyTo(Bitmap bitmap) {
        copy(getPixels(), bitmap);
    }

    private static void copy(Bitmap from, Bitmap to) {
        if (from.getWidth() != to.getWidth() || from.getHeight() != to.getHeight()) {
            throw new RSIllegalArgumentException("cannot copy " + from.getWidth() + "x"
                    + from.getHeight() + " to " + to.getWidth() + "x" + to.getHeight());
        }
        Bitmap source = from;
        if (from.getConfig() != Bitmap.Config.ARGB_8888) {
            source = from.copy(Bitmap.Config.ARGB_8888, false);
        }
        NativeEffects.copy(source, to);
        if (source != from) {
            source.recycle();
        }
    }

    public void destroy() {
        if (mBitmap != null) {
            mBitmap.recycle();
            mBitmap = null;
        }
    }
}
