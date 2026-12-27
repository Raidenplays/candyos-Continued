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

import android.app.Application;
import android.content.Context;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import java.util.List;

/**
 * CandyOS: CyanogenMod 11's com.android.contacts.common.compat.MSimTelephonyManager, the dual-SIM half of
 * CM's telephony framework, does not exist now. This answers the calls CM11's apps make
 * from the public TelephonyManager and SubscriptionManager. A "subscription" is a SIM slot
 * index, as it was in CM11.
 */
public final class MSimTelephonyManager {

    /** CM11's MultiSimVariants. Phones today run their SIMs standby, not active. */
    public enum MultiSimVariants { DSDS, DSDA, TSTS, UNKNOWN }

    private static MSimTelephonyManager sInstance;
    private final Context mContext;

    private MSimTelephonyManager(Context context) {
        mContext = context.getApplicationContext();
    }

    public static synchronized MSimTelephonyManager from(Context context) {
        if (sInstance == null) {
            sInstance = new MSimTelephonyManager(context);
        }
        return sInstance;
    }

    /** CM11's static accessor; uses the process's application. */
    public static synchronized MSimTelephonyManager getDefault() {
        if (sInstance == null) {
            sInstance = new MSimTelephonyManager(currentApplication());
        }
        return sInstance;
    }

    private static Context currentApplication() {
        try {
            return (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No application context", e);
        }
    }

    private TelephonyManager tm() {
        return (TelephonyManager) mContext.getSystemService(Context.TELEPHONY_SERVICE);
    }

    /** The TelephonyManager for the SIM in a slot, or the default one. */
    private TelephonyManager tm(int slot) {
        int subId = subIdForSlot(slot);
        return subId >= 0 ? tm().createForSubscriptionId(subId) : tm();
    }

    /** The subscription id of the active SIM in a slot, or -1. */
    public int subIdForSlot(int slot) {
        SubscriptionManager sm = mContext.getSystemService(SubscriptionManager.class);
        try {
            SubscriptionInfo info = sm.getActiveSubscriptionInfoForSimSlotIndex(slot);
            return info != null ? info.getSubscriptionId() : -1;
        } catch (SecurityException e) {
            return -1;
        }
    }

    /** The slot of a subscription id, or -1. */
    public int slotForSubId(int subId) {
        return SubscriptionManager.getSlotIndex(subId);
    }

    public int getPhoneCount() {
        return tm().getPhoneCount();
    }

    /**
     * CandyOS: true only while two or more SIMs are active. CodeAurora's version was true on
     * any dual-slot phone, so with one SIM in, every message was labelled "Carrier-1:" and
     * sending asked which SIM to use.
     */
    public boolean isMultiSimEnabled() {
        if (getPhoneCount() < 2) {
            return false;
        }
        try {
            SubscriptionManager sm = mContext.getSystemService(SubscriptionManager.class);
            return sm != null && sm.getActiveSubscriptionInfoCount() > 1;
        } catch (SecurityException e) {
            return false;
        }
    }

    public MultiSimVariants getMultiSimConfiguration() {
        return isMultiSimEnabled() ? MultiSimVariants.DSDS : MultiSimVariants.UNKNOWN;
    }

    public int getSimState(int slot) {
        return tm().getSimState(slot);
    }

    public boolean hasIccCard(int slot) {
        int state = getSimState(slot);
        return state != TelephonyManager.SIM_STATE_ABSENT
                && state != TelephonyManager.SIM_STATE_UNKNOWN;
    }

    public String getVoiceMailNumber(int slot) {
        try {
            return tm(slot).getVoiceMailNumber();
        } catch (SecurityException e) {
            return null;
        }
    }

    /** IMEI or MEID. Only the system's own apps may read it now; otherwise null. */
    public String getDeviceId(int slot) {
        try {
            return tm().getImei(slot);
        } catch (SecurityException e) {
            return null;
        }
    }

    public int getCurrentPhoneType(int slot) {
        return tm(slot).getPhoneType();
    }

    public int getCallState() {
        return tm().getCallState();
    }

    /** The SIM's own phone number, if the SIM reports it and the app may read it; else null. */
    public String getLine1Number(int slot) {
        try {
            return tm(slot).getLine1Number();
        } catch (SecurityException e) {
            return null;
        }
    }

    public String getSimCountryIso(int slot) {
        return tm(slot).getSimCountryIso();
    }

    /** The slot of the SIM used for mobile data (and so for MMS), or slot 0. */
    public int getPreferredDataSubscription() {
        int slot = slotForSubId(SubscriptionManager.getDefaultDataSubscriptionId());
        return slot >= 0 ? slot : MSimConstants.DEFAULT_SUBSCRIPTION;
    }

    public String getSimOperatorName(int slot) {
        return tm(slot).getSimOperatorName();
    }

    /** The user-visible name of the SIM in a slot (CM showed this in the SIM pickers). */
    public String getFormattedSimName(int slot) {
        SubscriptionManager sm = mContext.getSystemService(SubscriptionManager.class);
        try {
            SubscriptionInfo info = sm.getActiveSubscriptionInfoForSimSlotIndex(slot);
            if (info != null && info.getDisplayName() != null) {
                return info.getDisplayName().toString();
            }
        } catch (SecurityException e) {
            // fall through
        }
        return "SIM" + (slot + 1);
    }

    /**
     * CM11's Settings.Global.getSimNameForSubscription(): the SIM's name, or
     * {@code defaultName} if there is none.
     */
    public static String getSimNameForSubscription(Context context, int slot,
            String defaultName) {
        MSimTelephonyManager m = from(context);
        try {
            SubscriptionInfo info = m.mContext.getSystemService(SubscriptionManager.class)
                    .getActiveSubscriptionInfoForSimSlotIndex(slot);
            if (info != null && info.getDisplayName() != null) {
                return info.getDisplayName().toString();
            }
        } catch (SecurityException e) {
            // fall through
        }
        return defaultName != null ? defaultName : "SIM" + (slot + 1);
    }

    /**
     * CM11's Settings.Global.MULTI_SIM_VOICE_PROMPT: ask which SIM for each call. The
     * platform asks when no SIM is set as the default for calls.
     */
    public boolean isVoicePromptEnabled() {
        return isMultiSimEnabled() && SubscriptionManager.getDefaultVoiceSubscriptionId()
                == SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    }

    /**
     * The Telecom phone account of the SIM in a slot, for placing a call on that SIM; null
     * if there is none. CM11 put the slot in the call intent's "subscription" extra for its
     * phone service; Telecom takes a phone account instead. Telephony's account ids are the
     * SIM's subscription id.
     */
    public android.telecom.PhoneAccountHandle getPhoneAccountForSlot(int slot) {
        int subId = subIdForSlot(slot);
        try {
            android.telecom.TelecomManager tm =
                    mContext.getSystemService(android.telecom.TelecomManager.class);
            for (android.telecom.PhoneAccountHandle h : tm.getCallCapablePhoneAccounts()) {
                if (String.valueOf(subId).equals(h.getId())) {
                    return h;
                }
            }
        } catch (SecurityException e) {
            // fall through
        }
        return null;
    }

    /**
     * The SIM phone book (ADN) of a slot, from the platform's IccProvider. CodeAurora used
     * content://iccmsim/adn and adn_sub2 for its dual-SIM phones; the platform's provider
     * takes the SIM's subscription id instead.
     */
    public static android.net.Uri adnUri(int slot) {
        MSimTelephonyManager m = getDefault();
        if (!m.isMultiSimEnabled()) {
            return android.net.Uri.parse("content://icc/adn");
        }
        return android.net.Uri.parse("content://icc/adn/subId/" + m.subIdForSlot(slot));
    }

    /** The slot the user chose for calls, or slot 0. */
    public int getPreferredVoiceSubscription() {
        int slot = slotForSubId(SubscriptionManager.getDefaultVoiceSubscriptionId());
        return slot >= 0 ? slot : MSimConstants.DEFAULT_SUBSCRIPTION;
    }

    public int getDefaultSubscription() {
        int slot = slotForSubId(SubscriptionManager.getDefaultSubscriptionId());
        return slot >= 0 ? slot : MSimConstants.DEFAULT_SUBSCRIPTION;
    }

    /** All active SIMs, for pickers. */
    public List<SubscriptionInfo> getActiveSubscriptions() {
        try {
            return mContext.getSystemService(SubscriptionManager.class)
                    .getActiveSubscriptionInfoList();
        } catch (SecurityException e) {
            return null;
        }
    }
}
