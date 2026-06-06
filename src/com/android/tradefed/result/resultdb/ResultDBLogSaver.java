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
package com.android.tradefed.result.resultdb;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.TestInvocation;
import com.android.tradefed.invoker.tracing.CloseableTraceScope;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.ILogSaver;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.result.LogFileSaver;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.GCSFileUploader;
import com.android.tradefed.util.RunInterruptedException;
import com.android.tradefed.util.RunUtil;
import com.android.tradefed.util.StreamUtil;
import com.android.tradefed.util.executor.ParallelDeviceExecutor;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** A class that saves log files directly to Google Cloud Storage (GCS) for partner runs. */
@OptionClass(alias = "resultdb-log-saver")
public class ResultDBLogSaver implements ILogSaver {

    private static final long UPLOAD_THREAD_JOIN_TIMEOUT_MS = 10 * 60 * 1000;
    private static final long DEFAULT_PERIODIC_UPLOAD_FREQ_MS = 2 * 60 * 1000;

    private final File mLogRootPath =
            new File(System.getProperty("java.io.tmpdir"), "stage-resultdb-api");

    private LogFileSaver mLogFileSaver = null;
    private String mGcsBasePath = null;
    private boolean mInitialized = false;

    /**
     * A counter to control access to methods which modify this class's directories. Acting as a
     * non-blocking reentrant lock, this int blocks access to sharded child invocations from
     * attempting to create or delete directories.
     */
    private int mShardingLock = 0;

    /** Thread in charge of uploading files. */
    private UploadThread mUploadThread = null;

    /** Track if the object has reach the end of its lifecycle */
    private boolean mLifecycleDone = false;

    private final Map<String, String> mFilePathToGcsUriMap = new ConcurrentHashMap<>();
    private final Set<String> mUploadedLogs = Collections.synchronizedSet(new LinkedHashSet<>());
    private String mModuleName = null;
    private File mHostLogFile = null;

    @Override
    public void init(IInvocationContext context) {
        mGcsBasePath = context.getAttribute("resultdb_gcs_base_path");
        if (Strings.isNullOrEmpty(mGcsBasePath)) {
            CLog.i("resultdb_gcs_base_path is not set. ResultDBLogSaver is disabled.");
            return;
        }
        mInitialized = true;

        // Early staging initialization to avoid NPEs if saveLogData is called before
        // invocationStarted. Passing null buildInfo to LogFileSaver is safe and will stage files
        // directly under the staging root directory without invocation subfolders.
        synchronized (this) {
            if (mLogFileSaver == null) {
                mLogFileSaver = new LogFileSaver(mLogRootPath);
            }
        }
        CLog.i("ResultDBLogSaver initialized successfully with GCS base path: %s", mGcsBasePath);
    }

    @Override
    public void invocationStarted(IInvocationContext context) {
        if (!mInitialized) {
            return;
        }

        IBuildInfo buildInfo = context.getBuildInfos().get(0);
        synchronized (this) {
            if (mShardingLock == 0) {
                if (mLogFileSaver == null) {
                    mLogFileSaver = new LogFileSaver(buildInfo, mLogRootPath);
                }
                CLog.i(
                        "ResultDBLogSaver: Staging logs locally in directory: %s",
                        mLogFileSaver.getFileDir().getAbsolutePath());
            }
            mShardingLock++;
        }

        mUploadThread = new UploadThread(DEFAULT_PERIODIC_UPLOAD_FREQ_MS);
        mUploadThread.start();
    }

    @Override
    public void invocationEnded(long elapsedTime) {
        if (!mInitialized) {
            return;
        }
        mLifecycleDone = true;

        CLog.i("ResultDBLogSaver invocation ended. Finalizing GCS uploads...");
        try (CloseableTraceScope ignored =
                new CloseableTraceScope("resultdb-log-saver:invocationEnded")) {
            waitForUploadThread();

            List<String> stagedPaths = listStagedFiles(mLogFileSaver.getFileDir());
            if (stagedPaths == null || stagedPaths.isEmpty()) {
                cleanupLogDir();
                CLog.i("ResultDBLogSaver: No remaining staged files to upload.");
                return;
            }

            CLog.i(
                    "ResultDBLogSaver: Uploading %d remaining staged files in parallel...",
                    stagedPaths.size());

            int poolSize = Math.min(stagedPaths.size(), 50);
            ParallelDeviceExecutor<Boolean> executor = new ParallelDeviceExecutor<>(poolSize);
            List<Callable<Boolean>> callableTasks = new ArrayList<>();
            for (String stagedPath : stagedPaths) {
                mUploadedLogs.add(stagedPath);
                callableTasks.add(
                        () -> {
                            uploadFile(stagedPath);
                            return true;
                        });
            }
            executor.invokeAll(callableTasks, 0L, TimeUnit.MINUTES);

            cleanupLogDir();
        }
    }

    private void cleanupLogDir() {
        synchronized (this) {
            if (--mShardingLock == 0) {
                File stagingDir = mLogFileSaver.getFileDir();
                List<String> remainingPaths = listStagedFiles(stagingDir);
                if (remainingPaths != null && remainingPaths.isEmpty()) {
                    FileUtil.recursiveDelete(stagingDir);
                }
            }
            if (mShardingLock < 0) {
                CLog.w(
                        "Sharding lock exited more times than entered, possible "
                                + "unbalanced invocationStarted/Ended calls");
            }
        }
    }

    @Override
    public LogFile saveLogData(String dataName, LogDataType dataType, InputStream dataStream)
            throws IOException {
        if (!mInitialized) {
            return new LogFile("", "", dataType);
        }

        File log = null;
        try {
            // Special handling for host logs:
            // Throughout the invocation, Tradefed stages an early host log file (TRADEFED_LOG_NAME)
            // locally (tracked in mHostLogFile). At the very end of the invocation, after all test
            // reporting is completed, the framework outputs final metrics and shutdown logs as a
            // separate stream (TRADEFED_END_HOST_LOG).
            // Instead of uploading this final stream as a separate scattered file, we directly
            // append its contents to the physical staged TRADEFED_LOG_NAME file. This guarantees
            // that the final uploaded host log file in GCS is completely whole and contains all the
            // crucial post-invocation shutdown logs.
            if (TestInvocation.TRADEFED_END_HOST_LOG.equals(dataName) && mHostLogFile != null) {
                if (mHostLogFile.exists()) {
                    try (OutputStream output = new FileOutputStream(mHostLogFile, true)) {
                        StreamUtil.copyStreams(dataStream, output);
                    }
                    if (dataStream.markSupported()) {
                        dataStream.reset();
                    } else if (dataStream instanceof FileInputStream) {
                        ((FileInputStream) dataStream).getChannel().position(0L);
                    }
                }
            }

            log = mLogFileSaver.saveLogData(dataName, dataType, dataStream);
            String gcsUri = calculateGcsUri(log.getName());
            CLog.d(
                    "ResultDBLogSaver: Staged file '%s' locally at %s. Target GCS URI: %s",
                    dataName, log.getAbsolutePath(), gcsUri);

            mFilePathToGcsUriMap.put(log.getAbsolutePath(), gcsUri);

            return new LogFile(
                    log.getAbsolutePath(), gcsUri, dataType.isCompressed(), dataType, log.length());
        } finally {
            if (TestInvocation.TRADEFED_LOG_NAME.equals(dataName) && mHostLogFile == null) {
                mHostLogFile = log;
            }
            if (mLifecycleDone) {
                if (log != null) {
                    mUploadedLogs.add(log.getAbsolutePath());
                    uploadFile(log.getAbsolutePath());
                    FileUtil.recursiveDelete(mLogFileSaver.getFileDir());
                }
            }
        }
    }

    @Override
    public LogFile saveLogFile(String dataName, LogDataType dataType, File fileToLog)
            throws IOException {
        if (!mInitialized) {
            return new LogFile("", "", dataType);
        }

        File log = null;
        try {
            log = mLogFileSaver.saveLogFile(dataName, dataType, fileToLog);
            String gcsUri = calculateGcsUri(log.getName());
            CLog.d(
                    "ResultDBLogSaver: Staged file '%s' locally at %s (hardlinked). Target GCS URI:"
                            + " %s",
                    dataName, log.getAbsolutePath(), gcsUri);

            mFilePathToGcsUriMap.put(log.getAbsolutePath(), gcsUri);

            return new LogFile(
                    log.getAbsolutePath(), gcsUri, dataType.isCompressed(), dataType, log.length());
        } finally {
            if (mLifecycleDone) {
                if (log != null) {
                    mUploadedLogs.add(log.getAbsolutePath());
                    uploadFile(log.getAbsolutePath());
                    FileUtil.recursiveDelete(mLogFileSaver.getFileDir());
                }
            }
        }
    }

    @Override
    public LogFile getLogReportDir() {
        if (!mInitialized) {
            return new LogFile("", "", LogDataType.DIR);
        }
        String base = sanitizeGcsPath(mGcsBasePath);
        return new LogFile(
                mLogFileSaver.getFileDir().getAbsolutePath(), "gs://" + base, LogDataType.DIR);
    }

    @Override
    public void testModuleStarted(IInvocationContext context) {
        if (!mInitialized) {
            return;
        }
        String moduleName = context.getConfigurationDescriptor().getModuleName();
        if (moduleName != null) {
            mModuleName = moduleName;
        }
    }

    @Override
    public void testModuleEnded() {
        if (!mInitialized) {
            return;
        }
        mModuleName = null;
    }

    private String calculateGcsUri(String fileName) {
        String base = sanitizeGcsPath(mGcsBasePath);
        String module = mModuleName;
        String folder = !Strings.isNullOrEmpty(module) ? module : "invocation";
        return String.format("gs://%s/%s/%s", base, folder, fileName);
    }

    private static String sanitizeGcsPath(String path) {
        if (path.startsWith("gs://")) {
            path = path.substring(5);
        }
        if (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    private void uploadFile(String filePath) {
        String gcsUri = mFilePathToGcsUriMap.get(filePath);
        if (gcsUri == null) {
            CLog.e("No target GCS URI mapped for file: %s", filePath);
            return;
        }

        CLog.i("ResultDBLogSaver: Uploading staged file %s to GCS: %s ...", filePath, gcsUri);
        try (CloseableTraceScope ignored =
                new CloseableTraceScope("resultdb-gcs-upload:" + new File(filePath).getName())) {
            uploadFileToGCS(filePath, gcsUri);
            FileUtil.deleteFile(new File(filePath));
            CLog.i(
                    "ResultDBLogSaver: Successfully uploaded and cleaned up staged file %s.",
                    filePath);
        } catch (IOException e) {
            CLog.e("Failed to upload %s to GCS at %s", filePath, gcsUri);
            CLog.e(e);
        }
    }

    /**
     * Uploads a staged file to GCS using {@link GCSFileUploader}.
     *
     * <p>This method is package-private (instead of private) to allow overriding in unit tests to
     * mock GCS uploads and avoid real network dependencies.
     *
     * @param filePath The absolute local path of the staged file.
     * @param gcsUri The target GCS URI of the file (e.g., gs://bucket/path/to/file).
     * @throws IOException If the GCS upload fails.
     */
    void uploadFileToGCS(String filePath, String gcsUri) throws IOException {
        String pathWithoutScheme = gcsUri.substring(5);
        int firstSlash = pathWithoutScheme.indexOf('/');
        if (firstSlash == -1) {
            throw new IllegalArgumentException("Invalid GCS URI: " + gcsUri);
        }
        String bucketName = pathWithoutScheme.substring(0, firstSlash);
        String gcsFilename = pathWithoutScheme.substring(firstSlash + 1);

        GCSFileUploader uploader = new GCSFileUploader();
        File f = new File(filePath);
        try (InputStream is = new FileInputStream(f)) {
            String contentType = FileUtil.getContentType(filePath);
            uploader.uploadFile(bucketName, gcsFilename, is, contentType, false);
        }
    }

    private List<String> listStagedFiles(File parentDir) {
        final File[] files = parentDir.listFiles();
        if (files == null) {
            return null;
        }

        List<String> paths = new LinkedList<>();
        for (File file : files) {
            String filepath = file.getAbsolutePath();
            if (!mUploadedLogs.contains(filepath)) {
                paths.add(filepath);
            }
        }
        return paths;
    }

    @VisibleForTesting
    class UploadThread extends Thread {
        private boolean mCancel = false;
        private final long mFrequency;

        public UploadThread(long frequency) {
            setDaemon(true);
            setName("ResultDBLogSaver-UploadThread");
            mFrequency = frequency;
        }

        @Override
        public void run() {
            RunUtil.getDefault().allowInterrupt(true);
            while (!mCancel) {
                List<String> stagedPaths = listStagedFiles(mLogFileSaver.getFileDir());
                if (stagedPaths != null && !stagedPaths.isEmpty()) {
                    RunUtil.getDefault().allowInterrupt(false);
                    int poolSize = Math.min(stagedPaths.size(), 50);
                    ParallelDeviceExecutor<Boolean> executor =
                            new ParallelDeviceExecutor<>(poolSize);
                    List<Callable<Boolean>> callableTasks = new ArrayList<>();
                    for (String stagedPath : stagedPaths) {
                        if (mCancel) {
                            return;
                        }
                        // mark this log file as handled for upload, so that it's not
                        // considered for upload during next rounds of periodic upload.
                        mUploadedLogs.add(stagedPath);
                        callableTasks.add(
                                () -> {
                                    uploadFile(stagedPath);
                                    return true;
                                });
                    }
                    executor.invokeAll(callableTasks, 0L, TimeUnit.MINUTES);
                }

                try {
                    RunUtil.getDefault().allowInterrupt(true);
                    if (mCancel) {
                        return;
                    }
                    RunUtil.getDefault().sleep(mFrequency);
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
            RunUtil.getDefault().interrupt(this, "Canceling ResultDB GCS upload thread");
        }
    }

    @VisibleForTesting
    void waitForUploadThread() {
        if (mUploadThread != null) {
            mUploadThread.cancel();
            try {
                CLog.d("Waiting for the periodic upload thread.");
                mUploadThread.join(UPLOAD_THREAD_JOIN_TIMEOUT_MS);
                CLog.d("Done waiting for the periodic upload thread.");
            } catch (InterruptedException e) {
                CLog.e(e);
            }
        }
    }
}
