/*
 * Copyright (C) 2026 The CandyOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.camera.compat;

import java.lang.reflect.Method;

/**
 * CandyOS: android.os.SystemProperties is platform API; Camera2 only reads its
 * debug.camera.* and persist.camera.* switches. Reads go through the platform class when
 * it is reachable and fall back to the default otherwise.
 */
public final class SystemProperties {
    private SystemProperties() {}

    public static String get(String key) {
        return get(key, "");
    }

    public static String get(String key, String def) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method m = c.getMethod("get", String.class, String.class);
            return (String) m.invoke(null, key, def);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return def;
        }
    }

    public static int getInt(String key, int def) {
        try {
            return Integer.parseInt(get(key, Integer.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static boolean getBoolean(String key, boolean def) {
        String v = get(key, "").trim();
        if (v.isEmpty()) return def;
        if (v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("y")
                || v.equalsIgnoreCase("yes") || v.equalsIgnoreCase("on")) return true;
        if (v.equals("0") || v.equalsIgnoreCase("false") || v.equalsIgnoreCase("n")
                || v.equalsIgnoreCase("no") || v.equalsIgnoreCase("off")) return false;
        return def;
    }
}
