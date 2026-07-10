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
package com.google.android.tradefed.result.teststorage;

import com.android.tradefed.invoker.tracing.CloseableTraceScope;
import com.android.tradefed.log.LogUtil.CLog;

import com.google.api.client.util.Strings;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiException;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.TestArtifactServiceClient;
import com.google.internal.android.testresults.ants.v4.TestArtifactUpdateRequest;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/**
 * Encapsulates a background thread that uploads log associations.
 */
public final class LogAssociationUploader implements ILogAssociationUploader, Runnable {

    /* Max number of concurrent outbound requests to AnTS. */
    private static final int MAX_CONCURRENT_REQUESTS = 50;

    /* The AnTS test artifact service client. */
    private final TestArtifactServiceClient mTestArtifactServiceClient;

    /* The background thread that uploads log associations. */
    private final Thread mUploadThread;

    /* The thread pool used to run the upload futures. */
    private final ExecutorService mExecutorService;

    /* Used to limit the number of concurrent outbound requests to AnTS. */
    private final Semaphore mConcurrentRequestsSemaphore;

    /* Synchronizes access to the mutable state fields below. */
    private final Object mLock = new Object();

    /* The queue of log associations to upload. */
    private final Queue<LogAssociation> mQueue = new ArrayDeque<>();

    /* The list of futures for the in-flight requests. */
    private final List<Future<Void>> mFutures = new ArrayList<>();

    /* Whether the background thread should be cancelled. */
    private volatile boolean mCanceled = false;

    /* Stores any uncaught exception from the background thread. */
    private volatile IOException mUncaughtException = null;

    /* List of listeners to notify when a log association has been uploaded. */
    private ILogAssociationListener mListener = null;

    /**
     * Constructs a new {@link LogAssociationUploader} with default max concurrent requests.
     *
     * @param testArtifactServiceClient The AnTS test artifact service client.
     */
    public LogAssociationUploader(TestArtifactServiceClient testArtifactServiceClient) {
        this(testArtifactServiceClient, MAX_CONCURRENT_REQUESTS);
    }

    /**
     * Constructs a new {@link LogAssociationUploader}.
     *
     * @param testArtifactServiceClient The AnTS test artifact service client.
     * @param maxConcurrentRequests The maximum number of concurrent outbound requests to AnTS.
     */
    public LogAssociationUploader(
            TestArtifactServiceClient testArtifactServiceClient,
            int maxConcurrentRequests) {
        mTestArtifactServiceClient = testArtifactServiceClient;
        mConcurrentRequestsSemaphore = new Semaphore(maxConcurrentRequests);
        mExecutorService = Executors.newFixedThreadPool(maxConcurrentRequests, r -> {
            Thread t = new Thread(r, "AnTS V4 Log Association upload worker thread");
            t.setDaemon(true);
            return t;
        });
        mUploadThread = new Thread(this, "AnTS V4 log association upload thread");
        mUploadThread.setDaemon(true);
        mUploadThread.setUncaughtExceptionHandler((t, e) -> {
            synchronized (mLock) {
                if (mUncaughtException != null) {
                    return;
                }
                mUncaughtException = new IOException(
                        "Uncaught exception in log association uploader thread.", e);
            }
        });
        mUploadThread.start();
    }

    /**
     * Sets the listener to be notified of log association upload completion
     * notifications.
     *
     * To be ensure the upload of a given log association is notified,
     * this method must be called before the enqueue of the given log association
     * is called.
     *
     * @param listener The listener to be notified of log association upload.
     */
    public void setListener(ILogAssociationListener listener) {
        synchronized (mLock) {
            if (listener == null) {
                throw new IllegalArgumentException("listener cannot be null");
            }
            if (mListener != null) {
                throw new IllegalStateException("setListener() has already been called");
            }
            mListener = listener;
        }
    }

    /**
     * Enqueues a list of log associations for upload.
     *
     * @param logAssociations The list of log associations to upload.
     */
    @Override
    public void enqueue(List<LogAssociation> logAssociations) {
        synchronized (mLock) {
            if (mCanceled) {
                throw new IllegalStateException(
                        "Attempted to upload log associations after upload thread was cancelled");
            }
            for (LogAssociation assoc : logAssociations) {
                if (assoc.isTestResultScoped() && Strings.isNullOrEmpty(assoc.getTestResultId())) {
                    // This should never happen - if the test result failed to upload,
                    // the caller should have converted the LogAssociation to be work
                    // unit scoped.
                    throw new IllegalArgumentException(
                            "Log association "
                                    + assoc.getResourceId()
                                    + " for work unit "
                                    + assoc.getWorkUnitId()
                                    + " has specified association to a test result, but the test"
                                    + " result has not been uploaded yet.");
                }
                if (assoc.isSupported()) {
                    mQueue.add(assoc);
                } else {
                    CLog.w("Log saver does not support association for %s", assoc);
                }
            }
            mLock.notifyAll();
        }
    }

    /**
     * Finalizes the upload and releases all resources associated with the background thread.
     * To verify all uploads succeeded, call {@link #waitForUploadsSucceeded()}.
     *
     * This method is idempotent.
     */
    public void close() {
        mCanceled = true;
        synchronized (mLock) {
            mLock.notifyAll();
        }
        try {
            mUploadThread.join();
        } catch (InterruptedException e) {
            throw new RuntimeException(
                    "Interrupted while waiting for log associations to finish uploading.", e);
        } finally {
            mExecutorService.shutdown();
        }
    }

    /**
     * Waits for all log associations to be uploaded and verifies that no exceptions were thrown by
     * the background thread. This method is idempotent. It is guaranteed that when this method
     * returns that:
     * <ul>
     * <li>all log associations which could be uploaded have been uploaded, and
     * <li>that all successful uploads were notified to the configured ILogAssociationListener.
     * </ul>
     *
     * @throws IOException if any error occurred during the upload process.
     */
    public void waitForUploadsSucceeded() throws IOException {
        close();
        if (mUncaughtException != null) {
            throw mUncaughtException;
        }
    }

    /** Implements Runnable.run(). */
    @Override
    public void run() {
        try (CloseableTraceScope start =
                new CloseableTraceScope("ants:logAssociationUploaderRun")) {
            while (!mCanceled) {
                synchronized (mLock) {
                    try {
                        mLock.wait(10000L);
                    } catch (InterruptedException e) {
                        throw e;
                    }
                }
                uploadAssociations();
            }
            uploadAssociations();
            waitForFutures();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Uploads log associations from the queue.
     */
    private void uploadAssociations() throws InterruptedException {
        while (true) {
            LogAssociation association = null;
            ILogAssociationListener listener = null;
            synchronized (mLock) {
                if (!mQueue.isEmpty()) {
                    association = mQueue.poll();
                }
                listener = mListener;
            }
            if (association == null) {
                break;
            }
            var future = uploadAssociation(association, listener);
            synchronized (mLock) {
                mFutures.add(future);
                mFutures.removeIf(Future::isDone);
            }
        }
    }

    /**
     * Uploads a single log association to the Test Artifacts API.
     *
     * @param association The log association to upload.
     * @return A {@link Future} representing the pending upload task.
     * @throws InterruptedException if the thread is interrupted while acquiring a permit.
     */
    private Future<Void> uploadAssociation(LogAssociation association, ILogAssociationListener listener) throws InterruptedException {
        TestArtifactUpdateRequest.Builder builder = TestArtifactUpdateRequest.newBuilder()
                .setInvocationId(association.getInvocationId())
                .setResourceId(association.getResourceId())
                .setWorkUnitId(association.getWorkUnitId());
        if (association.isTestResultScoped()) {
            builder.setResultId(association.getTestResultId());
        }
        TestArtifactUpdateRequest request = builder.build();

        mConcurrentRequestsSemaphore.acquire();
        try {
            return mExecutorService.submit(
                    () -> {
                        try {
                            BuildArtifactMetadata response =
                                    mTestArtifactServiceClient.update(request);

                            // Notify any listeners.
                            // This must happen synchronously to ensure callers can rely on the
                            // fact that when waitForUploadsSucceeded returns, all uploads have
                            // been notified to the configured listener.
                            if (listener != null) {
                                var v3Response = ConverterV3V4.toBuildArtifactMetadataV3(response);
                                listener.onUploadSucceeded(association, v3Response);
                            }
                        } catch (Exception e) {
                            IOException wrappedException;
                            if (e instanceof ApiException) {
                                ApiException apiException = (ApiException) e;
                                wrappedException =
                                        new IOException(
                                                String.format(
                                                        "TestArtifactsService.Update request for"
                                                            + " invocation %s, resource %s failed,"
                                                            + " status code: %s, reason: %s",
                                                        request.getInvocationId(),
                                                        request.getResourceId(),
                                                        apiException.getStatusCode(),
                                                        apiException.getReason()),
                                                apiException);
                            } else {
                                wrappedException =
                                        new IOException(
                                                String.format(
                                                        "Update of test artifact %s for invocation"
                                                                + " %s failed",
                                                        request.getResourceId(),
                                                        request.getInvocationId()),
                                                e);
                            }
                            CLog.e(wrappedException);
                            synchronized (mLock) {
                                if (mUncaughtException == null) {
                                    mUncaughtException = wrappedException;
                                }
                            }
                        } finally {
                            mConcurrentRequestsSemaphore.release();
                        }
                        return null;
                    });
        } catch (Exception e) {
            mConcurrentRequestsSemaphore.release();
            throw e;
        }
    }

    /**
     * Waits for all pending futures to complete.
     *
     * This method assumes mFutures is no longer being modified.
     */
    private void waitForFutures() throws InterruptedException {
        List<Future<Void>> futuresToWait;
        synchronized (mLock) {
            futuresToWait = new ArrayList<>(mFutures);
        }
        for (Future<Void> future : futuresToWait) {
            try {
                future.get();
            } catch (Exception e) {
                // Exception is captured in the submit task
            }
        }
        synchronized (mLock) {
            mFutures.clear();
        }
    }
}
