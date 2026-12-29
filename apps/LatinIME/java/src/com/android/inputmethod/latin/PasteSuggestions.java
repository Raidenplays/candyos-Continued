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
import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.provider.MediaStore;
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
    private final ArrayList<Chip> mChips = new ArrayList<Chip>(); // chip index -> what it pastes

    private static final long SHOT_RECENT_MS = 2 * 60 * 1000;
    private static final String PREF_SHOTS_ASKED = "candyos_paste_screenshots_asked_v2";
    private long mUsedShotId = -1;
    private long mUsedImageClipTimestamp = -1;

    /** What a chip pastes: text, a picture, or the one-time offer to show screenshots. */
    public static final class Chip {
        public final String text;     // text to type, or null
        public final Uri uri;         // picture to send, or null
        public final String mime;
        public final boolean askScreenshots;
        final long shotId;
        final long clipStamp;
        Chip(String text, Uri uri, String mime, boolean ask, long shotId, long clipStamp) {
            this.text = text; this.uri = uri; this.mime = mime; this.askScreenshots = ask;
            this.shotId = shotId; this.clipStamp = clipStamp;
        }
    }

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
        // a screenshot taken while the keyboard is up shows straight away too
        mContext.getContentResolver().registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, mShotObserver);
    }

    private final android.database.ContentObserver mShotObserver =
            new android.database.ContentObserver(new android.os.Handler(
                    android.os.Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    if (mListener != null && hasPhotoAccess()) mListener.run();
                }
            };

    public void unregister() {
        mListener = null;
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm != null) cm.removePrimaryClipChangedListener(mClipListener);
        mContext.getContentResolver().unregisterContentObserver(mShotObserver);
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
        mChips.clear();
        ArrayList<SuggestedWordInfo> chips = new ArrayList<SuggestedWordInfo>();
        boolean password = isPasswordField(editorInfo);

        if (mCode != null && SystemClock.elapsedRealtime() < mCodeExpires) {
            String digits = mCode.replaceAll("[^0-9]", "");
            String text = isNumericField(editorInfo) && !digits.isEmpty() ? digits : mCode;
            chips.add(chip(new Chip(text, null, null, false, -1, -1),
                    password ? dots(text) : text));
        } else {
            mCode = null;
        }

        String clip = recentClip();
        if (clip != null && !clip.equals(mCode) && !isNumericField(editorInfo)) {
            chips.add(chip(new Chip(clip, null, null, false, -1, mClipTimestamp),
                    password || mClipSensitive ? dots(clip) : label(clip)));
        }

        // pictures: in any text box (apps that don't take them directly get them by paste)
        if (!password && !isNumericField(editorInfo) && editorInfo != null
                && (editorInfo.inputType & InputType.TYPE_MASK_CLASS)
                        == InputType.TYPE_CLASS_TEXT) {
            Chip picture = recentImageClip();
            if (picture != null) chips.add(chip(picture, "\uD83D\uDDBC\uFE0F Copied picture"));
            if (hasPhotoAccess()) {
                Chip shot = recentScreenshot();
                if (shot != null) chips.add(chip(shot, "\uD83D\uDDBC\uFE0F Screenshot"));
            } else if (!prefs().getBoolean(PREF_SHOTS_ASKED, false)) {
                chips.add(chip(new Chip(null, null, null, true, -1, -1),
                        "Show screenshots here"));
            }
        }
        if (chips.isEmpty()) return null;
        return new SuggestedWords(chips, false /* typedWordValid */, false /* willAutoCorrect */,
                false /* isPunctuationSuggestions */, false /* isObsoleteSuggestions */,
                false /* isPrediction */);
    }

    private SharedPreferences prefs() {
        return mContext.getSharedPreferences("candyos_paste", Context.MODE_PRIVATE);
    }

    /**
     * The permission that lets the keyboard see new screenshots. Apps built for Android 12 or
     * older (this keyboard targets 29) still ask for storage; Android 13+ shows that as the
     * photos and videos permission. The newer READ_MEDIA_IMAGES only works for apps built for 13+.
     */
    public static String photoPermission(Context context) {
        return Build.VERSION.SDK_INT >= 33
                && context.getApplicationInfo().targetSdkVersion >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasPhotoAccess() {
        return mContext.checkSelfPermission(photoPermission(mContext))
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean acceptsImages(EditorInfo editorInfo) {
        if (editorInfo == null || editorInfo.contentMimeTypes == null) return false;
        for (String type : editorInfo.contentMimeTypes) {
            if (ClipDescription.compareMimeTypes("image/png", type)
                    || ClipDescription.compareMimeTypes("image/jpeg", type)) {
                return true;
            }
        }
        return false;
    }

    /** A picture copied in the last few minutes (e.g. "Copy" on an image). */
    private Chip recentImageClip() {
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm == null) return null;
        try {
            ClipDescription desc = cm.getPrimaryClipDescription();
            if (desc == null || !desc.hasMimeType("image/*")) return null;
            long stamp = desc.getTimestamp();
            if (stamp == mUsedImageClipTimestamp
                    || System.currentTimeMillis() - stamp > CLIP_RECENT_MS) return null;
            ClipData data = cm.getPrimaryClip();
            if (data == null || data.getItemCount() == 0) return null;
            Uri uri = data.getItemAt(0).getUri();
            if (uri == null) return null;
            String mime = mContext.getContentResolver().getType(uri);
            if (mime == null || !mime.startsWith("image/")) mime = "image/png";
            return new Chip(null, uri, mime, false, -1, stamp);
        } catch (SecurityException e) {
            return null;
        }
    }

    /** The newest screenshot, if it was taken in the last couple of minutes. */
    private Chip recentScreenshot() {
        ContentResolver cr = mContext.getContentResolver();
        long since = (System.currentTimeMillis() - SHOT_RECENT_MS) / 1000;
        Bundle args = new Bundle();
        args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,
                MediaStore.Images.Media.DATE_ADDED + " >= ? AND ("
                        + MediaStore.Images.Media.RELATIVE_PATH + " LIKE ? OR "
                        + MediaStore.Images.Media.DISPLAY_NAME + " LIKE ?)");
        args.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                new String[] { String.valueOf(since), "%Screenshots%", "Screenshot%" });
        args.putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS,
                new String[] { MediaStore.Images.Media.DATE_ADDED });
        args.putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
        args.putInt(ContentResolver.QUERY_ARG_LIMIT, 1);
        try (Cursor c = cr.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[] { MediaStore.Images.Media._ID, MediaStore.Images.Media.MIME_TYPE },
                args, null)) {
            if (c == null || !c.moveToFirst()) return null;
            long id = c.getLong(0);
            if (id == mUsedShotId) return null;
            String mime = c.getString(1);
            Uri uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    String.valueOf(id));
            return new Chip(null, uri, mime != null ? mime : "image/png", false, id, -1);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The picture the keyboard just put on the clipboard isn't offered back as a chip. */
    public void ignoreCurrentClip() {
        ClipboardManager cm = mContext.getSystemService(ClipboardManager.class);
        if (cm == null) return;
        try {
            ClipDescription desc = cm.getPrimaryClipDescription();
            if (desc != null) mUsedImageClipTimestamp = desc.getTimestamp();
        } catch (SecurityException e) {
            // not the default keyboard
        }
    }

    /** Remembers that the screenshot offer was used (asked once, not shown again). */
    public void markScreenshotsAsked() {
        prefs().edit().putBoolean(PREF_SHOTS_ASKED, true).apply();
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

    private SuggestedWordInfo chip(Chip c, String shown) {
        mChips.add(c);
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

    /** What a picked chip pastes, marking it used; null if it isn't a chip. */
    public Chip take(SuggestedWordInfo info, int index) {
        if (info == null || info.mKind != KIND_PASTE) return null;
        if (index < 0 || index >= mChips.size()) return null;
        Chip c = mChips.get(index);
        if (c.askScreenshots) {
            markScreenshotsAsked();
        } else if (c.uri != null) {
            if (c.shotId >= 0) mUsedShotId = c.shotId;
            else mUsedImageClipTimestamp = c.clipStamp;
        } else if (mCode != null && (c.text.equals(mCode)
                || c.text.equals(mCode.replaceAll("[^0-9]", "")))) {
            mCode = null;
        } else {
            mUsedClipTimestamp = c.clipStamp;
        }
        return c;
    }
}
