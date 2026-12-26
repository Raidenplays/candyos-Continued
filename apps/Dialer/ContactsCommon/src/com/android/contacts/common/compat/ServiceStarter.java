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

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * CandyOS: since Android 8 an app in the background may not start a service, and
 * startService() throws (from Android 12, BackgroundServiceStartNotAllowedException). 4.4
 * code started services from receivers and from the in-call screen's process. The work
 * those services do is optional (fetching a high-res photo, refreshing notifications that
 * are refreshed again on the next change), so a refused start is logged and skipped.
 */
public final class ServiceStarter {
    private static final String TAG = "ServiceStarter";

    private ServiceStarter() {}

    public static ComponentName start(Context context, Intent intent) {
        try {
            return context.startService(intent);
        } catch (IllegalStateException | SecurityException e) {
            Log.w(TAG, "Couldn't start " + intent + " from the background", e);
            return null;
        }
    }
}
