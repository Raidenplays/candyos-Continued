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

package com.android.mms.transaction;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.telephony.SmsManager;
import android.text.TextUtils;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sends and fetches MMS PDUs.
 *
 * <p>CandyOS: in 4.4 each transaction brought up the carrier's MMS data connection itself
 * and spoke HTTP to the MMSC (HttpUtils). Apps can no longer do either. The phone service
 * now does both for the default SMS app through SmsManager.sendMultimediaMessage() and
 * downloadMultimediaMessage(). This class makes those calls look like 4.4's: it blocks
 * until the result arrives and returns the response PDU, so the transactions above
 * (SendTransaction, RetrieveTransaction and the rest) are unchanged.
 */
public final class MmsTransport {

    private static final String TAG = "MmsTransport";
    private static final String ACTION_RESULT = "com.android.mms.transaction.MMS_RESULT";
    private static final String EXTRA_ID = "id";
    /** Longer than the phone service's own HTTP timeouts and retries. */
    private static final long TIMEOUT_MINUTES = 5;
    /** PendingIntent.FLAG_MUTABLE: the phone service fills in the result. */
    private static final int FLAG_MUTABLE = 1 << 25;

    private static final AtomicInteger sNextId = new AtomicInteger();
    private static Handler sResultHandler;

    private MmsTransport() {}

    /**
     * Sends a PDU (a SendReq, or a notify-response, acknowledge or read report) and returns
     * the MMSC's response PDU, which may be empty for the kinds that have none.
     *
     * @param mmscUrl the MMSC to send to, or null for the carrier's configured one
     */
    public static byte[] send(Context context, byte[] pdu, String mmscUrl) throws IOException {
        return send(context, pdu, mmscUrl, -1);
    }

    /**
     * Like {@link #send(Context, byte[], String)}, through the given subscription
     * (-1 for the default MMS SIM).
     */
    public static byte[] send(Context context, byte[] pdu, String mmscUrl, int subId)
            throws IOException {
        File file = MmsFileProvider.newFile(context, "send");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(pdu);
            } finally {
                out.close();
            }
            final Result result = new Result();
            PendingIntent sent = resultIntent(context, result);
            smsManager(subId).sendMultimediaMessage(context,
                    MmsFileProvider.uriFor(context, file),
                    TextUtils.isEmpty(mmscUrl) ? null : mmscUrl, null, sent);
            result.await();
            if (result.code != Activity.RESULT_OK) {
                throw new IOException("MMS send failed, result " + result.code
                        + ", HTTP " + result.httpStatus);
            }
            return result.data != null ? result.data : new byte[0];
        } finally {
            file.delete();
        }
    }

    /** Downloads the PDU at the given content location. */
    public static byte[] download(Context context, String url) throws IOException {
        return download(context, url, -1);
    }

    /**
     * Downloads through the given subscription (-1 for the default MMS SIM). An MMS has to be
     * fetched on the SIM its notification came to; another SIM's carrier won't serve it.
     */
    public static byte[] download(Context context, String url, int subId) throws IOException {
        File file = MmsFileProvider.newFile(context, "download");
        try {
            final Result result = new Result();
            PendingIntent downloaded = resultIntent(context, result);
            smsManager(subId).downloadMultimediaMessage(context, url,
                    MmsFileProvider.uriFor(context, file), null, downloaded);
            result.await();
            if (result.code != Activity.RESULT_OK) {
                throw new IOException("MMS download failed, result " + result.code
                        + ", HTTP " + result.httpStatus);
            }
            return readFile(file);
        } finally {
            file.delete();
        }
    }

    private static SmsManager smsManager(int subId) {
        return subId >= 0 ? SmsManager.getSmsManagerForSubscriptionId(subId)
                : SmsManager.getDefault();
    }

    private static final class Result {
        final CountDownLatch done = new CountDownLatch(1);
        int code = Activity.RESULT_CANCELED;
        int httpStatus;
        byte[] data;

        void await() throws IOException {
            try {
                if (!done.await(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                    throw new IOException("MMS request timed out");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted waiting for MMS result");
            }
        }
    }

    /** A one-off broadcast that records the result and wakes the waiting transaction. */
    private static PendingIntent resultIntent(Context context, final Result result) {
        final Context app = context.getApplicationContext();
        final int id = sNextId.incrementAndGet();
        final String action = ACTION_RESULT + "." + id;
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                result.code = getResultCode();
                result.httpStatus = intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0);
                result.data = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA);
                app.unregisterReceiver(this);
                result.done.countDown();
            }
        }, new IntentFilter(action), null, resultHandler(), Context.RECEIVER_NOT_EXPORTED);
        Intent intent = new Intent(action).setPackage(app.getPackageName());
        int flags = PendingIntent.FLAG_ONE_SHOT;
        if (Build.VERSION.SDK_INT >= 31) {
            flags |= FLAG_MUTABLE;
        }
        return PendingIntent.getBroadcast(app, id, intent, flags | PendingIntent.FLAG_MUTABLE);
    }

    /** Results arrive on their own thread: the transaction thread is waiting for them. */
    private static synchronized Handler resultHandler() {
        if (sResultHandler == null) {
            HandlerThread thread = new HandlerThread(TAG);
            thread.start();
            sResultHandler = new Handler(thread.getLooper());
        }
        return sResultHandler;
    }

    private static byte[] readFile(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            byte[] data = new byte[(int) file.length()];
            int read = 0;
            while (read < data.length) {
                int n = in.read(data, read, data.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            if (read == 0) {
                Log.w(TAG, "Downloaded PDU is empty");
            }
            return data;
        } finally {
            in.close();
        }
    }
}
