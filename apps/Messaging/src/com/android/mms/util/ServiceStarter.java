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

package com.android.mms.util;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * CandyOS: from Android 12 an app in the background may not start a service, and the
 * attempt throws. 4.4 started its services from anywhere, including from MmsApp when the
 * process starts in the background. The work those starts ask for (sending what is
 * queued, retrying downloads) is picked up again the next time a message arrives or the
 * app is opened, so a refused start is logged and skipped instead of crashing.
 */
public final class ServiceStarter {
    private static final String TAG = "Mms/ServiceStarter";

    private ServiceStarter() {}

    public static void start(Context context, Intent intent) {
        try {
            context.startService(intent);
        } catch (IllegalStateException e) {
            Log.w(TAG, "Not allowed to start " + intent.getComponent() + " now", e);
        }
    }
}
