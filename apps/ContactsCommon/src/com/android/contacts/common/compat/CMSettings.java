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

import android.app.Application;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;

/**
 * CandyOS: CyanogenMod 11 kept its phone features' settings (caller lookup providers,
 * the incoming-call style, the call-recording format, the blacklist switch, statistics) in
 * the system settings table, as keys it added to Settings.System. Apps may no longer add
 * keys there, so the same keys live in the phone app's own preferences, with CM11's
 * defaults, and the app's settings screen edits them.
 */
public final class CMSettings {
    private CMSettings() {}

    static final String PREFS = "cm_settings";

    static SharedPreferences prefs() {
        Context c;
        try {
            c = (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        // The in-call screen runs in its own process (com.android.incallui), so it must see
        // changes made in the phone app's process: MODE_MULTI_PROCESS rereads the file when
        // it has changed, and writes are committed straight to disk.
        return c.getSharedPreferences(PREFS, Context.MODE_MULTI_PROCESS);
    }

    /** The same calls as Settings.System, on the app's own store. */
    public static final class System {
        private System() {}

        public static final String ENABLE_FORWARD_LOOKUP = "enable_forward_lookup";
        public static final String ENABLE_PEOPLE_LOOKUP = "enable_people_lookup";
        public static final String ENABLE_REVERSE_LOOKUP = "enable_reverse_lookup";
        public static final String FORWARD_LOOKUP_PROVIDER = "forward_lookup_provider";
        public static final String PEOPLE_LOOKUP_PROVIDER = "people_lookup_provider";
        public static final String REVERSE_LOOKUP_PROVIDER = "reverse_lookup_provider";
        public static final String DIALER_OPENCNAM_ACCOUNT_SID = "dialer_opencnam_account_sid";
        public static final String DIALER_OPENCNAM_AUTH_TOKEN = "dialer_opencnam_auth_token";
        public static final String INCOMING_CALL_STYLE = "incoming_call_style";
        public static final int INCOMING_CALL_STYLE_FULLSCREEN_PHOTO = 1;
        public static final int INCOMING_CALL_STYLE_CLASSIC = 0;
        public static final String CALL_RECORDING_FORMAT = "call_recording_format";
        public static final String PHONE_BLACKLIST_ENABLED = "phone_blacklist_enabled";
        public static final String STATS_COLLECTION = "stats_collection";
        public static final String T9_SEARCH_INPUT_LOCALE = "t9_search_input_locale";

        public static int getInt(ContentResolver cr, String key, int def) {
            try {
                return prefs().getInt(key, def);
            } catch (ClassCastException e) {
                return def;
            }
        }

        public static int getInt(ContentResolver cr, String key) {
            return getInt(cr, key, 0);
        }

        public static String getString(ContentResolver cr, String key) {
            try {
                return prefs().getString(key, null);
            } catch (ClassCastException e) {
                return null;
            }
        }

        public static boolean putInt(ContentResolver cr, String key, int value) {
            return prefs().edit().putInt(key, value).commit();
        }

        public static boolean putString(ContentResolver cr, String key, String value) {
            return prefs().edit().putString(key, value).commit();
        }
    }
}
