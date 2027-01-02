/*
 * Copyright (C) 2027 CandyOS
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

package org.candyos.bugreport;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.os.SystemProperties;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * CandyOS Bug Reporter: one Holo screen. The user describes the problem; the phone's details
 * and recent crash logs are added and scrubbed; "Review and send" shows the exact report, and
 * Send posts it to the CandyOS website's inbox (R.string.report_url).
 */
public class ReportActivity extends Activity {

    private static final int PICK_SCREENSHOT = 1;
    private static final int MAX_SCREENSHOT = 4 * 1024 * 1024;
    private static final int MAX_LOGS = 400 * 1024;

    private EditText mTitle;
    private EditText mDescription;
    private EditText mSteps;
    private EditText mContact;
    private CheckBox mIncludeLogs;
    private Button mScreenshotButton;
    private byte[] mScreenshot;
    private final ExecutorService mWorker = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.app_name);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        form.setPadding(pad, pad, pad, pad);

        TextView intro = new TextView(this);
        intro.setText(R.string.intro);
        intro.setTextColor(0xffb3b3b3);
        form.addView(intro);

        mTitle = field(form, 0, R.string.title_hint, false);
        mDescription = field(form, R.string.description_label, R.string.description_hint, true);
        mSteps = field(form, R.string.steps_label, R.string.steps_hint, true);
        mContact = field(form, R.string.contact_label, R.string.contact_hint, false);

        mIncludeLogs = new CheckBox(this);
        mIncludeLogs.setText(R.string.include_logs);
        mIncludeLogs.setChecked(true);
        form.addView(mIncludeLogs, lp(dp(12)));

        mScreenshotButton = new Button(this);
        mScreenshotButton.setText(R.string.add_screenshot);
        mScreenshotButton.setOnClickListener(v -> {
            if (mScreenshot != null) {
                mScreenshot = null;
                mScreenshotButton.setText(R.string.add_screenshot);
            } else {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(pick, PICK_SCREENSHOT);
            }
        });
        form.addView(mScreenshotButton, lp(dp(8)));

        Button review = new Button(this);
        review.setText(R.string.review);
        review.setOnClickListener(v -> review());
        form.addView(review, lp(dp(16)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(form);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.ime());
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });
        setContentView(scroll);
    }

    @Override
    protected void onDestroy() {
        mWorker.shutdownNow();
        super.onDestroy();
    }

    private EditText field(LinearLayout form, int label, int hint, boolean multiLine) {
        if (label != 0) {
            TextView l = new TextView(this);
            l.setText(label);
            l.setTextColor(0xff33b5e5);
            l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            form.addView(l, lp(dp(16)));
        }
        EditText e = new EditText(this);
        e.setHint(hint);
        if (multiLine) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(3);
        } else {
            // One paragraph (Enter moves on), but long hints and text wrap instead of
            // being cut off at the edge.
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setHorizontallyScrolling(false);
            e.setMaxLines(4);
        }
        form.addView(e, lp(label == 0 ? dp(12) : 0));
        return e;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_SCREENSHOT || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while (in != null && (n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_SCREENSHOT) {
                    Toast.makeText(this, R.string.screenshot_too_big, Toast.LENGTH_LONG).show();
                    return;
                }
            }
            mScreenshot = out.toByteArray();
            mScreenshotButton.setText(R.string.remove_screenshot);
            Toast.makeText(this, R.string.screenshot_added, Toast.LENGTH_SHORT).show();
        } catch (IOException | SecurityException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // --- building the report -----------------------------------------------------------

    /** Everything about the phone the developers need, none of it personal. */
    private Map<String, String> phoneInfo() {
        Map<String, String> info = new LinkedHashMap<>();
        info.put("Manufacturer", Build.MANUFACTURER);
        info.put("Model", Build.MODEL);
        info.put("Codename", Build.DEVICE);
        // "37" from 24.0-20270102-OFFICIAL-build37-FP4; the full version next to it
        final String version = SystemProperties.get("ro.lineage.version", "");
        final java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("-build(\\d+)").matcher(version);
        info.put("CandyOS build", m.find() ? m.group(1) + " (" + version + ")"
                : (version.isEmpty() ? Build.DISPLAY : version));
        info.put("Android build", Build.DISPLAY);
        info.put("Build date", SystemProperties.get("ro.build.date", ""));
        info.put("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        info.put("Security patch", Build.VERSION.SECURITY_PATCH);
        info.put("Build type", Build.TYPE);
        info.put("Kernel", System.getProperty("os.version", ""));
        info.put("Baseband", SystemProperties.get("gsm.version.baseband", ""));
        info.put("Active slot", SystemProperties.get("ro.boot.slot_suffix", ""));
        StatFs data = new StatFs(Environment.getDataDirectory().getPath());
        info.put("Free storage", String.format("%.1f of %.1f GB",
                data.getAvailableBytes() / 1e9, data.getTotalBytes() / 1e9));
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(mem);
        info.put("Memory", String.format("%.1f of %.1f GB free",
                mem.availMem / 1e9, mem.totalMem / 1e9));
        info.put("Uptime", (SystemClock.elapsedRealtime() / 60000) + " min");
        info.put("Language", getResources().getConfiguration().getLocales().get(0).toLanguageTag());
        return info;
    }

    /** Recent crashes, then recent warnings and errors, scrubbed. */
    private String collectLogs() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== crashes ===\n").append(run("logcat", "-b", "crash", "-d", "-t", "3000"));
        sb.append("\n=== warnings and errors ===\n")
                .append(run("logcat", "-d", "-t", "2500", "*:W"));
        String logs = Scrubber.scrub(sb.toString());
        return logs.length() > MAX_LOGS ? logs.substring(logs.length() - MAX_LOGS) : logs;
    }

    private static String run(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    out.append(line).append('\n');
                }
            }
            p.waitFor();
            return out.toString();
        } catch (IOException e) {
            return "(couldn't read logs: " + e.getMessage() + ")\n";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        }
    }

    private void review() {
        final String description = mDescription.getText().toString().trim();
        if (description.isEmpty()) {
            mDescription.setError(getString(R.string.need_description));
            mDescription.requestFocus();
            return;
        }
        final ProgressDialog wait = ProgressDialog.show(this, null,
                getString(R.string.review) + "…", true);
        final boolean withLogs = mIncludeLogs.isChecked();
        mWorker.execute(() -> {
            final Map<String, String> info = phoneInfo();
            final String logs = withLogs ? collectLogs() : "";
            runOnUiThread(() -> {
                wait.dismiss();
                if (!isFinishing()) showReview(description, info, logs);
            });
        });
    }

    private void showReview(String description, Map<String, String> info, String logs) {
        final String title = Scrubber.scrub(mTitle.getText().toString().trim());
        final String steps = Scrubber.scrub(mSteps.getText().toString().trim());
        final String contact = mContact.getText().toString().trim();
        final String desc = Scrubber.scrub(description);

        StringBuilder shown = new StringBuilder();
        if (!title.isEmpty()) shown.append(title).append("\n\n");
        shown.append(desc).append("\n\n");
        if (!steps.isEmpty()) shown.append(steps).append("\n\n");
        if (!contact.isEmpty()) shown.append("Contact: ").append(contact).append("\n\n");
        shown.append("— ").append(getString(R.string.phone_section)).append(" —\n");
        for (Map.Entry<String, String> e : info.entrySet()) {
            shown.append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        }
        if (mScreenshot != null) {
            shown.append("\n+ screenshot (").append(mScreenshot.length / 1024).append(" KB)\n");
        }
        if (!logs.isEmpty()) shown.append("\n").append(logs);

        TextView text = new TextView(this);
        text.setText(shown);
        text.setTextIsSelectable(true);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);

        new AlertDialog.Builder(this)
                .setTitle(R.string.review_title)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.send, (d, w) ->
                        send(title, desc, steps, contact, info, logs))
                .show();
    }

    private void send(String title, String desc, String steps, String contact,
            Map<String, String> info, String logs) {
        final JSONObject body = new JSONObject();
        try {
            body.put("device", Build.DEVICE);
            body.put("model", Build.MANUFACTURER + " " + Build.MODEL);
            body.put("build", info.get("CandyOS build"));
            body.put("android", Build.VERSION.RELEASE);
            body.put("patch", Build.VERSION.SECURITY_PATCH);
            body.put("title", title);
            body.put("description", desc);
            body.put("steps", steps);
            body.put("contact", contact);
            body.put("info", new JSONObject(info));
            body.put("logs", logs);
            if (mScreenshot != null) {
                body.put("screenshot", Base64.encodeToString(mScreenshot, Base64.NO_WRAP));
            }
        } catch (JSONException e) {
            return;
        }
        final ProgressDialog wait = ProgressDialog.show(this, null,
                getString(R.string.sending), true);
        mWorker.execute(() -> {
            String error = null;
            int id = -1;
            try {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(getString(R.string.report_url)).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setDoOutput(true);
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
                int code = c.getResponseCode();
                if (code == 200) {
                    try (InputStream in = c.getInputStream()) {
                        id = new JSONObject(new String(in.readAllBytes(),
                                StandardCharsets.UTF_8)).optInt("id", -1);
                    }
                } else {
                    error = "HTTP " + code;
                }
                c.disconnect();
            } catch (IOException | JSONException e) {
                error = e.getClass().getSimpleName();
            }
            final String err = error;
            final int reportId = id;
            runOnUiThread(() -> {
                wait.dismiss();
                if (err != null) {
                    Toast.makeText(this, getString(R.string.send_failed, err),
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, getString(R.string.sent, reportId),
                            Toast.LENGTH_LONG).show();
                    finish();
                }
            });
        });
    }

    /** Removes secrets and personal details from text (the server scrubs again). */
    static final class Scrubber {
        private static final Pattern[] PATTERNS = {
            Pattern.compile("(?i)\\b(token|oauth2?|auth|authorization|password|passwd|pwd|"
                    + "secret|session|cookie|sid|lsid|apikey|api_key|bearer|refresh_token|"
                    + "access_token|Email|androidId|imei|meid|iccid|imsi)\\b(\\s*[=:]\\s*)"
                    + "(\"[^\"]*\"|'[^']*'|[^\\s,;&}\\]]+)"),
        };
        private static final String[][] SIMPLE = {
            {"(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+", "Bearer [removed]"},
            {"\\bya29\\.[A-Za-z0-9._-]+", "[removed]"},
            {"\\b1//[A-Za-z0-9._-]{20,}", "[removed]"},
            {"\\baas_et/[A-Za-z0-9._-]+", "[removed]"},
            {"\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]+", "[removed]"},
            {"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[email removed]"},
            // phone numbers and long IDs (IMEI, ICCID), not log columns or timestamps
            {"(?<![\\w.:])\\+?\\d{0,3}[ -]?\\(?\\d{3}\\)?[ -]\\d{3}[ -]\\d{4}(?![\\w.:])",
                    "[number removed]"},
            {"(?<![\\w.])\\d{14,20}(?![\\w.])", "[number removed]"},
        };

        static String scrub(String text) {
            for (Pattern p : PATTERNS) {
                text = p.matcher(text).replaceAll("$1$2[removed]");
            }
            for (String[] s : SIMPLE) {
                text = text.replaceAll(s[0], s[1]);
            }
            return text;
        }
    }
}
