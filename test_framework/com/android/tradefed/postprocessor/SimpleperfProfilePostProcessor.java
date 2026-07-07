/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.tradefed.postprocessor;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.invoker.logger.CurrentInvocation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.metrics.proto.MetricMeasurement.DataType;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.result.FileInputStreamSource;
import com.android.tradefed.result.InputStreamSource;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunUtil;
import com.android.tradefed.util.SearchArtifactUtil;
import com.android.tradefed.util.ZipUtil;

import com.google.common.annotations.VisibleForTesting;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** A post processor that finds simpleperf profiling data and generates a pprof profile. */
@OptionClass(alias = "simpleperf-profile-post-processor")
public class SimpleperfProfilePostProcessor extends BasePostProcessor {

    private static final String SIMPLEPERF_PPROF_PREFIX = "pprof_";

    @Option(
            name = "simpleperf-profiling-prefix",
            description = "Prefix for the simpleperf profiling data file.")
    private String mSimpleperfProfilingPrefix = ".*simpleperf_profiling.*";

    @Option(name = "post-processor-name", description = "The name of the post processor binary.")
    private String mPostProcessorName = "pprof_proto_generator";

    @Option(
            name = "run-binary-cache-builder",
            description = "Whether to run binary_cache_builder before generating pprof.")
    private boolean mRunBinaryCacheBuilder = true;

    @Option(
            name = "post-processor-timeout",
            description = "Timeout for the post processor to run.",
            isTimeVal = true)
    private long mPostProcessorTimeout = TimeUnit.MINUTES.toMillis(20);

    private File mPostProcessorBinary;
    private File mCacheBuilderBinary;
    private String mBinaryCacheBuilderName = "binary_cache_builder";
    private Map<String, File> mTestArtifactFilePathMap = new HashMap<>();

    @Override
    public Map<String, Metric.Builder> processTestMetricsAndLogs(
            TestDescription testDescription,
            HashMap<String, Metric> testMetrics,
            Map<String, LogFile> testLogs) {
        CLog.i("SimpleperfProfilePostProcessor: processTestMetricsAndLogs");
        return processLogs(testLogs, testDescription);
    }

    @Override
    public Map<String, Metric.Builder> processRunMetricsAndLogs(
            HashMap<String, Metric> rawMetrics, Map<String, LogFile> runLogs) {
        CLog.i("SimpleperfProfilePostProcessor: processRunMetricsAndLogs");
        return processLogs(runLogs, null);
    }

    /**
     * Finds and processes simpleperf profiling files from the logs.
     *
     * @param logs Log files from the test or test run.
     * @return An empty map, as this processor only generates log files.
     */
    private Map<String, Metric.Builder> processLogs(
            Map<String, LogFile> logs, TestDescription testDescription) {
        CLog.i("SimpleperfProfilePostProcessor: processLogs");
        Pattern pattern = Pattern.compile(mSimpleperfProfilingPrefix);
        for (String fileName : logs.keySet()) {
            if (pattern.matcher(fileName).matches()) {
                CLog.i("Processing profiling file: %s", fileName);
                processProfilingFile(logs.get(fileName), testDescription);
            } else {
                CLog.i("Cannot find simpleperf profiling data file matching pattern: %s", fileName);
            }
        }
        return new HashMap<>();
    }

    /**
     * Coordinates the simpleperf processing workflow by setting up an isolated environment.
     *
     * @param logFile The simpleperf profiling data file.
     */
    private void processProfilingFile(LogFile logFile, TestDescription testDescription) {
        CLog.i("SimpleperfProfilePostProcessor: processProfilingFile");
        File processingDir = null;
        File simpleperfDataFile = null;

        try {
            // Create a dedicated directory for isolation and environment continuity
            processingDir = createProcessingDir();
            simpleperfDataFile = new File(processingDir, "simpleperf_data_copy.data");

            // 1. Create a local copy of the simpleperf data to ensure file integrity and naming.
            try (InputStreamSource source = new FileInputStreamSource(new File(logFile.getPath()));
                    InputStream stream = source.createInputStream()) {
                if (stream == null) {
                    CLog.e("Failed to get stream for %s", logFile.getPath());
                    return;
                }
                FileUtil.writeToFile(stream, simpleperfDataFile);
                CLog.i("Successfully copied simpleperf data file to %s", simpleperfDataFile);
            } catch (IOException e) {
                CLog.e("Failed to read simpleperf data file.", e);
                return;
            }

            CLog.i("SimpleperfProfilePostProcessor: processProfilingFile - Create RunUtil");
            // Create a fresh RunUtil to ensure environment variables like PATH are isolated
            IRunUtil runUtil = createRunUtil();
            runUtil.setWorkingDir(processingDir);

            // 2. Run optional binary enrichment
            if (mRunBinaryCacheBuilder) {
                CLog.i(
                        "SimpleperfProfilePostProcessor: processProfilingFile - Run"
                                + " binary_cache_builder");
                runBinaryCacheBuilder(simpleperfDataFile, processingDir, runUtil);
            }

            // 3. Run mandatory profile generation
            runPprofProtoGenerator(simpleperfDataFile, processingDir, runUtil, testDescription);

        } catch (IOException e) {
            CLog.e("Error during simpleperf processing context setup", e);
        } finally {
            // Cleanup unzipped symbols and temporary binaries
            // FileUtil.recursiveDelete(processingDir);
        }
    }

    /** Executes binary_cache_builder to collect debug binaries into a local cache directory. */
    private void runBinaryCacheBuilder(File profilingData, File processingDir, IRunUtil runUtil) {
        CLog.i("Starting binary_cache_builder process.");

        if (mCacheBuilderBinary == null || !mCacheBuilderBinary.exists()) {
            mCacheBuilderBinary = getFileFromTestArtifacts(mBinaryCacheBuilderName);
        }
        if (mCacheBuilderBinary == null) {
            CLog.e("Failed to locate %s binary.", mBinaryCacheBuilderName);
            return;
        } else {
            CLog.i("Using binary_cache_builder from %s", mCacheBuilderBinary.getAbsolutePath());
        }
        FileUtil.chmodGroupRWX(mCacheBuilderBinary);

        // Step 1: Resolve the build symbols artifact zip
        IBuildInfo buildInfo = getBuildInfo();
        if (buildInfo == null) {
            CLog.e("Could not retrieve build information.");
            return;
        }
        File symbolsZip = buildInfo.getFile("symbols-zip");

        if (symbolsZip == null) {
            CLog.e("Build symbols artifact not found.");
            return;
        } else {
            CLog.i("Using build symbols artifact: %s", symbolsZip.getAbsolutePath());
        }

        try {
            // Step 2: Unzip the artifact into a dedicated folder
            File symbolsUnzipDir = new File(processingDir, "unzipped_symbols");
            symbolsUnzipDir.mkdir();
            CLog.i("Extracting symbols zip to %s", symbolsUnzipDir.getAbsolutePath());
            ZipUtil.extractZip(symbolsZip, symbolsUnzipDir);

            // Step 3: Find the "symbols" directory dynamically within the unzipped content.
            // This avoids hardcoding paths like "out/target/product/{product}/symbols".
            File libPath = FileUtil.findDirectory("symbols", symbolsUnzipDir);

            if (libPath != null && libPath.exists()) {
                CLog.i("Running binary_cache_builder with libPath: %s", libPath.getAbsolutePath());
                CommandResult result =
                        runUtil.runTimedCmd(
                                mPostProcessorTimeout,
                                mCacheBuilderBinary.getAbsolutePath(),
                                "-lib",
                                libPath.getAbsolutePath(),
                                "-i",
                                profilingData.getAbsolutePath());

                if (result == null || !CommandStatus.SUCCESS.equals(result.getStatus())) {
                    CLog.e(
                            "binary_cache_builder failed. Stderr: %s",
                            result == null ? "null" : result.getStderr());
                } else {
                    CLog.i("Successfully populated 'binary_cache' folder.");
                }
            } else {
                CLog.e(
                        "Could not find a 'symbols' directory within the unzipped artifact: %s",
                        symbolsUnzipDir.getAbsolutePath());
            }
        } catch (IOException e) {
            CLog.e("IO error during binary cache building", e);
        }
    }

    /** Executes pprof_proto_generator to produce the final pprof profile. */
    private void runPprofProtoGenerator(
            File profilingData,
            File processingDir,
            IRunUtil runUtil,
            TestDescription testDescription) {
        if (mPostProcessorBinary == null || !mPostProcessorBinary.exists()) {
            mPostProcessorBinary = getFileFromTestArtifacts(mPostProcessorName);
        }
        if (mPostProcessorBinary == null) {
            CLog.e("Failed to locate %s binary.", mPostProcessorName);
            return;
        }
        FileUtil.chmodGroupRWX(mPostProcessorBinary);

        String fileName =
                (testDescription != null)
                        ? String.format(
                                "%s%s_%s",
                                SIMPLEPERF_PPROF_PREFIX,
                                testDescription.getClassName(),
                                testDescription.getTestName())
                        : String.format("%srun", SIMPLEPERF_PPROF_PREFIX);
        File pprofOutputFile = new File(processingDir, fileName);

        List<String> command = new ArrayList<>();
        command.add(mPostProcessorBinary.getAbsolutePath());
        command.add("-i");
        command.add(profilingData.getAbsolutePath());
        command.add("-o");
        command.add(pprofOutputFile.getAbsolutePath());

        CLog.i("Running pprof_proto_generator on: %s", profilingData.getName());
        CommandResult result =
                runUtil.runTimedCmd(mPostProcessorTimeout, command.toArray(new String[0]));

        if (result != null && CommandStatus.SUCCESS.equals(result.getStatus())) {
            CLog.i("Successfully generated pprof profile: %s", pprofOutputFile.getName());
            try (InputStreamSource source = new FileInputStreamSource(pprofOutputFile, true)) {
                testLog(pprofOutputFile.getName(), LogDataType.PB, source);
            }
        } else {
            CLog.e(
                    "Failed to generate pprof profile. Stderr: %s",
                    result == null ? "null" : result.getStderr());
        }
    }

    @VisibleForTesting
    File getFileFromTestArtifacts(String fileName) {
        if (mTestArtifactFilePathMap.containsKey(fileName)) {
            return mTestArtifactFilePathMap.get(fileName);
        }

        File resolvedFile = SearchArtifactUtil.searchFile(fileName, true);
        if (resolvedFile == null || !resolvedFile.exists()) {
            CLog.e("Failed to retrieve file %s from test artifacts", fileName);
            return null;
        }

        CLog.i("Using file %s from %s", fileName, resolvedFile.getAbsolutePath());
        mTestArtifactFilePathMap.put(fileName, resolvedFile);
        return resolvedFile;
    }

    @VisibleForTesting
    File createProcessingDir() throws IOException {
        return FileUtil.createTempDir("simpleperf_processing");
    }

    @VisibleForTesting
    IRunUtil createRunUtil() {
        return new RunUtil();
    }

    /** Helper to retrieve the primary build information for the current invocation. */
    @VisibleForTesting
    IBuildInfo getBuildInfo() {
        if (CurrentInvocation.getInvocationContext() != null
                && !CurrentInvocation.getInvocationContext().getBuildInfos().isEmpty()) {
            return CurrentInvocation.getInvocationContext().getBuildInfos().get(0);
        }
        return null;
    }

    @Override
    protected DataType getMetricType() {
        return DataType.RAW;
    }
}
