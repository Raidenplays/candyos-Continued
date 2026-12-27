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

package com.android.mms.compat;

import android.app.PendingIntent;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;

import java.util.ArrayList;

/**
 * CandyOS: CodeAurora's android.telephony.MSimSmsManager, which CyanogenMod 11's Messaging used
 * on dual-SIM phones, rebuilt on the platform's per-subscription SmsManager. Subscriptions
 * here are SIM slots, as in CodeAurora's API.
 */
public final class MSimSmsManager {
    private static final MSimSmsManager sInstance = new MSimSmsManager();

    private MSimSmsManager() {}

    public static MSimSmsManager getDefault() {
        return sInstance;
    }

    /** The slot of the SIM chosen for SMS, or slot 0. */
    public int getPreferredSmsSubscription() {
        int slot = MSimTelephonyManager.getDefault().slotForSubId(
                SubscriptionManager.getDefaultSmsSubscriptionId());
        return slot >= 0 ? slot : MSimConstants.DEFAULT_SUBSCRIPTION;
    }

    /** Whether to ask which SIM to send from: two SIMs and no default set for SMS. */
    public boolean isSMSPromptEnabled() {
        return MSimTelephonyManager.getDefault().isMultiSimEnabled()
                && SubscriptionManager.getDefaultSmsSubscriptionId()
                        == SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    }

    /** The platform's SmsManager for a SIM slot. */
    public static SmsManager forSlot(int slot) {
        int subId = MSimTelephonyManager.getDefault().subIdForSlot(slot);
        return subId >= 0 ? SmsManager.getSmsManagerForSubscriptionId(subId)
                : SmsManager.getDefault();
    }

    public void sendTextMessage(String destinationAddress, String scAddress, String text,
            PendingIntent sentIntent, PendingIntent deliveryIntent, int subscription) {
        forSlot(subscription).sendTextMessage(destinationAddress, scAddress, text, sentIntent,
                deliveryIntent);
    }

    public void sendMultipartTextMessage(String destinationAddress, String scAddress,
            ArrayList<String> parts, ArrayList<PendingIntent> sentIntents,
            ArrayList<PendingIntent> deliveryIntents, int subscription) {
        forSlot(subscription).sendMultipartTextMessage(destinationAddress, scAddress, parts,
                sentIntents, deliveryIntents);
    }

    public ArrayList<String> divideMessage(String text) {
        return SmsManager.getDefault().divideMessage(text);
    }
}
