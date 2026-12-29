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

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * CandyOS: KitKat-style voice typing inside the keyboard. The mic key opens this panel in place
 * of the keys (instead of handing off to another app's voice keyboard); the platform's speech
 * recognition service does the listening. Words appear underlined while you speak and are typed
 * when each phrase ends; it keeps listening until you tap the mic, go back to the keys or leave
 * the field.
 */
public final class VoiceInputPanel extends FrameLayout {

    /** What the panel needs from the keyboard. */
    public interface Host {
        void onVoicePartial(String text);
        void onVoiceFinal(String text);
        void onVoiceDelete();
        void onVoiceClose();
        Locale getVoiceLocale();
        String getVoiceLanguageLabel();
    }

    private static final int HOLO_BLUE = 0xff33b5e5;
    private static final int KITKAT_RED = 0xffcc0000;

    private final Host mHost;
    private final TextView mStatus;
    private final TextView mLanguage;
    private final MicButton mMic;
    private SpeechRecognizer mRecognizer;
    private boolean mListening;
    private boolean mWantListening;
    private boolean mUsingOffline;

    public VoiceInputPanel(Context context, Host host) {
        super(context);
        mHost = host;
        setBackgroundColor(0xff1b1b1b);
        setClickable(true); // eat touches meant for the keys underneath

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(column, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        mStatus = new TextView(context);
        mStatus.setTextColor(0xffe6e6e6);
        mStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        mStatus.setGravity(Gravity.CENTER);
        mStatus.setPadding(0, dp(16), 0, 0);
        column.addView(mStatus, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        mMic = new MicButton(context);
        mMic.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mWantListening) pause(); else start();
            }
        });
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(mMic, micLp);

        // Bottom row: back to the keys | language | delete, on KitKat key caps
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), 0, dp(4), dp(6));
        column.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));

        TextView keys = new TextView(context);
        keys.setText("ABC");
        keys.setTextColor(Color.WHITE);
        keys.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        keys.setGravity(Gravity.CENTER);
        keys.setBackground(keyBackground());
        keys.setContentDescription("Keyboard");
        keys.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                mHost.onVoiceClose();
            }
        });
        row.addView(keys, new LinearLayout.LayoutParams(dp(88), LinearLayout.LayoutParams.MATCH_PARENT));

        mLanguage = new TextView(context);
        mLanguage.setTextColor(0xff9a9a9a);
        mLanguage.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        mLanguage.setGravity(Gravity.CENTER);
        row.addView(mLanguage, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        ImageView delete = new ImageView(context);
        delete.setImageResource(R.drawable.sym_keyboard_delete_holo_dark);
        delete.setScaleType(ImageView.ScaleType.CENTER);
        delete.setBackground(keyBackground());
        delete.setContentDescription("Delete");
        delete.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                mHost.onVoiceDelete();
            }
        });
        row.addView(delete, new LinearLayout.LayoutParams(dp(88), LinearLayout.LayoutParams.MATCH_PARENT));
    }

    private Drawable keyBackground() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] { android.R.attr.state_pressed },
                getResources().getDrawable(R.drawable.btn_keyboard_key_dark_pressed_klp, null));
        d.addState(new int[0],
                getResources().getDrawable(R.drawable.btn_keyboard_key_dark_normal_holo, null));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Keyboard setting: use CandyOS Speech even when another recognizer is installed. */
    public static final String PREF_OFFLINE = "candyos_voice_offline";
    private static final android.content.ComponentName CANDY_SPEECH =
            new android.content.ComponentName("org.candyos.speech",
                    "org.candyos.speech.VoskRecognitionService");

    public static boolean isAvailable(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context) || isCandySpeechInstalled(context);
    }

    public static boolean isCandySpeechInstalled(Context context) {
        try {
            context.getPackageManager().getServiceInfo(CANDY_SPEECH, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** CandyOS Speech when chosen in settings, or when it's the only recognizer there is. */
    private boolean useOffline() {
        Context c = getContext();
        if (!isCandySpeechInstalled(c)) return false;
        if (android.preference.PreferenceManager.getDefaultSharedPreferences(c)
                .getBoolean(PREF_OFFLINE, false)) {
            return true;
        }
        java.util.List<android.content.pm.ResolveInfo> services = c.getPackageManager()
                .queryIntentServices(new Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0);
        for (android.content.pm.ResolveInfo ri : services) {
            if (ri.serviceInfo != null && !CANDY_SPEECH.getPackageName().equals(
                    ri.serviceInfo.packageName)) {
                return false;
            }
        }
        return true;
    }

    private boolean hasMicPermission() {
        return getContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Opens listening; if the mic isn't allowed yet, asks first. */
    public void start() {
        mLanguage.setText(mHost.getVoiceLanguageLabel());
        if (!hasMicPermission()) {
            mWantListening = false;
            setState("Allow the microphone to speak", false);
            Intent i = new Intent(getContext(), VoicePermissionActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
            return;
        }
        mWantListening = true;
        listen();
    }

    /** Stops listening but keeps the panel open. */
    public void pause() {
        mWantListening = false;
        cancelRecognizer();
        setState("Tap to speak", false);
    }

    /** Stops everything; call when the panel goes away. */
    public void stop() {
        mWantListening = false;
        if (mRecognizer != null) {
            mRecognizer.destroy();
            mRecognizer = null;
        }
        mListening = false;
        mMic.setLevel(0);
    }

    private void cancelRecognizer() {
        if (mRecognizer != null) mRecognizer.cancel();
        mListening = false;
        mMic.setLevel(0);
    }

    private void setState(String status, boolean active) {
        mStatus.setText(status);
        mMic.setActive(active);
    }

    private void listen() {
        final boolean offline = useOffline();
        if (mRecognizer != null && offline != mUsingOffline) {
            mRecognizer.destroy();
            mRecognizer = null;
        }
        if (mRecognizer == null) {
            mUsingOffline = offline;
            mRecognizer = offline
                    ? SpeechRecognizer.createSpeechRecognizer(getContext(), CANDY_SPEECH)
                    : SpeechRecognizer.createSpeechRecognizer(getContext());
            mRecognizer.setRecognitionListener(mListener);
        }
        mLanguage.setText(mHost.getVoiceLanguageLabel() + (offline ? " \u00b7 offline" : ""));
        Locale locale = mHost.getVoiceLocale();
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getContext().getPackageName());
        if (locale != null) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag());
        }
        setState("Speak now", true);
        mListening = true;
        mRecognizer.startListening(intent);
    }

    private static String first(Bundle results) {
        if (results == null) return null;
        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    private final RecognitionListener mListener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) { setState("Speak now", true); }
        @Override public void onBeginningOfSpeech() { setState("Listening\u2026", true); }
        @Override public void onRmsChanged(float rmsdB) { mMic.setLevel(rmsdB); }
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEndOfSpeech() { mMic.setLevel(0); }
        @Override public void onEvent(int eventType, Bundle params) {}

        @Override
        public void onPartialResults(Bundle partial) {
            String text = first(partial);
            if (text != null && !text.isEmpty()) mHost.onVoicePartial(text);
        }

        @Override
        public void onResults(Bundle results) {
            mListening = false;
            String text = first(results);
            if (text != null && !text.isEmpty()) mHost.onVoiceFinal(text);
            else mHost.onVoicePartial("");
            if (mWantListening) listen();
        }

        @Override
        public void onError(int error) {
            mListening = false;
            mMic.setLevel(0);
            mHost.onVoicePartial("");
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    // a quiet moment: keep going, as KitKat did, until the mic is tapped
                    if (mWantListening) { listen(); return; }
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    mWantListening = false;
                    setState("No connection. Tap to try again", false);
                    return;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    mWantListening = false;
                    setState("Allow the microphone to speak", false);
                    if (mUsingOffline) {
                        // CandyOS Speech listens itself, so it needs the microphone too
                        try {
                            getContext().startActivity(new Intent("org.candyos.speech.SETTINGS")
                                    .setPackage("org.candyos.speech")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (RuntimeException ignored) {
                            // not there
                        }
                    }
                    return;
                case SpeechRecognizer.ERROR_SERVER:
                    mWantListening = false;
                    setState(mUsingOffline ? "Speech model couldn't load" : "Tap to speak", false);
                    return;
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                    mWantListening = false;
                    setState("This language can't be heard yet", false);
                    return;
                default:
                    break;
            }
            mWantListening = false;
            setState("Tap to speak", false);
        }
    };

    /** The big round mic: red while listening, with a glow that follows your voice. */
    private static final class MicButton extends View {
        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable mIcon;
        private boolean mActive;
        private float mLevel; // 0..1, smoothed

        MicButton(Context context) {
            super(context);
            setClickable(true);
            setContentDescription("Microphone");
            mIcon = context.getResources().getDrawable(R.drawable.sym_keyboard_voice_holo_dark, null).mutate();
            mIcon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
            mRing.setStyle(Paint.Style.STROKE);
        }

        void setActive(boolean active) {
            mActive = active;
            invalidate();
        }

        void setLevel(float rmsdB) {
            // recognizers report roughly -2..10 dB
            float target = Math.max(0f, Math.min(1f, (rmsdB + 2f) / 12f));
            mLevel = mLevel * 0.6f + target * 0.4f;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float base = Math.min(getWidth(), getHeight()) * 0.26f;
            float density = getResources().getDisplayMetrics().density;
            if (mActive) {
                mGlow.setColor(KITKAT_RED);
                mGlow.setAlpha(70);
                canvas.drawCircle(cx, cy, base * (1.15f + 0.55f * mLevel), mGlow);
            }
            mRing.setStrokeWidth(2 * density);
            mRing.setColor(mActive ? 0x55ffffff : HOLO_BLUE);
            canvas.drawCircle(cx, cy, base + 3 * density, mRing);
            mFill.setColor(mActive ? KITKAT_RED : (isPressed() ? 0xff4a4a4a : 0xff3a3a3a));
            canvas.drawCircle(cx, cy, base, mFill);
            int iw = Math.round(base * 0.9f), ih = iw;
            mIcon.setBounds(Math.round(cx - iw / 2f), Math.round(cy - ih / 2f),
                    Math.round(cx + iw / 2f), Math.round(cy + ih / 2f));
            mIcon.draw(canvas);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
    }
}
