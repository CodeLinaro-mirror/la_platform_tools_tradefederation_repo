/*
 * Copyright (C) 2019 The Android Open Source Project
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

package com.android.tradefed.util;

import static com.google.common.base.Preconditions.checkState;

import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.testtype.coverage.CoverageOptions;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Lists;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

/**
 * A utility class that clears native coverage measurements and forces a flush of native coverage
 * data from processes on the device.
 */
public final class NativeCodeCoverageFlusher {

    private static final String BULK_EXTRACT_SIGCGT_FORMAT =
            "ls /proc/%s/status 2>/dev/null | xargs -r awk '/^SigCgt/ {print FILENAME \" \" $2}'";
    private static final long SIGNAL_37_BIT = 1L << (37 - 1);
    private static final String COVERAGE_FLUSH_COMMAND_FORMAT = "kill -37 %s";
    private static final String CLEAR_CLANG_COVERAGE_FILES_FORMAT =
            "find %s -name '*.profraw' -delete";
    private static final String CLEAR_GCOV_COVERAGE_FILES_FORMAT = "find %s -name '*.gcda' -delete";
    private static final long FLUSH_DELAY_MS = 2 * 60 * 1000; // 2 minutes

    private final ITestDevice mDevice;
    private final CoverageOptions mCoverageOptions;
    private IRunUtil mRunUtil = RunUtil.getDefault();

    public NativeCodeCoverageFlusher(ITestDevice device, CoverageOptions coverageOptions) {
        mDevice = device;
        mCoverageOptions = coverageOptions;
    }

    public void setRunUtil(IRunUtil runUtil) {
        mRunUtil = runUtil;
    }

    /**
     * Resets native coverage counters for processes running on the device and clears any existing
     * coverage measurements from disk. Device must be in adb root.
     *
     * @throws DeviceNotAvailableException
     */
    public void resetCoverage() throws DeviceNotAvailableException {
        forceCoverageFlush();
        deleteCoverageMeasurements();
    }

    /**
     * Deletes coverage measurements from the device. Device must be in adb root.
     *
     * @throws DeviceNotAvailableException
     */
    public void deleteCoverageMeasurements() throws DeviceNotAvailableException {
        for (String devicePath : mCoverageOptions.getDeviceCoveragePaths()) {
            mDevice.executeShellCommand(
                    String.format(CLEAR_CLANG_COVERAGE_FILES_FORMAT, devicePath));
            mDevice.executeShellCommand(
                    String.format(CLEAR_GCOV_COVERAGE_FILES_FORMAT, devicePath));
        }
    }

    /**
     * Forces a flush of native coverage data from processes running on the device. Device must be
     * in adb root.
     *
     * @throws DeviceNotAvailableException
     */
    public void forceCoverageFlush() throws DeviceNotAvailableException {
        checkState(mDevice.isAdbRoot(), "adb root is required to flush native coverage data.");

        List<Integer> signalHandlingPids =
                findSignalHandlingPids(
                        ImmutableSet.copyOf(mCoverageOptions.getCoverageProcesses()));
        StringJoiner pidString = new StringJoiner(" ");

        CLog.d("Signal handling pids: %s", signalHandlingPids.toString());

        for (Integer pid : signalHandlingPids) {
            pidString.add(pid.toString());
        }

        if (pidString.length() > 0) {
            mDevice.executeShellCommand(
                    String.format(COVERAGE_FLUSH_COMMAND_FORMAT, pidString.toString()));
        }

        // Wait 2 minutes for the device to complete flushing coverage data.
        mRunUtil.sleep(FLUSH_DELAY_MS);
        mDevice.waitForDeviceAvailable();
    }

    /**
     * Finds processes that handle the native coverage flush signal (37).
     *
     * <p>Signal 37 is user-defined for asking processes to flush coverage data. Only the processes
     * installing handlers for the signal 37 will be asked to flush coverage data.
     *
     * @param coverageProcessNames a list of process names to check. This is configured in {@link
     *     CoverageOptions} and is a configurable value in ATP test config.
     */
    private List<Integer> findSignalHandlingPids(Set<String> coverageProcessNames)
            throws DeviceNotAvailableException {
        // Get a list of all running pids.
        List<ProcessInfo> allProcessInfo =
                PsParser.getProcesses(mDevice.executeShellCommand("ps -e"));
        ImmutableList.Builder<Integer> signalHandlingPids = ImmutableList.builder();

        List<Integer> matchingPids = new ArrayList<>();
        for (ProcessInfo processInfo : allProcessInfo) {
            if (coverageProcessNames.isEmpty()
                    || coverageProcessNames.contains(processInfo.getName())) {
                matchingPids.add(processInfo.getPid());
            }
        }

        if (matchingPids.isEmpty()) {
            return signalHandlingPids.build();
        }

        // Avoid E2BIG (Argument list too long) and brace expansion limits by processing in batches
        // of 500. 500 pids (each around 18 bytes, e.g., /proc/xxxxx/status) create a single command
        // of ~9KB, which is well below the ARG_MAX of modern Android devices (2 MB) or older ones
        // (can be as low as 128 KB).
        List<List<Integer>> batches = Lists.partition(matchingPids, 500);
        for (List<Integer> batch : batches) {
            StringJoiner pids = new StringJoiner(",");
            for (Integer pid : batch) {
                pids.add(pid.toString());
            }

            // Brace expansion is only needed for more than one pid.
            String pidsArg = batch.size() == 1 ? pids.toString() : "{" + pids.toString() + "}";
            String command = String.format(BULK_EXTRACT_SIGCGT_FORMAT, pidsArg);
            CommandResult result = mDevice.executeShellV2Command(command);

            if (!result.getStatus().equals(CommandStatus.SUCCESS) || (result.getExitCode() != 0)) {
                CLog.w("%s failed: %s", command, result.getStderr());
                continue;
            }

            // The result of the awk command is a list of lines with the format "/proc/PID/status
            // SIGCGT". Example:
            // /proc/1/status 00000000000004ec
            // /proc/2/status 0000000000000000
            for (String line : result.getStdout().split("\n")) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }

                String[] parts = line.split("\\s+");
                if (parts.length != 2) {
                    CLog.w("Unexpected SigCgt output: %s", line);
                    continue;
                }

                String path = parts[0];
                String sigCgtStr = parts[1];

                try {
                    int pid = Integer.parseInt(path.split("/")[2]);
                    long sigCgt = Long.parseUnsignedLong(sigCgtStr, 16);

                    if ((sigCgt & SIGNAL_37_BIT) == SIGNAL_37_BIT) {
                        signalHandlingPids.add(pid);
                    }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                    CLog.w("Failed to parse SigCgt output: %s", line);
                }
            }
        }

        return signalHandlingPids.build();
    }
}
