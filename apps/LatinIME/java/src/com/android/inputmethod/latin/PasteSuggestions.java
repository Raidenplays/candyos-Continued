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
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;

import com.android.inputmethod.latin.SuggestedWords.SuggestedWordInfo;

import java.util.ArrayList;

/**
 * CandyOS: one-tap paste chips in the suggestion strip, before anything is typed.
 * <ul>
 *   <li>A one-time code from a text: CandyOS Messaging passes it here
 *       ({@link #ACTION_ONE_TIME_CODE}, only accepted from an app holding RECEIVE_SMS) for
 *       {@code expires_elapsed}; shown in any field, numeric and password ones included.</li>
 *   <li>What was copied in the last {@link #CLIP_RECENT_MS}: the default keyboard may read the
 *       clipboard. Text an app marked sensitive, or offered in a password field, shows as dots.</li>
 * </ul>
 * A chip, once used, isn't offered again. Nothing is stored or sent anywhere.
 */
public final class PasteSuggestions {
    public static final String ACTION_ONE_TIME_CODE = "org.candyos.inputmethod.ONE_TIME_CODE";
    private static final String EXTRA_CODE = "code";
    private static final String EXTRA_EXPIRES_ELAPSED = "expires_elapsed";
    private static final long CODE_MAX_MS = 10 * 60 * 1000;
    private static final long CLIP_RECENT_MS = 3 * 60 * 1000;
    private static final int MAX_LABEL = 24;

    /** SuggestedWordInfo kind of a paste chip (after the 4.4 kinds, 0-10). */
    public static final int KIND_PASTE = 11;

    private final Context mContext;
    private String mCode;
    private long mCodeExpires;
    private long mUsedClipTimestamp = -1;
    private final ArrayList<String> mTexts = new ArrayList<String>(); // chip index -> text

    private final BroadcastReceiver mCodeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String code = intent.getStringExtra(EXTRA_CODE);
            if (TextUtils.isEmpty(code) || code.length() > 16) return;
            long now = SystemClock.elapsedRealtime();
            long expires = intent.getLongExtra(EXTRA_EXPIRES_ELAPSED, now + CODE_MAX_MS);
            mCode = code;
            mCodeExpires = Math.min(expires, now + CODE_MAX_MS);
            if (mListener != null) mListener.run();
        }
    };

    private Runnable mListener;

    // a fresh copy while the keyboard is up shows straight away
    private final ClipboardManager.OnPrimaryClipChangedListener mClipListener =
            new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override
                public void onPrimaryClipChanged() {
                    if (mListener != null) mListener.run();
                }
            };

    public PasteSuggestions(Context context) {
        mContext = context;
    }

    /** Starts listening for codes; {@code onNewCode} runs when one arrives. */
    public void register(Runnable onNewCode) {
        mListener = onNewCode;
        mContext.registerReceiver(mCodeReceiver, new IntentFilter(ACTION_ONE_TIME_CODE),
                Manifest.permission.RECEIVE_SMS, null, Context.RECEIVER_EXPORTED);
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm != null) cm.addPrimaryClipChangedListener(mClipListener);
    }

    public void unregister() {
        mListener = null;
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm != null) cm.removePrimaryClipChangedListener(mClipListener);
        try {
            mContext.unregisterReceiver(mCodeReceiver);
        } catch (IllegalArgumentException e) {
            // not registered
        }
    }

    private static boolean isPasswordField(EditorInfo editorInfo) {
        if (editorInfo == null) return false;
        int variation = editorInfo.inputType & InputType.TYPE_MASK_VARIATION;
        int cls = editorInfo.inputType & InputType.TYPE_MASK_CLASS;
        return (cls == InputType.TYPE_CLASS_TEXT
                && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                        || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
                || (cls == InputType.TYPE_CLASS_NUMBER
                        && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }

    private static boolean isNumericField(EditorInfo editorInfo) {
        if (editorInfo == null) return false;
        int cls = editorInfo.inputType & InputType.TYPE_MASK_CLASS;
        return cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE;
    }

    /** The chips for this field right now, or null for none. */
    public SuggestedWords getSuggestions(EditorInfo editorInfo) {
        mTexts.clear();
        ArrayList<SuggestedWordInfo> chips = new ArrayList<SuggestedWordInfo>();
        boolean password = isPasswordField(editorInfo);

        if (mCode != null && SystemClock.elapsedRealtime() < mCodeExpires) {
            String digits = mCode.replaceAll("[^0-9]", "");
            String text = isNumericField(editorInfo) && !digits.isEmpty() ? digits : mCode;
            chips.add(chip(text, password ? dots(text) : text));
        } else {
            mCode = null;
        }

        String clip = recentClip();
        if (clip != null && !clip.equals(mCode) && !isNumericField(editorInfo)) {
            chips.add(chip(clip, password || mClipSensitive ? dots(clip) : label(clip)));
        }
        if (chips.isEmpty()) return null;
        return new SuggestedWords(chips, false /* typedWordValid */, false /* willAutoCorrect */,
                false /* isPunctuationSuggestions */, false /* isObsoleteSuggestions */,
                false /* isPrediction */);
    }

    private boolean mClipSensitive;
    private long mClipTimestamp;

    /** Text copied in the last few minutes and not yet pasted from a chip. */
    private String recentClip() {
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm == null) return null;
        try {
            ClipDescription desc = cm.getPrimaryClipDescription();
            if (desc == null) return null;
            long stamp = desc.getTimestamp(); // System.currentTimeMillis() of the copy
            if (stamp == mUsedClipTimestamp) return null;
            if (System.currentTimeMillis() - stamp > CLIP_RECENT_MS) return null;
            ClipData data = cm.getPrimaryClip();
            if (data == null || data.getItemCount() == 0) return null;
            CharSequence text = data.getItemAt(0).getText();
            if (TextUtils.isEmpty(text) || TextUtils.getTrimmedLength(text) == 0) return null;
            PersistableBundle extras = desc.getExtras();
            mClipSensitive = extras != null
                    && extras.getBoolean("android.content.extra.IS_SENSITIVE", false);
            mClipTimestamp = stamp;
            return text.toString();
        } catch (SecurityException e) {
            return null; // not the default keyboard
        }
    }

    private SuggestedWordInfo chip(String text, String shown) {
        mTexts.add(text);
        return new SuggestedWordInfo(shown, SuggestedWordInfo.MAX_SCORE, KIND_PASTE,
                null /* sourceDict */, SuggestedWordInfo.NOT_AN_INDEX,
                SuggestedWordInfo.NOT_A_CONFIDENCE);
    }

    private static String label(String text) {
        String one = text.replaceAll("\\s+", " ").trim();
        return one.length() <= MAX_LABEL ? one : one.substring(0, MAX_LABEL - 1) + "\u2026";
    }

    private static String dots(String text) {
        int n = Math.min(Math.max(text.length(), 4), 8);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append('\u2022');
        return sb.toString();
    }

    /** The text a picked chip stands for, marking it used; null if it isn't a chip. */
    public String take(SuggestedWordInfo info, int index) {
        if (info == null || info.mKind != KIND_PASTE) return null;
        int i = index >= 0 && index < mTexts.size() ? index : -1;
        if (i < 0) return null;
        String text = mTexts.get(i);
        if (mCode != null && (text.equals(mCode) || text.equals(mCode.replaceAll("[^0-9]", "")))) {
            mCode = null;
        } else {
            mUsedClipTimestamp = mClipTimestamp;
        }
        return text;
    }
}
