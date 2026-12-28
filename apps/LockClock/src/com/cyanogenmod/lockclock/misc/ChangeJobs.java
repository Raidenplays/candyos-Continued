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

package com.cyanogenmod.lockclock.misc;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.CalendarContract;
import android.util.Log;

import com.cyanogenmod.lockclock.ClockWidgetService;
import com.cyanogenmod.lockclock.weather.WeatherUpdateService;

/**
 * CandyOS: since Android 8 apps no longer get CONNECTIVITY_CHANGE or the calendar's
 * PROVIDER_CHANGED in their manifest, which is how 4.4's cLock heard that the network came
 * back (to fetch the weather it missed) or that an event changed (to redraw its calendar).
 * JobScheduler gives the same two signals:
 * <ul>
 *   <li>{@link #JOB_NETWORK}: when an update found no network, run it again once there is.</li>
 *   <li>{@link #JOB_CALENDAR}: whenever the calendar provider changes, refresh the widget's
 *       calendar panel (as PROVIDER_CHANGED did), then wait for the next change.</li>
 * </ul>
 */
public class ChangeJobs extends JobService {
    private static final String TAG = "ChangeJobs";

    public static final int JOB_NETWORK = 1;
    public static final int JOB_CALENDAR = 2;

    /** A weather update had no network: retry it when there is one. */
    public static void scheduleWeatherWhenOnline(Context context) {
        JobInfo job = new JobInfo.Builder(JOB_NETWORK, new ComponentName(context, ChangeJobs.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .build();
        context.getSystemService(JobScheduler.class).schedule(job);
    }

    /** Watch the calendar for as long as a widget shows it. */
    public static void watchCalendar(Context context) {
        JobInfo job = new JobInfo.Builder(JOB_CALENDAR, new ComponentName(context, ChangeJobs.class))
                .addTriggerContentUri(new JobInfo.TriggerContentUri(
                        CalendarContract.CONTENT_URI,
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(2000)
                .setTriggerContentMaxDelay(10000)
                .build();
        context.getSystemService(JobScheduler.class).schedule(job);
    }

    public static void cancelAll(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        js.cancel(JOB_NETWORK);
        js.cancel(JOB_CALENDAR);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        switch (params.getJobId()) {
            case JOB_NETWORK:
                Log.d(TAG, "Network is back: updating the weather");
                startService(new Intent(this, WeatherUpdateService.class));
                break;
            case JOB_CALENDAR:
                Log.d(TAG, "Calendar changed: refreshing the widget");
                startService(new Intent(this, ClockWidgetService.class)
                        .setAction(ClockWidgetService.ACTION_REFRESH_CALENDAR));
                // content-URI jobs fire once: watch for the next change
                watchCalendar(this);
                break;
        }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
