/*
 * Copyright (C) 2012 The CyanogenMod Project
 *
 * * Licensed under the GNU GPLv2 license
 *
 * The text of the license can be found in the LICENSE file
 * or at https://www.gnu.org/licenses/gpl-2.0.txt
 */

package com.cyanogenmod.updater.service;

import android.app.IntentService;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Parcelable;
import android.os.SystemProperties;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.Log;


import com.cyanogenmod.updater.R;
import com.cyanogenmod.updater.UpdateApplication;
import com.cyanogenmod.updater.net.Http;
import com.cyanogenmod.updater.UpdatesSettings;
import com.cyanogenmod.updater.misc.Constants;
import com.cyanogenmod.updater.misc.State;
import com.cyanogenmod.updater.misc.UpdateInfo;
import com.cyanogenmod.updater.receiver.DownloadReceiver;
import com.cyanogenmod.updater.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedList;

public class UpdateCheckService extends IntentService {

    private static final String TAG = "UpdateCheckService";

    // Set this to true if the update service should check for smaller, test updates
    // This is for internal testing only
    private static final boolean TESTING_DOWNLOAD = false;

    // request actions
    public static final String ACTION_CHECK = "com.cyanogenmod.cmupdater.action.CHECK";
    public static final String ACTION_CANCEL_CHECK = "com.cyanogenmod.cmupdater.action.CANCEL_CHECK";

    // broadcast actions
    public static final String ACTION_CHECK_FINISHED = "com.cyanogenmod.cmupdater.action.UPDATE_CHECK_FINISHED";
    // extra for ACTION_CHECK_FINISHED: total amount of found updates
    public static final String EXTRA_UPDATE_COUNT = "update_count";
    // extra for ACTION_CHECK_FINISHED: amount of updates that are newer than what is installed
    public static final String EXTRA_REAL_UPDATE_COUNT = "real_update_count";
    // extra for ACTION_CHECK_FINISHED: amount of updates that were found for the first time
    public static final String EXTRA_NEW_UPDATE_COUNT = "new_update_count";

    // max. number of updates listed in the expanded notification
    private static final int EXPANDED_NOTIF_UPDATE_COUNT = 4;

    public UpdateCheckService() {
        super("UpdateCheckService");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (TextUtils.equals(intent.getAction(), ACTION_CANCEL_CHECK)) {
            // CandyOS: the check is one short request; a running one just finishes
            return START_NOT_STICKY;
        }

        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    protected void onHandleIntent(Intent intent) {
        if (!Utils.isOnline(this)) {
            // Only check for updates if the device is actually connected to a network
            Log.i(TAG, "Could not check for updates. Not connected to the network.");
            return;
        }
        getAvailableUpdates();
    }

    private void recordAvailableUpdates(LinkedList<UpdateInfo> availableUpdates,
            Intent finishedIntent) {

        if (availableUpdates == null) {
            sendBroadcast(finishedIntent);
            return;
        }

        // Store the last update check time and ensure boot check completed is true
        Date d = new Date();
        PreferenceManager.getDefaultSharedPreferences(UpdateCheckService.this).edit()
                .putLong(Constants.LAST_UPDATE_CHECK_PREF, d.getTime())
                .putBoolean(Constants.BOOT_CHECK_COMPLETED, true)
                .apply();

        int realUpdateCount = finishedIntent.getIntExtra(EXTRA_REAL_UPDATE_COUNT, 0);
        UpdateApplication app = (UpdateApplication) getApplicationContext();

        // Write to log
        Log.i(TAG, "The update check successfully completed at " + d + " and found "
                + availableUpdates.size() + " updates ("
                + realUpdateCount + " newer than installed)");

        if (realUpdateCount != 0 && !app.isMainActivityActive()) {
            // There are updates available
            // The notification should launch the main app
            Intent i = new Intent(this, UpdatesSettings.class);
            i.putExtra(UpdatesSettings.EXTRA_UPDATE_LIST_UPDATED, true);
            PendingIntent contentIntent = PendingIntent.getActivity(this, 0, i,
                    PendingIntent.FLAG_ONE_SHOT);

            Resources res = getResources();
            String text = res.getQuantityString(R.plurals.not_new_updates_found_body,
                    realUpdateCount, realUpdateCount);

            // Get the notification ready
            Notification.Builder builder = new Notification.Builder(this)
                    .setSmallIcon(R.drawable.cm_updater)
                    .setWhen(System.currentTimeMillis())
                    .setTicker(res.getString(R.string.not_new_updates_found_ticker))
                    .setContentTitle(res.getString(R.string.not_new_updates_found_title))
                    .setContentText(text)
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true);

            LinkedList<UpdateInfo> realUpdates = new LinkedList<UpdateInfo>();
            for (UpdateInfo ui : availableUpdates) {
                if (ui.isNewerThanInstalled()) {
                    realUpdates.add(ui);
                }
            }

            Collections.sort(realUpdates, new Comparator<UpdateInfo>() {
                @Override
                public int compare(UpdateInfo lhs, UpdateInfo rhs) {
                    /* sort by date descending */
                    long lhsDate = lhs.getDate();
                    long rhsDate = rhs.getDate();
                    if (lhsDate == rhsDate) {
                        return 0;
                    }
                    return lhsDate < rhsDate ? 1 : -1;
                }
            });

            Notification.InboxStyle inbox = new Notification.InboxStyle(builder)
                    .setBigContentTitle(text);
            int added = 0, count = realUpdates.size();

            for (UpdateInfo ui : realUpdates) {
                if (added < EXPANDED_NOTIF_UPDATE_COUNT) {
                    inbox.addLine(ui.getName());
                    added++;
                }
            }
            if (added != count) {
                inbox.setSummaryText(res.getQuantityString(R.plurals.not_additional_count,
                        count - added, count - added));
            }
            builder.setStyle(inbox);
            builder.setNumber(availableUpdates.size());

            if (count == 1) {
                i = new Intent(this, DownloadReceiver.class);
                i.setAction(DownloadReceiver.ACTION_START_DOWNLOAD);
                i.putExtra(DownloadReceiver.EXTRA_UPDATE_INFO, (Parcelable) realUpdates.getFirst());
                PendingIntent downloadIntent = PendingIntent.getBroadcast(this, 0, i,
                        PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_UPDATE_CURRENT);

                builder.addAction(R.drawable.ic_tab_download,
                        res.getString(R.string.not_action_download), downloadIntent);
            }

            // Trigger the notification
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(R.string.not_new_updates_found_title, builder.build());
        }

        sendBroadcast(finishedIntent);
    }

    /**
     * CandyOS: the update feed. CM11 asked Cyanogen's update server (gone); CandyOS
     * publishes a LineageOS-style JSON feed per device (scripts/candyos-publish-ota.sh),
     * named by lineage.updater.uri with {device} for the device name.
     */
    private String getFeedUrl() {
        String uri = SystemProperties.get("lineage.updater.uri");
        if (TextUtils.isEmpty(uri)) {
            uri = SystemProperties.get("cm.updater.uri");
        }
        if (TextUtils.isEmpty(uri)) {
            uri = getString(R.string.conf_update_server_url_def);
        }
        // The stable branch has its own list: {device}-stable.json.
        final String device = Utils.getDeviceType();
        return uri.replace("{device}", Utils.getUpdateType(this) == Constants.UPDATE_TYPE_STABLE
                ? device + "-stable" : device);
    }

    private void getAvailableUpdates() {
        final Intent finishedIntent = new Intent(ACTION_CHECK_FINISHED);
        final String json;
        try {
            json = Http.get(getFeedUrl(), Utils.getUserAgentString(this));
        } catch (java.io.IOException e) {
            Log.e(TAG, "Could not get the update feed", e);
            sendBroadcast(finishedIntent);
            return;
        }
        LinkedList<UpdateInfo> lastUpdates = State.loadState(this);
        LinkedList<UpdateInfo> updates = parseJSON(json, Utils.getUpdateType(this));

        int newUpdates = 0, realUpdates = 0;
        for (UpdateInfo ui : updates) {
            if (!lastUpdates.contains(ui)) {
                newUpdates++;
            }
            if (ui.isNewerThanInstalled()) {
                realUpdates++;
            }
        }

        finishedIntent.putExtra(EXTRA_UPDATE_COUNT, updates.size());
        finishedIntent.putExtra(EXTRA_REAL_UPDATE_COUNT, realUpdates);
        finishedIntent.putExtra(EXTRA_NEW_UPDATE_COUNT, newUpdates);

        recordAvailableUpdates(updates, finishedIntent);
        State.saveState(this, updates);
    }

    /** The feed: a JSON array of builds, or LineageOS's {"response": [...]}. */
    private LinkedList<UpdateInfo> parseJSON(String jsonString, int updateType) {
        LinkedList<UpdateInfo> updates = new LinkedList<UpdateInfo>();
        try {
            final String trimmed = jsonString.trim();
            final JSONArray updateList = trimmed.startsWith("[")
                    ? new JSONArray(trimmed)
                    : new JSONObject(trimmed).getJSONArray("response");
            Log.d(TAG, "Got update JSON data with " + updateList.length() + " entries");
            for (int i = 0; i < updateList.length(); i++) {
                if (updateList.isNull(i)) {
                    continue;
                }
                final JSONObject build = updateList.getJSONObject(i);
                final JSONArray files = build.optJSONArray("files");
                if (files != null) {
                    for (int j = 0; j < files.length(); j++) {
                        UpdateInfo info = parseUpdateJSONObject(build, files.getJSONObject(j),
                                updateType);
                        if (info != null) updates.add(info);
                    }
                } else {
                    UpdateInfo info = parseUpdateJSONObject(build, build, updateType);
                    if (info != null) updates.add(info);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error in JSON result", e);
        }
        return updates;
    }

    private UpdateInfo parseUpdateJSONObject(JSONObject build, JSONObject file, int updateType)
            throws JSONException {
        final String url = file.getString("url");
        UpdateInfo ui = new UpdateInfo.Builder()
                .setFileName(file.getString("filename"))
                .setDownloadUrl(url)
                .setChangelogUrl(changelogUrlFor(url))
                // CandyOS: the feed carries SHA-256; it takes CM11's MD5 slot
                .setMD5Sum(file.optString("sha256", file.optString("md5sum", "")))
                .setApiLevel(file.optInt("os_sdk_level", build.optInt("os_sdk_level",
                        Utils.getInstalledApiLevel())))
                .setBuildDate(build.optLong("datetime", file.optLong("datetime", 0)))
                .setType(build.optString("type", "unofficial"))
                .setIncremental(build.optString("version", ""))
                .build();

        // Only builds newer than the installed one, on either branch: moving from nightly
        // to stable waits for a stable newer than the nightly installed (no downgrades).
        if (!ui.isNewerThanInstalled()) {
            Log.d(TAG, "Build " + ui.getFileName() + " is older than the installed build");
            return null;
        }

        return ui;
    }

    /** The GitHub release API page for a release download URL, else "". */
    private static String changelogUrlFor(String downloadUrl) {
        final java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https://github.com/([^/]+)/([^/]+)/releases/download/([^/]+)/.*")
                .matcher(downloadUrl);
        return m.matches() ? "https://api.github.com/repos/" + m.group(1) + "/" + m.group(2)
                + "/releases/tags/" + m.group(3) : "";
    }
}
