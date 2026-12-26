/*
 * Copyright (C) 2013 The Android Open Source Project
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

import android.content.ComponentName;
import android.content.Intent;
import android.telecom.VideoProfile;

import com.android.services.telephony.common.AudioMode;
import com.android.services.telephony.common.Call;

import java.util.List;

/**
 * Sends the in-call UI's commands to the phone.
 *
 * <p>CandyOS: in 4.4 these went to the phone service over the private ICallCommandService
 * interface. They now go to the {@link android.telecom.Call} objects and the
 * {@link android.telecom.InCallService} that {@link CallHandlerService} holds. The methods
 * and their arguments are the 4.4 ones.
 */
public class CallCommandClient {

    private static final String DIALER_ACTIVITY = "com.android.dialer.DialtactsActivity";
    /** The extra the 4.4 phone service set when opening the dialer to add a call. */
    private static final String ADD_CALL_MODE_KEY = "add_call_mode";

    private static CallCommandClient sInstance;

    public static synchronized CallCommandClient getInstance() {
        if (sInstance == null) {
            sInstance = new CallCommandClient();
        }
        return sInstance;
    }

    private CallCommandClient() {
    }

    private static CallHandlerService service() {
        CallHandlerService service = CallHandlerService.getInstance();
        if (service == null) {
            Log.e(CallCommandClient.class, "No call service");
        }
        return service;
    }

    private static android.telecom.Call telecomCall(int callId) {
        CallHandlerService service = service();
        android.telecom.Call call = service != null ? service.getTelecomCall(callId) : null;
        if (call == null) {
            Log.e(CallCommandClient.class, "No call with id " + callId);
        }
        return call;
    }

    /** The call that has the foreground: active, else dialing, else ringing. */
    private static android.telecom.Call foregroundCall() {
        CallHandlerService service = service();
        if (service == null) {
            return null;
        }
        android.telecom.Call best = null;
        for (android.telecom.Call call : service.getTelecomCalls()) {
            if (call.getParent() != null) {
                continue;
            }
            int state = call.getState();
            if (state == android.telecom.Call.STATE_ACTIVE) {
                return call;
            }
            if (best == null && (state == android.telecom.Call.STATE_DIALING
                    || state == android.telecom.Call.STATE_CONNECTING)) {
                best = call;
            }
        }
        return best;
    }

    public void answerCall(int callId) {
        Log.i(this, "answerCall: " + callId);
        android.telecom.Call call = telecomCall(callId);
        if (call != null) {
            call.answer(VideoProfile.STATE_AUDIO_ONLY);
        }
    }

    public void rejectCall(Call call, boolean rejectWithMessage, String message) {
        Log.i(this, "rejectCall: " + call.getCallId() +
                ", with rejectMessage? " + rejectWithMessage);
        android.telecom.Call telecom = telecomCall(call.getCallId());
        if (telecom != null) {
            telecom.reject(rejectWithMessage, message);
        }
    }

    public void disconnectCall(int callId) {
        Log.i(this, "disconnect Call: " + callId);
        android.telecom.Call call = telecomCall(callId);
        if (call != null) {
            call.disconnect();
        }
    }

    public void separateCall(int callId) {
        Log.i(this, "separate Call: " + callId);
        android.telecom.Call call = telecomCall(callId);
        if (call != null) {
            call.splitFromConference();
        }
    }

    public void mute(boolean onOff) {
        Log.i(this, "mute: " + onOff);
        CallHandlerService service = service();
        if (service != null) {
            service.setMuted(onOff);
        }
    }

    public void hold(int callId, boolean onOff) {
        Log.i(this, "hold call(" + onOff + "): " + callId);
        android.telecom.Call call = telecomCall(callId);
        if (call == null) {
            return;
        }
        if (onOff) {
            call.hold();
        } else {
            call.unhold();
        }
    }

    public void merge() {
        Log.i(this, "merge calls");
        android.telecom.Call call = foregroundCall();
        if (call == null) {
            return;
        }
        if (call.getDetails().can(android.telecom.Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
            call.mergeConference();
        } else {
            List<android.telecom.Call> others = call.getConferenceableCalls();
            if (!others.isEmpty()) {
                call.conference(others.get(0));
            }
        }
    }

    public void swap() {
        Log.i(this, "swap active/hold calls");
        android.telecom.Call call = foregroundCall();
        if (call == null) {
            return;
        }
        if (call.getDetails().can(android.telecom.Call.Details.CAPABILITY_SWAP_CONFERENCE)) {
            call.swapConference();
            return;
        }
        android.telecom.Call held = service().findHeld(call);
        if (held != null) {
            // Taking a call off hold puts the active one on hold.
            held.unhold();
        }
    }

    public void addCall() {
        Log.i(this, "add a new call");
        CallHandlerService service = service();
        if (service == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_DIAL)
                .setComponent(new ComponentName(service.getPackageName(), DIALER_ACTIVITY))
                .putExtra(ADD_CALL_MODE_KEY, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        service.startActivity(intent);
    }

    public void setAudioMode(int mode) {
        Log.i(this, "Set Audio Mode: " + AudioMode.toString(mode));
        CallHandlerService service = service();
        if (service != null) {
            // The 4.4 AudioMode bits and the route constants have the same values.
            service.setAudioRoute(mode);
        }
    }

    public void playDtmfTone(char digit, boolean timedShortTone) {
        Log.v(this, "Sending dtmf tone " + digit);
        android.telecom.Call call = foregroundCall();
        if (call != null) {
            call.playDtmfTone(digit);
            if (timedShortTone) {
                call.stopDtmfTone();
            }
        }
    }

    public void stopDtmfTone() {
        Log.v(this, "Stop dtmf tone ");
        android.telecom.Call call = foregroundCall();
        if (call != null) {
            call.stopDtmfTone();
        }
    }

    public void postDialWaitContinue(int callId) {
        Log.v(this, "postDialWaitContinue()");
        android.telecom.Call call = telecomCall(callId);
        if (call != null) {
            call.postDialContinue(true);
        }
    }

    public void postDialCancel(int callId) {
        Log.v(this, "postDialCancel()");
        android.telecom.Call call = telecomCall(callId);
        if (call != null) {
            call.postDialContinue(false);
        }
    }

    /**
     * In 4.4 this disabled the navigation bar while the incoming-call ring was showing. Apps
     * can no longer do that; the platform's own call handling covers accidental touches.
     */
    public void setSystemBarNavigationEnabled(boolean enable) {
        Log.v(this, "setSystemBarNavigationEnabled() enabled = " + enable);
    }
}
