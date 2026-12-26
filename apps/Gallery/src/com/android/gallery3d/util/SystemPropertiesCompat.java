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

package com.android.gallery3d.util;

import android.util.Log;

/**
 * CandyOS: android.os.SystemProperties is hidden. CyanogenMod 11's CodeAurora video
 * settings read and write a few streaming properties with it. Reading still works by
 * name; writing only succeeds where the system lets this app set them, and otherwise
 * leaves the property as it was.
 */
public final class SystemPropertiesCompat {
    private static final String TAG = "SystemPropertiesCompat";

    private SystemPropertiesCompat() {}

    public static String get(String key, String def) {
        try {
            return (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class).invoke(null, key, def);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return def;
        }
    }

    public static boolean getBoolean(String key, boolean def) {
        String v = get(key, null);
        if (v == null || v.isEmpty()) return def;
        return "1".equals(v) || "y".equals(v) || "yes".equals(v) || "on".equals(v)
                || "true".equals(v);
    }

    public static void set(String key, String value) {
        try {
            Class.forName("android.os.SystemProperties")
                    .getMethod("set", String.class, String.class).invoke(null, key, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Not allowed to set " + key, e);
        }
    }
}
