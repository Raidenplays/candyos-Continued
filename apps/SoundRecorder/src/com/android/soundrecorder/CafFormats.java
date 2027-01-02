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
package com.android.soundrecorder;

import android.media.MediaRecorder;

/**
 * CandyOS: CM11's recorder used formats from Qualcomm's (CAF) framework additions:
 * QCP files with QCELP or EVRC voice, and WAV files with raw PCM. Stock Android has none of
 * them. These stand-in values keep CM11's menus and messages working, and {@link #map}
 * turns a choice into the closest format stock MediaRecorder writes.
 */
final class CafFormats {
    // values outside MediaRecorder's own constants
    static final int OUTPUT_QCP = 100;
    static final int OUTPUT_WAVE = 101;
    static final int ENCODER_QCELP = 102;
    static final int ENCODER_EVRC = 103;
    static final int ENCODER_LPCM = 104;

    private CafFormats() {}

    /** {outputFormat, encoder} that MediaRecorder accepts, and the file extension. */
    static final class Choice {
        final int outputFormat;
        final int encoder;
        final String extension;

        Choice(int outputFormat, int encoder, String extension) {
            this.outputFormat = outputFormat;
            this.encoder = encoder;
            this.extension = extension;
        }
    }

    static Choice map(int outputFormat, int encoder, String extension) {
        if (outputFormat == OUTPUT_QCP || encoder == ENCODER_QCELP || encoder == ENCODER_EVRC) {
            // narrowband voice: AMR is stock Android's equivalent
            return new Choice(MediaRecorder.OutputFormat.AMR_NB,
                    MediaRecorder.AudioEncoder.AMR_NB, ".amr");
        }
        if (outputFormat == OUTPUT_WAVE || encoder == ENCODER_LPCM) {
            // lossless WAV isn't available: high quality AAC instead
            return new Choice(MediaRecorder.OutputFormat.MPEG_4,
                    MediaRecorder.AudioEncoder.AAC, ".m4a");
        }
        return new Choice(outputFormat, encoder, extension);
    }
}
