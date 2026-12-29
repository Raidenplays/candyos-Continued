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

package org.candyos.speech;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

/** What CandyOS Speech is, and the microphone permission it needs to listen. */
public class SpeechSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings);
        if (!hasMic()) requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        refresh();
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refresh() {
        final boolean mic = hasMic();
        ((TextView) findViewById(R.id.mic_state)).setText(mic ? R.string.mic_allowed
                : R.string.mic_needed);
        Button action = findViewById(R.id.action);
        action.setText(mic ? R.string.done : R.string.allow_mic);
        action.setOnClickListener(v -> {
            if (hasMic()) finish();
            else requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 1);
        });
    }
}
