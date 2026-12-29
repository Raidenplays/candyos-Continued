/*
 * Copyright (C) 2026 CandyOS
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

package com.android.inputmethod.latin;

import android.content.ClipDescription;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * CandyOS: sends a picture chip (a screenshot or a copied picture) to the app being typed in.
 * The picture is copied into the keyboard's own cache first, so the app only ever gets a
 * read-once link to that copy, never access to the rest of the photos.
 */
final class PastePictures {
    static final String AUTHORITY = "com.android.inputmethod.latin.paste";
    private static final int KEEP = 5;

    private PastePictures() {}

    /**
     * Sends the picture straight to the app if it takes pictures; otherwise puts it on the
     * clipboard and presses Paste, which apps that can paste images accept.
     * {@code onClipboard} runs after the picture was put on the clipboard.
     */
    static void send(final InputMethodService ims, final Uri source, final String mime,
            final boolean direct, final Runnable onClipboard) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Uri shared = copy(ims, source, mime);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (shared == null) {
                            Toast.makeText(ims, "Couldn't open the picture",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (direct && commit(ims, shared, mime)) return;
                        pasteViaClipboard(ims, shared);
                        if (onClipboard != null) onClipboard.run();
                    }
                });
            }
        }, "PastePicture").start();
    }

    private static Uri copy(final InputMethodService ims, final Uri source, final String mime) {
        final File dir = new File(ims.getCacheDir(), "paste");
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        prune(dir);
        final String ext = mime.endsWith("jpeg") || mime.endsWith("jpg") ? ".jpg"
                : mime.endsWith("webp") ? ".webp" : mime.endsWith("gif") ? ".gif" : ".png";
        final File out = new File(dir, "picture-" + System.currentTimeMillis() + ext);
        try (InputStream in = ims.getContentResolver().openInputStream(source);
             OutputStream os = new FileOutputStream(out)) {
            if (in == null) return null;
            final byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } catch (Exception e) {
            out.delete();
            return null;
        }
        return FileProvider.getUriForFile(ims, AUTHORITY, out);
    }

    /** Keeps only the last few copies. */
    private static void prune(final File dir) {
        final File[] files = dir.listFiles();
        if (files == null || files.length < KEEP) return;
        java.util.Arrays.sort(files, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (int i = 0; i <= files.length - KEEP; i++) files[i].delete();
    }

    private static void pasteViaClipboard(final InputMethodService ims, final Uri uri) {
        final android.content.ClipboardManager cm =
                ims.getSystemService(android.content.ClipboardManager.class);
        final InputConnection ic = ims.getCurrentInputConnection();
        if (cm == null || ic == null) return;
        cm.setPrimaryClip(android.content.ClipData.newUri(ims.getContentResolver(), "Picture",
                uri));
        if (!ic.performContextMenuAction(android.R.id.paste)) {
            Toast.makeText(ims, "Picture copied: long-press and Paste", Toast.LENGTH_SHORT)
                    .show();
        }
    }

    private static boolean commit(final InputMethodService ims, final Uri uri, final String mime) {
        final InputConnection ic = ims.getCurrentInputConnection();
        if (ic == null) return false;
        final InputContentInfo info = new InputContentInfo(uri,
                new ClipDescription("Picture", new String[] { mime }), null);
        return ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                null);
    }
}
