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
 * CandyOS: contacts kept on the phone rather than in an online account.
 *
 * <p>CodeAurora's framework, which CyanogenMod 11 used, kept them in an account of its own,
 * "PHONE" of type com.android.localphone, which its contacts provider accepted without an
 * account manager entry. The platform's contacts provider removes the rows of accounts the
 * account manager doesn't know, and keeps on-phone contacts with no account at all. So the
 * app still shows CM11's phone account, but stores it as no account, and reads no account
 * back as it.
 */
public final class LocalAccount {
    private LocalAccount() {}

    public static final String TYPE = "com.android.localphone";
    public static final String NAME = "PHONE";

    /** Whether an account type (as stored, or as CM11 named it) is the phone itself. */
    public static boolean isPhone(String accountType) {
        return accountType == null || TYPE.equals(accountType);
    }

    /** The account name to store in the contacts provider. */
    public static String storedName(String accountName, String accountType) {
        return isPhone(accountType) ? null : accountName;
    }

    /** The account type to store in the contacts provider. */
    public static String storedType(String accountType) {
        return isPhone(accountType) ? null : accountType;
    }
}
