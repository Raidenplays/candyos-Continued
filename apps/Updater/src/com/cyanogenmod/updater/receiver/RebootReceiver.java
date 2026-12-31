/*
 * Copyright (C) 2026 The CandyOS Project
 *
 * Licensed under the GNU GPLv2 license, like the rest of CMUpdater.
 */
package com.cyanogenmod.updater.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.cyanogenmod.updater.utils.ABUpdateInstaller;

/** CandyOS: "Restart now" on the update-installed notification. */
public class RebootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (ABUpdateInstaller.ACTION_REBOOT.equals(intent.getAction())) {
            ABUpdateInstaller.reboot(context);
        }
    }
}
