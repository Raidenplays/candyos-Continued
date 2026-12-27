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

package com.android.mms.mmslib.util;

import android.content.Context;
import android.os.Build;
import android.preference.PreferenceManager;
import android.telephony.PhoneNumberUtils;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * CandyOS: this phone's own numbers, for leaving the user out of group MMS recipients.
 *
 * <p>4.4 used TelephonyManager.getLine1Number(), the number stored on the SIM. Many carriers
 * leave it blank, and a group conversation then lists the user as one of its members and sends
 * replies to them too. This also asks Android 13's SubscriptionManager.getPhoneNumber(), which
 * knows numbers from the carrier and IMS, covers every active SIM, and falls back to the number
 * the user typed in Messaging's settings.
 */
public final class MyNumbers {
    /** Shared preference holding the number the user typed, if any. */
    public static final String PREF_MY_NUMBER = "pref_key_candyos_my_number";

    private MyNumbers() {
    }

    /** Every number this phone answers to; may be empty, never null. */
    public static List<String> get(Context context) {
        List<String> out = new ArrayList<>();
        String typed = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_MY_NUMBER, null);
        add(out, typed);
        try {
            SubscriptionManager sm = context.getSystemService(SubscriptionManager.class);
            List<SubscriptionInfo> subs = sm == null ? null : sm.getActiveSubscriptionInfoList();
            if (subs != null) {
                for (SubscriptionInfo info : subs) {
                    add(out, phoneNumber(sm, info.getSubscriptionId()));
                    add(out, info.getNumber());
                }
            }
        } catch (SecurityException e) {
            // No phone-state permission: fall through to the SIM number below.
        }
        try {
            TelephonyManager tm = context.getSystemService(TelephonyManager.class);
            if (tm != null) {
                add(out, tm.getLine1Number());
            }
        } catch (SecurityException e) {
            // Leave it out.
        }
        return out;
    }

    /** The first number in {@link #get}, or null. */
    public static String first(Context context) {
        List<String> numbers = get(context);
        return numbers.isEmpty() ? null : numbers.get(0);
    }

    /** Whether {@code number} is one of this phone's own numbers. */
    public static boolean isMine(Context context, String number) {
        if (TextUtils.isEmpty(number) || number.indexOf('@') >= 0) {
            return false;
        }
        for (String mine : get(context)) {
            if (PhoneNumberUtils.compare(number, mine)) {
                return true;
            }
        }
        return false;
    }

    private static void add(List<String> out, String number) {
        if (TextUtils.isEmpty(number)) {
            return;
        }
        for (String n : out) {
            if (PhoneNumberUtils.compare(n, number)) {
                return;
            }
        }
        out.add(number);
    }

    /** SubscriptionManager.getPhoneNumber(int), which arrived in Android 13 (API 33). */
    private static String phoneNumber(SubscriptionManager sm, int subId) {
        if (Build.VERSION.SDK_INT < 33) {
            return null;
        }
        try {
            Method m = SubscriptionManager.class.getMethod("getPhoneNumber", int.class);
            return (String) m.invoke(sm, subId);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
