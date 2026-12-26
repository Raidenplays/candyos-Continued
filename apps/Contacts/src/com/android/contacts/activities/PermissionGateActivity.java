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

package com.android.contacts.activities;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

import com.android.contacts.R;

import java.util.ArrayList;

/**
 * CandyOS: asks for the contacts permissions before the contact list opens.
 *
 * <p>In 4.4 they were granted at install. The ROM still grants them up front to the
 * system's contacts app, so there this is never shown; an installed copy asks here first,
 * because the 4.4 screens start loading contacts as soon as they open.
 */
public class PermissionGateActivity extends Activity {

    private static final int REQUEST_PERMISSIONS = 1;

    private static final String[] REQUIRED_PERMISSIONS = {
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.GET_ACCOUNTS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.CALL_PHONE,
    };

    /** Whether a permission the contact screens need is missing. */
    static boolean isNeeded(Context context) {
        return !missingPermissions(context).isEmpty();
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
        if (savedInstanceState == null) {
            ArrayList<String> missing = missingPermissions(this);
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
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
            Intent original = getIntent().getParcelableExtra(Intent.EXTRA_INTENT);
            startActivity(original != null ? original : new Intent(this, PeopleActivity.class));
        } else {
            Toast.makeText(this, R.string.candyos_permissions_needed, Toast.LENGTH_LONG).show();
        }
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
}
