/*
 * Copyright (C) 2026 CandyOS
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

package com.android.mms.ui;

import android.database.Cursor;
import android.database.CursorWrapper;

/**
 * CandyOS: the conversation cursor without the rows that became reaction badges
 * ({@link Reactions.Index#isHidden}). Every position the list and ComposeMessageActivity see is
 * a position in this filtered view, so nothing else needs to know the rows were there.
 */
final class ReactionFilterCursor extends CursorWrapper {
    private final int[] mMap; // filtered position -> wrapped position
    private int mPos = -1;

    ReactionFilterCursor(Cursor cursor, Reactions.Index index) {
        super(cursor);
        int total = cursor.getCount();
        mMap = new int[total - index.hiddenCount()];
        int n = 0;
        for (int i = 0; i < total && n < mMap.length; i++) {
            if (!index.isHidden(i)) mMap[n++] = i;
        }
        super.moveToPosition(-1);
    }

    /** The cursor underneath, unfiltered. */
    Cursor getUnfiltered() {
        return getWrappedCursor();
    }

    @Override
    public int getCount() {
        return mMap.length;
    }

    @Override
    public int getPosition() {
        return mPos;
    }

    @Override
    public boolean moveToPosition(int position) {
        if (position >= mMap.length) {
            mPos = mMap.length;
            super.moveToPosition(super.getCount());
            return false;
        }
        if (position < 0) {
            mPos = -1;
            super.moveToPosition(-1);
            return false;
        }
        mPos = position;
        return super.moveToPosition(mMap[position]);
    }

    @Override
    public boolean move(int offset) {
        return moveToPosition(mPos + offset);
    }

    @Override
    public boolean moveToFirst() {
        return moveToPosition(0);
    }

    @Override
    public boolean moveToLast() {
        return moveToPosition(mMap.length - 1);
    }

    @Override
    public boolean moveToNext() {
        return moveToPosition(mPos + 1);
    }

    @Override
    public boolean moveToPrevious() {
        return moveToPosition(mPos - 1);
    }

    @Override
    public boolean isFirst() {
        return mPos == 0 && mMap.length > 0;
    }

    @Override
    public boolean isLast() {
        return mMap.length > 0 && mPos == mMap.length - 1;
    }

    @Override
    public boolean isBeforeFirst() {
        return mMap.length == 0 || mPos == -1;
    }

    @Override
    public boolean isAfterLast() {
        return mMap.length == 0 || mPos == mMap.length;
    }
}
