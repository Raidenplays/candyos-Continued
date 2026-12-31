/*
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the GNU GPLv2 license, like the rest of CMUpdater.
 */
package com.cyanogenmod.updater.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * CandyOS: the few plain GET requests the updater makes (the update feed and the
 * changelog), in place of CM11's Volley library, which Android 17's tree no longer has.
 * Call off the main thread.
 */
public final class Http {
    private static final int TIMEOUT_MS = 20000;

    private Http() {}

    public static String get(String url, String userAgent) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            if (userAgent != null) conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            final int code = conn.getResponseCode();
            if (code / 100 != 2) throw new IOException("HTTP " + code + " for " + url);
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            conn.disconnect();
        }
    }
}
