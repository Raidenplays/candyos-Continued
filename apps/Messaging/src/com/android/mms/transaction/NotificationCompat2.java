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

package com.android.mms.transaction;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;

import com.android.mms.R;

/**
 * CandyOS: Notification.setLatestEventInfo() was removed in API 23 and every notification
 * needs a channel from Android 8. This rebuilds 4.4's simple notifications on the same fields
 * (icon, ticker, sound, vibrate, flags) and puts them on the messaging channels.
 */
public final class NotificationCompat2 {

    public static final String CHANNEL_MESSAGES = "messages";
    public static final String CHANNEL_ALERTS = "alerts";

    private NotificationCompat2() {}

    public static void createChannels(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel messages = new NotificationChannel(CHANNEL_MESSAGES,
                context.getString(R.string.app_label), NotificationManager.IMPORTANCE_HIGH);
        // 4.4 played its own ringtone and vibration from the app's settings.
        messages.setSound(null, null);
        messages.enableVibration(false);
        nm.createNotificationChannel(messages);
        NotificationChannel alerts = new NotificationChannel(CHANNEL_ALERTS,
                context.getString(R.string.message_send_failed_title),
                NotificationManager.IMPORTANCE_DEFAULT);
        alerts.setSound(null, null);
        nm.createNotificationChannel(alerts);
    }

    /**
     * Equivalent of the removed notification.setLatestEventInfo(...). Returns a new
     * notification carrying the old one's icon, ticker, defaults, sound and flags on the
     * alerts channel; callers use the returned object.
     */
    public static Notification setLatestEventInfo(Notification notification, Context context,
            CharSequence title, CharSequence text, PendingIntent intent) {
        createChannels(context);
        Notification n = new Notification.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(notification.icon)
                .setTicker(notification.tickerText)
                .setWhen(notification.when != 0 ? notification.when : System.currentTimeMillis())
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(intent)
                .build();
        n.defaults = notification.defaults;
        n.flags |= notification.flags;
        n.sound = notification.sound;
        return n;
    }
}
