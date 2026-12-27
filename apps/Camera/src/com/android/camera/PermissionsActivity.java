/*
 * Copyright (C) 2026 The CandyOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.camera;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

import com.android.camera2.R;

import java.util.ArrayList;
import java.util.List;

/**
 * CandyOS: asks for the runtime permissions the camera needs (Android 6+), then starts
 * the camera again with the intent it was launched with. 4.4 granted them at install.
 */
public class PermissionsActivity extends Activity {

    /** The original launch intent, to replay once permissions are granted. */
    public static final String EXTRA_NEXT = "com.android.camera.extra.NEXT";

    private static final String[] REQUIRED = {
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
    };
    private static final String[] OPTIONAL = {
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
    };
    private static final int REQUEST = 1;

    /** True when every permission the camera can't run without is granted. */
    public static boolean hasRequired(Context context) {
        for (String p : REQUIRED) {
            if (context.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) return; // the request is already showing
        List<String> ask = new ArrayList<String>();
        for (String p : REQUIRED) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) ask.add(p);
        }
        for (String p : OPTIONAL) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) ask.add(p);
        }
        if (ask.isEmpty()) {
            next();
        } else {
            requestPermissions(ask.toArray(new String[ask.size()]), REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        if (hasRequired(this)) {
            next();
        } else {
            Toast.makeText(this, R.string.camera_permissions_needed, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void next() {
        Intent next = getIntent().getParcelableExtra(EXTRA_NEXT);
        if (next != null) {
            // Started from inside the camera's own task: the launcher's NEW_TASK flags
            // would only bring this task back to the front instead of opening the camera.
            next.setFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(next);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
