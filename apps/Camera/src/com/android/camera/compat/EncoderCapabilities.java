/*
 * Copyright (C) 2026 The CandyOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.camera.compat;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaRecorder;
import android.util.Range;

import java.util.ArrayList;
import java.util.List;

/**
 * CandyOS: 4.4's hidden android.media.EncoderCapabilities, answered from the public
 * MediaCodecList. Camera2 uses it to check a video size against the encoder's limits and
 * to cap the bit rate of high-frame-rate recording.
 */
public final class EncoderCapabilities {
    private EncoderCapabilities() {}

    public static final class VideoEncoderCap {
        public final int mCodec;
        public final int mMinBitRate, mMaxBitRate;
        public final int mMinFrameRate, mMaxFrameRate;
        public final int mMinFrameWidth, mMaxFrameWidth;
        public final int mMinFrameHeight, mMaxFrameHeight;
        public final int mMaxHFRFrameWidth, mMaxHFRFrameHeight;
        public final int mMaxHFRMode;

        VideoEncoderCap(int codec, MediaCodecInfo.VideoCapabilities v) {
            mCodec = codec;
            Range<Integer> br = v.getBitrateRange();
            mMinBitRate = br.getLower();
            mMaxBitRate = br.getUpper();
            Range<Integer> fr = v.getSupportedFrameRates();
            mMinFrameRate = fr.getLower();
            mMaxFrameRate = fr.getUpper();
            Range<Integer> w = v.getSupportedWidths();
            Range<Integer> h = v.getSupportedHeights();
            mMinFrameWidth = w.getLower();
            mMaxFrameWidth = w.getUpper();
            mMinFrameHeight = h.getLower();
            mMaxFrameHeight = h.getUpper();
            mMaxHFRFrameWidth = mMaxFrameWidth;
            mMaxHFRFrameHeight = mMaxFrameHeight;
            mMaxHFRMode = mMaxFrameRate;
        }
    }

    public static List<VideoEncoderCap> getVideoEncoders() {
        List<VideoEncoderCap> caps = new ArrayList<VideoEncoderCap>();
        int[] codecs = {MediaRecorder.VideoEncoder.H263, MediaRecorder.VideoEncoder.H264,
                MediaRecorder.VideoEncoder.MPEG_4_SP, MediaRecorder.VideoEncoder.VP8,
                MediaRecorder.VideoEncoder.HEVC};
        String[] mimes = {"video/3gpp", "video/avc", "video/mp4v-es", "video/x-vnd.on2.vp8",
                "video/hevc"};
        MediaCodecInfo[] infos = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        for (int i = 0; i < codecs.length; i++) {
            for (MediaCodecInfo info : infos) {
                if (!info.isEncoder()) continue;
                MediaCodecInfo.CodecCapabilities cc;
                try {
                    cc = info.getCapabilitiesForType(mimes[i]);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (cc != null && cc.getVideoCapabilities() != null) {
                    caps.add(new VideoEncoderCap(codecs[i], cc.getVideoCapabilities()));
                    break;
                }
            }
        }
        return caps;
    }
}
