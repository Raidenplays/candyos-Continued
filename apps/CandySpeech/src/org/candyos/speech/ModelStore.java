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

package org.candyos.speech;

import android.content.Context;
import android.content.res.AssetManager;

import org.vosk.Model;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Finds and loads the speech model. In the ROM the model is installed read-only under
 * /product/etc/candyos-speech/en-us (used in place, no copy). A standalone APK carries it in
 * its assets instead, unpacked once into the app's files.
 */
final class ModelStore {
    static final String ROM_MODEL = "/product/etc/candyos-speech/en-us";
    private static final String ASSET_MODEL = "model-en-us";
    private static final String STAMP = ".unpacked-1";

    private static Model sModel;
    private static org.vosk.Recognizer sRecognizer;
    private static float sRecognizerRate;

    private ModelStore() {}

    /** The loaded model, loading it the first time (takes a second or two). */
    static synchronized Model get(Context context) throws IOException {
        if (sModel == null) sModel = new Model(path(context));
        return sModel;
    }

    /**
     * The recognizer, built once and reused: building it composes the model's graphs, the
     * slow part (a second or two on a phone). Callers reset() it before each phrase.
     */
    static synchronized org.vosk.Recognizer recognizer(Context context, float rate)
            throws IOException {
        if (sRecognizer == null || sRecognizerRate != rate) {
            if (sRecognizer != null) sRecognizer.close();
            sRecognizer = new org.vosk.Recognizer(get(context), rate);
            sRecognizerRate = rate;
        } else {
            sRecognizer.reset();
        }
        return sRecognizer;
    }

    /** Loads the model and builds the recognizer ahead of the first phrase. */
    static void warmUp(final Context context) {
        new Thread(() -> {
            try {
                synchronized (ModelStore.class) {
                    if (sRecognizer == null) recognizer(context, 16000f);
                }
            } catch (Throwable t) {
                android.util.Log.w("CandySpeech", "warm-up failed", t);
            }
        }, "CandySpeech-warmup").start();
    }

    private static String path(Context context) throws IOException {
        if (new File(ROM_MODEL, "am/final.mdl").isFile()) return ROM_MODEL;
        File dir = new File(context.getFilesDir(), ASSET_MODEL);
        if (!new File(dir, STAMP).isFile()) {
            deleteTree(dir);
            copyAssets(context.getAssets(), ASSET_MODEL, dir);
            if (!new File(dir, STAMP).createNewFile()) throw new IOException("can't mark model");
        }
        return dir.getAbsolutePath();
    }

    private static void copyAssets(AssetManager am, String from, File to) throws IOException {
        String[] children = am.list(from);
        if (children == null || children.length == 0) {
            to.getParentFile().mkdirs();
            try (InputStream in = am.open(from); OutputStream out = new FileOutputStream(to)) {
                byte[] buf = new byte[256 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return;
        }
        if (!to.isDirectory() && !to.mkdirs()) throw new IOException("can't create " + to);
        for (String child : children) copyAssets(am, from + "/" + child, new File(to, child));
    }

    private static void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
