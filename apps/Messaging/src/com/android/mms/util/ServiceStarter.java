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

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;

import com.android.mms.R;

/**
 * CandyOS: starts Messaging's services on Android 8 to 17. A plain start works
 * while Messaging is in use (and while it handles an incoming SMS or MMS, as
 * the default SMS app). When Android refuses it because Messaging is in the
 * background, the service is started as a foreground service instead, with a
 * quiet notification while it works, so no message is dropped. Every service
 * calls {@link #onStartCommand} first thing.
 */
public final class ServiceStarter {
    private static final String TAG = "Mms/ServiceStarter";

    /** Set on intents started with startForegroundService. */
    public static final String EXTRA_FOREGROUND = "candyos_foreground";

    private static final String CHANNEL_WORKING = "working";
    private static final int ID_WORKING = 0x7cd1000;

    private ServiceStarter() {}

    public static void start(Context context, Intent intent) {
        try {
            context.startService(intent);
            return;
        } catch (IllegalStateException e) {
            Log.i(TAG, "Background start refused, starting " + intent.getComponent()
                    + " in the foreground");
        }
        intent.putExtra(EXTRA_FOREGROUND, true);
        try {
            context.startForegroundService(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not start " + intent.getComponent(), e);
        }
    }

    /**
     * A PendingIntent for one of Messaging's services that also works when it
     * fires with Messaging in the background (retry alarms, notification
     * taps). Same arguments as PendingIntent.getService.
     */
    public static android.app.PendingIntent getService(Context context, int requestCode,
            Intent intent, int flags) {
        intent.putExtra(EXTRA_FOREGROUND, true);
        return android.app.PendingIntent.getForegroundService(context, requestCode, intent,
                flags | android.app.PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Call at the top of a service's onStartCommand. If it was started as a
     * foreground service, it goes foreground at once, as Android requires
     * within a few seconds. Android removes the notification when the service
     * stops.
     */
    public static void onStartCommand(Service service, Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_FOREGROUND, false)) {
            return;
        }
        NotificationManager nm = service.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL_WORKING,
                service.getString(R.string.candyos_channel_working),
                NotificationManager.IMPORTANCE_MIN);
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
        Notification n = new Notification.Builder(service, CHANNEL_WORKING)
                .setSmallIcon(R.drawable.stat_notify_sms)
                .setContentTitle(service.getString(R.string.app_label))
                .setContentText(service.getString(R.string.candyos_working_text))
                .build();
        try {
            // Android 14: a foreground service declares its type (sending and fetching messages)
            service.startForeground(ID_WORKING, n,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } catch (RuntimeException e) {
            Log.w(TAG, "startForeground refused", e);
        }
    }
}
