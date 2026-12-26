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

package com.android.contacts.common.util;

import java.util.Arrays;

/**
 * The attributes of a sync adapter's ContactsDataKind element. 4.4 read them through the
 * hidden android.R.styleable.ContactsDataKind; the attributes themselves are public.
 */
public final class ContactsDataKindAttrs {

    /** For obtainStyledAttributes(), which needs them sorted. */
    public static final int[] ATTRS;

    static {
        ATTRS = new int[] {
                android.R.attr.mimeType,
                android.R.attr.summaryColumn,
                android.R.attr.detailColumn,
                android.R.attr.allContactsName,
        };
        Arrays.sort(ATTRS);
    }

    private ContactsDataKindAttrs() {}

    /** Index of an attribute in the TypedArray from {@link #ATTRS}. */
    public static int index(int attr) {
        return Arrays.binarySearch(ATTRS, attr);
    }
}
