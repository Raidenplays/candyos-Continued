/*
 * Copyright (C) 2012 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.contacts.common;

import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.telephony.PhoneNumberUtils;

import com.android.contacts.common.compat.MSimConstants;
import com.android.phone.common.PhoneConstants;

/**
 * Utilities related to calls.
 */
public class CallUtil {

    public static final String SCHEME_TEL = "tel";
    public static final String SCHEME_SMSTO = "smsto";
    public static final String SCHEME_MAILTO = "mailto";
    public static final String SCHEME_IMTO = "imto";
    public static final String SCHEME_SIP = "sip";

    /**
     * Return an Intent for making a phone call. Scheme (e.g. tel, sip) will be determined
     * automatically.
     */
    public static Intent getCallIntent(String number) {
        return getCallIntent(number, null);
    }

    /**
     * Return an Intent for making a phone call. A given Uri will be used as is (without any
     * sanity check).
     */
    public static Intent getCallIntent(Uri uri) {
        return getCallIntent(uri, null);
    }

    /**
     * A variant of {@link #getCallIntent(String)} but also accept a call origin. For more
     * information about call origin, see comments in Phone package (PhoneApp).
     */
    public static Intent getCallIntent(String number, String callOrigin) {
        return getCallIntent(getCallUri(number), callOrigin);
    }

    /**
     * A variant of {@link #getCallIntent(android.net.Uri)} but also accept a call origin. For more
     * information about call origin, see comments in Phone package (PhoneApp).
     */
    public static Intent getCallIntent(Uri uri, String callOrigin) {
        // CandyOS: 4.4 sent CALL_PRIVILEGED straight to the phone app's outgoing call
        // broadcaster. Calls now go through Telecom with ACTION_CALL; the dialpad places
        // its calls with TelecomManager, which also handles emergency numbers.
        final Intent intent = new Intent(Intent.ACTION_CALL, uri);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (callOrigin != null) {
            intent.putExtra(PhoneConstants.EXTRA_CALL_ORIGIN, callOrigin);
        }
        // CandyOS: other apps (Zoom, Skype...) also take ACTION_CALL, so a bare intent makes
        // Android ask which app to call with. 4.4's CALL_PRIVILEGED only reached the phone
        // app; send this one only to the system's own call handler (Telecom) the same way.
        String telecom = systemCallHandler();
        if (telecom != null && "tel".equals(uri.getScheme())) {
            intent.setPackage(telecom);
        }
        return intent;
    }

    private static String sSystemCallHandler;

    /** The package of the system app that handles ACTION_CALL (Telecom), or null. */
    private static synchronized String systemCallHandler() {
        if (sSystemCallHandler != null) {
            return sSystemCallHandler;
        }
        try {
            android.content.Context c = (android.content.Context) Class
                    .forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            for (android.content.pm.ResolveInfo ri : c.getPackageManager().queryIntentActivities(
                    new Intent(Intent.ACTION_CALL, Uri.parse("tel:123")),
                    android.content.pm.PackageManager.MATCH_SYSTEM_ONLY)) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (sSystemCallHandler == null || pkg.contains("telecom")) {
                    sSystemCallHandler = pkg;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Leave the intent open to any app, as before.
        }
        return sSystemCallHandler;
    }

    public static Intent getSlotIntent(String number, int subscription) {
        Intent slotIntent = getCallIntent(number);
        slotIntent.putExtra(MSimConstants.SUBSCRIPTION_KEY, subscription);
        // CandyOS: Telecom chooses the SIM from a phone account, not CM11's extra.
        android.telecom.PhoneAccountHandle account = com.android.contacts.common.compat
                .MSimTelephonyManager.getDefault().getPhoneAccountForSlot(subscription);
        if (account != null) {
            slotIntent.putExtra(android.telecom.TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,
                    account);
        }
        return slotIntent;
    }

    /**
     * CandyOS: an IP call (CodeAurora): the number with the user's IP-call prefix for that
     * SIM in front, placed on that SIM. CM11's phone service added the prefix when it saw
     * the "ip_call" extra; Telecom doesn't, so the dialer does.
     */
    public static Intent getIPCallIntent(String number, int subscription) {
        String prefix = MoreContactUtils.getIPPrefix(subscription);
        String dial = TextUtils.isEmpty(prefix) ? number : prefix + number;
        Intent intent = getSlotIntent(dial, subscription);
        intent.putExtra("ip_call", true);
        return intent;
    }

    /**
     * Checks whether two phone numbers resolve to the same phone.
     */
    public static boolean phoneNumbersEqual(String number1, String number2) {
        if (isUriNumber(number1) || isUriNumber(number2)) {
            return sipAddressesEqual(number1, number2);
        } else {
            return PhoneNumberUtils.compare(number1, number2);
        }
    }

    private static boolean sipAddressesEqual(String number1, String number2) {
        if (number1 == null || number2 == null) return number1 == number2;

        int index1 = number1.indexOf('@');
        final String userinfo1;
        final String rest1;
        if (index1 != -1) {
            userinfo1 = number1.substring(0, index1);
            rest1 = number1.substring(index1);
        } else {
            userinfo1 = number1;
            rest1 = "";
        }

        int index2 = number2.indexOf('@');
        final String userinfo2;
        final String rest2;
        if (index2 != -1) {
            userinfo2 = number2.substring(0, index2);
            rest2 = number2.substring(index2);
        } else {
            userinfo2 = number2;
            rest2 = "";
        }

        return userinfo1.equals(userinfo2) && rest1.equalsIgnoreCase(rest2);
    }

    /**
     * Return Uri with an appropriate scheme, accepting Voicemail, SIP, and usual phone call
     * numbers.
     */
    public static Uri getCallUri(String number) {
        if (isUriNumber(number)) {
             return Uri.fromParts(SCHEME_SIP, number, null);
        }
        return Uri.fromParts(SCHEME_TEL, number, null);
     }

    /**
     * Whether the number is a SIP address rather than a phone number. CandyOS: the hidden
     * PhoneNumberUtils.isUriNumber(), which 4.4 used for this.
     */
    public static boolean isUriNumber(String number) {
        return number != null && (number.contains("@") || number.contains("%40"));
    }

    /** The part of a SIP address before the "@". The hidden PhoneNumberUtils method. */
    public static String getUsernameFromUriNumber(String number) {
        int at = number.indexOf('@');
        if (at < 0) {
            at = number.indexOf("%40");
        }
        return at < 0 ? number : number.substring(0, at);
    }
}
