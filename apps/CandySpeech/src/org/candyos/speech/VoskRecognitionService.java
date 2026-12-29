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

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Android's speech recognition service backed by Vosk. One phrase per session, like the
 * platform's other recognizers: partial results while you speak, a final result when you
 * pause (or when the caller stops listening). Audio is read here and never leaves the phone.
 */
public class VoskRecognitionService extends RecognitionService {
    private static final String TAG = "CandySpeech";
    private static final int RATE = 16000;
    private static final long NO_SPEECH_TIMEOUT_MS = 8000;
    private static final long MAX_SESSION_MS = 60000;

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private static final Object SESSION_LOCK = new Object();
    private Session mSession;
    private android.os.ParcelFileDescriptor mSessionSource;
    private int mSessionRate = RATE;

    @Override
    protected void onStartListening(Intent intent, Callback listener) {
        stopSession();
        // Audio handed over by the caller (Android 13+ EXTRA_AUDIO_SOURCE) needs no microphone.
        android.os.ParcelFileDescriptor source = Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,
                        android.os.ParcelFileDescriptor.class)
                : null;
        if (source != null && Build.VERSION.SDK_INT >= 33) {
            int rate = intent.getIntExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE);
            int enc = intent.getIntExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,
                    AudioFormat.ENCODING_PCM_16BIT);
            int channels = intent.getIntExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
            if (enc != AudioFormat.ENCODING_PCM_16BIT || channels != 1) {
                error(listener, SpeechRecognizer.ERROR_AUDIO);
                return;
            }
            mSessionSource = source;
            mSessionRate = rate;
        } else {
            mSessionSource = null;
            mSessionRate = RATE;
        }
        if (mSessionSource == null && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            error(listener, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
            return;
        }
        String language = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE);
        if (language != null && !language.toLowerCase(Locale.ROOT).startsWith("en")) {
            error(listener, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE);
            return;
        }
        boolean partials = intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        // Before Android checks the caller's microphone access (right after this returns):
        // only a foreground app may record, so listen as a microphone foreground service.
        goForeground();
        mSession = new Session(listener, partials, mSessionSource, mSessionRate);
        mSession.start();
    }

    @Override
    protected void onStopListening(Callback listener) {
        if (mSession != null) mSession.finish();
    }

    @Override
    protected void onCancel(Callback listener) {
        stopSession();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ModelStore.warmUp(this); // so the first tap of the mic doesn't wait for the model
    }

    @Override
    public void onDestroy() {
        stopSession();
        super.onDestroy();
    }

    private void stopSession() {
        if (mSession != null) {
            mSession.cancel();
            mSession = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private static final int NOTIFICATION_ID = 1;
    private static final String CHANNEL = "listening";

    private void goForeground() {
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            android.app.NotificationChannel ch = new android.app.NotificationChannel(CHANNEL,
                    getString(R.string.channel), android.app.NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        android.app.Notification n = new android.app.Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(getString(R.string.listening))
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, n,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, n);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "can't listen in the foreground", e);
        }
    }

    private static void error(Callback cb, int code) {
        try {
            cb.error(code);
        } catch (RemoteException ignored) {
            // the caller is gone
        }
    }

    private static String text(String json, String key) {
        try {
            return new JSONObject(json).optString(key, "").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static Bundle results(String text) {
        Bundle b = new Bundle();
        ArrayList<String> list = new ArrayList<String>();
        list.add(text);
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, list);
        b.putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES, new float[] { 1f });
        return b;
    }

    /** One listening session on its own thread. */
    private final class Session extends Thread {
        private final Callback mCb;
        private final boolean mPartials;
        private volatile boolean mCancelled;
        private volatile boolean mFinishRequested;
        private final android.os.ParcelFileDescriptor mSource;
        private final int mRate;

        Session(Callback cb, boolean partials, android.os.ParcelFileDescriptor source, int rate) {
            super("CandySpeech-session");
            mCb = cb;
            mPartials = partials;
            mSource = source;
            mRate = rate;
        }

        void finish() {
            mFinishRequested = true;
        }

        void cancel() {
            mCancelled = true;
            interrupt();
        }

        private void post(final Runnable r) {
            mMain.post(new Runnable() {
                @Override
                public void run() {
                    if (mCancelled) return;
                    try {
                        r.run();
                    } catch (RuntimeException e) {
                        Log.w(TAG, "callback failed", e);
                    }
                }
            });
        }

        private void fail(final int code) {
            post(new Runnable() {
                @Override public void run() { error(mCb, code); }
            });
        }

        @Override
        public void run() {
            // one session at a time uses the shared recognizer; a cancelled one exits within a
            // buffer (~200 ms)
            synchronized (SESSION_LOCK) {
                if (!mCancelled) runLocked();
            }
            final Session self = this;
            mMain.post(new Runnable() {
                @Override
                public void run() {
                    if (mSession == self) {
                        mSession = null;
                        stopForeground(STOP_FOREGROUND_REMOVE); // done listening
                    }
                }
            });
        }

        private void runLocked() {
            Model model;
            try {
                model = ModelStore.get(VoskRecognitionService.this);
            } catch (Throwable t) {
                Log.e(TAG, "can't load the speech model", t);
                fail(SpeechRecognizer.ERROR_SERVER);
                return;
            }
            int minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            int bufSize = Math.max(minBuf, mRate / 5 * 2); // ~200 ms
            AudioRecord rec = null;
            java.io.InputStream in = null;
            if (mSource != null) {
                in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(mSource);
            } else {
                try {
                    rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                            bufSize * 2);
                } catch (Exception e) {
                    fail(SpeechRecognizer.ERROR_AUDIO);
                    return;
                }
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                    rec.release();
                    fail(SpeechRecognizer.ERROR_AUDIO);
                    return;
                }
            }
            try {
                final Recognizer recognizer = ModelStore.recognizer(VoskRecognitionService.this, mRate);
                if (rec != null) rec.startRecording();
                post(new Runnable() {
                    @Override public void run() {
                        try { mCb.readyForSpeech(new Bundle()); } catch (RemoteException ignored) { }
                    }
                });
                byte[] buf = new byte[bufSize];
                long started = System.currentTimeMillis();
                boolean heard = false;
                String lastPartial = "";
                String finalText = null;
                while (!mCancelled) {
                    int n = rec != null ? rec.read(buf, 0, buf.length) : readFully(in, buf);
                    if (n <= 0) {
                        if (rec == null) { // the handed-over audio ended
                            finalText = text(recognizer.getFinalResult(), "text");
                            break;
                        }
                        fail(SpeechRecognizer.ERROR_AUDIO);
                        return;
                    }
                    final float rms = rmsDb(buf, n);
                    post(new Runnable() {
                        @Override public void run() {
                            try { mCb.rmsChanged(rms); } catch (RemoteException ignored) { }
                        }
                    });
                    if (recognizer.acceptWaveForm(buf, n)) {
                        String t = text(recognizer.getResult(), "text");
                        if (!t.isEmpty()) {
                            finalText = t;
                            break;
                        }
                    } else {
                        final String p = text(recognizer.getPartialResult(), "partial");
                        if (!p.isEmpty() && !p.equals(lastPartial)) {
                            lastPartial = p;
                            if (!heard) {
                                heard = true;
                                post(new Runnable() {
                                    @Override public void run() {
                                        try { mCb.beginningOfSpeech(); } catch (RemoteException ignored) { }
                                    }
                                });
                            }
                            if (mPartials) {
                                post(new Runnable() {
                                    @Override public void run() {
                                        try { mCb.partialResults(results(p)); } catch (RemoteException ignored) { }
                                    }
                                });
                            }
                        }
                    }
                    long elapsed = System.currentTimeMillis() - started;
                    if (mFinishRequested || elapsed > MAX_SESSION_MS) {
                        finalText = text(recognizer.getFinalResult(), "text");
                        break;
                    }
                    if (!heard && elapsed > NO_SPEECH_TIMEOUT_MS) {
                        fail(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
                        return;
                    }
                }
                if (mCancelled) return;
                final String done = finalText == null ? "" : finalText;
                post(new Runnable() {
                    @Override public void run() {
                        try {
                            mCb.endOfSpeech();
                            if (done.isEmpty()) mCb.error(SpeechRecognizer.ERROR_NO_MATCH);
                            else mCb.results(results(done));
                        } catch (RemoteException ignored) { }
                    }
                });
            } catch (Throwable t) {
                Log.e(TAG, "recognition failed", t);
                fail(SpeechRecognizer.ERROR_CLIENT);
            } finally {
                if (rec != null) {
                    try { rec.stop(); } catch (Exception ignored) { }
                    rec.release();
                }
                if (in != null) {
                    try { in.close(); } catch (Exception ignored) { }
                }
            }
        }
    }

    /** Reads a whole buffer from handed-over audio (pipes deliver it in pieces). */
    private static int readFully(java.io.InputStream in, byte[] buf) throws java.io.IOException {
        int total = 0;
        while (total < buf.length) {
            int n = in.read(buf, total, buf.length - total);
            if (n < 0) break;
            total += n;
        }
        return total & ~1; // whole 16-bit samples
    }

    /** Loudness in roughly the -2..10 dB range Android's recognizers report. */
    private static float rmsDb(byte[] buf, int n) {
        long sum = 0;
        int samples = n / 2;
        for (int i = 0; i + 1 < n; i += 2) {
            int s = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
            sum += (long) s * s;
        }
        double rms = Math.sqrt(sum / (double) Math.max(1, samples));
        double db = 20 * Math.log10(Math.max(rms, 1) / 32768.0) + 60; // ~0..60
        return (float) (db / 5.0 - 2.0);
    }
}
