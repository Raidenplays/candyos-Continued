/*
 * Copyright (C) 2013 The CyanogenMod Project
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * version 3 as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston,
 * MA  02110-1301, USA.
 */

package net.cactii.flash2;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * CandyOS: CM11 drove the flash through the old Camera API, kernel sysfs files or CM's own
 * torch service (ITorchService), none of which Android 17 has (or lets apps touch). This
 * keeps the class's interface and uses Android's flashlight API instead:
 * CameraManager.setTorchMode, and for the bright "death ray" mode the torch strength levels
 * (Android 13+) where the flash has them. It also follows the torch when something else
 * (the quick settings tile, the camera) turns it off.
 */
public class FlashDevice {
    private static final String MSG_TAG = "TorchDevice";

    public static final int OFF       = 0;
    public static final int ON        = 1;
    public static final int HIGH      = 128;
    public static final int DEATH_RAY = 3;

    private static FlashDevice sInstance;

    private final CameraManager mCameraManager;
    private final String mCameraId;
    private final int mMaxStrength;
    private final int mDefaultStrength;
    private int mFlashMode = OFF;

    public static class InitializationException extends RuntimeException {
        public InitializationException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private FlashDevice(Context context) {
        mCameraManager = context.getSystemService(CameraManager.class);
        String id = null;
        int max = 1;
        int def = 1;
        try {
            for (String c : mCameraManager.getCameraIdList()) {
                CameraCharacteristics cc = mCameraManager.getCameraCharacteristics(c);
                Boolean flash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flash) && facing != null
                        && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    id = c;
                    Integer m = cc.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                    Integer d = cc.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL);
                    if (m != null) max = m;
                    if (d != null) def = d;
                    break;
                }
            }
        } catch (CameraAccessException | RuntimeException e) {
            Log.e(MSG_TAG, "Could not list the cameras", e);
        }
        mCameraId = id;
        mMaxStrength = max;
        mDefaultStrength = def;
        if (mCameraId != null) {
            mCameraManager.registerTorchCallback(new CameraManager.TorchCallback() {
                @Override
                public void onTorchModeChanged(String cameraId, boolean enabled) {
                    if (cameraId.equals(mCameraId) && !enabled) {
                        synchronized (FlashDevice.this) {
                            mFlashMode = OFF;
                        }
                    }
                }
            }, new Handler(Looper.getMainLooper()));
        }
    }

    public static synchronized FlashDevice instance(Context context) {
        if (sInstance == null) {
            sInstance = new FlashDevice(context.getApplicationContext());
        }
        return sInstance;
    }

    public synchronized void setFlashMode(int mode) {
        Log.d(MSG_TAG, "setFlashMode " + mode);
        if (mFlashMode == mode) return;
        if (mCameraId == null) {
            throw new InitializationException("No camera with a flash", null);
        }
        try {
            if (mode == OFF) {
                mCameraManager.setTorchMode(mCameraId, false);
            } else if ((mode == DEATH_RAY || mode == HIGH) && mMaxStrength > 1) {
                mCameraManager.turnOnTorchWithStrengthLevel(mCameraId, mMaxStrength);
            } else if (mMaxStrength > 1) {
                mCameraManager.turnOnTorchWithStrengthLevel(mCameraId, mDefaultStrength);
            } else {
                mCameraManager.setTorchMode(mCameraId, true);
            }
            mFlashMode = mode;
        } catch (CameraAccessException | IllegalArgumentException e) {
            throw new InitializationException("Can't use the flash (the camera may be in use)", e);
        }
    }

    /** True when the flash has brightness levels (Android 13+), for "High brightness". */
    public boolean hasStrengthLevels() {
        return mMaxStrength > 1;
    }

    public synchronized int getFlashMode() {
        return mFlashMode;
    }
}
