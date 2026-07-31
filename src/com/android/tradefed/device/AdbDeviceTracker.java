/*
 * Copyright (C) 2023 The Android Open Source Project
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
package com.android.tradefed.device;

import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunUtil;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.Sets;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provides device connection and state change events by running and parsing the output of the 'adb
 * track-devices' command.
 *
 * <p>This class is designed for the device detection. It runs in a background thread and notifies
 * registered {@link IAdbDeviceChangeListener}s of any changes.
 */
public class AdbDeviceTracker implements Runnable {

    // Regex to find a 'device {' block in the output. The DOTALL flag allows '.' to match
    // newlines.
    private static final Pattern DEVICE_BLOCK_PATTERN =
            Pattern.compile("device(?:s)?\\s*\\{\\s*([^}]+)\\}", Pattern.DOTALL);
    // Regex to extract a quoted value from a key, e.g., from 'serial: "12345"' it extracts '12345'.
    private static final Pattern SERIAL_PATTERN = Pattern.compile("serial:\\s*\"([^\"]+)\"");
    private static final Pattern STATE_PATTERN = Pattern.compile("state:\\s*\"?([A-Za-z_]+)\"?");
    private final IRunUtil mRunUtil;
    private final String mAdbPath;
    private volatile boolean mIsRunning = true;
    private boolean mUseProtoText = true;
    private Process mAdbTrackProcess = null;

    // Use a CopyOnWriteArrayList for thread-safe listener management. This is efficient
    // for scenarios with infrequent writes (add/remove listener) and frequent reads (iterations).
    private final List<IAdbDeviceChangeListener> mListeners = new CopyOnWriteArrayList<>();

    // This map holds the last known state of every device we have seen. It is the source of
    // truth for determining if a device is new, has changed state, or has disconnected.
    // Access to this map must be synchronized.
    private final Map<String, String> mKnownDeviceStates = new HashMap<>();

    /** Creates a new AdbDeviceTracker. */
    public AdbDeviceTracker(String adbPath) {
        mRunUtil = RunUtil.getDefault();
        mAdbPath = adbPath;
    }

    @VisibleForTesting
    AdbDeviceTracker(String adbPath, IRunUtil runUtil) {
        mAdbPath = adbPath;
        mRunUtil = runUtil;
    }

    /**
     * Adds a listener to be notified of device events.
     *
     * @param listener the {@link IAdbDeviceChangeListener} to add.
     */
    public void addListener(IAdbDeviceChangeListener listener) {
        if (listener != null) {
            mListeners.add(listener);
        }
    }

    /**
     * Removes a previously added listener.
     *
     * @param listener the {@link IAdbDeviceChangeListener} to remove.
     */
    public void removeListener(IAdbDeviceChangeListener listener) {
        if (listener != null) {
            mListeners.remove(listener);
        }
    }

    public synchronized void stop() {
        mIsRunning = false;
        if (mAdbTrackProcess != null) {
            mAdbTrackProcess.destroy();
        }
    }

    /** The main execution loop. This should be run in a dedicated thread. */
    @Override
    public void run() {
        while (mIsRunning) {
            Process localProcess = null;
            long startTime = System.currentTimeMillis();
            try {
                synchronized (this) {
                    if (!mIsRunning) {
                        break;
                    }
                    if (mUseProtoText) {
                        localProcess =
                                mRunUtil.runCmdInBackground(
                                        mAdbPath, "track-devices", "--proto-text");
                        CLog.d("AdbDeviceTracker: Spawned adb track-devices --proto-text process.");
                    } else {
                        localProcess = mRunUtil.runCmdInBackground(mAdbPath, "track-devices");
                        CLog.d("AdbDeviceTracker: Spawned adb track-devices process.");
                    }
                    mAdbTrackProcess = localProcess;
                }

                try (InputStream stdout = localProcess.getInputStream()) {
                    byte[] lengthBuffer = new byte[4];
                    while (mIsRunning) {
                        // 1. Read 4-byte length prefix
                        readFully(stdout, lengthBuffer);
                        String lengthStr = new String(lengthBuffer, StandardCharsets.US_ASCII);
                        int length;
                        try {
                            length = Integer.parseInt(lengthStr, 16);
                        } catch (NumberFormatException e) {
                            CLog.e(
                                    "AdbDeviceTracker: Failed to parse length prefix from '%s'",
                                    lengthStr);
                            break;
                        }

                        // 2. Read 'length' bytes of payload
                        byte[] payloadBuffer = readFully(stdout, length);
                        String payload = new String(payloadBuffer, StandardCharsets.UTF_8);

                        processDeviceList(payload);
                    }
                }
            } catch (IOException e) {
                if (mIsRunning) {
                    CLog.e(
                            "Failed to start or read from 'adb track-devices' process. Retrying"
                                    + " soon.");
                    CLog.e(e);
                }
            } catch (Throwable t) {
                CLog.e("Error in AdbDeviceTracker run loop. Retrying soon.");
                CLog.e(t);
            } finally {
                synchronized (this) {
                    if (localProcess != null) {
                        if (!localProcess.isAlive()) {
                            int exitCode = localProcess.exitValue();
                            CLog.w("AdbDeviceTracker: Process exited with code: %d", exitCode);
                            if (mUseProtoText) {
                                long duration = System.currentTimeMillis() - startTime;
                                if (duration < 2000 && exitCode != 0) {
                                    CLog.w(
                                            "AdbDeviceTracker: --proto-text failed. Falling back to"
                                                    + " plain text tracking.");
                                    mUseProtoText = false;
                                }
                            }

                            try (BufferedReader errReader =
                                    new BufferedReader(
                                            new InputStreamReader(localProcess.getErrorStream()))) {
                                String errLine;
                                while ((errLine = errReader.readLine()) != null) {
                                    CLog.e("AdbDeviceTracker stderr: %s", errLine);
                                }
                            } catch (IOException e) {
                                CLog.e("Failed to read adb track-devices stderr.");
                                CLog.e(e);
                            }
                        }
                        localProcess.destroy();
                    }
                    mAdbTrackProcess = null;
                }
                // If the loop exits but we are supposed to keep running (e.g., adb server died),
                // wait for a bit before trying to restart the process to avoid spamming errors.
                if (mIsRunning) {
                    mRunUtil.sleep(100);
                }
            }
        }
        CLog.d("AdbDeviceTracker has been stopped.");
    }

    @VisibleForTesting
    void setUseProtoText(boolean useProtoText) {
        mUseProtoText = useProtoText;
    }

    /**
     * Manually parses the text output for a list of devices.
     *
     * @param text The complete text of a DeviceList message.
     */
    @VisibleForTesting
    void processDeviceList(String text) {
        Map<String, String> newSnapshot = new HashMap<>();
        if (mUseProtoText) {
            Matcher blockMatcher = DEVICE_BLOCK_PATTERN.matcher(text);
            // Find each 'device { ... }' block in the text
            while (blockMatcher.find()) {
                String deviceBlock = blockMatcher.group(1);

                Matcher serialMatcher = SERIAL_PATTERN.matcher(deviceBlock);
                Matcher stateMatcher = STATE_PATTERN.matcher(deviceBlock);
                if (serialMatcher.find() && stateMatcher.find()) {
                    String serial = serialMatcher.group(1);
                    String state = stateMatcher.group(1);
                    // TODO: adb track-devices --proto-text also include information such as product
                    // name,
                    // model, device... we can use them while create new IDevice to save
                    // adb shell getprop call.
                    newSnapshot.put(serial, state);
                } else {
                    CLog.w("Could not parse device block: %s", deviceBlock);
                }
            }
        } else {
            // Parse plain-text format: <serial>\t<state>\n
            String[] lines = text.split("\n");
            for (String line : lines) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                if (parts.length >= 2) {
                    String serial = parts[0];
                    String state = parts[1];
                    newSnapshot.put(serial, state);
                } else {
                    CLog.w("AdbDeviceTracker: Could not parse plain text device line: %s", line);
                }
            }
        }
        processDeviceSnapshot(newSnapshot);
    }

    /**
     * Compares the new device snapshot with the last known state and fires appropriate events to
     * listeners. This method is synchronized to protect access to mKnownDeviceStates.
     *
     * @param newSnapshot A map of serials to states for all devices seen in the latest update.
     */
    private synchronized void processDeviceSnapshot(Map<String, String> newSnapshot) {
        // 1. Find disconnected devices and fire events
        Set<String> disconnectedSerials =
                Sets.difference(mKnownDeviceStates.keySet(), newSnapshot.keySet());
        for (String serial : disconnectedSerials) {
            CLog.d("Tracker detected disconnected device: %s", serial);
            for (IAdbDeviceChangeListener listener : mListeners) {
                listener.deviceDisconnected(serial);
            }
        }

        // 2. Fire events for present devices (preserving connect vs change distinction)
        for (Map.Entry<String, String> entry : newSnapshot.entrySet()) {
            String serial = entry.getKey();
            String state = entry.getValue();

            for (IAdbDeviceChangeListener listener : mListeners) {
                if (!mKnownDeviceStates.containsKey(serial)) {
                    CLog.d("Tracker reported CONNECTED for %s with state %s", serial, state);
                    listener.deviceConnected(serial, state);
                } else {
                    // We ALWAYS fire deviceChanged for existing devices so DeviceManager stays
                    // synced
                    CLog.d("Tracker reported CHANGED for %s with state %s", serial, state);
                    listener.deviceChanged(serial, state);
                }
            }
        }

        // 3. Update known states for next time
        mKnownDeviceStates.clear();
        mKnownDeviceStates.putAll(newSnapshot);
    }

    private static byte[] readFully(InputStream is, int length) throws IOException {
        byte[] buffer = new byte[length];
        readFully(is, buffer);
        return buffer;
    }

    private static void readFully(InputStream is, byte[] buffer) throws IOException {
        int bytesRead = 0;
        int length = buffer.length;
        while (bytesRead < length) {
            int count = is.read(buffer, bytesRead, length - bytesRead);
            if (count < 0) {
                throw new EOFException("Reached EOF before reading " + length + " bytes");
            }
            bytesRead += count;
        }
    }
}
