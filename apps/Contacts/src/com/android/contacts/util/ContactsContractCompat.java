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

package com.android.contacts.util;

import android.net.Uri;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.ProviderStatus;

/**
 * CandyOS: the parts of 4.4's ContactsContract that are hidden from apps now, under their
 * 4.4 names, with the values the contacts provider still uses.
 */
public final class ContactsContractCompat {

    private ContactsContractCompat() {}

    /** ContactsContract.Intents.UI: what other apps ask the contact list to show. */
    public static final class UI {
        public static final String TITLE_EXTRA_KEY = "com.android.contacts.extra.TITLE_EXTRA";
        public static final String LIST_DEFAULT = "com.android.contacts.action.LIST_DEFAULT";
        public static final String LIST_GROUP_ACTION = "com.android.contacts.action.LIST_GROUP";
        public static final String GROUP_NAME_EXTRA_KEY = "com.android.contacts.extra.GROUP";
        public static final String LIST_ALL_CONTACTS_ACTION =
                "com.android.contacts.action.LIST_ALL_CONTACTS";
        public static final String LIST_CONTACTS_WITH_PHONES_ACTION =
                "com.android.contacts.action.LIST_CONTACTS_WITH_PHONES";
        public static final String LIST_STARRED_ACTION =
                "com.android.contacts.action.LIST_STARRED";
        public static final String LIST_FREQUENT_ACTION =
                "com.android.contacts.action.LIST_FREQUENT";
        public static final String LIST_STREQUENT_ACTION =
                "com.android.contacts.action.LIST_STREQUENT";
        public static final String FILTER_CONTACTS_ACTION =
                "com.android.contacts.action.FILTER_CONTACTS";
        public static final String FILTER_TEXT_EXTRA_KEY =
                "com.android.contacts.extra.FILTER_TEXT";

        private UI() {}
    }

    /**
     * ProviderStatus values. The provider now reports only normal, busy and empty: an
     * upgrade shows as busy, and having no accounts and no contacts as empty. It never
     * reports a locale change or running out of memory any more, so those two keep their
     * screens but can no longer be reached.
     */
    public static final int STATUS_NO_ACCOUNTS_NO_CONTACTS = ProviderStatus.STATUS_EMPTY;
    public static final int STATUS_UPGRADING = ProviderStatus.STATUS_BUSY;
    public static final int STATUS_CHANGING_LOCALE = -3;
    public static final int STATUS_UPGRADE_OUT_OF_MEMORY = -2;

    /** ContactsContract.Authorization: asks the provider for a pre-authorized photo URI. */
    public static final String AUTHORIZATION_METHOD = "authorize";
    public static final String KEY_URI_TO_AUTHORIZE = "uri_to_authorize";
    public static final String KEY_AUTHORIZED_URI = "authorized_uri";

    /** The hidden RawContacts.NAME_VERIFIED column. */
    public static final String NAME_VERIFIED = "name_verified";

    /**
     * AggregationSuggestions.builder(): the URI of the suggestions to join with a contact,
     * matched by the given names.
     */
    public static Uri aggregationSuggestionsUri(long contactId, int limit, String... names) {
        Uri.Builder builder = Contacts.CONTENT_URI.buildUpon()
                .appendEncodedPath(String.valueOf(contactId))
                .appendPath(Contacts.AggregationSuggestions.CONTENT_DIRECTORY)
                .appendQueryParameter("limit", String.valueOf(limit));
        for (String name : names) {
            if (name != null && name.length() != 0) {
                builder.appendQueryParameter("query", "name:" + name);
            }
        }
        return builder.build();
    }

    /**
     * android.net.WebAddress, as 4.4 used it to open a contact's website: adds "http://"
     * when the address has no scheme.
     */
    public static String normalizeWebAddress(String address) {
        String trimmed = address.trim();
        if (Uri.parse(trimmed).getScheme() == null) {
            return "http://" + trimmed;
        }
        return trimmed;
    }
}
