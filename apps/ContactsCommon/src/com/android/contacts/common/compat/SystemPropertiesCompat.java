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

package com.android.contacts.common.compat;

/**
 * CandyOS: android.os.SystemProperties is hidden. Reading still works by name; writing
 * only succeeds where the system lets the app, and otherwise changes nothing.
 */
public final class SystemPropertiesCompat {
    private SystemPropertiesCompat() {}

    public static String get(String key) {
        return get(key, "");
    }

    public static String get(String key, String def) {
        try {
            Object v = Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class).invoke(null, key, def);
            return v != null ? (String) v : def;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return def;
        }
    }

    public static int getInt(String key, int def) {
        try {
            return Integer.parseInt(get(key, "").trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static boolean getBoolean(String key, boolean def) {
        String v = get(key, "");
        if (v.isEmpty()) return def;
        return v.equals("1") || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("yes")
                || v.equalsIgnoreCase("on") || v.equalsIgnoreCase("y");
    }

    public static void set(String key, String value) {
        try {
            Class.forName("android.os.SystemProperties")
                    .getMethod("set", String.class, String.class).invoke(null, key, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // not allowed for this app
        }
    }
}
