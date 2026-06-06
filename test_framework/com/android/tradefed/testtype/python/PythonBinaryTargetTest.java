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
package com.android.tradefed.testtype.python;

import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.error.HarnessRuntimeException;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.testtype.IDeviceTest;
import com.android.tradefed.testtype.PythonUnitTestResultParser;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Test runner for Python executable running on the target. */
@OptionClass(alias = "python-target")
public class PythonBinaryTargetTest extends PythonTestBase implements IDeviceTest {

    @Option(
            name = "python-binaries",
            description =
                    "The full path to a runnable python binary on the device. It must be pushed to"
                            + " the device before this test. Can be repeated.")
    private Set<String> mBinaries = new LinkedHashSet<>();

    private ITestDevice mDevice = null;

    @Override
    public void setDevice(ITestDevice device) {
        mDevice = device;
    }

    @Override
    public ITestDevice getDevice() {
        return mDevice;
    }

    @Override
    public void run(TestInformation testInfo, ITestInvocationListener listener)
            throws DeviceNotAvailableException {
        if (mDevice == null) {
            throw new IllegalArgumentException("Device has not been set");
        }

        if (mBinaries.isEmpty()) {
            CLog.w("No python-binaries specified. Nothing to run.");
            return;
        }

        for (String binaryPath : mBinaries) {
            if (!mDevice.doesFileExist(binaryPath)) {
                reportFailure(listener, binaryPath, "Could not find Python binary: " + binaryPath);
                continue;
            }

            runTest(listener, binaryPath);
        }
    }

    private void runTest(final ITestInvocationListener listener, final String fullPath)
            throws DeviceNotAvailableException {
        CLog.d("PythonBinaryTargetTest runTest: " + fullPath);

        String testName;
        String workingDir = null;
        int lastSlash = fullPath.lastIndexOf('/');
        if (lastSlash != -1) {
            testName = fullPath.substring(lastSlash + 1);
            workingDir = fullPath.substring(0, lastSlash);
            if (workingDir.isEmpty()) {
                workingDir = "/";
            }
        } else {
            testName = fullPath;
        }

        StringBuilder commandBuilder = new StringBuilder();
        if (workingDir != null) {
            commandBuilder.append("cd '").append(workingDir.replace("'", "'\\''")).append("' && ");
        }
        commandBuilder.append("'").append(fullPath.replace("'", "'\\''")).append("'");

        // Pass the test filters to python's unittest framework.
        for (String arg : getIncludeFilterArguments()) {
            commandBuilder.append(" '").append(arg.replace("'", "'\\''")).append("'");
        }

        // Apply test options provided via XML
        for (String option : getTestOptions()) {
            commandBuilder.append(" '").append(option.replace("'", "'\\''")).append("'");
        }

        CommandResult result = null;
        try {
            result =
                    mDevice.executeShellV2Command(
                            commandBuilder.toString(), getTestTimeout(), TimeUnit.MILLISECONDS, 0);
        } catch (DeviceNotAvailableException dnae) {
            CLog.e("Device became unavailable while running %s", testName);
            // Must trigger a mock run cycle before throwing DNAE, otherwise the test report breaks
            reportFailure(listener, testName, dnae.getMessage());
            throw dnae;
        }

        checkCommandResult(result, listener, testName);
    }

    private void checkCommandResult(
            CommandResult result, ITestInvocationListener listener, String runName) {

        PythonUnitTestResultParser parser =
                new PythonUnitTestResultParser(
                        Arrays.asList(listener), runName, getIncludeFilters(), getExcludeFilters());

        try {
            // Python unittest output goes to stderr by default.
            if (result.getStderr() != null) {
                parser.processNewLines(result.getStderr().split("\n"));
            } else {
                reportFailure(
                        listener,
                        runName,
                        "Python unittest stderr was null, execution might have failed"
                                + " prematurely.");
            }
        } catch (HarnessRuntimeException e) {
            reportFailure(
                    listener, runName, "Failed to parse python test output: " + e.getMessage());
        }
        logPythonOutput(listener, runName, result.getStdout(), result.getStderr());

        if (CommandStatus.TIMED_OUT.equals(result.getStatus())) {
            reportFailure(listener, runName, String.format("Python binary %s timed out.", runName));
        } else if (!CommandStatus.SUCCESS.equals(result.getStatus())) {
            CLog.w(
                    "Python binary %s returned non-zero exit code: %s",
                    runName, result.getExitCode());
            // Do NOT call listener.testFailed() here blindly, as the parser has already driven
            // the state machine. If parser captured the fail, it reported it. If it crashed,
            // the catch block above handled it via testRunFailed.
        }
    }
}
