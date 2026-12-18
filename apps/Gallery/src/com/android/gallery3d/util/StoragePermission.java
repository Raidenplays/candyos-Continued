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
 * limitations under the License.
 */

package com.android.gallery3d.util;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

import com.android.gallery3d.R;

/** Runtime storage permission, which 4.4 granted at install time. */
public final class StoragePermission {
    private static final int REQUEST_CODE = 0x5370;

    private StoragePermission() {}

    public static boolean isGranted(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || (context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                        == PackageManager.PERMISSION_GRANTED
                && context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        == PackageManager.PERMISSION_GRANTED);
    }

    /** Asks for the permission if it is missing. Returns true if it was already there. */
    public static boolean request(Activity activity) {
        if (isGranted(activity)) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // ACCESS_MEDIA_LOCATION keeps the location in the photo details.
            activity.requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.ACCESS_MEDIA_LOCATION}, REQUEST_CODE);
        } else {
            activity.requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_CODE);
        }
        return false;
    }

    /**
     * For onRequestPermissionsResult. Returns true if the answer was yes, and closes the
     * activity if it was no.
     */
    public static boolean onResult(Activity activity, int requestCode) {
        if (requestCode != REQUEST_CODE) return false;
        if (isGranted(activity)) return true;
        Toast.makeText(activity, R.string.storage_permission_needed, Toast.LENGTH_LONG).show();
        activity.finish();
        return false;
    }
}
