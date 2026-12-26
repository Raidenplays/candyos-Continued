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

import android.provider.ContactsContract;

/**
 * CandyOS: CyanogenMod 11 added ContactsContract.CommonDataKinds.LocalGroup, a contact's
 * membership in a phone-only group, to its framework. The platform no longer has it; the
 * data row is an ordinary contacts data row with this mime type, so it keeps working.
 * The URIs that CodeAurora's contacts provider served under data/local-groups are served
 * by the Contacts app's LocalGroupsProvider (see {@link LocalGroups}).
 */
public final class LocalGroup {
    private LocalGroup() {}

    public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/local-groups";
    /** The local group's id, in DATA1. */
    public static final String GROUP = ContactsContract.Data.DATA1;
    public static final String DATA = ContactsContract.Data.DATA1;
    public static final String DATA1 = ContactsContract.Data.DATA1;

    /** A group, as an intent's data: CONTENT_URI/&lt;group id&gt;. */
    public static final android.net.Uri CONTENT_URI = LocalGroups.CONTENT_URI;
    /** The contacts in a group: CONTENT_FILTER_URI/&lt;group id&gt;. */
    public static final android.net.Uri CONTENT_FILTER_URI =
            android.net.Uri.withAppendedPath(LocalGroups.CONTENT_URI, "filter");
}
