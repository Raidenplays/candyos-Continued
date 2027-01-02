package com.android.launcher3;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

import java.util.List;

/**
 * A singleton wrapper class for GEL Integration.
 * Requires EdgeGestureManager functionality that is only available
 * in CyanogenMod.
 */
public class GelIntegrationHelper {
    private static final String TAG = "GelIntegrationHelper";
    private static final String GEL_ACTIVITY = "com.google.android.velvet.ui.VelvetActivity";
    private static final String GEL_PACKAGE_NAME = "com.google.android.googlequicksearchbox";

    private static final int EDGE_GESTURE_SERVICE_RIGHT_EDGE = 4;
    private static final int EDGE_GESTURE_SERVICE_LEFT_EDGE = 1;

    private static GelIntegrationHelper sInstance;

    private GelIntegrationHelper() {}

    public static GelIntegrationHelper getInstance() {
        if(sInstance == null) {
            sInstance = new GelIntegrationHelper();
        }
        return sInstance;
    }

    /**
     * 1. Registers an EdgeGestureActivationListener with the EdgeGestureManager so that
     *    the user can return to Trebuchet when they swipe from the right edge of the device.
     * 2. Starts the Google Now Activity with an exit_out_right transition animation so that
     *    the new Activity appears to slide in as another screen (similar to GEL).
     */
    public void registerSwipeBackGestureListenerAndStartGel(final Activity launcherActivity, boolean isLayoutRtl) {
        // CandyOS: CM11's EdgeGestureManager (swipe back from Google Now) doesn't exist on
        // Android 17; Back or Home returns to Trebuchet.
        // Attempt to use Intent.ACTION_ASSIST, if supported
        Intent intent = new Intent(Intent.ACTION_ASSIST);
        // Target only the Google Now Activity for right now.
        intent.setPackage(GEL_PACKAGE_NAME);
        if (!isIntentSupported(launcherActivity, intent)) {
            // Start the Global Search Activity
            final SearchManager searchManager =
                    (SearchManager) launcherActivity.getSystemService(Context.SEARCH_SERVICE);
            ComponentName globalSearchActivity = searchManager.getGlobalSearchActivity();
            intent = new Intent();
            intent.setComponent(globalSearchActivity);
        }

        try {
            launcherActivity.startActivity(intent);
            launcherActivity.overridePendingTransition(0, R.anim.exit_out_right);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "Unable to launch global search activity.");
        }
    }

    private boolean isIntentSupported(Context context, Intent intent) {
        PackageManager pm = context.getPackageManager();
        return pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null;
    }

}
