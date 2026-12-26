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

import android.content.ContentUris;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class MediaStoreUtils {
    private static final int SCAN_TIMEOUT_SECONDS = 30;

    private MediaStoreUtils() {}

    /**
     * Adds a finished image or video to the media library, or refreshes its entry. The
     * scanner reads date, size, location and orientation from the file itself. Blocks, so
     * not for the main thread.
     *
     * @return the item's Uri, or null if it could not be added.
     */
    public static Uri scan(Context context, File file, String mimeType) {
        final Uri[] result = new Uri[1];
        final CountDownLatch done = new CountDownLatch(1);
        MediaScannerConnection.scanFile(context.getApplicationContext(),
                new String[] {file.getAbsolutePath()}, new String[] {mimeType},
                new MediaScannerConnection.OnScanCompletedListener() {
                    @Override
                    public void onScanCompleted(String path, Uri uri) {
                        result[0] = uri;
                        done.countDown();
                    }
                });
        try {
            done.await(SCAN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (result[0] == null) return null;
        // The scanner may name the volume differently than the rest of the app.
        Uri collection = mimeType.startsWith("video/")
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        return ContentUris.withAppendedId(collection, ContentUris.parseId(result[0]));
    }
}
