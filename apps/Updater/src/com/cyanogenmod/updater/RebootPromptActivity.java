package com.cyanogenmod.updater;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;

import com.cyanogenmod.updater.utils.ABUpdateInstaller;

/**
 * CandyOS: the "Update installed" popup. Opens by itself the moment an update finishes
 * installing (and from the notification): restart now, or later (the notification stays).
 */
public class RebootPromptActivity extends Activity {
    private AlertDialog mDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mDialog = new AlertDialog.Builder(this, android.R.style.Theme_Holo_Dialog_Alert)
                .setIcon(android.R.drawable.stat_sys_download_done)
                .setTitle(R.string.ab_installed_title)
                .setMessage(R.string.ab_installed_text)
                .setPositiveButton(R.string.ab_reboot_now,
                        (d, w) -> ABUpdateInstaller.reboot(this))
                .setNegativeButton(R.string.ab_reboot_later, (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .create();
        mDialog.show();
    }

    @Override
    protected void onDestroy() {
        if (mDialog != null) mDialog.dismiss();
        super.onDestroy();
    }
}
