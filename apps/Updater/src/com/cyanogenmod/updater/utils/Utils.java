/*
 * Copyright (C) 2013 The CyanogenMod Project
 *
 * * Licensed under the GNU GPLv2 license
 *
 * The text of the license can be found in the LICENSE file
 * or at https://www.gnu.org/licenses/gpl-2.0.txt
 */

package com.cyanogenmod.updater.utils;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Environment;
import android.os.PowerManager;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.Log;

import com.cyanogenmod.updater.R;
import com.cyanogenmod.updater.misc.Constants;
import com.cyanogenmod.updater.service.UpdateCheckService;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

public class Utils {
    private Utils() {
        // this class is not supposed to be instantiated
    }

    public static File makeUpdateFolder() {
        // CandyOS: the folder update_engine installs from (init.lineage-updater.rc,
        // system:cache 0770; the app is in the cache group through ACCESS_CACHE_FILESYSTEM)
        return new File("/data/lineageos_updates");
    }

    public static void cancelNotification(Context context) {
        final NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancel(R.string.not_new_updates_found_title);
        nm.cancel(R.string.not_download_success);
    }

    public static String getDeviceType() {
        // CandyOS: LineageOS's device property, as the CandyOS update feed is named
        final String device = SystemProperties.get("ro.lineage.device");
        return TextUtils.isEmpty(device) ? SystemProperties.get("ro.product.device") : device;
    }

    public static String getInstalledVersion() {
        return SystemProperties.get("ro.lineage.version");
    }

    public static int getInstalledApiLevel() {
        return SystemProperties.getInt("ro.build.version.sdk", 0);
    }

    public static long getInstalledBuildDate() {
        return SystemProperties.getLong("ro.build.date.utc", 0);
    }

    public static String getIncremental() {
        return SystemProperties.get("ro.build.version.incremental");
    }

    public static String getUserAgentString(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(context.getPackageName(), 0);
            return pi.packageName + "/" + pi.versionName;
        } catch (PackageManager.NameNotFoundException nnfe) {
            return null;
        }
    }

    public static boolean isOnline(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo netInfo = cm.getActiveNetworkInfo();
        if (netInfo != null && netInfo.isConnected()) {
            return true;
        }
        return false;
    }

    public static void scheduleUpdateService(Context context, int updateFrequency) {
        // Load the required settings from preferences
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        long lastCheck = prefs.getLong(Constants.LAST_UPDATE_CHECK_PREF, 0);

        // Get the intent ready
        Intent i = new Intent(context, UpdateCheckService.class);
        i.setAction(UpdateCheckService.ACTION_CHECK);
        PendingIntent pi = PendingIntent.getService(context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT);

        // Clear any old alarms and schedule the new alarm
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi);

        if (updateFrequency != Constants.UPDATE_FREQ_NONE) {
            am.setRepeating(AlarmManager.RTC_WAKEUP, lastCheck + updateFrequency, updateFrequency, pi);
        }
    }

    /**
     * CandyOS: installs a downloaded update. CM11 wrote a recovery command and rebooted
     * into recovery; the Fairphone and other A/B phones install through update_engine
     * while Android keeps running, then restart once (ABUpdateInstaller).
     */
    public static void triggerUpdate(Context context, String updateFileName) throws IOException {
        final File update = new File(makeUpdateFolder(), updateFileName);
        if (!update.isFile()) {
            throw new IOException("No downloaded update " + update);
        }
        // Also for zips downloaded before the fix above: update_engine must be able to read it.
        update.setReadable(true, false);
        ABUpdateInstaller.get(context).install(update);
    }

    /** Moves a file, copying across filesystems. True on success. */
    public static boolean moveFile(File from, File to) {
        if (from.renameTo(to)) return true;
        try (java.io.InputStream in = new java.io.FileInputStream(from);
                java.io.OutputStream out = new java.io.FileOutputStream(to)) {
            byte[] buf = new byte[1 << 20];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } catch (IOException e) {
            to.delete();
            return false;
        }
        from.delete();
        return true;
    }

    /** The branch this phone's build came from: stable for SNAPSHOT/STABLE/RELEASE builds. */
    public static int getUpdateType() {
        int updateType = Constants.UPDATE_TYPE_NIGHTLY;
        try {
            String releaseType = SystemProperties.get("ro.lineage.releasetype");
            if (TextUtils.equals(releaseType, Constants.CM_RELEASETYPE_SNAPSHOT)
                    || TextUtils.equals(releaseType, "STABLE")
                    || TextUtils.equals(releaseType, "RELEASE")) {
                updateType = Constants.UPDATE_TYPE_STABLE;
            }
        } catch (RuntimeException ignored) {
        }
        return updateType;
    }

    /** CandyOS: the branch chosen in the updater, else the installed build's own branch. */
    public static int getUpdateType(android.content.Context context) {
        return android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .getInt(Constants.UPDATE_TYPE_PREF, getUpdateType());
    }
}
