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

package com.android.inputmethod.latin;

import android.Manifest;
import android.app.Activity;
import android.os.Bundle;

/**
 * CandyOS: a keyboard can't show the permission dialog itself, so this see-through screen asks
 * for one permission (the microphone for voice typing by default, or photos so screenshots can
 * be pasted from the suggestion bar), then closes.
 */
public final class VoicePermissionActivity extends Activity {
    public static final String EXTRA_PERMISSION = "permission";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String permission = getIntent().getStringExtra(EXTRA_PERMISSION);
        if (!Manifest.permission.RECORD_AUDIO.equals(permission)
                && !PasteSuggestions.photoPermission(this).equals(permission)) {
            permission = Manifest.permission.RECORD_AUDIO;
        }
        if (checkSelfPermission(permission)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            finish();
            return;
        }
        requestPermissions(new String[] { permission }, 1);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        finish();
    }
}
