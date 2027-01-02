/*
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the GNU GPLv2 license, like the rest of CMUpdater.
 */
package com.cyanogenmod.updater.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.ServiceSpecificException;
import android.os.UpdateEngine;
import android.os.UpdateEngineCallback;
import android.util.Log;

import com.cyanogenmod.updater.R;
import com.cyanogenmod.updater.UpdatesSettings;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * CandyOS: installs an A/B update package through update_engine, in place of CM11's
 * reboot into recovery. Android keeps running while the update is written to the other
 * slot; a notification shows the progress and, when done, offers the restart.
 * Same steps as LineageOS's ABUpdateInstaller: payload.bin's offset inside the zip and
 * payload_properties.txt's lines go to UpdateEngine.applyPayload.
 */
public final class ABUpdateInstaller {
    private static final String TAG = "ABUpdateInstaller";
    private static final String PAYLOAD_BIN = "payload.bin";
    private static final String PAYLOAD_PROPERTIES = "payload_properties.txt";
    private static final int NOTIFICATION_ID = R.string.ab_installing_title;
    /** Broadcast to the updates screen when the update is installed and needs a restart. */
    public static final String ACTION_INSTALLED = "com.cyanogenmod.updater.action.AB_INSTALLED";
    public static final String ACTION_REBOOT = "com.cyanogenmod.updater.action.REBOOT";

    private static ABUpdateInstaller sInstance;

    private final Context mContext;
    private final UpdateEngine mUpdateEngine = new UpdateEngine();
    private boolean mBound;
    private boolean mInstalling;

    private final UpdateEngineCallback mCallback = new UpdateEngineCallback() {
        @Override
        public void onStatusUpdate(int status, float percent) {
            switch (status) {
                case UpdateEngine.UpdateStatusConstants.DOWNLOADING:
                    progress(R.string.ab_installing_text, Math.round(percent * 100));
                    break;
                case UpdateEngine.UpdateStatusConstants.FINALIZING:
                    progress(R.string.ab_finalizing_text, Math.round(percent * 100));
                    break;
                case UpdateEngine.UpdateStatusConstants.UPDATED_NEED_REBOOT:
                    installed();
                    break;
                default:
                    break;
            }
        }

        @Override
        public void onPayloadApplicationComplete(int errorCode) {
            mInstalling = false;
            if (errorCode == UpdateEngine.ErrorCodeConstants.SUCCESS) {
                installed();
            } else {
                Log.e(TAG, "Update failed, update_engine error " + errorCode);
                failed();
            }
        }
    };

    private ABUpdateInstaller(Context context) {
        mContext = context.getApplicationContext();
    }

    public static synchronized ABUpdateInstaller get(Context context) {
        if (sInstance == null) sInstance = new ABUpdateInstaller(context);
        return sInstance;
    }

    public boolean isInstalling() {
        return mInstalling;
    }

    public void install(File update) throws IOException {
        if (mInstalling) {
            Log.w(TAG, "An update is already being installed");
            return;
        }
        final long offset;
        final String[] headers;
        try (ZipFile zip = new ZipFile(update)) {
            offset = payloadOffset(zip);
            final ZipEntry props = zip.getEntry(PAYLOAD_PROPERTIES);
            if (props == null) throw new IOException("Not an A/B update: no " + PAYLOAD_PROPERTIES);
            final List<String> lines = new ArrayList<>();
            try (InputStream in = zip.getInputStream(props);
                    BufferedReader br = new BufferedReader(new InputStreamReader(in))) {
                for (String line; (line = br.readLine()) != null; ) lines.add(line);
            }
            headers = lines.toArray(new String[0]);
        }
        if (!mBound) {
            mBound = mUpdateEngine.bind(mCallback);
            if (!mBound) throw new IOException("Could not bind to update_engine");
        }
        mInstalling = true;
        progress(R.string.ab_installing_text, 0);
        try {
            mUpdateEngine.applyPayload("file://" + update.getAbsolutePath(), offset, 0, headers);
        } catch (ServiceSpecificException e) {
            if (e.errorCode == 66 /* kUpdateAlreadyInstalled */) {
                mInstalling = false;
                installed();
                return;
            }
            mInstalling = false;
            throw new IOException("update_engine refused the update", e);
        }
    }

    /** payload.bin's data offset in the zip (it is stored, not compressed). */
    private static long payloadOffset(ZipFile zip) throws IOException {
        final int fixedHeader = 30;
        long offset = 0;
        final Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            final ZipEntry entry = entries.nextElement();
            final int n = entry.getName().length();
            final int m = entry.getExtra() == null ? 0 : entry.getExtra().length;
            offset += fixedHeader + n + m;
            if (entry.getName().equals(PAYLOAD_BIN)) return offset;
            offset += entry.getCompressedSize();
        }
        throw new IOException("Not an A/B update: no " + PAYLOAD_BIN);
    }

    private PendingIntent openApp() {
        return PendingIntent.getActivity(mContext, 0,
                new Intent(mContext, UpdatesSettings.class)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private int mLastPercent = -1;
    private int mLastTextRes;

    private void progress(int textRes, int percent) {
        // CandyOS: update the one notification only when the number changes,
        // and quietly (no new alert or ticker for each percent)
        if (percent == mLastPercent && textRes == mLastTextRes) {
            return;
        }
        mLastPercent = percent;
        mLastTextRes = textRes;
        final Notification n = new Notification.Builder(mContext)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(mContext.getString(R.string.ab_installing_title))
                .setContentText(mContext.getString(textRes) + " " + percent + "%")
                .setProgress(100, percent, percent == 0)
                .setOngoing(true)
                .setContentIntent(openApp())
                .build();
        notificationManager().notify(NOTIFICATION_ID, n);
    }

    private void installed() {
        final PendingIntent reboot = PendingIntent.getBroadcast(mContext, 0,
                new Intent(ACTION_REBOOT).setPackage(mContext.getPackageName()),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Tapping the notification brings the restart popup back.
        final Intent prompt = new Intent(mContext, com.cyanogenmod.updater.RebootPromptActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        final Notification n = new Notification.Builder(mContext)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(mContext.getString(R.string.ab_installed_title))
                .setContentText(mContext.getString(R.string.ab_installed_text))
                .setContentIntent(PendingIntent.getActivity(mContext, 1, prompt,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .addAction(0, mContext.getString(R.string.ab_reboot_now), reboot)
                .setOngoing(true)
                .build();
        notificationManager().notify(NOTIFICATION_ID, n);
        mContext.sendBroadcast(new Intent(ACTION_INSTALLED).setPackage(mContext.getPackageName()));
        // Ask straight away: restart now or later (START_ACTIVITIES_FROM_BACKGROUND lets the
        // Updater open this over whatever is on screen).
        try {
            mContext.startActivity(prompt);
        } catch (RuntimeException e) {
            android.util.Log.w("ABUpdateInstaller", "Couldn't show the restart prompt", e);
        }
    }

    private void failed() {
        final Notification n = new Notification.Builder(mContext)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(mContext.getString(R.string.ab_failed_title))
                .setContentText(mContext.getString(R.string.ab_failed_text))
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .build();
        notificationManager().notify(NOTIFICATION_ID, n);
    }

    /** Restarts into the updated slot. */
    public static void reboot(Context context) {
        context.getSystemService(PowerManager.class).reboot(null);
    }

    private NotificationManager notificationManager() {
        return mContext.getSystemService(NotificationManager.class);
    }
}
