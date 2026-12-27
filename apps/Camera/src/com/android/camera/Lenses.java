/*
 * Copyright (C) 2026 The CandyOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.camera;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Camera.CameraInfo;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.util.SizeF;
import android.view.View;
import android.widget.TextView;

import com.android.camera2.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * CandyOS: phones with several rear cameras (main, ultra-wide, telephoto).
 *
 * <p>4.4 knew one back and one front camera. Here the back cameras are the "lenses":
 * the front/back switch goes between the current lens and the front camera, and a lens
 * button above the shutter steps through the back lenses, widest first, labelled by
 * zoom ("0.6x", "1x", "5x") from each lens's field of view relative to the main one, or
 * "Macro" for a lens that focuses much closer than the main one; all of it from what the
 * camera driver reports (focal length, sensor size, closest focus).
 * Left out: depth-only and monochrome cameras, second ids for a lens already listed (the
 * same field of view, such as the FP4's camera 3, which LineageOS's own camera ignores
 * too), and any id in config_ignoredCameraIds.
 */
public final class Lenses {

    private static final String PREFS = "candyos_lenses";
    /** 5 cm: macro cameras focus at least this close. */
    private static final float MACRO_MIN_DIOPTERS = 20f;
    /** ...and at least this many times closer than the main lens. */
    private static final float MACRO_VS_MAIN = 1.5f;
    private static final String KEY_LAST_BACK = "last_back_lens";

    private static Lenses sInstance;

    private final List<Integer> mBack = new ArrayList<Integer>();
    private final List<String> mLabels = new ArrayList<String>();
    private final List<Float> mZooms = new ArrayList<Float>();
    private final List<Integer> mMacros = new ArrayList<Integer>();
    private static float sCurrentZoom = 1f;
    private int mFront = -1;
    private final SharedPreferences mPrefs;

    public static synchronized Lenses get(Context context) {
        if (sInstance == null) sInstance = new Lenses(context.getApplicationContext());
        return sInstance;
    }

    private Lenses(Context context) {
        mPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<Integer> ignored = new ArrayList<Integer>();
        for (int id : context.getResources().getIntArray(R.array.config_ignoredCameraIds)) {
            ignored.add(id);
        }
        CameraInfo[] infos = CameraHolder.instance().getCameraInfo();
        final float[] fov = new float[infos.length];
        final float[] minFocus = new float[infos.length];
        CameraManager manager = context.getSystemService(CameraManager.class);
        for (int id = 0; id < infos.length; id++) {
            if (ignored.contains(id)) continue;
            if (infos[id].facing == CameraInfo.CAMERA_FACING_FRONT) {
                if (mFront < 0) mFront = id;
            } else {
                if (!isPhotoCamera(manager, id)) continue;
                fov[id] = fieldOfView(manager, id);
                minFocus[id] = minimumFocusDiopters(manager, id);
                if (duplicatesLens(fov, minFocus, id)) continue;
                mBack.add(id);
            }
        }
        // The main lens is the first back camera, as 4.4 used it.
        final int main = mBack.isEmpty() ? -1 : mBack.get(0);
        final float mainFov = main < 0 ? 0f : fov[main];
        // Macro: focuses much closer than the main lens (macro cameras reach a few cm,
        // 20+ diopters; main cameras around 10 cm). Reported by the camera driver.
        for (int id : mBack) {
            if (id != main && minFocus[id] >= MACRO_MIN_DIOPTERS
                    && minFocus[id] >= MACRO_VS_MAIN * Math.max(minFocus[main], 1f)) {
                mMacros.add(id);
            }
        }
        Collections.sort(mBack, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                boolean ma = mMacros.contains(a), mb = mMacros.contains(b);
                if (ma != mb) return ma ? 1 : -1; // macro last
                return Float.compare(fov[b], fov[a]); // widest first
            }
        });
        for (int id : mBack) {
            float zoom = fov[id] > 0f && mainFov > 0f ? mainFov / fov[id] : 1f;
            mZooms.add(zoom);
            mLabels.add(mMacros.contains(id)
                    ? context.getString(R.string.lens_macro) : label(zoom));
        }
    }

    /** False for depth-only and monochrome cameras, which can't take ordinary photos. */
    private static boolean isPhotoCamera(CameraManager manager, int id) {
        try {
            CameraCharacteristics c = manager.getCameraCharacteristics(Integer.toString(id));
            int[] caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            if (caps == null) return true;
            boolean color = false;
            for (int cap : caps) {
                if (cap == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) {
                    color = true;
                }
                if (cap == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME) {
                    return false;
                }
            }
            return color;
        } catch (CameraAccessException | IllegalArgumentException | SecurityException e) {
            return true;
        }
    }

    /**
     * A back camera that is a second id for a lens already listed: the same field of view
     * and the same closest focus (so a macro beside the main lens is kept).
     */
    private boolean duplicatesLens(float[] fov, float[] minFocus, int id) {
        if (fov[id] <= 0f) return false;
        for (int other : mBack) {
            if (fov[other] > 0f && Math.abs(fov[other] - fov[id]) / fov[other] < 0.02f
                    && Math.abs(minFocus[other] - minFocus[id]) < 1f) {
                return true;
            }
        }
        return false;
    }

    /** Closest focus in diopters (1 / metres), 0 for fixed focus or unknown. */
    private static float minimumFocusDiopters(CameraManager manager, int id) {
        try {
            Float d = manager.getCameraCharacteristics(Integer.toString(id))
                    .get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
            return d == null ? 0f : d;
        } catch (CameraAccessException | IllegalArgumentException | SecurityException e) {
            return 0f;
        }
    }

    /** Horizontal field of view (radians) of a camera, or 0 if unknown. */
    private static float fieldOfView(CameraManager manager, int id) {
        try {
            CameraCharacteristics c = manager.getCameraCharacteristics(Integer.toString(id));
            float[] focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            SizeF sensor = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            if (focal == null || focal.length == 0 || sensor == null) return 0f;
            return (float) (2 * Math.atan(sensor.getWidth() / (2 * focal[0])));
        } catch (CameraAccessException | IllegalArgumentException | SecurityException e) {
            return 0f;
        }
    }

    private static String label(float zoom) {
        float rounded = Math.round(zoom * 10f) / 10f;
        if (Math.abs(rounded - Math.round(rounded)) < 0.05f) {
            return String.format(Locale.ROOT, "%dx", Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1fx", rounded);
    }

    public boolean isBack(int id) { return mBack.contains(id); }
    public int frontId() { return mFront; }
    public boolean hasSeveralLenses() { return mBack.size() > 1; }

    /** The back lens to return to from the front camera: the last one used. */
    public int lastBackLens() {
        int last = mPrefs.getInt(KEY_LAST_BACK, -1);
        if (mBack.contains(last)) return last;
        return mBack.isEmpty() ? 0 : mainLens();
    }

    /** The 1x lens (4.4's back camera). */
    public int mainLens() {
        for (int i = 0; i < mBack.size(); i++) {
            if ("1x".equals(mLabels.get(i))) return mBack.get(i);
        }
        return mBack.get(0);
    }

    /** Remembers the lens in use, so switching back from the front camera returns to it. */
    public void onCameraOpened(int id) {
        int i = mBack.indexOf(id);
        sCurrentZoom = i < 0 || mMacros.contains(id) ? 1f : mZooms.get(i);
        if (i >= 0) mPrefs.edit().putInt(KEY_LAST_BACK, id).apply();
    }

    /**
     * Optical zoom of the open lens relative to the main lens (1 for the front camera and
     * macro). The pinch-zoom readout multiplies the lens's digital zoom by it, so a 10x
     * periscope zooming digitally reads 10x up to its total (100x on such phones).
     */
    public static float currentZoom() {
        return sCurrentZoom;
    }

    public int nextLens(int id) {
        int i = mBack.indexOf(id);
        return mBack.get((i + 1) % mBack.size());
    }

    public String labelFor(int id) {
        int i = mBack.indexOf(id);
        return i < 0 ? "" : mLabels.get(i);
    }

    /** Callback for a lens tap: a camera switch to the given id. */
    public interface Listener {
        void onCameraPickerClicked(int cameraId);
    }

    /** Shows the lens button for the open camera, or hides it. */
    public void bind(View root, final int cameraId, final Listener listener) {
        if (root == null) return;
        final TextView button = (TextView) root.findViewById(R.id.lens_switcher);
        if (button == null) return;
        onCameraOpened(cameraId);
        if (!hasSeveralLenses() || !isBack(cameraId)) {
            button.setVisibility(View.GONE);
            return;
        }
        button.setText(labelFor(cameraId));
        button.setContentDescription(root.getContext().getString(
                R.string.accessibility_lens_switcher, labelFor(cameraId)));
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onCameraPickerClicked(nextLens(cameraId));
            }
        });
    }
}
