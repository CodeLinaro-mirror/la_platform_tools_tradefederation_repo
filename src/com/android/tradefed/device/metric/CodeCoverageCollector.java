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

package com.android.tradefed.device.metric;

import static com.android.tradefed.testtype.coverage.CoverageOptions.Toolchain.CLANG;

import static com.google.common.base.Verify.verifyNotNull;
import static com.google.common.io.Files.getNameWithoutExtension;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IConfigurationReceiver;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.logger.CurrentInvocation;
import com.android.tradefed.invoker.tracing.CloseableTraceScope;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.result.FileInputStreamSource;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.testtype.coverage.CoverageOptions;
import com.android.tradefed.util.AdbRootElevator;
import com.android.tradefed.util.ClangProfileIndexer;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.JavaCodeCoverageFlusher;
import com.android.tradefed.util.NativeCodeCoverageFlusher;
import com.android.tradefed.util.ProcessInfo;
import com.android.tradefed.util.PsParser;
import com.android.tradefed.util.RunUtil;
import com.android.tradefed.util.TarUtil;
import com.android.tradefed.util.ZipUtil;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Splitter;
import com.google.common.base.Strings;

import org.jacoco.core.data.ExecutionData;
import org.jacoco.core.data.ExecutionDataReader;
import org.jacoco.core.data.ExecutionDataWriter;
import org.jacoco.core.data.SessionInfoStore;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * A {@link com.android.tradefed.device.metric.BaseDeviceMetricCollector} that will pull Java and
 * native coverage measurements off of the device and log them as test artifacts.
 */
public final class CodeCoverageCollector extends BaseDeviceMetricCollector
        implements IConfigurationReceiver {

    public static final String COVERAGE_MEASUREMENT_KEY = "coverageFilePath";
    public static final String COVERAGE_DIRECTORY = "/data/misc/trace";
    public static final String FIND_COVERAGE_FILES =
            String.format("find %s -name '*.ec'", COVERAGE_DIRECTORY);
    public static final String COMPRESS_COVERAGE_FILES =
            String.format("%s | tar -czf - -T - 2>/dev/null", FIND_COVERAGE_FILES);

    // Finds .profraw files and compresses those files only. Stores the full
    // path of the file on the device.
    private static final String ZIP_CLANG_FILES_COMMAND_FORMAT =
            "find %s -name '*.profraw' | tar -czf - -T - 2>/dev/null";

    // Deletes .profraw files in the directory.
    private static final String DELETE_COVERAGE_FILES_COMMAND_FORMAT =
            "find %s -name '*.profraw' -delete";

    private Map<Long, ExecutionData> mJavaExecutionDataMap;
    private SessionInfoStore mJavaSessionInfoStore;

    private JavaCodeCoverageFlusher mJavaFlusher;

    private IRunUtil mRunUtil = RunUtil.getDefault();
    private NativeCodeCoverageFlusher mClangFlusher;
    private File mLlvmProfileTool;

    private IConfiguration mConfiguration;
    // Timeout for pulling cross-process coverage files from the device, in milliseconds.
    private long mTimeoutMilli = 20 * 60 * 1000;
    private int mTestCount = 0;

    @Override
    public void onTestRunStart(DeviceMetricData runData, int testCount) {
        // Capture the test count at the start of the run
        mTestCount = testCount;
    }

    @Override
    public void extraInit(IInvocationContext context, ITestInvocationListener listener)
            throws DeviceNotAvailableException {
        super.extraInit(context, listener);

        verifyNotNull(mConfiguration);
        setCoverageOptions(mConfiguration.getCoverageOptions());

        boolean initJavaCoverage = isJavaCoverageEnabled();
        boolean initClangCoverage = isClangCoverageEnabled();

        if (!initJavaCoverage && !initClangCoverage) {
            return;
        }

        if (mConfiguration.getCoverageOptions().shouldResetCoverageBeforeTest()) {
            for (ITestDevice device : getRealDevices()) {
                try (AdbRootElevator adbRoot = new AdbRootElevator(device)) {
                    if (initJavaCoverage) {
                        getJavaCoverageFlusher(device).resetCoverage();
                    }
                    if (initClangCoverage) {
                        getNativeCoverageFlusher(device).deleteCoverageMeasurements();
                    }
                }
            }
        }
    }

    @Override
    public void setConfiguration(IConfiguration configuration) {
        mConfiguration = configuration;
    }

    @Override
    public void rebootEnded(ITestDevice device) throws DeviceNotAvailableException {
        if (isClangCoverageEnabled()
                && mConfiguration.getCoverageOptions().shouldResetCoverageBeforeTest()) {
            getNativeCoverageFlusher(device).deleteCoverageMeasurements();
        }
    }

    @Override
    public void onTestRunEnd(DeviceMetricData runData, final Map<String, Metric> runMetrics)
            throws DeviceNotAvailableException {
        // Return early if no tests were expected in this run
        if (mTestCount == 0) {
            CLog.d("Skip coverage collection because no tests were ran.");
            return;
        }

        if (!isJavaCoverageEnabled() && !isClangCoverageEnabled()) {
            return;
        }

        String testCoveragePath = null;

        if (isJavaCoverageEnabled()) {
            // Get the path of the coverage measurement on the device.
            Metric devicePathMetric = runMetrics.get(COVERAGE_MEASUREMENT_KEY);
            if (devicePathMetric == null) {
                CLog.d("No Java code coverage measurement.");
            } else {
                testCoveragePath = devicePathMetric.getMeasurements().getSingleString();
                if (testCoveragePath == null) {
                    CLog.d("No Java code coverage measurement.");
                }
            }
        }

        for (ITestDevice device : getRealDevices()) {
            collectCoverageFromDevice(device, testCoveragePath);
        }

        // Log the merged coverage data file if the flag is set.
        if (shouldMergeCoverage() && (mJavaExecutionDataMap != null)) {
            File mergedCoverage = null;
            try {
                mergedCoverage = FileUtil.createTempFile("merged_java_coverage", ".ec");
                try (OutputStream out =
                        new BufferedOutputStream(new FileOutputStream(mergedCoverage))) {
                    ExecutionDataWriter writer = new ExecutionDataWriter(out);
                    for (ExecutionData data : mJavaExecutionDataMap.values()) {
                        writer.visitClassExecution(data);
                    }
                    if (mJavaSessionInfoStore != null) {
                        mJavaSessionInfoStore.accept(writer);
                    }
                }
                logJavaCoverageMeasurement(mergedCoverage);
            } catch (IOException e) {
                CLog.e("Failed to save merged coverage data.");
                CLog.e(e);
            } finally {
                mJavaExecutionDataMap = null;
                mJavaSessionInfoStore = null;
                FileUtil.deleteFile(mergedCoverage);
            }
        }
    }

    private void collectCoverageFromDevice(ITestDevice device, String testCoveragePath)
            throws DeviceNotAvailableException {
        try (AdbRootElevator adbRoot = new AdbRootElevator(device)) {
            flushCoverage(device);

            if (isJavaCoverageEnabled()) {
                collectJavaCoverage(device, testCoveragePath);
            }
            if (isClangCoverageEnabled()) {
                collectClangCoverage(device);
            }
        }
    }

    private boolean isCoverageFlushEnabled() {
        IInvocationContext moduleContext = CurrentInvocation.getModuleContext();
        if (moduleContext != null && moduleContext.getAttributes() != null) {
            List<String> values = moduleContext.getAttributes().get("coverage-flush");
            if (values != null && !values.isEmpty()) {
                return Boolean.parseBoolean(values.get(0));
            }
        }
        return mConfiguration.getCoverageOptions().isCoverageFlushEnabled();
    }

    private void flushCoverage(ITestDevice device) throws DeviceNotAvailableException {
        if (isJavaCoverageEnabled()) {
            getJavaCoverageFlusher(device).forceCoverageFlushSystemServer();
        }

        try (CloseableTraceScope ignored = new CloseableTraceScope("forceCoverageFlush")) {
            if (isCoverageFlushEnabled()) {
                if (isClangCoverageEnabled()) {
                    CLog.i(
                            "Flushing native coverage for module '%s' on device %s",
                            getModuleName(), device.getSerialNumber());
                    getNativeCoverageFlusher(device).forceCoverageFlush();
                }
            } else {
                CLog.i(
                        "Coverage flush is disabled for module '%s', skipping native flush on"
                                + " device %s",
                        getModuleName(), device.getSerialNumber());
            }
        }
    }

    private void collectJavaCoverage(ITestDevice device, String testCoveragePath)
            throws DeviceNotAvailableException {
        // Pull and log the test coverage file.
        if (testCoveragePath != null) {
            if (!new File(testCoveragePath).isAbsolute()) {
                testCoveragePath = "/sdcard/googletest/internal_use/" + testCoveragePath;
            }
            File testCoverage = null;
            try {
                testCoverage = device.pullFile(testCoveragePath);
            } catch (DeviceNotAvailableException e) {
                CLog.e(
                        String.format(
                                "Failed to pull %s because device was not available.",
                                testCoveragePath),
                        e);
            }
            if (testCoverage == null) {
                // Log a warning only, since multi-device tests will not have this
                // file on all devices.
                CLog.w("Failed to pull test coverage file %s from the device.", testCoveragePath);
            } else {
                try {
                    saveJavaCoverageMeasurement(testCoverage);
                } finally {
                    FileUtil.deleteFile(testCoverage);
                }
            }
        }

        File coverageTarGz = null;
        File untarDir = null;
        try {
            // Stream compressed coverage measurements from /data/misc/trace to the
            // host.
            coverageTarGz = FileUtil.createTempFile("java_coverage", ".tar.gz");
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(coverageTarGz))) {
                CommandResult result =
                        device.executeShellV2Command(
                                COMPRESS_COVERAGE_FILES,
                                null,
                                out,
                                mTimeoutMilli,
                                TimeUnit.MILLISECONDS,
                                1);
                if (!CommandStatus.SUCCESS.equals(result.getStatus())) {
                    throw new IOException(result.toString());
                }
            }

            // Decompress the files and log the measurements.
            try (CloseableTraceScope ignored = new CloseableTraceScope("extractTarGzipToTemp")) {
                untarDir = TarUtil.extractTarGzipToTemp(coverageTarGz, "java_coverage");
                for (String coveragePath : FileUtil.findFiles(untarDir, ".*\\.ec")) {
                    saveJavaCoverageMeasurement(new File(coveragePath));
                }
            }
        } catch (IOException e) {
            CLog.e("Failed to stream coverage data from the device");
            CLog.e(e);
        } finally {
            FileUtil.deleteFile(coverageTarGz);
            FileUtil.recursiveDelete(untarDir);

            // Clean up device coverage files.
            cleanUpDeviceCoverageFiles(device);
        }
    }

    private void collectClangCoverage(ITestDevice device) throws DeviceNotAvailableException {
        try {
            logNativeCoverageMeasurement(device, generateNativeMeasurementFileName());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @VisibleForTesting
    void setJavaCoverageFlusher(JavaCodeCoverageFlusher flusher) {
        mJavaFlusher = flusher;
    }

    @VisibleForTesting
    void setClangFlusherRunUtil(IRunUtil runUtil) {
        mRunUtil = runUtil;
        if (mClangFlusher != null) {
            mClangFlusher.setRunUtil(runUtil);
        }
    }

    private JavaCodeCoverageFlusher getJavaCoverageFlusher(ITestDevice device) {
        if (mJavaFlusher == null) {
            mJavaFlusher =
                    new JavaCodeCoverageFlusher(
                            device, mConfiguration.getCoverageOptions().getCoverageProcesses());
        }
        return mJavaFlusher;
    }

    /** Saves Java coverage file data. */
    private void saveJavaCoverageMeasurement(File coverageFile) {
        if (shouldMergeCoverage()) {
            if (mJavaExecutionDataMap == null) {
                mJavaExecutionDataMap = new HashMap<>();
                mJavaSessionInfoStore = new SessionInfoStore();
            }
            try (InputStream in = new BufferedInputStream(new FileInputStream(coverageFile))) {
                loadJavaExecutionData(in, mJavaExecutionDataMap, mJavaSessionInfoStore);
            } catch (Exception e) {
                CLog.w(
                        "Failed to load coverage measurement %s. Uploading to AnTS anyway to"
                                + " guarantee data completeness.",
                        coverageFile);
                CLog.w(e);
                // Log with a unique suffix to ease filtering during analysis and debugging.
                logJavaCoverageMeasurement(coverageFile, "_incompatible_runtime_coverage");
            }
        } else {
            logJavaCoverageMeasurement(coverageFile);
        }
    }

    private void loadJavaExecutionData(
            InputStream inputStream,
            Map<Long, ExecutionData> executionDataMap,
            SessionInfoStore sessionInfoStore)
            throws IOException {
        ExecutionDataReader reader = new ExecutionDataReader(inputStream);
        reader.setSessionInfoVisitor(
                sessionInfoStore != null ? sessionInfoStore : new SessionInfoStore());
        boolean resolveConflicts = shouldResolveJacocoNameConflicts();
        reader.setExecutionDataVisitor(
                data ->
                        executionDataMap.merge(
                                data.getId(),
                                (ExecutionData) data,
                                (existingData, newData) ->
                                        mergeExecutionData(
                                                existingData, newData, resolveConflicts)));
        reader.read();
    }

    private static ExecutionData mergeExecutionData(
            ExecutionData existingData, ExecutionData newData, boolean resolveConflicts) {
        // Happy path: names match, or name conflict resolution is disabled.
        if (!resolveConflicts || existingData.getName().equals(newData.getName())) {
            existingData.merge(newData);
            return existingData;
        }

        // Collision path: names differ due to class name mismatch or NUL corruption.
        if (isValidName(existingData.getName())) {
            // Keep existing valid name, fix newData to match so merge() won't throw on name.
            newData =
                    new ExecutionData(
                            existingData.getId(), existingData.getName(), getProbes(newData));
        } else {
            // Existing name is invalid, promote the new one.
            existingData =
                    new ExecutionData(
                            existingData.getId(), newData.getName(), getProbes(existingData));
        }
        existingData.merge(newData);
        return existingData;
    }

    private static Method sProbesMethod;

    private static synchronized Method getProbesMethod() {
        if (sProbesMethod == null) {
            try {
                sProbesMethod = ExecutionData.class.getMethod("getProbesCopy");
            } catch (NoSuchMethodException e) {
                try {
                    sProbesMethod = ExecutionData.class.getMethod("getProbes");
                } catch (NoSuchMethodException ex) {
                    throw new IllegalStateException(
                            "Neither getProbesCopy nor getProbes found on ExecutionData", ex);
                }
            }
        }
        return sProbesMethod;
    }

    private static boolean[] getProbes(ExecutionData data) {
        try {
            return (boolean[]) getProbesMethod().invoke(data);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to get probes from ExecutionData", e);
        }
    }

    private static boolean isValidName(String name) {
        if (Strings.isNullOrEmpty(name)) {
            return false;
        }
        return !name.chars().allMatch(c -> c == '\u0000');
    }

    /** Logs files as Java coverage measurements. */
    private void logJavaCoverageMeasurement(File coverageFile) {
        logJavaCoverageMeasurement(coverageFile, "_runtime_coverage");
    }

    /** Logs files as Java coverage measurements with a custom suffix. */
    private void logJavaCoverageMeasurement(File coverageFile, String suffix) {
        try (FileInputStreamSource source = new FileInputStreamSource(coverageFile, true)) {
            testLog(
                    generateJavaMeasurementFileName(coverageFile, suffix),
                    LogDataType.COVERAGE,
                    source);
        }
    }

    /** Generate the .ec file prefix in format "$moduleName_MODULE_$runName". */
    private String generateJavaMeasurementFileName(File coverageFile) {
        return generateJavaMeasurementFileName(coverageFile, "_runtime_coverage");
    }

    /**
     * Generate the .ec file prefix in format "$moduleName_MODULE_$runName" with a custom suffix.
     */
    private String generateJavaMeasurementFileName(File coverageFile, String suffix) {
        String moduleName = Strings.nullToEmpty(getModuleName());
        if (moduleName.length() > 0) {
            moduleName += "_MODULE_";
        }
        return moduleName
                + getRunName()
                + "_"
                + getNameWithoutExtension(coverageFile.getName())
                + suffix;
    }

    /** Cleans up .ec files in /data/misc/trace. */
    private void cleanUpDeviceCoverageFiles(ITestDevice device) throws DeviceNotAvailableException {
        List<Integer> activePids = getRunningProcessIds(device);

        String fileList = device.executeShellCommand(FIND_COVERAGE_FILES);
        List<String> filesToDelete = new ArrayList<>();
        List<String> allFiles = Splitter.on('\n').omitEmptyStrings().splitToList(fileList);
        for (String devicePath : allFiles) {
            if (devicePath.endsWith(".mm.ec")) {
                // Check if the process was still running. The file will have the format
                // /data/misc/trace/jacoco-XXXXX.mm.ec where XXXXX is the process id.
                int start = devicePath.indexOf('-') + 1;
                int end = devicePath.indexOf('.');
                try {
                    int pid = Integer.parseInt(devicePath.substring(start, end));
                    if (!activePids.contains(pid)) {
                        filesToDelete.add(devicePath);
                    }
                } catch (NumberFormatException e) {
                    CLog.w("Failed to parse PID from filename %s. Skipping deletion.", devicePath);
                }
            } else {
                filesToDelete.add(devicePath);
            }
        }
        deleteCoverageFiles(device, filesToDelete);
        CLog.d(
                "Deleted %d coverage files from the device. %d files were not deleted.",
                filesToDelete.size(),
                allFiles.size() - filesToDelete.size());
    }

    /**
     * Deletes files on the device using 'rm -rf'.
     *
     * <p>If the number of files is large, it will split the deletion into multiple commands to
     * avoid exceeding the maximum argument length (ARG_MAX).
     */
    private void deleteCoverageFiles(ITestDevice device, List<String> filesToDelete)
            throws DeviceNotAvailableException {
        if (filesToDelete.isEmpty()) {
            return;
        }

        long argMax = getArgMaxBytes(device);
        List<String> currentBatch = new ArrayList<>();
        long currentBatchLength = 4; // Length of "-rf "

        for (String file : filesToDelete) {
            // Check if adding this file (plus a space) would exceed argMax.
            if (currentBatchLength + file.length() + 1 > argMax && !currentBatch.isEmpty()) {
                device.executeShellCommand("rm -rf " + String.join(" ", currentBatch));
                currentBatch.clear();
                currentBatchLength = 4;
            }
            currentBatch.add(file);
            currentBatchLength += file.length() + 1;
        }

        if (!currentBatch.isEmpty()) {
            device.executeShellCommand("rm -rf " + String.join(" ", currentBatch));
        }
    }

    private long getArgMaxBytes(ITestDevice device) {
        try {
            // Remaining bytes for arguments:
            // ARG_MAX - env_bytes - (num_env_vars * pointer_size) - safety_margin
            // safety_margin is 4KB, which is the typical memory page size on Android.
            String cmd =
                    "echo $(( $(getconf ARG_MAX) - $(env | wc -c) - $(env | wc -l) * 8 - 4096 ))";
            String result = device.executeShellCommand(cmd);
            return Long.parseLong(result);
        } catch (Exception e) {
            return 120000; // Safe 120KB fallback if command fails
        }
    }

    /** Parses the output of `ps -e` to get a list of running process ids. */
    private List<Integer> getRunningProcessIds(ITestDevice device)
            throws DeviceNotAvailableException {
        List<ProcessInfo> processes = PsParser.getProcesses(device.executeShellCommand("ps -e"));
        List<Integer> pids = new ArrayList<>();

        for (ProcessInfo process : processes) {
            pids.add(process.getPid());
        }
        return pids;
    }

    private boolean isJavaCoverageEnabled() {
        return mConfiguration != null
                && mConfiguration.getCoverageOptions().isCoverageEnabled()
                && mConfiguration
                        .getCoverageOptions()
                        .getCoverageToolchains()
                        .contains(CoverageOptions.Toolchain.JACOCO);
    }

    private boolean isClangCoverageEnabled() {
        return mConfiguration != null
                && mConfiguration.getCoverageOptions().isCoverageEnabled()
                && mConfiguration.getCoverageOptions().getCoverageToolchains().contains(CLANG);
    }

    /**
     * Creates a {@link NativeCodeCoverageFlusher} if one does not already exist.
     *
     * @return a NativeCodeCoverageFlusher
     */
    private NativeCodeCoverageFlusher getNativeCoverageFlusher(ITestDevice device) {
        if (mClangFlusher == null) {
            verifyNotNull(mConfiguration);
            mClangFlusher =
                    new NativeCodeCoverageFlusher(device, mConfiguration.getCoverageOptions());
            mClangFlusher.setRunUtil(mRunUtil);
        }
        return mClangFlusher;
    }

    /** Generate the .profdata file prefix in format "$moduleName_MODULE_$runName". */
    private String generateNativeMeasurementFileName() {
        String moduleName = Strings.nullToEmpty(getModuleName());
        if (moduleName.length() > 0) {
            moduleName += "_MODULE_";
        }
        return moduleName + getRunName().replace(' ', '_');
    }

    /**
     * Logs Clang coverage measurements from the device.
     *
     * @param runName name used in the log file
     * @throws DeviceNotAvailableException
     * @throws IOException
     */
    private void logNativeCoverageMeasurement(ITestDevice device, String runName)
            throws DeviceNotAvailableException, IOException {
        Map<String, File> untarDirs = new HashMap<>();
        File profileTool = null;
        File indexedProfileFile = null;
        try {
            Set<String> rawProfileFiles = new HashSet<>();
            for (String devicePath : mConfiguration.getCoverageOptions().getDeviceCoveragePaths()) {
                File coverageTarGz = FileUtil.createTempFile("clang_coverage", ".tar.gz");

                try {
                    // Compress coverage measurements on the device before streaming to the host.
                    try (OutputStream out =
                            new BufferedOutputStream(new FileOutputStream(coverageTarGz))) {
                        device.executeShellV2Command(
                                String.format(
                                        ZIP_CLANG_FILES_COMMAND_FORMAT, devicePath), // Command
                                null, // File pipe as input
                                out, // OutputStream to write to
                                mTimeoutMilli, // Timeout in milliseconds
                                TimeUnit.MILLISECONDS, // Timeout units
                                1); // Retry count
                    }

                    try (CloseableTraceScope ignored =
                            new CloseableTraceScope("extractTarGzipToTemp")) {
                        File untarDir =
                                TarUtil.extractTarGzipToTemp(coverageTarGz, "clang_coverage");
                        untarDirs.put(devicePath, untarDir);
                        rawProfileFiles.addAll(
                                FileUtil.findFiles(
                                        untarDir,
                                        mConfiguration.getCoverageOptions().getProfrawFilter()));
                    }
                } catch (IOException e) {
                    CLog.e("Failed to pull Clang coverage data from %s", devicePath);
                    CLog.e(e);
                } finally {
                    FileUtil.deleteFile(coverageTarGz);
                }
            }

            if (rawProfileFiles.isEmpty()) {
                CLog.i("No Clang code coverage measurements found.");
                return;
            }

            CLog.i("Received %d Clang code coverage measurements.", rawProfileFiles.size());

            ClangProfileIndexer indexer = new ClangProfileIndexer(getProfileTool(), mRunUtil);

            // Create the output file.
            try (CloseableTraceScope ignored = new CloseableTraceScope("indexProfileFiles")) {
                indexedProfileFile =
                        FileUtil.createTempFile(runName + "_clang_runtime_coverage", ".profdata");
                indexer.index(rawProfileFiles, indexedProfileFile);
            }

            try (FileInputStreamSource source =
                    new FileInputStreamSource(indexedProfileFile, true)) {
                testLog(runName + "_clang_runtime_coverage", LogDataType.CLANG_COVERAGE, source);
            }
        } finally {
            // Delete coverage files on the device.
            for (String devicePath : mConfiguration.getCoverageOptions().getDeviceCoveragePaths()) {
                device.executeShellCommand(
                        String.format(DELETE_COVERAGE_FILES_COMMAND_FORMAT, devicePath));
            }
            for (File untarDir : untarDirs.values()) {
                FileUtil.recursiveDelete(untarDir);
            }
            FileUtil.recursiveDelete(mLlvmProfileTool);
            FileUtil.deleteFile(indexedProfileFile);
        }
    }

    /**
     * Retrieves the profile tool and dependencies from the build, and extracts them.
     *
     * @return the directory containing the profile tool and dependencies
     */
    private File getProfileTool() throws IOException {
        // If llvm-profdata-path was set in the Configuration, pass it through. Don't save the path
        // locally since the parent process is responsible for cleaning it up.
        File configurationTool = mConfiguration.getCoverageOptions().getLlvmProfdataPath();
        if (configurationTool != null) {
            return configurationTool;
        }
        if (mLlvmProfileTool != null && mLlvmProfileTool.exists()) {
            return mLlvmProfileTool;
        }

        // Otherwise, try to download llvm-profdata.zip from the build and cache it.
        File profileToolZip = null;
        for (IBuildInfo info : getBuildInfos()) {
            if (info.getFile("llvm-profdata.zip") != null) {
                profileToolZip = info.getFile("llvm-profdata.zip");
                mLlvmProfileTool = ZipUtil.extractZipToTemp(profileToolZip, "llvm-profdata");
                return mLlvmProfileTool;
            }
        }
        return mLlvmProfileTool;
    }

    private boolean shouldMergeCoverage() {
        return mConfiguration != null && mConfiguration.getCoverageOptions().shouldMergeCoverage();
    }

    private boolean shouldResolveJacocoNameConflicts() {
        return mConfiguration != null
                && mConfiguration.getCoverageOptions().shouldResolveJacocoNameConflicts();
    }

    private void setCoverageOptions(CoverageOptions coverageOptions) {
        mTimeoutMilli = coverageOptions.getPullTimeout();
    }
}
