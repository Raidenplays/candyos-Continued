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

package com.android.calculator2;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

/**
 * CandyOS: what Android 8 to 17 needs for the floating calculator, which
 * CyanogenMod 11 drew as a phone-type system window with no questions asked.
 */
public final class CandyCompat {

    private static final String TAG = "CandyCompat";

    private CandyCompat() {
    }

    /**
     * Starts the floating calculator. Since Android 6 it needs "Display over
     * other apps"; if that's missing, opens the screen to allow it instead.
     *
     * @return true if the floating calculator was started.
     */
    public static boolean startFloatingCalculator(final Context context) {
        if (!Settings.canDrawOverlays(context)) {
            final Intent allow = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(allow);
            } catch (final RuntimeException e) {
                Log.w(TAG, "No screen for overlay access", e);
            }
            return false;
        }
        try {
            context.startService(new Intent(context, FloatingCalculator.class));
            return true;
        } catch (final RuntimeException e) {
            Log.w(TAG, "Could not start the floating calculator", e);
            return false;
        }
    }
}
