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

package com.android.mms.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * CandyOS: keeps the last crash's details on the phone and shows them the next time the app
 * opens, with a Copy button, so a crash can be reported without a computer. Nothing is sent
 * anywhere; the file is deleted once shown.
 */
public final class CrashReport {
    private static final String FILE = "last_crash.txt";

    private CrashReport() {}

    public static void install(final Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("CandyOS Messaging crash");
                pw.println("Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT
                        + "), " + Build.MANUFACTURER + " " + Build.MODEL);
                pw.println("Thread: " + thread.getName());
                error.printStackTrace(pw);
                pw.flush();
                try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(),
                        FILE))) {
                    out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
                // never get in the way of the crash itself
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Shows the last crash, if there is one, then forgets it. */
    public static void showIfAny(final Activity activity) {
        final File file = new File(activity.getFilesDir(), FILE);
        if (!file.exists()) return;
        final String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            file.delete();
            return;
        }
        file.delete();
        new AlertDialog.Builder(activity)
                .setTitle("Messaging stopped last time")
                .setMessage(text.length() > 3000 ? text.substring(0, 3000) + "\u2026" : text)
                .setPositiveButton("Copy", (d, w) -> {
                    ClipboardManager cm = activity.getSystemService(ClipboardManager.class);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Crash", text));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
