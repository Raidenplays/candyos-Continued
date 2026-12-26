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

import com.android.services.telephony.common.AudioMode;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.telecom.CallAudioState;
import android.telecom.DisconnectCause;
import android.telecom.GatewayInfo;
import android.telecom.InCallService;
import android.util.SparseArray;

import com.android.services.telephony.common.Call;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The in-call UI's connection to the phone.
 *
 * <p>CandyOS: in 4.4 the phone service bound this service through the private
 * ICallHandlerService interface and sent the UI ready-made Call objects. That interface is
 * gone; the platform now binds an {@link InCallService} instead. This class keeps the 4.4
 * class name and does the same job: it turns each {@link android.telecom.Call} into the 4.4
 * {@link Call} model and hands it to {@link CallList}, {@link InCallPresenter} and
 * {@link AudioModeProvider} exactly as the 4.4 messages did, so the rest of the in-call UI
 * is unchanged. Commands go back through {@link CallCommandClient}.
 */
public class CallHandlerService extends InCallService {

    private static final String TAG = CallHandlerService.class.getSimpleName();

    private static CallHandlerService sInstance;

    private final Map<android.telecom.Call, Integer> mIds =
            new HashMap<android.telecom.Call, Integer>();
    private final SparseArray<android.telecom.Call> mCalls =
            new SparseArray<android.telecom.Call>();
    /** Calls the UI has been told about as incoming. */
    private final Set<Integer> mAnnounced = new HashSet<Integer>();
    /** Calls the user has been asked to pick a SIM for. */
    private final Set<Integer> mAskedForAccount = new HashSet<Integer>();
    /** Calls the UI has been told have ended. */
    private final Set<Integer> mEnded = new HashSet<Integer>();
    private int mNextId = 1;

    private AudioManager mAudioManager;
    private CallList mCallList;
    private InCallPresenter mInCallPresenter;
    private AudioModeProvider mAudioModeProvider;
    private boolean mServiceStarted = false;

    /** The service that is currently bound, or null between calls. */
    static CallHandlerService getInstance() {
        return sInstance;
    }

    private final android.telecom.Call.Callback mCallback = new android.telecom.Call.Callback() {
        @Override
        public void onStateChanged(android.telecom.Call call, int state) {
            update(call);
        }

        @Override
        public void onParentChanged(android.telecom.Call call, android.telecom.Call parent) {
            update(call);
        }

        @Override
        public void onChildrenChanged(android.telecom.Call call,
                List<android.telecom.Call> children) {
            update(call);
        }

        @Override
        public void onDetailsChanged(android.telecom.Call call,
                android.telecom.Call.Details details) {
            update(call);
        }

        @Override
        public void onConferenceableCallsChanged(android.telecom.Call call,
                List<android.telecom.Call> conferenceableCalls) {
            update(call);
        }

        @Override
        public void onCannedTextResponsesLoaded(android.telecom.Call call,
                List<String> cannedTextResponses) {
            Integer id = mIds.get(call);
            if (id != null && mAnnounced.contains(id) && mServiceStarted) {
                // CallList keeps them as an ArrayList.
                mCallList.onIncoming(toCall(call),
                        new ArrayList<String>(cannedTextResponses));
            }
        }

        @Override
        public void onPostDialWait(android.telecom.Call call, String remainingPostDialSequence) {
            Integer id = mIds.get(call);
            if (id != null && mServiceStarted) {
                mInCallPresenter.onPostDialCharWait(id, remainingPostDialSequence);
            }
        }
    };

    @Override
    public void onCreate() {
        Log.i(TAG, "onCreate");
        super.onCreate();
        sInstance = this;
        mAudioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "onDestroy");
        doStop();
        if (sInstance == this) {
            sInstance = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG, "onUnbind");
        doStop();
        return super.onUnbind(intent);
    }

    @Override
    public void onCallAdded(android.telecom.Call call) {
        Log.i(TAG, "onCallAdded: " + call);
        if (!mServiceStarted) {
            doStart();
        }
        int id = mNextId++;
        mIds.put(call, id);
        mCalls.put(id, call);
        call.registerCallback(mCallback);
        update(call);
    }

    @Override
    public void onCallRemoved(android.telecom.Call call) {
        Log.i(TAG, "onCallRemoved: " + call);
        Integer id = mIds.get(call);
        if (id == null) {
            return;
        }
        if (mServiceStarted && !mEnded.contains(id)) {
            Call ended = toCall(call);
            ended.setState(Call.State.DISCONNECTED);
            mEnded.add(id);
            mCallList.onDisconnect(ended);
        }
        call.unregisterCallback(mCallback);
        mIds.remove(call);
        mCalls.remove(id);
        mAnnounced.remove(id);
        mAskedForAccount.remove(id);
        mEnded.remove(id);
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState audioState) {
        if (!mServiceStarted) {
            return;
        }
        // The 4.4 AudioMode bits and the route constants have the same values.
        updateVBStatus(audioState.getRoute());
        mAudioModeProvider.onSupportedAudioModeChange(audioState.getSupportedRouteMask());
        mAudioModeProvider.onAudioModeChange(audioState.getRoute(), audioState.isMuted());
    }

    @Override
    public void onBringToForeground(boolean showDialpad) {
        Log.i(TAG, "onBringToForeground " + showDialpad);
        if (mInCallPresenter != null) {
            mInCallPresenter.bringToForeground(showDialpad);
        }
    }

    android.telecom.Call getTelecomCall(int callId) {
        return mCalls.get(callId);
    }

    List<android.telecom.Call> getTelecomCalls() {
        return getCalls();
    }

    private void update(android.telecom.Call changed) {
        Integer id = mIds.get(changed);
        if (id == null || !mServiceStarted) {
            return;
        }
        if (changed.getState() == android.telecom.Call.STATE_SELECT_PHONE_ACCOUNT) {
            if (mAskedForAccount.add(id)) {
                SelectPhoneAccountActivity.start(this, id);
            }
            return;
        }
        Call call = toCall(changed);
        if (call.getState() == Call.State.DISCONNECTED) {
            if (mEnded.add(id)) {
                mCallList.onDisconnect(call);
            }
        } else if ((call.getState() == Call.State.INCOMING
                || call.getState() == Call.State.CALL_WAITING) && mAnnounced.add(id)) {
            List<String> responses = changed.getCannedTextResponses();
            // CallList keeps them as an ArrayList.
            mCallList.onIncoming(call, responses != null
                    ? new ArrayList<String>(responses) : new ArrayList<String>());
        }
        // The state of one call can change how the others read, as with call waiting
        // or a conference, so send them all, as the 4.4 phone service did.
        List<Call> calls = new ArrayList<Call>();
        for (android.telecom.Call c : getCalls()) {
            Integer cid = mIds.get(c);
            if (cid == null || mEnded.contains(cid)
                    || c.getState() == android.telecom.Call.STATE_SELECT_PHONE_ACCOUNT) {
                continue;
            }
            calls.add(c == changed ? call : toCall(c));
        }
        if (!calls.isEmpty()) {
            mCallList.onUpdate(calls);
        }
    }

    private int idOf(android.telecom.Call call) {
        Integer id = mIds.get(call);
        return id != null ? id : Call.INVALID_CALL_ID;
    }

    /** Builds the 4.4 view of a call. */
    private Call toCall(android.telecom.Call telecomCall) {
        final android.telecom.Call.Details details = telecomCall.getDetails();
        final Call call = new Call(idOf(telecomCall));

        final Uri handle = details.getHandle();
        call.setNumber(handle != null ? handle.getSchemeSpecificPart() : "");
        call.setNumberPresentation(details.getHandlePresentation());
        final String cnap = details.getCallerDisplayName();
        call.setCnapName(cnap != null ? cnap : "");
        call.setCnapNamePresentation(details.getCallerDisplayNamePresentation());

        final boolean conferenced = telecomCall.getParent() != null;
        call.setState(toState(telecomCall, conferenced));
        call.setDisconnectCause(toDisconnectCause(details.getDisconnectCause()));
        call.setConnectTime(details.getConnectTimeMillis());
        for (android.telecom.Call child : telecomCall.getChildren()) {
            call.addChildId(idOf(child));
        }

        final GatewayInfo gateway = details.getGatewayInfo();
        if (gateway != null && !gateway.isEmpty()) {
            call.setGatewayNumber(gateway.getGatewayAddress().getSchemeSpecificPart());
            call.setGatewayPackage(gateway.getGatewayProviderPackageName());
        }

        call.setCapabilities(toCapabilities(telecomCall, details));
        return call;
    }

    private int toState(android.telecom.Call call, boolean conferenced) {
        switch (call.getState()) {
            case android.telecom.Call.STATE_NEW:
            case android.telecom.Call.STATE_CONNECTING:
            case android.telecom.Call.STATE_DIALING:
            case android.telecom.Call.STATE_PULLING_CALL:
            case android.telecom.Call.STATE_SELECT_PHONE_ACCOUNT:
                return Call.State.DIALING;
            case android.telecom.Call.STATE_RINGING:
            case 13: // STATE_SIMULATED_RINGING, Android 11
                return hasOtherLiveCall(call) ? Call.State.CALL_WAITING : Call.State.INCOMING;
            case android.telecom.Call.STATE_ACTIVE:
            case 12: // STATE_AUDIO_PROCESSING, Android 11
                return conferenced ? Call.State.CONFERENCED : Call.State.ACTIVE;
            case android.telecom.Call.STATE_HOLDING:
                return conferenced ? Call.State.CONFERENCED : Call.State.ONHOLD;
            case android.telecom.Call.STATE_DISCONNECTING:
                return Call.State.DISCONNECTING;
            case android.telecom.Call.STATE_DISCONNECTED:
                return Call.State.DISCONNECTED;
            default:
                return Call.State.INVALID;
        }
    }

    private boolean hasOtherLiveCall(android.telecom.Call call) {
        for (android.telecom.Call other : getCalls()) {
            if (other == call) {
                continue;
            }
            int state = other.getState();
            if (state == android.telecom.Call.STATE_ACTIVE
                    || state == android.telecom.Call.STATE_HOLDING
                    || state == android.telecom.Call.STATE_DIALING) {
                return true;
            }
        }
        return false;
    }

    private int toCapabilities(android.telecom.Call call, android.telecom.Call.Details details) {
        int caps = 0;
        if (details.can(android.telecom.Call.Details.CAPABILITY_HOLD)) {
            caps |= Call.Capabilities.HOLD;
        }
        if (details.can(android.telecom.Call.Details.CAPABILITY_SUPPORT_HOLD)) {
            caps |= Call.Capabilities.SUPPORT_HOLD;
        }
        if (details.can(android.telecom.Call.Details.CAPABILITY_MERGE_CONFERENCE)
                || !call.getConferenceableCalls().isEmpty()) {
            caps |= Call.Capabilities.MERGE_CALLS;
        }
        if (details.can(android.telecom.Call.Details.CAPABILITY_SWAP_CONFERENCE)
                || (call.getState() == android.telecom.Call.STATE_ACTIVE && findHeld(call) != null)) {
            caps |= Call.Capabilities.SWAP_CALLS;
        }
        if (canAddCall()) {
            caps |= Call.Capabilities.ADD_CALL;
        }
        if (details.can(android.telecom.Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) {
            caps |= Call.Capabilities.RESPOND_VIA_TEXT;
        }
        if (details.can(android.telecom.Call.Details.CAPABILITY_MUTE)) {
            caps |= Call.Capabilities.MUTE;
        }
        if (details.hasProperty(android.telecom.Call.Details.PROPERTY_GENERIC_CONFERENCE)) {
            caps |= Call.Capabilities.GENERIC_CONFERENCE;
        }
        return caps;
    }

    /** A held call other than this one, or null. */
    android.telecom.Call findHeld(android.telecom.Call besides) {
        for (android.telecom.Call other : getCalls()) {
            if (other != besides && other.getParent() == null
                    && other.getState() == android.telecom.Call.STATE_HOLDING) {
                return other;
            }
        }
        return null;
    }

    private static Call.DisconnectCause toDisconnectCause(DisconnectCause cause) {
        if (cause == null) {
            return Call.DisconnectCause.UNKNOWN;
        }
        switch (cause.getCode()) {
            case DisconnectCause.LOCAL:
            case DisconnectCause.CANCELED:
                return Call.DisconnectCause.LOCAL;
            case DisconnectCause.REMOTE:
            case DisconnectCause.ANSWERED_ELSEWHERE:
            case DisconnectCause.CALL_PULLED:
                return Call.DisconnectCause.NORMAL;
            case DisconnectCause.MISSED:
                return Call.DisconnectCause.INCOMING_MISSED;
            case DisconnectCause.REJECTED:
                return Call.DisconnectCause.INCOMING_REJECTED;
            case DisconnectCause.BUSY:
                return Call.DisconnectCause.BUSY;
            case DisconnectCause.RESTRICTED:
                return Call.DisconnectCause.CS_RESTRICTED;
            case DisconnectCause.ERROR:
                return Call.DisconnectCause.ERROR_UNSPECIFIED;
            default:
                return Call.DisconnectCause.UNKNOWN;
        }
    }

    private static final String VOLUME_BOOST = "volume_boost";

    /**
     * CM11: turn the in-call volume boost off whenever the audio route changes. The boost is
     * a vendor audio parameter; where the audio HAL doesn't know it, this does nothing.
     */
    private void updateVBStatus(int newMode) {
        if (!(newMode == AudioMode.EARPIECE || newMode == AudioMode.BLUETOOTH
                || newMode == AudioMode.WIRED_HEADSET || newMode == AudioMode.SPEAKER)) {
            return;
        }
        if (mAudioManager != null && newMode != mAudioModeProvider.getAudioMode()) {
            String boost = mAudioManager.getParameters(VOLUME_BOOST);
            if (boost != null && boost.contains("=on")) {
                mAudioManager.setParameters(VOLUME_BOOST + "=off");
            }
        }
    }

    private void doStart() {
        Log.i(TAG, "doStart");
        mCallList = CallList.getInstance();
        mAudioModeProvider = AudioModeProvider.getInstance();
        mInCallPresenter = InCallPresenter.getInstance();
        mInCallPresenter.setUp(getApplicationContext(), mCallList, mAudioModeProvider);
        CallRecorder.getInstance().setUp(getApplicationContext());
        mServiceStarted = true;
    }

    private void doStop() {
        Log.i(TAG, "doStop");
        if (!mServiceStarted) {
            return;
        }
        mServiceStarted = false;
        for (android.telecom.Call call : mIds.keySet()) {
            call.unregisterCallback(mCallback);
        }
        mIds.clear();
        mCalls.clear();
        mAnnounced.clear();
        mAskedForAccount.clear();
        mEnded.clear();
        mCallList.clearOnDisconnect();
        mCallList = null;
        mInCallPresenter.tearDown();
        mInCallPresenter = null;
        mAudioModeProvider = null;
    }
}
