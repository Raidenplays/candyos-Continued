package com.android.gallery3d.data;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore.Files;
import android.provider.MediaStore.Files.FileColumns;
import android.provider.MediaStore.Images;
import android.provider.MediaStore.Images.ImageColumns;
import android.provider.MediaStore.Video;
import android.text.TextUtils;
import android.util.Log;

import com.android.gallery3d.common.ApiHelper;
import com.android.gallery3d.common.Utils;
import com.android.gallery3d.util.ThreadPool.JobContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;

class BucketHelper {

    private static final String TAG = "BucketHelper";
    private static final String EXTERNAL_MEDIA = "external";

    // BUCKET_DISPLAY_NAME is a string like "Camera" which is the directory
    // name of where an image or video is in. BUCKET_ID is a hash of the path
    // name of that directory (see computeBucketValues() in MediaProvider for
    // details). MEDIA_TYPE is video, image, audio, etc.
    //
    // The "albums" are not explicitly recorded in the database, but each image
    // or video has the two columns (BUCKET_ID, MEDIA_TYPE). We define an
    // "album" to be the collection of images/videos which have the same value
    // for the two columns.
    //
    // loadBucketEntries() finds all albums of the wanted types and sorts them by
    // the timestamp of the latest image/video in each of the album.
    //
    // 4.4 did this in SQL by smuggling a GROUP BY into the selection. MediaProvider
    // rejects that now, so group the rows here.
    private static final String[] PROJECTION_BUCKET = {
            ImageColumns.BUCKET_ID,
            ImageColumns.BUCKET_DISPLAY_NAME,
            ImageColumns.DATE_TAKEN,
            FileColumns.DATE_MODIFIED};

    private static final int INDEX_BUCKET_ID = 0;
    private static final int INDEX_BUCKET_NAME = 1;
    private static final int INDEX_DATE_TAKEN = 2;
    private static final int INDEX_DATE_MODIFIED = 3;

    public static BucketEntry[] loadBucketEntries(
            JobContext jc, ContentResolver resolver, int type) {
        ArrayList<Integer> mediaTypes = new ArrayList<Integer>();
        if ((type & MediaObject.MEDIA_TYPE_IMAGE) != 0) {
            mediaTypes.add(FileColumns.MEDIA_TYPE_IMAGE);
        }
        if ((type & MediaObject.MEDIA_TYPE_VIDEO) != 0) {
            mediaTypes.add(FileColumns.MEDIA_TYPE_VIDEO);
        }
        if (mediaTypes.isEmpty()) return new BucketEntry[0];

        Cursor cursor = null;
        try {
            cursor = resolver.query(getFilesContentUri(), PROJECTION_BUCKET,
                    FileColumns.MEDIA_TYPE + " IN (" + TextUtils.join(",", mediaTypes) + ")",
                    null, null);
        } catch (SecurityException e) {
            Log.w(TAG, "no storage permission");
        }
        if (cursor == null) {
            Log.w(TAG, "cannot open media database");
            return new BucketEntry[0];
        }
        HashMap<Integer, BucketEntry> buckets = new HashMap<Integer, BucketEntry>(64);
        try {
            while (cursor.moveToNext()) {
                if (jc.isCancelled()) return null;
                int bucketId = cursor.getInt(INDEX_BUCKET_ID);
                BucketEntry entry = buckets.get(bucketId);
                if (entry == null) {
                    entry = new BucketEntry(bucketId, cursor.getString(INDEX_BUCKET_NAME));
                    buckets.put(bucketId, entry);
                }
                long date = cursor.getLong(INDEX_DATE_TAKEN);
                if (date == 0) date = cursor.getLong(INDEX_DATE_MODIFIED) * 1000;
                entry.dateTaken = Math.max(entry.dateTaken, date);
            }
        } finally {
            Utils.closeSilently(cursor);
        }
        BucketEntry[] entries = buckets.values().toArray(new BucketEntry[buckets.size()]);
        Arrays.sort(entries, new Comparator<BucketEntry>() {
            @Override
            public int compare(BucketEntry a, BucketEntry b) {
                // latest first
                return Long.compare(b.dateTaken, a.dateTaken);
            }
        });
        return entries;
    }

    private static String getBucketNameInTable(
            ContentResolver resolver, Uri tableUri, int bucketId) {
        String selectionArgs[] = new String[] {String.valueOf(bucketId)};
        Cursor cursor = resolver.query(tableUri, PROJECTION_BUCKET,
                "bucket_id = ?", selectionArgs, null);
        try {
            if (cursor != null && cursor.moveToNext()) {
                return cursor.getString(INDEX_BUCKET_NAME);
            }
        } finally {
            Utils.closeSilently(cursor);
        }
        return null;
    }

    @TargetApi(ApiHelper.VERSION_CODES.HONEYCOMB)
    private static Uri getFilesContentUri() {
        return Files.getContentUri(EXTERNAL_MEDIA);
    }

    public static String getBucketName(ContentResolver resolver, int bucketId) {
        String result = getBucketNameInTable(resolver, getFilesContentUri(), bucketId);
        return result == null ? "" : result;
    }

    public static class BucketEntry {
        public String bucketName;
        public int bucketId;
        public long dateTaken;

        public BucketEntry(int id, String name) {
            bucketId = id;
            bucketName = Utils.ensureNotNull(name);
        }

        @Override
        public int hashCode() {
            return bucketId;
        }

        @Override
        public boolean equals(Object object) {
            if (!(object instanceof BucketEntry)) return false;
            BucketEntry entry = (BucketEntry) object;
            return bucketId == entry.bucketId;
        }
    }
}
