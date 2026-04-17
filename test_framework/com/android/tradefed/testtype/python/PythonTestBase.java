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
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.result.ByteArrayInputStreamSource;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.FileInputStreamSource;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.proto.TestRecordProto.FailureStatus;
import com.android.tradefed.testtype.IRemoteTest;
import com.android.tradefed.testtype.ITestFilterReceiver;

import com.google.common.base.Strings;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

/** Base class for Python tests. */
@OptionClass(alias = "python-test")
public abstract class PythonTestBase implements IRemoteTest, ITestFilterReceiver {

    protected static final String PYTHON_LOG_STDOUT_FORMAT = "%s-stdout";
    protected static final String PYTHON_LOG_STDERR_FORMAT = "%s-stderr";
    protected static final String PYTHON_LOG_TEST_OUTPUT_FORMAT = "%s-test-output";

    @Option(
            name = "test-timeout",
            description = "Timeout for a single test file to terminate.",
            isTimeVal = true)
    private long mTestTimeout = 20 * 1000L;

    @Option(
            name = "python-options",
            description = "Option string to be passed to the binary when running")
    private List<String> mTestOptions = new ArrayList<>();

    @Option(name = "include-filter", description = "The include filter of the test names to run.")
    private Set<String> mIncludeFilters = new LinkedHashSet<>();

    @Option(name = "exclude-filter", description = "The exclude filter of the test names to run.")
    private Set<String> mExcludeFilters = new LinkedHashSet<>();

    public long getTestTimeout() {
        return mTestTimeout;
    }

    public List<String> getTestOptions() {
        return mTestOptions;
    }

    /** {@inheritDoc} */
    @Override
    public void addIncludeFilter(String filter) {
        mIncludeFilters.add(filter);
    }

    /** {@inheritDoc} */
    @Override
    public void addExcludeFilter(String filter) {
        mExcludeFilters.add(filter);
    }

    /** {@inheritDoc} */
    @Override
    public void addAllIncludeFilters(Set<String> filters) {
        mIncludeFilters.addAll(filters);
    }

    /** {@inheritDoc} */
    @Override
    public void addAllExcludeFilters(Set<String> filters) {
        mExcludeFilters.addAll(filters);
    }

    /** {@inheritDoc} */
    @Override
    public void clearIncludeFilters() {
        mIncludeFilters.clear();
    }

    /** {@inheritDoc} */
    @Override
    public void clearExcludeFilters() {
        mExcludeFilters.clear();
    }

    /** {@inheritDoc} */
    @Override
    public Set<String> getIncludeFilters() {
        return mIncludeFilters;
    }

    /** {@inheritDoc} */
    @Override
    public Set<String> getExcludeFilters() {
        return mExcludeFilters;
    }

    /** Returns the list of arguments for filtering tests to be passed to the Python binary. */
    protected List<String> getIncludeFilterArguments() {
        List<String> filterArgs = new ArrayList<>();
        for (String filter : getIncludeFilters()) {
            filterArgs.add("-k");
            String testName = getTestNameFromFullyQualifiedName(filter);
            if (testName != null) {
                filterArgs.add(testName);
            } else {
                filterArgs.add(filter);
            }
        }
        return filterArgs;
    }

    /**
     * Extracts the test method name from a fully qualified name string.
     *
     * <p>This helper handles the format difference between Tradefed and Python unittest,
     * specifically targeting the '#' separator used in Tradefed strings.
     *
     * <p><b>Examples:</b>
     *
     * <ul>
     *   <li>Input: {@code "com.android.MyModule#testMethod"} -> Output: {@code "testMethod"}
     *   <li>Input: {@code "MyClass#test_logic_check"} -> Output: {@code "test_logic_check"}
     *   <li>Input: {@code "com.android.MyModule.testMethod"} -> Output: {@code null} (no '#' found)
     * </ul>
     *
     * @param fullyQualifiedName The string containing the class and method name separated by '#'.
     * @return The extracted test method name, or {@code null} if the pattern doesn't match.
     */
    @Nullable
    protected static String getTestNameFromFullyQualifiedName(String fullyQualifiedName) {
        Pattern p = Pattern.compile(".*#(\\w*)");
        Matcher matcher = p.matcher(fullyQualifiedName);
        if (!matcher.matches()) {
            return null;
        }
        return matcher.group(1);
    }

    /**
     * Reports a failure of the entire test run rather than an individual test case.
     *
     * <p>This method should be called when a fatal error occurs that prevents the tests from
     * running or being parsed correctly (e.g., missing binary, device unavailable during execution,
     * or output parsing failure).
     *
     * <p>It drives the Tradefed reporting state machine (testRunStarted -{@literal >} testRunFailed
     * -{@literal >} testRunEnded) to ensure the failure is properly recorded in the test report.
     *
     * @param listener The {@link ITestInvocationListener} to report to.
     * @param runName The name of the test run.
     * @param errorMessage The error message describing the failure.
     */
    protected static void reportFailure(
            ITestInvocationListener listener, String runName, String errorMessage) {
        listener.testRunStarted(runName, 0);
        FailureDescription description =
                FailureDescription.create(errorMessage, FailureStatus.TEST_FAILURE);
        listener.testRunFailed(description);
        listener.testRunEnded(0L, new HashMap<String, Metric>());
    }

    /**
     * Logs the python output to the listener.
     *
     * @param listener The {@link ITestInvocationListener} to report to.
     * @param runName The name of the test run.
     * @param stdout The stdout content.
     * @param stderr The stderr content.
     */
    protected static void logPythonOutput(
            ITestInvocationListener listener, String runName, String stdout, String stderr) {
        if (!Strings.isNullOrEmpty(stdout)) {
            try (InputStreamSource data = new ByteArrayInputStreamSource(stdout.getBytes())) {
                listener.testLog(
                        String.format(PYTHON_LOG_STDOUT_FORMAT, runName), LogDataType.TEXT, data);
            }
        }
        if (!Strings.isNullOrEmpty(stderr)) {
            try (InputStreamSource data = new ByteArrayInputStreamSource(stderr.getBytes())) {
                listener.testLog(
                        String.format(PYTHON_LOG_STDERR_FORMAT, runName), LogDataType.TEXT, data);
            }
        }
    }

    /**
     * Logs a file to the listener.
     *
     * @param listener The {@link ITestInvocationListener} to report to.
     * @param dataName The name of the log data.
     * @param f The file to log.
     */
    protected static void testLogFile(ITestInvocationListener listener, String dataName, File f) {
        try (FileInputStreamSource data = new FileInputStreamSource(f)) {
            listener.testLog(dataName, LogDataType.TEXT, data);
        }
    }
}
