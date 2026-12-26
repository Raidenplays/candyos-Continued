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

package com.android.contacts.group.local;

import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.database.ContentObserver;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.ContactsContract.Data;
import android.text.TextUtils;

import com.android.contacts.common.compat.LocalGroup;
import com.android.contacts.common.compat.LocalGroups;
import com.android.contacts.common.compat.LocalGroups.GroupColumns;

/**
 * CandyOS: CodeAurora's phone-only contact groups. CyanogenMod 11's contacts provider held
 * them, in a "local_groups" table under the authority com.android.contacts.groups, and
 * answered "data/local-groups/filter/&lt;id&gt;" with the contacts in a group. The platform's
 * contacts provider has neither, so this provider keeps the groups table and answers the
 * member query from the contacts provider's data rows (mime type {@link LocalGroup}).
 *
 * <pre>
 * local-groups            the groups (_id, title, count): query, insert, update, delete
 * local-groups/#          one group
 * local-groups/filter/#   the contacts in a group, with the requested contact columns
 * </pre>
 */
public class LocalGroupsProvider extends ContentProvider {

    private static final String TABLE = "local_groups";

    private static final int GROUPS = 1;
    private static final int GROUP_ID = 2;
    private static final int MEMBERS = 3;

    private static final UriMatcher sMatcher = new UriMatcher(UriMatcher.NO_MATCH);
    static {
        sMatcher.addURI(LocalGroups.AUTHORITY, "local-groups", GROUPS);
        sMatcher.addURI(LocalGroups.AUTHORITY, "local-groups/filter/#", MEMBERS);
        sMatcher.addURI(LocalGroups.AUTHORITY, "local-groups/#", GROUP_ID);
    }

    private SQLiteOpenHelper mHelper;
    private ContentObserver mContactsObserver;

    private static class Helper extends SQLiteOpenHelper {
        Helper(Context context) {
            super(context, "local_groups.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE " + TABLE + " ("
                    + GroupColumns._ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + GroupColumns.TITLE + " TEXT,"
                    + GroupColumns.COUNT + " INTEGER DEFAULT 0)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        }
    }

    @Override
    public boolean onCreate() {
        mHelper = new Helper(getContext());
        // Group membership changes in the contacts provider; tell the member lists.
        mContactsObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange) {
                getContext().getContentResolver().notifyChange(LocalGroup.CONTENT_FILTER_URI,
                        null);
            }
        };
        getContext().getContentResolver().registerContentObserver(
                ContactsContract.AUTHORITY_URI, true, mContactsObserver);
        return true;
    }

    @Override
    public String getType(Uri uri) {
        switch (sMatcher.match(uri)) {
            case GROUPS:
                return "vnd.android.cursor.dir/local-groups";
            case GROUP_ID:
                return LocalGroup.CONTENT_ITEM_TYPE;
            case MEMBERS:
                return ContactsContract.Contacts.CONTENT_TYPE;
            default:
                return null;
        }
    }

    private static String withId(Uri uri, String selection) {
        String byId = GroupColumns._ID + "=" + ContentUris.parseId(uri);
        return TextUtils.isEmpty(selection) ? byId : "(" + selection + ") AND " + byId;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        Cursor c;
        switch (sMatcher.match(uri)) {
            case GROUPS:
                c = mHelper.getReadableDatabase().query(TABLE, projection, selection,
                        selectionArgs, null, null, sortOrder);
                c.setNotificationUri(getContext().getContentResolver(), LocalGroups.CONTENT_URI);
                return c;
            case GROUP_ID:
                c = mHelper.getReadableDatabase().query(TABLE, projection,
                        withId(uri, selection), selectionArgs, null, null, sortOrder);
                c.setNotificationUri(getContext().getContentResolver(), LocalGroups.CONTENT_URI);
                return c;
            case MEMBERS:
                return queryMembers(uri, projection, sortOrder);
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
    }

    /**
     * The contacts in a group, one row per contact. Columns are read from the contacts
     * provider's data rows, which carry the contact's columns too; "_id" is the contact's id,
     * as in CodeAurora's provider.
     */
    private Cursor queryMembers(Uri uri, String[] projection, String sortOrder) {
        if (projection == null) {
            projection = new String[] { ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME };
        }
        String[] dataProjection = new String[projection.length];
        for (int i = 0; i < projection.length; i++) {
            dataProjection[i] = ContactsContract.Contacts._ID.equals(projection[i])
                    ? Data.CONTACT_ID : projection[i];
        }
        MatrixCursor result = new MatrixCursor(projection);
        long callerIdentity = android.os.Binder.clearCallingIdentity();
        Cursor c = null;
        try {
            c = getContext().getContentResolver().query(Data.CONTENT_URI, dataProjection,
                    Data.MIMETYPE + "=? AND " + LocalGroup.DATA1 + "=?",
                    new String[] { LocalGroup.CONTENT_ITEM_TYPE,
                            String.valueOf(ContentUris.parseId(uri)) },
                    sortOrder != null ? sortOrder : Data.DISPLAY_NAME_PRIMARY);
            java.util.HashSet<Long> seen = new java.util.HashSet<Long>();
            int contactColumn = -1;
            for (int i = 0; i < dataProjection.length; i++) {
                if (Data.CONTACT_ID.equals(dataProjection[i])) contactColumn = i;
            }
            while (c != null && c.moveToNext()) {
                if (contactColumn >= 0 && !seen.add(c.getLong(contactColumn))) {
                    continue;
                }
                Object[] row = new Object[projection.length];
                for (int i = 0; i < projection.length; i++) {
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_INTEGER: row[i] = c.getLong(i); break;
                        case Cursor.FIELD_TYPE_FLOAT: row[i] = c.getDouble(i); break;
                        case Cursor.FIELD_TYPE_BLOB: row[i] = c.getBlob(i); break;
                        case Cursor.FIELD_TYPE_NULL: row[i] = null; break;
                        default: row[i] = c.getString(i);
                    }
                }
                result.addRow(row);
            }
        } finally {
            if (c != null) c.close();
            android.os.Binder.restoreCallingIdentity(callerIdentity);
        }
        result.setNotificationUri(getContext().getContentResolver(), uri);
        return result;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        if (sMatcher.match(uri) != GROUPS) {
            throw new IllegalArgumentException("Unknown URI " + uri);
        }
        long id = mHelper.getWritableDatabase().insert(TABLE, null, values);
        if (id < 0) {
            return null;
        }
        notifyGroups();
        return ContentUris.withAppendedId(LocalGroups.CONTENT_URI, id);
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        int count;
        switch (sMatcher.match(uri)) {
            case GROUPS:
                count = mHelper.getWritableDatabase().update(TABLE, values, selection,
                        selectionArgs);
                break;
            case GROUP_ID:
                count = mHelper.getWritableDatabase().update(TABLE, values,
                        withId(uri, selection), selectionArgs);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
        if (count > 0) notifyGroups();
        return count;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        int count;
        switch (sMatcher.match(uri)) {
            case GROUPS:
                count = mHelper.getWritableDatabase().delete(TABLE, selection, selectionArgs);
                break;
            case GROUP_ID:
                count = mHelper.getWritableDatabase().delete(TABLE, withId(uri, selection),
                        selectionArgs);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
        if (count > 0) notifyGroups();
        return count;
    }

    private void notifyGroups() {
        getContext().getContentResolver().notifyChange(LocalGroups.CONTENT_URI, null);
    }
}
