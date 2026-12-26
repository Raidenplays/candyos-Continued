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
import android.provider.BaseColumns;
import android.provider.ContactsContract;

/**
 * CandyOS: the social stream classes of 4.4's ContactsContract (StreamItems,
 * StreamItemPhotos, PhotoFiles), which are no longer in the SDK. Same names and values,
 * so the 4.4 "Updates" code compiles unchanged. Nothing writes stream items any more, so
 * contacts never have updates and, as in 4.4, the Updates tab stays hidden.
 */
public final class StreamItemContract {

    private StreamItemContract() {}

    public static final class StreamItems implements BaseColumns {
        public static final Uri CONTENT_URI =
                Uri.withAppendedPath(ContactsContract.AUTHORITY_URI, "stream_items");
        public static final String TEXT = "text";
        public static final String COMMENTS = "comments";
        public static final String TIMESTAMP = "timestamp";
        public static final String ACCOUNT_NAME = "account_name";
        public static final String ACCOUNT_TYPE = "account_type";
        public static final String DATA_SET = "data_set";
        public static final String RES_PACKAGE = "res_package";
        public static final String RES_ICON = "icon";
        public static final String RES_LABEL = "label";

        public static final class StreamItemPhotos {
            public static final String CONTENT_DIRECTORY = "photo";
        }

        private StreamItems() {}
    }

    public static final class StreamItemPhotos implements BaseColumns {
        public static final String SORT_INDEX = "sort_index";
        public static final String PHOTO_FILE_ID = "photo_file_id";
        public static final String PHOTO_URI = "photo_uri";

        private StreamItemPhotos() {}
    }

    public static final class PhotoFiles implements BaseColumns {
        public static final String HEIGHT = "height";
        public static final String WIDTH = "width";
        public static final String FILESIZE = "filesize";

        private PhotoFiles() {}
    }
}
