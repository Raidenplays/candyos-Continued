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

package com.android.mms.util;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.TelephonyManager;
import android.provider.Telephony.Sms;
import android.text.TextUtils;
import android.util.Patterns;

import com.android.mms.mmslib.util.SqliteWrapper;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CandyOS: the helpers of 4.4's android.provider.Telephony that are hidden from apps now,
 * with 4.4's own implementations. They only read and write the public SMS provider, which
 * the default SMS app may do.
 */
public final class TelephonyCompat {

    private TelephonyCompat() {}

    /** Telephony.Mms.NAME_ADDR_EMAIL_PATTERN: "Name <address>". */
    private static final Pattern NAME_ADDR_EMAIL_PATTERN =
            Pattern.compile("\\s*(\"[^\"]*\"|[^<>\"]+)\\s*<([^<>]+)>\\s*");

    /** Telephony.Mms.extractAddrSpec(): the address part of "Name <address>". */
    public static String extractAddrSpec(String address) {
        Matcher match = NAME_ADDR_EMAIL_PATTERN.matcher(address);
        if (match.matches()) {
            return match.group(2);
        }
        return address;
    }

    /** Telephony.Mms.isEmailAddress(). */
    public static boolean isEmailAddress(String address) {
        if (TextUtils.isEmpty(address)) {
            return false;
        }
        String s = extractAddrSpec(address);
        return Patterns.EMAIL_ADDRESS.matcher(s).matches();
    }

    /** Telephony.Mms.isPhoneNumber(). */
    public static boolean isPhoneNumber(String number) {
        if (TextUtils.isEmpty(number)) {
            return false;
        }
        return Patterns.PHONE.matcher(number).matches();
    }

    /** Telephony.Sms.isOutgoingFolder(). */
    public static boolean isOutgoingFolder(int messageType) {
        return messageType == Sms.MESSAGE_TYPE_FAILED
                || messageType == Sms.MESSAGE_TYPE_OUTBOX
                || messageType == Sms.MESSAGE_TYPE_SENT
                || messageType == Sms.MESSAGE_TYPE_QUEUED;
    }

    /** Telephony.Sms.moveMessageToFolder(). */
    public static boolean moveMessageToFolder(Context context, Uri uri, int folder, int error) {
        if (uri == null) {
            return false;
        }
        boolean markAsUnread = false;
        boolean markAsRead = false;
        switch (folder) {
            case Sms.MESSAGE_TYPE_INBOX:
            case Sms.MESSAGE_TYPE_DRAFT:
                break;
            case Sms.MESSAGE_TYPE_OUTBOX:
            case Sms.MESSAGE_TYPE_SENT:
                markAsRead = true;
                break;
            case Sms.MESSAGE_TYPE_FAILED:
            case Sms.MESSAGE_TYPE_QUEUED:
                markAsUnread = true;
                break;
            default:
                return false;
        }
        ContentValues values = new ContentValues(3);
        values.put(Sms.TYPE, folder);
        if (markAsUnread) {
            values.put(Sms.READ, 0);
        } else if (markAsRead) {
            values.put(Sms.READ, 1);
        }
        values.put(Sms.ERROR_CODE, error);
        return 1 == SqliteWrapper.update(context, context.getContentResolver(),
                uri, values, null, null);
    }

    /** Telephony.Sms.addMessageToUri(). */
    public static Uri addMessageToUri(ContentResolver resolver, Uri uri, String address,
            String body, String subject, Long date, boolean read, boolean deliveryReport,
            long threadId) {
        ContentValues values = new ContentValues(7);
        values.put(Sms.ADDRESS, address);
        if (date != null) {
            values.put(Sms.DATE, date);
        }
        values.put(Sms.READ, read ? 1 : 0);
        values.put(Sms.SUBJECT, subject);
        values.put(Sms.BODY, body);
        if (deliveryReport) {
            values.put(Sms.STATUS, Sms.STATUS_PENDING);
        }
        if (threadId != -1L) {
            values.put(Sms.THREAD_ID, threadId);
        }
        return resolver.insert(uri, values);
    }

    /**
     * CM11's Telephony.Sms.addMessageToUri() with a subscription: the SIM slot the message is
     * sent from, stored as that SIM's subscription id, as the platform's call log and
     * messages do.
     */
    public static Uri addMessageToUri(ContentResolver resolver, Uri uri, String address,
            String body, String subject, Long date, boolean read, boolean deliveryReport,
            long threadId, int slot) {
        ContentValues values = new ContentValues(8);
        values.put(Sms.ADDRESS, address);
        if (date != null) {
            values.put(Sms.DATE, date);
        }
        values.put(Sms.READ, read ? 1 : 0);
        values.put(Sms.SUBJECT, subject);
        values.put(Sms.BODY, body);
        if (deliveryReport) {
            values.put(Sms.STATUS, Sms.STATUS_PENDING);
        }
        if (threadId != -1L) {
            values.put(Sms.THREAD_ID, threadId);
        }
        int subId = com.android.mms.compat.MSimTelephonyManager.getDefault().subIdForSlot(slot);
        if (subId >= 0) {
            values.put(Sms.SUBSCRIPTION_ID, subId);
        }
        return resolver.insert(uri, values);
    }

    /** Telephony.Sms.Inbox.addMessage(). */
    public static Uri addInboxMessage(ContentResolver resolver, String address, String body,
            String subject, Long date, boolean read) {
        return addMessageToUri(resolver, Sms.Inbox.CONTENT_URI, address, body, subject, date,
                read, false, -1L);
    }

    /** Telephony.Sms.Sent.addMessage(). */
    public static Uri addSentMessage(ContentResolver resolver, String address, String body,
            String subject, Long date) {
        return addMessageToUri(resolver, Sms.Sent.CONTENT_URI, address, body, subject, date,
                true, false, -1L);
    }

    // ---- Constants that were hidden (values are 4.4's and unchanged since) -----------------

    /** TelephonyIntents.ACTION_SERVICE_STATE_CHANGED. */
    public static final String ACTION_SERVICE_STATE_CHANGED = "android.intent.action.SERVICE_STATE";
    /** TelephonyIntents.ACTION_SHOW_NOTICE_ECM_BLOCK_OTHERS. */
    public static final String ACTION_SHOW_NOTICE_ECM_BLOCK_OTHERS =
            "com.android.phone.action.ACTION_SHOW_NOTICE_ECM_BLOCK_OTHERS";
    /** Intent.ACTION_DEVICE_STORAGE_FULL / _NOT_FULL. */
    public static final String ACTION_DEVICE_STORAGE_FULL = "android.intent.action.DEVICE_STORAGE_FULL";
    public static final String ACTION_DEVICE_STORAGE_NOT_FULL =
            "android.intent.action.DEVICE_STORAGE_NOT_FULL";
    /** ContactsContract.Intents.ACTION_GET_MULTIPLE_PHONES / EXTRA_PHONE_URIS. */
    public static final String ACTION_GET_MULTIPLE_PHONES =
            "com.android.contacts.action.GET_MULTIPLE_PHONES";
    public static final String EXTRA_PHONE_URIS = "com.android.contacts.extra.PHONE_URIS";
    /** SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE. */
    public static final int RESULT_ERROR_FDN_CHECK_FAILURE = 6;

    // ---- Replacements for hidden calls -----------------------------------------------------

    private static TelephonyManager tm(Context context) {
        return (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
    }

    /** Stands in for CountryDetector: SIM country, then network country, then the locale. */
    public static String detectCountryIso(Context context) {
        TelephonyManager tm = tm(context);
        String iso = tm != null ? tm.getSimCountryIso() : null;
        if (TextUtils.isEmpty(iso) && tm != null) {
            iso = tm.getNetworkCountryIso();
        }
        if (TextUtils.isEmpty(iso)) {
            iso = Locale.getDefault().getCountry();
        }
        return TextUtils.isEmpty(iso) ? null : iso.toUpperCase(Locale.US);
    }

    /** Stands in for ServiceState.newFromBundle(extras).getState() == STATE_IN_SERVICE. */
    public static boolean isInService(Context context) {
        try {
            ServiceState state = tm(context).getServiceState();
            return state == null || state.getState() == ServiceState.STATE_IN_SERVICE;
        } catch (SecurityException e) {
            // Without READ_PHONE_STATE assume service, as 4.4 did when the extras were empty.
            return true;
        }
    }

    /** Stands in for ServiceState.newFromBundle(extras).getRoaming(). */
    public static boolean isNetworkRoaming(Context context) {
        TelephonyManager tm = tm(context);
        return tm != null && tm.isNetworkRoaming();
    }

    /** Stands in for ConnectivityManager.getMobileDataEnabled(). */
    public static boolean isMobileDataEnabled(Context context) {
        try {
            return tm(context).isDataEnabled();
        } catch (SecurityException e) {
            return Settings.Global.getInt(context.getContentResolver(), "mobile_data", 1) != 0;
        }
    }

    /**
     * Stands in for reading the ril.cdma.inecmmode system property. Apps can no longer read
     * it, so this reports false and sending goes ahead; the phone process still enforces ECM.
     */
    public static boolean isInEmergencyCallbackMode(Context context) {
        return false;
    }

    /** Stands in for IccUtils.bytesToHexString(). */
    public static String bytesToHexString(byte[] bytes) {
        if (bytes == null) return null;
        StringBuilder ret = new StringBuilder(2 * bytes.length);
        for (byte b : bytes) {
            ret.append("0123456789abcdef".charAt((b >> 4) & 0xf));
            ret.append("0123456789abcdef".charAt(b & 0xf));
        }
        return ret.toString();
    }

    /** Stands in for NetworkUtils.trimV4AddrZeros(): "010.001.002.003" becomes "10.1.2.3". */
    public static String trimV4AddrZeros(String addr) {
        if (addr == null) return null;
        String[] octets = addr.split("\\.");
        if (octets.length != 4) return addr;
        StringBuilder builder = new StringBuilder(16);
        for (int i = 0; i < 4; i++) {
            try {
                if (octets[i].length() > 3) return addr;
                builder.append(Integer.parseInt(octets[i]));
            } catch (NumberFormatException e) {
                return addr;
            }
            if (i < 3) builder.append('.');
        }
        return builder.toString();
    }

    /** Reads a framework bool by name (com.android.internal.R is not linkable). */
    public static boolean getFrameworkBoolean(Context context, String name, boolean def) {
        int id = context.getResources().getIdentifier(name, "bool", "android");
        return id != 0 ? context.getResources().getBoolean(id) : def;
    }
}
