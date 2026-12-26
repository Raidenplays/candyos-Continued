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

package com.android.contacts.common.compat;

import android.content.ContentValues;
import android.content.Context;
import android.provider.BlockedNumberContract;
import android.provider.BlockedNumberContract.BlockedNumbers;
import android.util.Log;

/**
 * CandyOS: CyanogenMod 11's com.android.internal.telephony.util.BlacklistUtils kept a phone
 * blacklist in CM's telephony provider, which the phone service checked on each incoming
 * call. The platform now has its own blocked-numbers list, which the telephony stack checks
 * the same way and which the default phone app may edit; this keeps CM11's calls on it.
 * CM11 could block calls and messages separately; the platform list blocks both.
 */
public final class BlacklistUtils {
    private static final String TAG = "BlacklistUtils";

    private BlacklistUtils() {}

    public static final int MATCH_NONE = 0;
    public static final int MATCH_PRIVATE = 1;
    public static final int MATCH_UNKNOWN = 2;
    public static final int MATCH_LIST = 3;
    public static final int MATCH_REGEX = 4;

    public static final int BLOCK_CALLS = 1 << 0;
    public static final int BLOCK_MESSAGES = 1 << 1;

    /** Whether this app may use the blocked-numbers list (it is the default phone app). */
    public static boolean isBlacklistEnabled(Context context) {
        try {
            return BlockedNumberContract.canCurrentUserBlockNumbers(context);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static int isListed(Context context, String number, int mode) {
        if (number == null) return MATCH_NONE;
        try {
            return BlockedNumberContract.isBlocked(context, number) ? MATCH_LIST : MATCH_NONE;
        } catch (RuntimeException e) {
            Log.w(TAG, "Can't read the blocked numbers", e);
            return MATCH_NONE;
        }
    }

    /**
     * Sets how a number is blocked: {@code flags} the modes to turn on within
     * {@code valid}. Any mode on puts it on the list; none takes it off.
     */
    public static boolean addOrUpdate(Context context, String number, int flags, int valid) {
        if (number == null) return false;
        try {
            if ((flags & valid) != 0) {
                ContentValues values = new ContentValues();
                values.put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number);
                context.getContentResolver().insert(BlockedNumbers.CONTENT_URI, values);
            } else {
                BlockedNumberContract.unblock(context, number);
            }
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Can't change the blocked numbers", e);
            return false;
        }
    }
}
