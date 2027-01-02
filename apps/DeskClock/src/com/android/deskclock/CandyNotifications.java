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

package com.android.deskclock;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * CandyOS: notification channels, foreground services and Doze-proof alarms,
 * which Android 8 to 17 need and the KitKat clock predates. Every
 * notification the clock posts goes through {@link #builder}.
 */
public final class CandyNotifications {

    private static final String TAG = "CandyNotifications";

    /** A ringing alarm (full-screen alert, snooze and dismiss). */
    public static final String CHANNEL_ALARM_FIRING = "alarm_firing";
    /** Upcoming, snoozed and missed alarms. */
    public static final String CHANNEL_ALARM_STATUS = "alarm_status";
    /** A timer that has run out. */
    public static final String CHANNEL_TIMER_TIMES_UP = "timer_times_up";
    /** Running timers and the stopwatch. */
    public static final String CHANNEL_RUNNING = "running";

    /** Foreground id of the ringing alarm (kept apart from the per-alarm ids). */
    public static final int ID_ALARM_FIRING = 0x7cd0001;
    /** Foreground id of the timer ringtone service. */
    public static final int ID_TIMER_RINGING = 0x7cd0002;

    private static boolean sChannelsCreated;

    private CandyNotifications() {
    }

    private static void ensureChannels(final Context context) {
        if (sChannelsCreated) {
            return;
        }
        final NotificationManager nm = context.getSystemService(NotificationManager.class);
        // The clock plays its own sounds (the alarm klaxon, the timer
        // ringtone), so no channel makes a sound of its own.
        final NotificationChannel firing = new NotificationChannel(CHANNEL_ALARM_FIRING,
                context.getString(R.string.candyos_channel_alarm_firing),
                NotificationManager.IMPORTANCE_HIGH);
        firing.setSound(null, null);
        firing.enableVibration(false);
        firing.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        final NotificationChannel status = new NotificationChannel(CHANNEL_ALARM_STATUS,
                context.getString(R.string.candyos_channel_alarm_status),
                NotificationManager.IMPORTANCE_LOW);
        status.setShowBadge(false);
        final NotificationChannel timesUp = new NotificationChannel(CHANNEL_TIMER_TIMES_UP,
                context.getString(R.string.candyos_channel_timer_times_up),
                NotificationManager.IMPORTANCE_HIGH);
        timesUp.setSound(null, null);
        timesUp.enableVibration(false);
        timesUp.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        final NotificationChannel running = new NotificationChannel(CHANNEL_RUNNING,
                context.getString(R.string.candyos_channel_running),
                NotificationManager.IMPORTANCE_LOW);
        running.setShowBadge(false);
        nm.createNotificationChannel(firing);
        nm.createNotificationChannel(status);
        nm.createNotificationChannel(timesUp);
        nm.createNotificationChannel(running);
        sChannelsCreated = true;
    }

    /** A notification builder on the given channel. */
    public static Notification.Builder builder(final Context context, final String channel) {
        ensureChannels(context);
        return new Notification.Builder(context, channel);
    }

    /** Starts a service that must run in the foreground (Android 8+). */
    public static void startForegroundService(final Context context, final Intent intent) {
        try {
            context.startForegroundService(intent);
        } catch (final RuntimeException e) {
            Log.e(TAG, "Could not start " + intent.getComponent(), e);
        }
    }

    /**
     * Sends a command to a service that may or may not be running. Android 8+
     * throws if a background app starts a service, so a refused start is
     * logged rather than crashing the clock.
     */
    public static void startServiceQuietly(final Context context, final Intent intent) {
        try {
            context.startService(intent);
        } catch (final RuntimeException e) {
            Log.w(TAG, "Could not start " + intent.getComponent(), e);
        }
    }

    /** Makes a service foreground, or at least shows its notification. */
    public static void startForeground(final Service service, final int id,
            final Notification notification) {
        try {
            service.startForeground(id, notification);
        } catch (final RuntimeException e) {
            Log.w(TAG, "startForeground refused", e);
            service.getSystemService(NotificationManager.class).notify(id, notification);
        }
    }

    /**
     * Schedules a ringing alarm. setAlarmClock fires on time even in Doze, and
     * lets the system show the next alarm (lock screen, quick settings).
     */
    public static void setAlarmClock(final Context context, final long triggerAtMillis,
            final PendingIntent operation) {
        final AlarmManager am = context.getSystemService(AlarmManager.class);
        final Intent show = new Intent(context, DeskClock.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        final PendingIntent showIntent = PendingIntent.getActivity(context, 0, show,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation);
    }

    /** An exact alarm that also fires in Doze (timers, alarm state changes). */
    public static void setExactAllowWhileIdle(final Context context, final int type,
            final long triggerAt, final PendingIntent operation) {
        context.getSystemService(AlarmManager.class)
                .setExactAndAllowWhileIdle(type, triggerAt, operation);
    }
}
