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

package com.android.dialer.calllog;

import android.database.Cursor;
import android.provider.CallLog.Calls;

import com.android.contacts.common.compat.MSimTelephonyManager;

/**
 * CandyOS: CyanogenMod 11's call log had two columns of its own: the SIM slot a call used
 * ("subscription") and a duration type. The platform's call log records the call's phone
 * account instead, which for SIM calls is the SIM's subscription id; this turns it back
 * into a slot. The duration type has no counterpart, so every call shows its connected
 * duration, CM11's default ("active").
 */
public final class CallLogCompat {
    private CallLogCompat() {}

    /** Projected in place of CM11's Calls.SUBSCRIPTION. */
    public static final String SUBSCRIPTION = Calls.PHONE_ACCOUNT_ID;

    public static final int DURATION_TYPE_ACTIVE = 0;
    public static final int DURATION_TYPE_CALLOUT = 1;

    /** The SIM slot of the call at the cursor's row, from its phone account; 0 if unknown. */
    public static int getSubscription(Cursor c, int column) {
        String id = c.getString(column);
        if (id == null) return 0;
        try {
            int slot = MSimTelephonyManager.getDefault().slotForSubId(Integer.parseInt(id));
            return slot >= 0 ? slot : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The phone account id (subscription id) for a SIM slot, for filtering by SIM. */
    public static String accountIdForSlot(int slot) {
        return Integer.toString(MSimTelephonyManager.getDefault().subIdForSlot(slot));
    }
}
