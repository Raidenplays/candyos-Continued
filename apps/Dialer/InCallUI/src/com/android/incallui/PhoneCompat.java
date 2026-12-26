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
 * limitations under the License
 */

package com.android.incallui;

import com.android.contacts.common.CallUtil;

import android.content.Context;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import java.util.Locale;

/**
 * Public-API versions of the hidden phone helpers the 4.4 in-call UI used. Each method
 * notes the 4.4 call it replaces.
 */
final class PhoneCompat {

    private PhoneCompat() {}

    /** CallUtil.isUriNumber(): a SIP address rather than a phone number. */
    static boolean isUriNumber(String number) {
        return number != null && (number.contains("@") || number.contains("%40"));
    }

    /** PhoneNumberUtils.getUsernameFromUriNumber(). */
    static String getUsernameFromUriNumber(String number) {
        int at = number.indexOf('@');
        if (at < 0) {
            at = number.indexOf("%40");
        }
        return at < 0 ? number : number.substring(0, at);
    }

    /** PhoneNumberUtils.isLocalEmergencyNumber(). */
    static boolean isEmergencyNumber(Context context, String number) {
        try {
            return context.getSystemService(TelephonyManager.class).isEmergencyNumber(number);
        } catch (RuntimeException e) {
            return PhoneNumberUtils.isEmergencyNumber(number);
        }
    }

    /** PhoneNumberUtils.isVoiceMailNumber(). */
    static boolean isVoiceMailNumber(Context context, String number) {
        try {
            String voicemail = context.getSystemService(TelephonyManager.class)
                    .getVoiceMailNumber();
            return !TextUtils.isEmpty(voicemail) && !TextUtils.isEmpty(number)
                    && PhoneNumberUtils.compare(PhoneNumberUtils.extractNetworkPortion(number),
                            voicemail);
        } catch (SecurityException e) {
            return false;
        }
    }

    /** TelephonyManager.getDefault().getVoiceMailAlphaTag(). */
    static String getVoiceMailAlphaTag(Context context) {
        try {
            return context.getSystemService(TelephonyManager.class).getVoiceMailAlphaTag();
        } catch (SecurityException e) {
            return null;
        }
    }

    /** CountryDetector.detectCountry(): network country, else SIM country, else locale. */
    static String getCurrentCountryIso(Context context, Locale locale) {
        TelephonyManager tm = context.getSystemService(TelephonyManager.class);
        String iso = tm != null ? tm.getNetworkCountryIso() : null;
        if (TextUtils.isEmpty(iso) && tm != null) {
            iso = tm.getSimCountryIso();
        }
        if (TextUtils.isEmpty(iso)) {
            iso = locale.getCountry();
        }
        return iso.toUpperCase(Locale.US);
    }
}
