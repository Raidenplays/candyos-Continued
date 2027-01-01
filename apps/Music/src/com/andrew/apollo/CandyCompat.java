/*
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at http://www.apache.org/licenses/LICENSE-2.0 Unless required by
 * applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS
 * OF ANY KIND, either express or implied. See the License for the specific
 * language governing permissions and limitations under the License.
 */

package com.andrew.apollo;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * CandyOS: the pieces Android 8 to 17 need that CyanogenMod 11's Apollo
 * predates, kept in one place so the donor code changes stay small.
 */
public final class CandyCompat {

    private static final String TAG = "CandyCompat";

    /**
     * Set on intents that start {@link MusicPlaybackService} with
     * startForegroundService: the service then goes foreground at once, as
     * Android requires within a few seconds of such a start.
     */
    public static final String EXTRA_START_FOREGROUND = "candyos_start_foreground";

    /** Immutable flag for every PendingIntent the app hands out (Android 12+ rule). */
    public static final int IMMUTABLE = PendingIntent.FLAG_IMMUTABLE;

    /** Request code for the runtime storage permission. */
    public static final int REQUEST_STORAGE = 4401;

    /** Request code for the Android 11+ "delete these songs?" system dialog. */
    public static final int REQUEST_DELETE = 4402;

    private CandyCompat() {
    }

    /**
     * Starts the playback service from a context that may be in the
     * background (a headset button, a widget): Android 8+ allows that only as
     * a foreground service.
     */
    public static void startPlaybackService(final Context context, final Intent intent) {
        intent.putExtra(EXTRA_START_FOREGROUND, true);
        try {
            context.startForegroundService(intent);
        } catch (final RuntimeException e) {
            // Android 12+ refuses some background starts outright; the press
            // is lost, but the app must not crash for it.
            Log.w(TAG, "Could not start the playback service", e);
        }
    }

    /** A PendingIntent that starts the playback service the same way. */
    public static PendingIntent playbackServicePendingIntent(final Context context,
            final int requestCode, final Intent intent) {
        intent.putExtra(EXTRA_START_FOREGROUND, true);
        return PendingIntent.getForegroundService(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The permission that lets the app read the music library. */
    public static String storagePermission() {
        return Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    /** True if the music library can be read. */
    public static boolean hasStoragePermission(final Context context) {
        return context.checkSelfPermission(storagePermission())
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Asks for the music library permission if it hasn't been granted. */
    public static boolean requestStoragePermissionIfNeeded(final Activity activity) {
        if (hasStoragePermission(activity)) {
            return false;
        }
        activity.requestPermissions(new String[] {
            storagePermission()
        }, REQUEST_STORAGE);
        return true;
    }

    /**
     * Setting the ringtone needs the "modify system settings" special access
     * since Android 6. Opens that screen if it's missing.
     *
     * @return true if the ringtone may be written now.
     */
    public static boolean canWriteRingtone(final Context context) {
        if (Settings.System.canWrite(context)) {
            return true;
        }
        final Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + context.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (final RuntimeException e) {
            Log.w(TAG, "No screen for system settings access", e);
        }
        return false;
    }

    /**
     * Android 11+ only lets an app delete other apps' media through a system
     * confirmation. Shows it for the given songs.
     *
     * @return true if the system dialog was shown (the files are deleted when
     *         the user confirms it), false if the caller should delete directly.
     */
    public static boolean requestSystemDelete(final Context context, final long[] ids) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !(context instanceof Activity)) {
            return false;
        }
        final List<Uri> uris = new ArrayList<Uri>(ids.length);
        for (final long id : ids) {
            uris.add(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id));
        }
        try {
            final PendingIntent request =
                    MediaStore.createDeleteRequest(context.getContentResolver(), uris);
            ((Activity)context).startIntentSenderForResult(request.getIntentSender(),
                    REQUEST_DELETE, null, 0, 0, 0);
            return true;
        } catch (final IntentSender.SendIntentException | RuntimeException e) {
            Log.w(TAG, "Could not ask to delete songs", e);
            return false;
        }
    }

    /**
     * Call from onActivityResult: refreshes the lists once the system delete
     * dialog has removed the songs.
     */
    public static void onActivityResult(final Context context, final int requestCode,
            final int resultCode) {
        if (requestCode == REQUEST_DELETE && resultCode == Activity.RESULT_OK) {
            context.getContentResolver().notifyChange(Uri.parse("content://media"), null);
            com.andrew.apollo.utils.MusicUtils.refresh();
        }
    }

    /**
     * Pins a launcher shortcut. The INSTALL_SHORTCUT broadcast Apollo used
     * was retired in Android 8; launchers take pin requests instead.
     *
     * @return true if the launcher accepted the request.
     */
    public static boolean pinShortcut(final Context context, final String id, final String name,
            final Bitmap icon, final Intent launch) {
        final ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) {
            return false;
        }
        final ShortcutInfo info = new ShortcutInfo.Builder(context, id)
                .setShortLabel(name)
                .setIcon(icon != null ? Icon.createWithBitmap(icon)
                        : Icon.createWithResource(context, R.drawable.ic_launcher))
                .setIntent(launch)
                .build();
        return manager.requestPinShortcut(info, null);
    }

    /**
     * Last.fm stopped serving artist pictures in 2019; every artist now gets
     * the same grey star. Treat that placeholder as "no picture".
     */
    public static boolean isLastFmPlaceholder(final String url) {
        return url != null && url.contains("2a96cbd8b46e442fc41c2b86b821562f");
    }
}
