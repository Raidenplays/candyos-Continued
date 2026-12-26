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

package com.android.contacts.common.vcard;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import java.io.File;

/**
 * CandyOS: where vCard import and export read and write, and the permission for it.
 *
 * <p>4.4 used the top of shared storage, with a storage permission granted at install. Apps
 * can no longer write there, so vCards now go to and are found in Downloads. The app uses
 * legacy storage (requestLegacyExternalStorage), so that import can find vCards other apps
 * saved there; in that mode reading and writing need the storage permission, which apps
 * targeting Android 10 can still be given on later versions, so it is asked for here.
 */
final class StoragePermission {

    static final int REQUEST_CODE = 0x5C0;

    private static final String[] PERMISSIONS = {
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
    };

    private StoragePermission() {}

    /**
     * Returns true if storage is accessible. Otherwise asks for it and returns false; the
     * activity then passes the answer to {@link #onResult}.
     */
    static boolean ensure(Activity activity) {
        for (String permission : PERMISSIONS) {
            if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(PERMISSIONS, REQUEST_CODE);
                return false;
            }
        }
        return true;
    }

    /** The directory vCards are exported to and imported from. */
    static File directory() {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    }

    /** Starts the activity again if access was granted, and closes it if not. */
    static void onResult(Activity activity, int requestCode) {
        if (requestCode != REQUEST_CODE) {
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            activity.recreate();
        } else {
            activity.finish();
        }
    }
}
