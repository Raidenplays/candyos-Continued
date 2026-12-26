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


package com.android.mms.ui;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.widget.Toast;

import com.android.mms.R;

import java.util.ArrayList;

/**
 * CandyOS: asks to be the default SMS app, or for permissions, before Messaging opens.
 *
 * <p>4.4 introduced the default SMS app, but it was a setting and Messaging's permissions
 * were granted at install. Now the default SMS app is a role the user grants; holding it
 * grants SMS access, and the message list cannot be read without it. In the ROM Messaging is
 * already the default and this is never shown. If the user says no, Messaging still opens
 * with 4.4's own "not your default SMS app" banner, as long as it can read the messages.
 */
public class PermissionGateActivity extends Activity {

    private static final int REQUEST_DEFAULT_SMS = 1;
    private static final int REQUEST_PERMISSIONS = 2;
    private static final String PREF_ASKED_DEFAULT = "candyos_asked_default_sms";

    private static String[] requiredPermissions() {
        ArrayList<String> list = new ArrayList<String>();
        list.add(Manifest.permission.READ_SMS);
        list.add(Manifest.permission.READ_CONTACTS);
        list.add(Manifest.permission.READ_PHONE_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            list.add("android.permission.POST_NOTIFICATIONS");
        }
        return list.toArray(new String[list.size()]);
    }

    static boolean isNeeded(Context context) {
        if (!missingPermissions(context).isEmpty()) {
            return true;
        }
        return canRequestRole(context) && !isDefault(context)
                && !prefs(context).getBoolean(PREF_ASKED_DEFAULT, false);
    }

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
        if (canRequestRole(this) && !isDefault(this)
                && !prefs(this).getBoolean(PREF_ASKED_DEFAULT, false)) {
            prefs(this).edit().putBoolean(PREF_ASKED_DEFAULT, true).apply();
            RoleManager roleManager = getSystemService(RoleManager.class);
            startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS),
                    REQUEST_DEFAULT_SMS);
        } else {
            requestMissingPermissions();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_DEFAULT_SMS) {
            requestMissingPermissions();
        }
    }

    private void requestMissingPermissions() {
        ArrayList<String> missing = missingPermissions(this);
        if (missing.isEmpty()) {
            continueToMessaging();
        } else {
            if (missing.contains("android.permission.POST_NOTIFICATIONS")) {
                prefs(this).edit().putBoolean("candyos_asked_notifications", true).apply();
            }
            requestPermissions(missing.toArray(new String[missing.size()]), REQUEST_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        if (requestCode != REQUEST_PERMISSIONS) {
            return;
        }
        if (missingEssential(this)) {
            Toast.makeText(this, R.string.candyos_permissions_needed, Toast.LENGTH_LONG).show();
            finish();
        } else {
            continueToMessaging();
        }
    }

    private void continueToMessaging() {
        // The caches MmsApp fills at start-up were refused before the permissions came in.
        new Thread(new Runnable() {
            public void run() {
                com.android.mms.data.RecipientIdCache.fill();
            }
        }, "RecipientIdCache.refill").start();
        com.android.mms.data.Conversation.init(getApplicationContext());
        Intent original = getIntent().getParcelableExtra(Intent.EXTRA_INTENT);
        if (original == null) {
            original = new Intent(this, ConversationList.class);
        }
        startActivity(original);
        finish();
    }

    /** SMS and contacts are needed to show anything; notifications are optional. */
    private static boolean missingEssential(Context context) {
        for (String p : missingPermissions(context)) {
            if (!"android.permission.POST_NOTIFICATIONS".equals(p)) {
                return true;
            }
        }
        return false;
    }

    private static ArrayList<String> missingPermissions(Context context) {
        ArrayList<String> missing = new ArrayList<String>();
        for (String permission : requiredPermissions()) {
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        // Asking for notifications once is enough; a "no" must not lock the app.
        if (missing.contains("android.permission.POST_NOTIFICATIONS")
                && prefs(context).getBoolean("candyos_asked_notifications", false)) {
            missing.remove("android.permission.POST_NOTIFICATIONS");
        }
        return missing;
    }

    private static boolean canRequestRole(Context context) {
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        return roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS);
    }

    private static boolean isDefault(Context context) {
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        return roleManager != null && roleManager.isRoleHeld(RoleManager.ROLE_SMS);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
