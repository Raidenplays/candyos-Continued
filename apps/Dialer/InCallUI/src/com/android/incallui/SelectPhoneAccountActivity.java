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
 * limitations under the License
 */

package com.android.incallui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Asks which SIM to call from, when the phone has more than one and no default is set.
 *
 * <p>CandyOS addition: 4.4 had no dual-SIM support, so there is no 4.4 screen for this. It
 * is a plain Holo dialog, as 4.4 used for its other one-question prompts.
 */
public class SelectPhoneAccountActivity extends Activity {

    private static final String EXTRA_CALL_ID = "call_id";

    private android.telecom.Call mCall;
    private boolean mChosen;

    static void start(Context context, int callId) {
        context.startActivity(new Intent(context, SelectPhoneAccountActivity.class)
                .putExtra(EXTRA_CALL_ID, callId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CallHandlerService service = CallHandlerService.getInstance();
        int callId = getIntent().getIntExtra(EXTRA_CALL_ID, -1);
        mCall = service != null ? service.getTelecomCall(callId) : null;
        if (mCall == null
                || mCall.getState() != android.telecom.Call.STATE_SELECT_PHONE_ACCOUNT) {
            finish();
            return;
        }

        final TelecomManager telecom = getSystemService(TelecomManager.class);
        Bundle extras = mCall.getDetails().getIntentExtras();
        List<PhoneAccountHandle> available = extras == null ? null
                : extras.<PhoneAccountHandle>getParcelableArrayList(
                        android.telecom.Call.AVAILABLE_PHONE_ACCOUNTS);
        if (available == null || available.isEmpty()) {
            available = telecom.getCallCapablePhoneAccounts();
        }
        final List<PhoneAccountHandle> handles = new ArrayList<PhoneAccountHandle>(available);
        CharSequence[] labels = new CharSequence[handles.size()];
        for (int i = 0; i < handles.size(); i++) {
            PhoneAccount account = telecom.getPhoneAccount(handles.get(i));
            labels[i] = account != null ? account.getLabel() : handles.get(i).getId();
        }

        new AlertDialog.Builder(this, AlertDialog.THEME_HOLO_DARK)
                .setTitle(R.string.select_phone_account_title)
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mChosen = true;
                        mCall.phoneAccountSelected(handles.get(which), false);
                    }
                })
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(DialogInterface dialog) {
                        if (!mChosen) {
                            mCall.disconnect();
                        }
                        finish();
                    }
                })
                .show();
    }
}
