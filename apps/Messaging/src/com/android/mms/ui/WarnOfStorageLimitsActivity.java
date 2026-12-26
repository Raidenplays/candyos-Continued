package com.android.mms.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;

import com.android.mms.R;

/**
 * This is the UI for telling the user about the storage limit setting.
 *
 * CandyOS: 4.4 drew this with the framework's internal AlertController inside the activity's
 * own window. That class is hidden from apps now, so the same Holo alert is shown as a public
 * AlertDialog over a translucent activity. Text, buttons and behaviour are 4.4's.
 */
public class WarnOfStorageLimitsActivity extends Activity implements
        DialogInterface.OnClickListener, DialogInterface.OnDismissListener {

    private static final int POSITIVE_BUTTON = AlertDialog.BUTTON_POSITIVE;

    private AlertDialog mDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mDialog = new AlertDialog.Builder(this, AlertDialog.THEME_HOLO_LIGHT)
                .setMessage(R.string.storage_limits_message)
                .setPositiveButton(R.string.storage_limits_setting, this)
                .setNegativeButton(R.string.storage_limits_setting_dismiss, this)
                .create();
        mDialog.setOnDismissListener(this);
        mDialog.show();
    }

    /**
     * {@inheritDoc}
     */
    public void onClick(DialogInterface dialog, int which) {

        if (which == POSITIVE_BUTTON) {
            Intent intent = new Intent(this,
                    MessagingPreferenceActivity.class);
            startActivity(intent);
        }
        dialog.dismiss();

        // No matter what, finish the activity
        finish();
    }

    public void onDismiss(DialogInterface dialog) {
        if (!isFinishing()) {
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        if (mDialog != null && mDialog.isShowing()) {
            mDialog.setOnDismissListener(null);
            mDialog.dismiss();
        }
        super.onDestroy();
    }
}
