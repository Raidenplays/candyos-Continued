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

/**
 * CandyOS: CyanogenMod 11's com.android.internal.telephony.MSimConstants, which was part
 * of CM's dual-SIM framework and does not exist now. Subscriptions here are SIM slot
 * numbers, as in CM11.
 */
public final class MSimConstants {
    private MSimConstants() {}

    public static final String SUBSCRIPTION_KEY = "subscription";
    public static final int INVALID_SUBSCRIPTION = -1;
    public static final int DEFAULT_SUBSCRIPTION = 0;
    public static final int SUB1 = 0;
    public static final int SUB2 = 1;
    public static final int SUB3 = 2;
}
