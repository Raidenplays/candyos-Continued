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

import java.util.regex.Pattern;

/**
 * CandyOS: CyanogenMod 11 used PhoneNumberUtil.stripExtension() from the platform's copy of
 * libphonenumber, which the public library doesn't have.
 */
public final class PhoneNumberCompat {
    private PhoneNumberCompat() {}

    private static final Pattern EXTENSION = Pattern.compile(
            "(?i)[\\s,;]*(?:#|x|ext\\.?|extension)[\\s.:]*\\d{1,7}#?$");

    /** The number without a trailing extension ("x123", "ext. 123", "#123"). */
    public static String stripExtension(String number) {
        if (number == null) return null;
        return EXTENSION.matcher(number).replaceFirst("");
    }
}
