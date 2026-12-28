/*
 * Copyright (C) 2012-2014 The CyanogenMod Project (DvTonder)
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

package com.cyanogenmod.lockclock.preference;

import android.annotation.SuppressLint;
import android.app.ActionBar;
import android.appwidget.AppWidgetManager;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.PreferenceActivity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import com.cyanogenmod.lockclock.R;

import java.util.List;

public class Preferences extends PreferenceActivity {

    // only used when adding a new widget
    private int mNewWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    private static final int REQUEST_PERMISSIONS = 1;
    private static final int REQUEST_BACKGROUND_LOCATION = 2;

    /**
     * CandyOS: 4.4 granted cLock its calendar and location access at install. Since Android 6
     * they are asked for: here, when the widget is added or its settings open. The weather
     * update runs from an alarm, so the location also needs "allow all the time" (asked for
     * separately, as Android 11+ requires). Without location the weather still works with a
     * custom location.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) return;
        java.util.ArrayList<String> ask = new java.util.ArrayList<String>();
        if (com.cyanogenmod.lockclock.misc.Preferences.showCalendar(this)
                && !granted(Manifest.permission.READ_CALENDAR)) {
            ask.add(Manifest.permission.READ_CALENDAR);
        }
        if (wantsDeviceLocation() && !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            ask.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!ask.isEmpty()) {
            requestPermissions(ask.toArray(new String[0]), REQUEST_PERMISSIONS);
        } else {
            askBackgroundLocation();
        }
    }

    private boolean wantsDeviceLocation() {
        return com.cyanogenmod.lockclock.misc.Preferences.showWeather(this)
                && !com.cyanogenmod.lockclock.misc.Preferences.useCustomWeatherLocation(this);
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void askBackgroundLocation() {
        if (wantsDeviceLocation() && granted(Manifest.permission.ACCESS_COARSE_LOCATION)
                && !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
            requestPermissions(new String[] { Manifest.permission.ACCESS_BACKGROUND_LOCATION },
                    REQUEST_BACKGROUND_LOCATION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        if (requestCode == REQUEST_PERMISSIONS) {
            askBackgroundLocation();
        }
        // redraw with what we may now read
        sendBroadcast(new Intent(this, com.cyanogenmod.lockclock.ClockWidgetProvider.class)
                .setAction(com.cyanogenmod.lockclock.ClockWidgetService.ACTION_REFRESH_CALENDAR));
        com.cyanogenmod.lockclock.weather.WeatherUpdateService.scheduleNextUpdate(this, true);
    }

    @Override
    public void onBuildHeaders(List<Header> target) {
        loadHeadersFromResource(R.xml.preferences_headers, target);

        // Check if triggered from adding a new widget
        Intent intent = getIntent();
        if (intent != null
                && AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(intent.getAction())) {
            mNewWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mNewWidgetId);
            // See http://code.google.com/p/android/issues/detail?id=2539
            myResult(RESULT_CANCELED);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.options_menu, menu);

        ActionBar mActionBar = getActionBar();
        // Show up navigation and hide 'done' button when not triggered from adding a new widget
        if ((mActionBar != null) && (mNewWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID)) {
            mActionBar.setDisplayHomeAsUpEnabled(true);
            MenuItem item = menu.findItem(R.id.menu_done);
            item.setVisible(false);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle item selection
        switch (item.getItemId()) {
            case R.id.menu_done:
            case android.R.id.home:
                myResult(RESULT_OK);
                finish();
                return true;
            default:
                return super.onOptionsItemSelected(item);
        }
    }

    @Override
    public void onBackPressed() {
        // If launched from the configure intent, signal RESULT_OK
        myResult(RESULT_OK);
        super.onBackPressed();
    }

    private void myResult(int result) {
        if (mNewWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(result, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mNewWidgetId));
        }
    }

    /**
     * This is required to be able to build with API level 19
     */
    @SuppressLint("Override")
    @Override
    public boolean isValidFragment(String fragmentName) {
        // Assume a valid fragment name at all times
        return true;
    }
}
