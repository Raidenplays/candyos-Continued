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
package com.cyanogenmod.filemanager.util;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.core.content.FileProvider;

import java.io.File;

/**
 * CandyOS: CM11 handed files to other apps as file:// links. Android 7.0+ blocks those
 * leaving an app, and apps built for Android 11+ can't read most paths anyway, so files go
 * out as content:// links from this app's FileProvider (res/xml/file_paths.xml), which the
 * receiving app reads through the grant on the intent.
 */
public final class FileUris {
    private static final String TAG = "FileUris";
    public static final String AUTHORITY = "com.cyanogenmod.filemanager.files";

    private FileUris() {}

    public static Uri forFile(Context context, File file) {
        try {
            return FileProvider.getUriForFile(context, AUTHORITY, file);
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "no content link for " + file + "; using a file link", e);
            return Uri.fromFile(file);
        }
    }
}
