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

package com.android.mms.transaction;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CandyOS: hands a one-time code from an incoming text to the CandyOS keyboard, which shows it
 * in its suggestion bar to type in with one tap.
 *
 * <p>Since Android 15 texts with one-time codes are kept from apps that read SMS; Messaging,
 * the default SMS app, still sees them. Only the code goes, only to the keyboard
 * ({@link #KEYBOARD_PACKAGE}, explicit broadcast; the keyboard only accepts it from an app
 * holding RECEIVE_SMS), and it expires after {@link #VALID_MS}. Nothing is stored.
 */
public final class OneTimeCodes {
    private static final String TAG = "OneTimeCodes";

    public static final String ACTION_ONE_TIME_CODE = "org.candyos.inputmethod.ONE_TIME_CODE";
    public static final String EXTRA_CODE = "code";
    /** SystemClock.elapsedRealtime() after which the keyboard drops it. */
    public static final String EXTRA_EXPIRES_ELAPSED = "expires_elapsed";
    public static final String KEYBOARD_PACKAGE = "com.android.inputmethod.latin";
    static final long VALID_MS = 10 * 60 * 1000;

    // Words that say a text carries a code, in the languages CM11's keyboard has dictionaries for.
    // Word edges are spelled out with \p{L}/\p{N} instead of \b so the pattern means the same on
    // Android's regex engine and desktop Java (Android doesn't take UNICODE_CHARACTER_CLASS).
    private static final Pattern KEYWORDS = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(code|codes|otp|passcode|pass code|pin|password|one[- ]time|2fa|"
            + "verify|verification|security|login|log in|sign[- ]in|confirm|confirmation|"
            + "authenticat\\p{L}*|token|c[oó]digo|code de|codice|kod|код|пароль|"
            + "bestätigung\\p{L}*|best[aä]tigungscode|verifizierung\\p{L}*)(?![\\p{L}\\p{N}_])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // 4-8 digits, maybe split in two by a space or dash (123 456, 123-456), or a letter prefix
    // like Google's G-123456. Not part of a longer number, amount, time or link.
    private static final Pattern CODE = Pattern.compile(
            "(?<![\\w$€£¥.,:/#@-])((?:[A-Z]{1,3}-)?(?:\\d{3,4}[ -]\\d{3,4}|\\d{4,8}))(?![\\w%.,:/]\\w|\\w)");

    /** The code in a text, or null when it doesn't look like a one-time code message. */
    public static String extract(String body) {
        if (body == null || body.length() > 400) return null;
        if (!KEYWORDS.matcher(body).find()) return null;
        Matcher m = CODE.matcher(body);
        String best = null;
        while (m.find()) {
            String token = m.group(1);
            String digits = token.replaceAll("[^0-9]", "");
            if (digits.length() < 4 || digits.length() > 8) continue;
            // a year (2026) or what reads as a phone number isn't a code
            if (digits.length() == 4 && digits.matches("(19|20)\\d\\d")) continue;
            if (isPhoneLike(body, m.start(1))) continue;
            best = token.contains("-") && token.matches("[A-Z]{1,3}-\\d+") ? token : digits;
            break; // the first one: codes come before footers and phone numbers
        }
        return best;
    }

    private static boolean isPhoneLike(String body, int at) {
        String before = body.substring(Math.max(0, at - 12), at).toLowerCase(Locale.ROOT);
        return before.contains("call") || before.contains("+1") || before.contains("tel")
                || before.contains("(");
    }

    /** Called for each incoming text. */
    static void handleIncoming(Context context, String body) {
        String code = extract(body);
        if (code == null) return;
        Intent i = new Intent(ACTION_ONE_TIME_CODE)
                .setPackage(KEYBOARD_PACKAGE)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_EXPIRES_ELAPSED, SystemClock.elapsedRealtime() + VALID_MS)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        context.sendBroadcast(i);
        Log.d(TAG, "one-time code passed to the keyboard");
    }

    private OneTimeCodes() {}
}
