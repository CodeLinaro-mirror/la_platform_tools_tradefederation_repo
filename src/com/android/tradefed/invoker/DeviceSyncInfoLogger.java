/*
 * Copyright (C) 2026 The Android Open Source Project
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
package com.android.tradefed.invoker;

import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.StubDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunInterruptedException;
import com.android.tradefed.util.RunUtil;

import com.google.common.annotations.VisibleForTesting;

import java.util.List;

/**
 * A listener that periodically logs sync information (device date/time offset and timezone) for all
 * non-stub devices during an invocation.
 */
public class DeviceSyncInfoLogger implements ITestInvocationListener {

    public static final long DEFAULT_FREQUENCY_MS = 2 * 60 * 1000L; // 2 minutes
    private static final long THREAD_JOIN_TIMEOUT_MS = 10 * 1000L; // 10 seconds

    private final long mFrequency;
    private DeviceSyncThread mSyncThread = null;
    private IInvocationContext mContext = null;

    public DeviceSyncInfoLogger() {
        this(DEFAULT_FREQUENCY_MS);
    }

    public DeviceSyncInfoLogger(long frequencyMs) {
        mFrequency = frequencyMs;
    }

    @Override
    public void invocationStarted(IInvocationContext context) {
        mContext = context;
        if (mSyncThread == null) {
            mSyncThread = createDeviceSyncThread(mFrequency);
            mSyncThread.start();
        }
    }

    @Override
    public void invocationEnded(long elapsedTime) {
        waitForSyncThread();
    }

    @VisibleForTesting
    DeviceSyncThread createDeviceSyncThread(long frequency) {
        return new DeviceSyncThread(frequency);
    }

    @VisibleForTesting
    void waitForSyncThread() {
        if (mSyncThread != null) {
            mSyncThread.cancel();
            try {
                CLog.d("Waiting for device sync info thread to finish.");
                mSyncThread.join(THREAD_JOIN_TIMEOUT_MS);
                CLog.d("Done waiting for device sync info thread.");
            } catch (InterruptedException e) {
                CLog.e(e);
                Thread.currentThread().interrupt();
            }
        }
    }

    @VisibleForTesting
    IRunUtil getRunUtil() {
        return RunUtil.getDefault();
    }

    @VisibleForTesting
    DeviceSyncThread getSyncThread() {
        return mSyncThread;
    }

    /** Performs logging of sync info for all non-stub devices in the invocation context. */
    @VisibleForTesting
    void logSyncInfoForDevices() {
        if (mContext == null) {
            return;
        }
        List<ITestDevice> devices = mContext.getDevices();
        if (devices == null) {
            return;
        }
        for (ITestDevice device : devices) {
            if (device == null
                    || device.getIDevice() == null
                    || device.getIDevice() instanceof StubDevice) {
                continue;
            }
            try {
                device.logSyncInfo();
            } catch (DeviceNotAvailableException e) {
                CLog.w(
                        "Device %s was not available when logging sync info: %s",
                        device.getSerialNumber(), e.getMessage());
            } catch (Exception e) {
                CLog.w(
                        "Error logging sync info for device %s: %s",
                        device.getSerialNumber(), e.getMessage());
            }
        }
    }

    /** Thread that periodically executes logSyncInfo for all non-stub devices. */
    @VisibleForTesting
    class DeviceSyncThread extends Thread {
        private volatile boolean mCancel = false;
        private final long mFrequency;

        public DeviceSyncThread(long frequency) {
            setDaemon(true);
            setName("DeviceSyncInfoLogger-Thread");
            mFrequency = frequency;
        }

        @Override
        public void run() {
            getRunUtil().allowInterrupt(true);
            while (!mCancel) {
                try {
                    getRunUtil().allowInterrupt(false);
                    logSyncInfoForDevices();
                } finally {
                    getRunUtil().allowInterrupt(true);
                }

                try {
                    if (mCancel) {
                        return;
                    }
                    getRunUtil().sleep(mFrequency);
                } catch (RunInterruptedException e) {
                    if (!mCancel) {
                        throw e;
                    }
                    return;
                }
            }
        }

        public void cancel() {
            mCancel = true;
            CLog.d("Marking DeviceSyncThread as canceled for end of invocation.");
            getRunUtil().interrupt(this, "Canceling device sync info thread");
        }
    }
}
