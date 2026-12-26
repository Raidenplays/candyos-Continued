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

import android.content.Context;

/**
 * Stand-in for the part of the RenderScript API that the 4.4 photo editor uses.
 *
 * RenderScript is gone from current Android, and its compiler from the build. The
 * classes in this package keep the donor's names and signatures so that the editor
 * code stays as it was; the five effect scripts are C in jni/filters/rs_effects.c.
 * Everything runs synchronously on the calling thread.
 */
public class RenderScript {
    private final Context mContext;

    private RenderScript(Context context) {
        mContext = context.getApplicationContext();
    }

    public static RenderScript create(Context context) {
        return new RenderScript(context);
    }

    public Context getApplicationContext() {
        return mContext;
    }

    /** Nothing is ever pending. */
    public void finish() {}

    public void destroy() {}
}
