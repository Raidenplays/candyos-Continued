/*
 * Copyright (C) 2013 The Android Open Source Project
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

package com.android.dialer.calllog;

import com.android.contacts.common.compat.ServiceStarter;

import com.android.contacts.common.compat.SystemPropertiesCompat;

import android.telecom.TelecomManager;
import android.content.Context;
import android.content.Intent;
import android.os.RemoteException;
import android.util.Log;


/**
 * Helper class operating on call log notifications.
 */
public class CallLogNotificationsHelper {
    private static final String TAG = "CallLogNotificationsHelper";

    /**
     * Removes the missed call notifications. CandyOS: through TelecomManager, which the
     * default phone app may use, instead of the private ITelephony.
     */
    public static void removeMissedCallNotifications(Context context) {
        try {
            context.getSystemService(TelecomManager.class).cancelMissedCallsNotification();
        } catch (SecurityException e) {
            Log.w(TAG, "Not allowed to clear the missed calls notification", e);
        }
    }

    /** Update the voice mail notifications. */
    public static void updateVoicemailNotifications(Context context) {
        Intent serviceIntent = new Intent(context, CallLogNotificationsService.class);
        serviceIntent.setAction(CallLogNotificationsService.ACTION_UPDATE_NOTIFICATIONS);
        ServiceStarter.start(context, serviceIntent);
    }

    public static boolean isVTSupported() {
        return SystemPropertiesCompat.getBoolean("persist.radio.csvt.enabled"
            /* TelephonyProperties.PROPERTY_CSVT_ENABLED*/, false);
    }

    /** Send broadcast to let VideoCall app cancel the missed vtcall notifications. */
    public static void removeMissedVTCallNotifications(Context context) {
        if (isVTSupported()) {
            Intent intent = new Intent("com.borqs.videocall.action.clearMissedVTCall");
            intent.putExtra("update_calllog", false);
            context.sendBroadcast(intent);
        }
    }
}
