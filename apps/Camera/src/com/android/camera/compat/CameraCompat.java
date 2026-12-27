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

package com.android.camera.compat;

import android.hardware.Camera;
import android.hardware.Camera.Parameters;
import android.hardware.Camera.Size;
import android.media.CamcorderProfile;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * CandyOS: the CyanogenMod 11 framework additions Camera2 was built against.
 *
 * <p>CM11 added Qualcomm camera extras to {@link Parameters} (ISO, denoise, sharpness, ...).
 * Each was a named camera parameter; these helpers read and set the same names through
 * the public string API, exactly as CM11's framework did (android_frameworks_base cm-11.0,
 * Camera.java). A camera that reports a parameter gets the feature; one that doesn't
 * returns null, which Camera2 already treats as "not supported".
 *
 * <p>CM11's histogram, metadata and longshot calls went to CM's native camera service and
 * have no public equivalent; they report "unsupported" here.
 */
public final class CameraCompat {

    private CameraCompat() {}

    private static final String SUPPORTED_VALUES_SUFFIX = "-values";
    private static final String TRUE = "true";

    // CM11 Camera.Parameters keys
    private static final String KEY_ISO_MODE = "iso";
    private static final String KEY_POWER_MODE_SUPPORTED = "power-mode-supported";
    private static final String KEY_QC_HFR_SIZE = "hfr-size";
    private static final String KEY_QC_HISTOGRAM = "histogram";
    private static final String KEY_QC_SKIN_TONE_ENHANCEMENT = "skinToneEnhancement";
    private static final String KEY_QC_AUTO_EXPOSURE = "auto-exposure";
    private static final String KEY_QC_SHARPNESS = "sharpness";
    private static final String KEY_QC_MAX_SHARPNESS = "max-sharpness";
    private static final String KEY_QC_CONTRAST = "contrast";
    private static final String KEY_QC_MAX_CONTRAST = "max-contrast";
    private static final String KEY_QC_SATURATION = "saturation";
    private static final String KEY_QC_MAX_SATURATION = "max-saturation";
    private static final String KEY_QC_DENOISE = "denoise";
    private static final String KEY_QC_SELECTABLE_ZONE_AF = "selectable-zone-af";
    private static final String KEY_QC_FACE_DETECTION = "face-detection";
    private static final String KEY_QC_REDEYE_REDUCTION = "redeye-reduction";
    private static final String KEY_QC_ZSL = "zsl";
    private static final String KEY_QC_CAMERA_MODE = "camera-mode";
    private static final String KEY_QC_VIDEO_HIGH_FRAME_RATE = "video-hfr";
    private static final String KEY_QC_VIDEO_HDR = "video-hdr";

    /** CM11 Camera.CameraInfo: the camera is in ZSL / non-ZSL snapshot mode. */
    public static final int CAMERA_SUPPORT_MODE_ZSL = 2;
    public static final int CAMERA_SUPPORT_MODE_NONZSL = 3;

    // ---- Camera.Parameters ----

    public static void setISOValue(Parameters p, String iso) { p.set(KEY_ISO_MODE, iso); }
    public static List<String> getSupportedIsoValues(Parameters p) { return values(p, KEY_ISO_MODE); }

    public static void setDenoise(Parameters p, String v) { p.set(KEY_QC_DENOISE, v); }
    public static List<String> getSupportedDenoiseModes(Parameters p) { return values(p, KEY_QC_DENOISE); }

    public static void setAutoExposure(Parameters p, String v) { p.set(KEY_QC_AUTO_EXPOSURE, v); }
    public static String getAutoExposure(Parameters p) { return p.get(KEY_QC_AUTO_EXPOSURE); }
    public static List<String> getSupportedAutoexposure(Parameters p) {
        return values(p, KEY_QC_AUTO_EXPOSURE);
    }

    public static void setRedeyeReductionMode(Parameters p, String v) {
        p.set(KEY_QC_REDEYE_REDUCTION, v);
    }
    public static List<String> getSupportedRedeyeReductionModes(Parameters p) {
        return values(p, KEY_QC_REDEYE_REDUCTION);
    }

    public static void setSelectableZoneAf(Parameters p, String v) {
        p.set(KEY_QC_SELECTABLE_ZONE_AF, v);
    }
    public static List<String> getSupportedSelectableZoneAf(Parameters p) {
        return values(p, KEY_QC_SELECTABLE_ZONE_AF);
    }

    public static List<String> getSupportedHistogramModes(Parameters p) {
        return values(p, KEY_QC_HISTOGRAM);
    }

    public static List<String> getSupportedSkinToneEnhancementModes(Parameters p) {
        return values(p, KEY_QC_SKIN_TONE_ENHANCEMENT);
    }

    public static void setFaceDetectionMode(Parameters p, String v) {
        p.set(KEY_QC_FACE_DETECTION, v);
    }
    public static List<String> getSupportedFaceDetectionModes(Parameters p) {
        return values(p, KEY_QC_FACE_DETECTION);
    }

    public static void setContrast(Parameters p, int contrast) {
        checkRange("Contrast", contrast, getMaxContrast(p));
        p.set(KEY_QC_CONTRAST, String.valueOf(contrast));
    }
    public static int getMaxContrast(Parameters p) { return getInt(p, KEY_QC_MAX_CONTRAST); }

    public static void setSaturation(Parameters p, int saturation) {
        checkRange("Saturation", saturation, getMaxSaturation(p));
        p.set(KEY_QC_SATURATION, String.valueOf(saturation));
    }
    public static int getMaxSaturation(Parameters p) { return getInt(p, KEY_QC_MAX_SATURATION); }

    public static void setSharpness(Parameters p, int sharpness) {
        checkRange("Sharpness", sharpness, getMaxSharpness(p));
        p.set(KEY_QC_SHARPNESS, String.valueOf(sharpness));
    }
    public static int getMaxSharpness(Parameters p) { return getInt(p, KEY_QC_MAX_SHARPNESS); }

    public static List<String> getSupportedVideoHighFrameRateModes(Parameters p) {
        return values(p, KEY_QC_VIDEO_HIGH_FRAME_RATE);
    }
    public static String getVideoHighFrameRate(Parameters p) {
        return p.get(KEY_QC_VIDEO_HIGH_FRAME_RATE);
    }
    public static void setVideoHighFrameRate(Parameters p, String hfr) {
        p.set(KEY_QC_VIDEO_HIGH_FRAME_RATE, hfr);
    }

    /** Sizes as "WxH,WxH"; null when the camera reports none. */
    public static List<Size> getSupportedHfrSizes(Parameters p) {
        List<String> sizes = values(p, KEY_QC_HFR_SIZE);
        if (sizes == null) return null;
        List<Size> result = new ArrayList<Size>();
        for (String s : sizes) {
            int x = s.indexOf('x');
            if (x <= 0) continue;
            try {
                result.add(newSize(Integer.parseInt(s.substring(0, x).trim()),
                        Integer.parseInt(s.substring(x + 1).trim())));
            } catch (NumberFormatException e) {
                // skip malformed entries
            }
        }
        return result;
    }

    public static List<String> getSupportedVideoHDRModes(Parameters p) {
        return values(p, KEY_QC_VIDEO_HDR);
    }
    public static String getVideoHDRMode(Parameters p) { return p.get(KEY_QC_VIDEO_HDR); }
    public static void setVideoHDRMode(Parameters p, String v) { p.set(KEY_QC_VIDEO_HDR, v); }

    public static void setZSLMode(Parameters p, String zsl) { p.set(KEY_QC_ZSL, zsl); }
    public static void setCameraMode(Parameters p, int mode) { p.set(KEY_QC_CAMERA_MODE, mode); }

    public static boolean isPowerModeSupported(Parameters p) {
        return TRUE.equals(p.get(KEY_POWER_MODE_SUPPORTED));
    }

    // ---- Camera (CM's native extras: not available) ----

    /** CM11 Camera.CameraDataCallback (histogram data). */
    public interface CameraDataCallback {
        void onCameraData(int[] data, Camera camera);
    }

    /** CM11 Camera.CameraMetaDataCallback. */
    public interface CameraMetaDataCallback {
        void onCameraMetaData(byte[] data, Camera camera);
    }

    public static void setHistogramMode(Camera camera, CameraDataCallback cb) {}
    public static void sendHistogramData(Camera camera) {}
    public static void setMetadataCb(Camera camera, CameraMetaDataCallback cb) {}
    public static void setLongshot(Camera camera, boolean enable) {}

    // ---- CamcorderProfile qualities ----
    //
    // CM11 numbered its extra qualities 8-13; Android later gave several of those numbers
    // to other qualities (8 is 2160p now). Camera2 uses these instead: the platform's
    // value where the quality still exists, otherwise an id no profile has.

    public static final int QUALITY_FWVGA = 100008;
    public static final int QUALITY_WVGA = 100009;
    public static final int QUALITY_VGA = 9;      // CamcorderProfile.QUALITY_VGA
    public static final int QUALITY_WQVGA = 100011;
    public static final int QUALITY_4kUHD = 8;    // CamcorderProfile.QUALITY_2160P
    public static final int QUALITY_4kDCI = 10;   // CamcorderProfile.QUALITY_4KDCI

    /** CamcorderProfile.hasProfile() that answers false for qualities the platform lacks. */
    public static boolean hasProfile(int cameraId, int quality) {
        if (quality >= 100000) return false;
        try {
            return CamcorderProfile.hasProfile(cameraId, quality);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** CamcorderProfile.hasProfile(quality), for the first back camera. */
    public static boolean hasProfile(int quality) {
        if (quality >= 100000) return false;
        try {
            return CamcorderProfile.hasProfile(quality);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** MediaMetadataRetriever.release(), which declares IOException since Android 13. */
    public static void release(android.media.MediaMetadataRetriever retriever) {
        try {
            retriever.release();
        } catch (java.io.IOException e) {
            // nothing to recover
        }
    }

    // ---- helpers ----

    private static List<String> values(Parameters p, String key) {
        return split(p.get(key + SUPPORTED_VALUES_SUFFIX));
    }

    private static List<String> split(String str) {
        if (str == null) return null;
        TextUtils.StringSplitter splitter = new TextUtils.SimpleStringSplitter(',');
        splitter.setString(str);
        ArrayList<String> substrings = new ArrayList<String>();
        for (String s : splitter) substrings.add(s);
        return substrings;
    }

    private static int getInt(Parameters p, String key) {
        try {
            return Integer.parseInt(p.get(key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void checkRange(String what, int value, int max) {
        if (value < 0 || value > max) {
            throw new IllegalArgumentException("Invalid " + what + " " + value);
        }
    }

    private static Size newSize(int w, int h) {
        // Camera.Size is an inner (non-static) class: build it through a throwaway outer.
        try {
            java.lang.reflect.Constructor<Size> c =
                    Size.class.getDeclaredConstructor(Camera.class, int.class, int.class);
            c.setAccessible(true);
            return c.newInstance(null, w, h);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
