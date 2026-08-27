/*
 * Copyright (C) 2011 The Android Open Source Project
 *
 * Licensed under the Apache
 * License, Version 2.0 (the "License");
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

import com.android.ddmlib.IShellOutputReceiver;
import com.android.ddmlib.TimeoutException;
import com.android.tradefed.invoker.tracing.CloseableTraceScope;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunInterruptedException;
import com.android.tradefed.util.RunUtil;
import com.android.tradefed.util.TimeUtil;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import com.google.common.primitives.Doubles;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Runs a command on a given device repeating as necessary until the action is canceled.
 * <p>
 * When the class is run, the command is run on the device in a separate thread and the output is
 * collected in a temporary host file.
 * </p><p>
 * This is done so:
 * </p><ul>
 * <li>if device goes permanently offline during a test, the log data is retained.</li>
 * <li>to capture more data than may fit in device's circular log.</li>
 * </ul>
 */
public class BackgroundDeviceAction extends Thread {
    public static final String BACKGROUND_DEVICE_ACTION = "BackgroundDeviceAction";
    private static final long ONLINE_POLL_INTERVAL_MS = 10 * 1000;
    private IShellOutputReceiver mReceiver;
    private ITestDevice mTestDevice;
    private String mCommand;

    // if set, this command will be used for subsequent runs after the device comes back online.
    private String mSubsequentCommand;
    private String mDescriptor;
    private boolean mIsCancelled;
    private int mLogStartDelay;
    private boolean mNoRepetitiveLogging;
    private long mLastInterruptionTime = 0;

    /**
     * Creates a {@link BackgroundDeviceAction}
     *
     * @param command the command to run
     * @param descriptor the description of the command. For logging only.
     * @param device the device to run the command on
     * @param receiver the receiver for collecting the output of the command
     * @param startDelay the delay to wait after the device becomes online
     * @param noRepetitiveLogging whether to suppress repetitive logging
     */
    public BackgroundDeviceAction(String command, String descriptor, ITestDevice device,
            IShellOutputReceiver receiver, int startDelay, boolean noRepetitiveLogging) {
        super(BACKGROUND_DEVICE_ACTION + "-" + command);
        mCommand = command;
        mDescriptor = descriptor;
        mTestDevice = device;
        mReceiver = receiver;
        mLogStartDelay = startDelay;
        mNoRepetitiveLogging = noRepetitiveLogging;
        // don't keep VM open if this thread is still running
        setDaemon(true);
    }

    public BackgroundDeviceAction(String command, String descriptor, ITestDevice device,
            IShellOutputReceiver receiver, int startDelay) {
        this(command, descriptor, device, receiver, startDelay, false);
    }

    /**
     * Gets the device uptime formatted as a readable string, or null if unavailable.
     */
    @VisibleForTesting
    String getDeviceUptime() {
        try {
            if (mTestDevice != null
                    && mTestDevice.getIDevice() != null
                    && !(mTestDevice.getIDevice() instanceof StubDevice)) {
                CommandResult result =
                        mTestDevice.executeShellV2CommandNoRecovery(
                                "cat /proc/uptime", 5000L, TimeUnit.MILLISECONDS);
                if (result != null
                        && CommandStatus.SUCCESS.equals(result.getStatus())
                        && !Strings.isNullOrEmpty(result.getStdout())) {
                    // /proc/uptime outputs "<uptime_seconds> <idle_seconds>" (e.g. "123.45 678.90").
                    String stdout = result.getStdout().trim();
                    String[] parts = stdout.split("\\s+");
                    if (parts.length > 0) {
                        Double uptimeSec = Doubles.tryParse(parts[0]);
                        if (uptimeSec != null) {
                            return TimeUtil.formatElapsedTime((long) (uptimeSec * 1000));
                        }
                    }
                }
            }
        } catch (Exception e) {
            CLog.d(
                    "Could not retrieve device uptime for %s: %s",
                    mTestDevice != null ? mTestDevice.getSerialNumber() : "unknown",
                    e);
        }
        return null;
    }

    /**
     * Creates the separator string inserted before command output.
     *
     * @param firstAttempt whether this is the first execution attempt
     * @return formatted separator string
     */
    @VisibleForTesting
    String createSeparator(boolean firstAttempt) {
        String activeCmd =
                (firstAttempt || Strings.isNullOrEmpty(mSubsequentCommand))
                        ? mCommand
                        : mSubsequentCommand;
        String cmdPrefix = "";
        if (!Strings.isNullOrEmpty(activeCmd)) {
            cmdPrefix = String.format("cmd: '%s', ", activeCmd);
        }
        if (firstAttempt) {
            return String.format(
                    "\n========== beginning of new [%s] output (%sstarted at %s) ==========\n",
                    mDescriptor, cmdPrefix, TimeUtil.formatTimeStamp(System.currentTimeMillis()));
        } else {
            long resumedTime = System.currentTimeMillis();
            String resumedTimeStr = TimeUtil.formatTimeStamp(resumedTime);
            String uptimeStr = getDeviceUptime();
            String uptimeInfo =
                    !Strings.isNullOrEmpty(uptimeStr)
                            ? String.format(", device uptime: %s", uptimeStr)
                            : "";
            if (mLastInterruptionTime > 0) {
                String interruptionTimeStr = TimeUtil.formatTimeStamp(mLastInterruptionTime);
                String durationStr =
                        TimeUtil.formatElapsedTime(resumedTime - mLastInterruptionTime);
                mLastInterruptionTime = 0;
                return String.format(
                        "\n========== beginning of new [%s] output (%sinterrupted at %s, resumed at"
                                + " %s, gap: %s%s; note: logs may contain duplicate buffer content)"
                                + " ==========\n",
                        mDescriptor,
                        cmdPrefix,
                        interruptionTimeStr,
                        resumedTimeStr,
                        durationStr,
                        uptimeInfo);
            } else {
                return String.format(
                        "\n========== beginning of new [%s] output (%sresumed at %s%s; note: logs may contain duplicate buffer content) ==========\n",
                        mDescriptor, cmdPrefix, resumedTimeStr, uptimeInfo);
            }
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * Repeats the command until canceled.
     * </p>
     */
    @Override
    public void run() {
        try {
            getRunUtil().allowInterrupt(true);
            boolean loggedStarting = false;
            boolean firstAttempt = true;
            while (!isCancelled()) {
                try (CloseableTraceScope ignore = new CloseableTraceScope()) {
                    if (mLogStartDelay > 0) {
                        CLog.d(
                                "Sleep for %d before starting %s for %s.",
                                mLogStartDelay, mDescriptor, mTestDevice.getSerialNumber());
                        getRunUtil().sleep(mLogStartDelay);
                    }
                    blockUntilOnlineNoThrow(!loggedStarting);
                    // check again if the operation has been cancelled after the wait for online
                    if (isCancelled()) {
                        break;
                    }
                    if (!mNoRepetitiveLogging || !loggedStarting) {
                        CLog.d("Starting %s for %s.", mDescriptor, mTestDevice.getSerialNumber());
                        String separator = createSeparator(firstAttempt);
                        mReceiver.addOutput(separator.getBytes(), 0, separator.length());
                        loggedStarting = true;
                    }
                    try {
                        try {
                            if (firstAttempt || Strings.isNullOrEmpty(mSubsequentCommand)) {
                                firstAttempt = false;
                                mTestDevice.executeShellV2CommandNoRecovery(
                                        mCommand, mReceiver, 0L, TimeUnit.MILLISECONDS);
                            } else {
                                mTestDevice.executeShellV2CommandNoRecovery(
                                        mSubsequentCommand, mReceiver, 0L, TimeUnit.MILLISECONDS);
                            }
                        } finally {
                            if (!isCancelled()) {
                                mLastInterruptionTime = System.currentTimeMillis();
                            }
                        }
                    } catch (IOException | TimeoutException e) {
                        waitForDeviceRecovery(e.getClass().getName());
                    } catch (DeviceNotAvailableException e) {
                        // For command rejected wait a bit to let the device reach a stable state
                        // again.
                        getRunUtil().sleep(ONLINE_POLL_INTERVAL_MS);
                        waitForDeviceRecovery(e.getClass().getName());
                    }
                } catch (RunInterruptedException e) {
                    CLog.d("BackgroundDeviceAction was interrupted: %s", e.getMessage());
                }
            }
        } catch (RunInterruptedException e) {
            CLog.d("BackgroundDeviceAction was interrupted: %s", e.getMessage());
        }
    }

    /**
     * If device goes offline for any reason, the recovery will be triggered from the main so we
     * just have to block until it recovers or invocation fails for device unavailable.
     *
     * @param exceptionType the class name or description of the exception triggering recovery
     */
    protected void waitForDeviceRecovery(String exceptionType) {
        CLog.d("%s while running %s on %s. May see duplicated content in log.", exceptionType,
                mDescriptor, mTestDevice.getSerialNumber());
        blockUntilOnlineNoThrow(true);
    }

    /** Returns the timestamp in milliseconds when the last interruption occurred. */
    @VisibleForTesting
    long getLastInterruptionTime() {
        return mLastInterruptionTime;
    }

    @VisibleForTesting
    void setLastInterruptionTime(long lastInterruptionTime) {
        mLastInterruptionTime = lastInterruptionTime;
    }

    /**
     * Cancels the command.
     */
    public synchronized void cancel() {
        mIsCancelled = true;
        getRunUtil().interrupt(this, "cancel BackgroundDeviceAction", null);
        interrupt();
    }

    /**
     * Cancels the background command by running another command to terminate it.
     *
     * <p>cancel() only sends a SIGINT to the process on the host, which does not propagate the
     * signal to the device. To send a SIGINT/SIGTERM to the process on the device, a cmd (e.g.
     * pkill) needs to be executed directly on the device.
     *
     * <p>This cancel method is meant to be used when the background command needs to terminate
     * cleanly. If the background device command has a long or delayed signal-handling, it may be
     * advantageous for the cmd provided here to wait for the background command to terminate (e.g.
     * killall -w, or a custom command).
     *
     * <p>Throws exceptions if encountered to indicate that the host command already terminated
     * which means the device command likely did as well (but probably not cleanly).
     */
    public synchronized CommandResult cancel(String cmd) throws DeviceNotAvailableException {
        try {
            mIsCancelled = true;
            return mTestDevice.executeShellV2Command(cmd);
        } finally {
            getRunUtil().interrupt(this, "cancel BackgroundDeviceAction", null);
            interrupt();
        }
    }

    /**
     * If the command is cancelled.
     */
    public synchronized boolean isCancelled() {
        return mIsCancelled;
    }

    /**
     * Get the {@link RunUtil} instance to use.
     * <p/>
     * Exposed for unit testing.
     */
    IRunUtil getRunUtil() {
        return RunUtil.getDefault();
    }

    private void blockUntilOnlineNoThrow(boolean logging) {
        if (logging) {
            CLog.d("Waiting for device %s online before starting.", mTestDevice.getSerialNumber());
        }
        while (!isCancelled()) {
            // For stub device we wait no matter what to avoid flooding with logs.
            if ((mTestDevice.getIDevice() instanceof StubDevice)
                    || !TestDeviceState.ONLINE.equals(mTestDevice.getDeviceState())) {
                getRunUtil().sleep(ONLINE_POLL_INTERVAL_MS);
            } else {
                if (logging) {
                    CLog.d("Device %s now online.", mTestDevice.getSerialNumber());
                }
                break;
            }
        }
    }

    /**
     * Sets the command to use for subsequent runs after device is recovered, instead of using the
     * initial mCommand.
     */
    public void setSubsequentCommand(String subsequentCommand) {
        this.mSubsequentCommand = subsequentCommand;
    }
}
