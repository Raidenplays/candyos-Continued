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
 * limitations under the License
 */

package com.android.dialer;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * CandyOS: asks to be the default phone app, or for permissions, before the dialer opens.
 *
 * <p>4.4 was the phone app by being part of the system, and its permissions were granted
 * at install. A phone app is now one the user chooses, which grants its permissions and
 * gives it the in-call screen. The 4.4 screens load contacts and call history as soon as
 * they open, so they wait here until the answer is in. In the ROM the app is already the
 * default phone app and this is never shown.
 */
public class PermissionGateActivity extends Activity {

    private static final int REQUEST_DEFAULT_DIALER = 1;
    private static final int REQUEST_PERMISSIONS = 2;
    private static final String PREF_ASKED_DEFAULT = "candyos_asked_default_dialer";

    static final String[] REQUIRED_PERMISSIONS = {
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
    };

    /**
     * Whether the dialer has to stop here first: a permission is missing, or it has never
     * asked to be the default phone app.
     */
    static boolean isNeeded(Context context) {
        if (!missingPermissions(context).isEmpty()) {
            return true;
        }
        return canRequestRole(context) && !isDefault(context)
                && !prefs(context).getBoolean(PREF_ASKED_DEFAULT, false);
    }

    /** Opens the gate in place of the given launch, which it repeats once it is done. */
    static void start(Activity from) {
        Intent gate = new Intent(from, PermissionGateActivity.class);
        gate.putExtra(Intent.EXTRA_INTENT, new Intent(from.getIntent()));
        from.startActivity(gate);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return;
        }
        if (canRequestRole(this) && !isDefault(this)) {
            prefs(this).edit().putBoolean(PREF_ASKED_DEFAULT, true).apply();
            RoleManager roleManager = getSystemService(RoleManager.class);
            startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER),
                    REQUEST_DEFAULT_DIALER);
        } else {
            requestMissingPermissions();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_DEFAULT_DIALER) {
            requestMissingPermissions();
        }
    }

    private void requestMissingPermissions() {
        ArrayList<String> missing = missingPermissions(this);
        if (missing.isEmpty()) {
            continueToDialer();
        } else {
            requestPermissions(missing.toArray(new String[missing.size()]),
                    REQUEST_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        if (requestCode != REQUEST_PERMISSIONS) {
            return;
        }
        if (missingPermissions(this).isEmpty()) {
            continueToDialer();
        } else {
            showPermissionsNeeded();
        }
    }

    /**
     * Android 13 and later block some permissions (call log among them) for apps installed
     * from a file, without asking; the request just fails. Say so, and offer the app's info
     * page, where "Allow restricted settings" (in its menu) lifts the block.
     */
    private void showPermissionsNeeded() {
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_HOLO_LIGHT)
                .setMessage(R.string.candyos_permissions_restricted)
                .setPositiveButton(R.string.candyos_open_app_info,
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        startActivity(new Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", getPackageName(), null)));
                        finish();
                    }
                })
                .setNegativeButton(android.R.string.cancel,
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        finish();
                    }
                })
                .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(android.content.DialogInterface d) {
                        finish();
                    }
                })
                .show();
    }

    private void continueToDialer() {
        Intent original = getIntent().getParcelableExtra(Intent.EXTRA_INTENT);
        if (original == null) {
            original = new Intent(this, DialtactsActivity.class);
        }
        startActivity(original);
        finish();
    }

    private static ArrayList<String> missingPermissions(Context context) {
        ArrayList<String> missing = new ArrayList<String>();
        for (String permission : REQUIRED_PERMISSIONS) {
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        return missing;
    }

    private static boolean canRequestRole(Context context) {
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        return roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER);
    }

    private static boolean isDefault(Context context) {
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        return roleManager != null && roleManager.isRoleHeld(RoleManager.ROLE_DIALER);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
