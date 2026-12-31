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
package org.candyos.extras;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import lineageos.providers.LineageSettings;

/**
 * CandyOS: Candy Extras. Each module is a switch over a setting CandyOS's own code reads
 * (no code injection, unlike Xposed): KitKat stays the default, a module brings back
 * something CandyOS replaced or adds something that doesn't fit the project.
 */
public class ExtrasActivity extends Activity {

    /** Where a module's setting lives, and which value means "module on". */
    private static final class Module {
        final int title, summary;
        final boolean lineageSystem; // LineageSettings.System instead of Settings.Secure
        final String key;
        final int onValue, offValue;
        final String confirm;        // shown before turning on, or null

        Module(int title, int summary, boolean lineageSystem, String key, int onValue,
                int offValue, String confirm) {
            this.title = title;
            this.summary = summary;
            this.lineageSystem = lineageSystem;
            this.key = key;
            this.onValue = onValue;
            this.offValue = offValue;
            this.confirm = confirm;
        }
    }

    private static final Module[] MODULES = {
            new Module(R.string.mod_screenshot_title, R.string.mod_screenshot_summary,
                    false, "candy_extras_screenshot_popup", 1, 0, null),
            new Module(R.string.mod_power_title, R.string.mod_power_summary,
                    false, "candy_extras_power_grid", 1, 0, null),
            // CM11's lock screen is on when candylock_enabled = 1 (the default)
            new Module(R.string.mod_lockscreen_title, R.string.mod_lockscreen_summary,
                    true, LineageSettings.System.CANDYLOCK_ENABLED, 0, 1, null),
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView header = new TextView(this);
        header.setText(R.string.header);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        header.setPadding((int) (16 * dp), (int) (16 * dp), (int) (16 * dp), (int) (8 * dp));
        list.addView(header);
        for (Module m : MODULES) list.addView(row(m, dp));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        setContentView(scroll);
    }

    private View row(Module m, float dp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight((int) (72 * dp));
        row.setPadding((int) (16 * dp), (int) (8 * dp), (int) (16 * dp), (int) (8 * dp));
        TypedValue bg = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true);
        row.setBackgroundResource(bg.resourceId);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(m.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        TextView summary = new TextView(this);
        summary.setText(m.summary);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        summary.setAlpha(0.7f);
        texts.addView(title);
        texts.addView(summary);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(read(m) == m.onValue);
        sw.setOnCheckedChangeListener((b, on) -> {
            if (on && m.confirm != null) {
                new AlertDialog.Builder(this, AlertDialog.THEME_HOLO_DARK)
                        .setTitle(m.title)
                        .setMessage(m.confirm)
                        .setPositiveButton(android.R.string.ok, (d, w) -> write(m, true))
                        .setNegativeButton(android.R.string.cancel, (d, w) -> b.setChecked(false))
                        .setOnCancelListener(d -> b.setChecked(false))
                        .show();
            } else {
                write(m, on);
            }
        });
        row.setOnClickListener(v -> sw.toggle());
        row.addView(sw);
        return row;
    }

    private int read(Module m) {
        ContentResolver cr = getContentResolver();
        return m.lineageSystem ? LineageSettings.System.getInt(cr, m.key, m.offValue)
                : Settings.Secure.getInt(cr, m.key, m.offValue);
    }

    private void write(Module m, boolean on) {
        ContentResolver cr = getContentResolver();
        int v = on ? m.onValue : m.offValue;
        if (m.lineageSystem) {
            LineageSettings.System.putInt(cr, m.key, v);
        } else {
            Settings.Secure.putInt(cr, m.key, v);
        }
    }
}
