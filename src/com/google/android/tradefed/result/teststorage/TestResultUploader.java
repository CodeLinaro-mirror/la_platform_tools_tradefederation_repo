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
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiException;
import com.google.internal.android.testresults.ants.shadow.rpc.Code;
import com.google.internal.android.testresults.ants.v4.BatchInsertEntry;
import com.google.internal.android.testresults.ants.v4.BatchInsertError;
import com.google.internal.android.testresults.ants.v4.TestResultBatchInsertRequest;
import com.google.internal.android.testresults.ants.v4.TestResultBatchInsertRequestBody;
import com.google.internal.android.testresults.ants.v4.TestResultBatchInsertResponse;
import com.google.internal.android.testresults.ants.v4.TestResultServiceClient;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Encapsulates a background thread that uploads test results.
 * <p>
 * This class uploads test results in batches to the AnTS v4 API. For performance, the uploader
 * uploads multiple batches of results in parallel.
 */
public final class TestResultUploader implements Runnable {
    /* Default max number of test results in a batch. */
    private static final int DEFAULT_MAX_BATCH_ITEMS = 1024;

    /*
     * Max size in bytes in a single upload request, as measured by the serialised size of all
     * protos included in the request, in binary form. 4096 bytes is reserved for overheads.
     */
    private static final int MAX_BATCH_BYTES = 8 * 1024 * 1024 - 4096;

    /* Default max number of concurrent outbound requests to AnTS. */
    private static final int DEFAULT_MAX_CONCURRENT_REQUESTS = 10;

    /* The AnTS test result service client. */
    private final TestResultServiceClient mTestResultServiceClient;

    /* The background thread that uploads test results. */
    private final Thread mUploadThread;

    /* The thread pool used to run the upload futures. */
    private final ExecutorService mExecutorService;

    /* Used to limit the number of concurrent outbound requests to AnTS. */
    private final Semaphore mConcurrentRequestsSemaphore;

    /* Synchronizes access to the mutable state fields below. */
    private final Object mLock = new Object();

    /* The queue of test results to upload. */
    private final TestResultQueue mResultQueue = new TestResultQueue();

    /* The list of futures for the in-flight requests. */
    private final List<Future<Void>> mFutures = new ArrayList<>();

    /* Whether the background thread is should be cancelled. */
    private volatile boolean mCanceled = false;

    /* Stores any uncaught exception from the background thread. */
    private volatile IOException mUncaughtException = null;

    /* Number of test results that failed to be uploaded. */
    private final AtomicInteger mDroppedTestResultCount = new AtomicInteger(0);

    private final ILogAssociationUploader mLogAssociationUploader;
    private final int mMaxBatchSize;
    private final int mInsertBatchSize;

    public TestResultUploader(
            TestResultServiceClient testResultServiceClient,
            ILogAssociationUploader logAssociationUploader) {
        this(
                testResultServiceClient,
                logAssociationUploader,
                DEFAULT_MAX_CONCURRENT_REQUESTS,
                DEFAULT_MAX_BATCH_ITEMS,
                0);
    }

    public TestResultUploader(
            TestResultServiceClient testResultServiceClient,
            ILogAssociationUploader logAssociationUploader,
            int maxConcurrentRequests,
            int maxBatchSize,
            int insertBatchSize) {
        mTestResultServiceClient = testResultServiceClient;
        mLogAssociationUploader = logAssociationUploader;
        int concurrentRequests =
                maxConcurrentRequests > 0 ? maxConcurrentRequests : DEFAULT_MAX_CONCURRENT_REQUESTS;
        mConcurrentRequestsSemaphore = new Semaphore(concurrentRequests);
        mMaxBatchSize = maxBatchSize > 0 ? maxBatchSize : DEFAULT_MAX_BATCH_ITEMS;
        mInsertBatchSize = insertBatchSize;
        mExecutorService =
                Executors.newFixedThreadPool(
                        concurrentRequests,
                        r -> {
                            Thread t = new Thread(r, "AnTS V4 Test Result upload worker thread");
                            t.setDaemon(true);
                            return t;
                        });
        mUploadThread = new Thread(this, "AnTS V4 test result upload thread");
        mUploadThread.setDaemon(true);
        mUploadThread.setUncaughtExceptionHandler((t, e) -> {
            synchronized (mLock) {
                if (mUncaughtException != null) {
                    // A previous unhandled exception was already captured.
                    return;
                }
                // Catch any unhandled exception and rethrow it in finalizeUploads().
                mUncaughtException = new IOException(
                        "Uncaught exception in test result uploader thread.", e);
            }
        });
        mUploadThread.start();
    }

    /**
     * Enqueues a test result for upload.
     *
     * @param request The test result upload request.
     */
    public void enqueue(TestResultUploadRequest request) {
        synchronized (mLock) {
            if (mCanceled) {
                throw new IllegalStateException(
                        "Attempted to upload results after upload thread was cancelled (via"
                                + " finalizeUploads())");
            }
            mResultQueue.enqueue(request);
            if (mResultQueue.hasCompleteBatch()) {
                mLock.notifyAll();
            }
        }
    }

    /**
     * Ensures all uploads are completed and releases all resources associated with the background
     * thread. To verify all uploads succeeded, call {@link #waitForUploadsSucceeded()}. This method
     * is idempotent.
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
                    "Interrupted while waiting for test results to finish uploading.", e);
        } finally {
            mExecutorService.shutdown();
        }
    }

    /**
     * Waits for all test results to have been uploaded and verifies that no exceptions were thrown
     * by the background thread. This method also stops further test results from being uploaded.
     * This method is idempotent.
     */
    public void waitForUploadsSucceeded() throws IOException {
        // Wait for the uploads to finish.
        close();

        if (mUncaughtException != null) {
            // We couldn't upload all test results the client wanted us to.
            // Bubble up the exception.
            int droppedCount = mDroppedTestResultCount.get();
            if (droppedCount > 0) {
                String message =
                        mUncaughtException.getMessage() != null
                                ? String.format(
                                        "dropped %d test results: %s",
                                        droppedCount, mUncaughtException.getMessage())
                                : String.format("dropped %d test results", droppedCount);
                throw new IOException(message, mUncaughtException.getCause());
            }
            throw mUncaughtException;
        }
    }

    /** Implements Runnable.run(). */
    @Override
    public void run() {
        try (CloseableTraceScope start = new CloseableTraceScope("ants:testResultUploaderRun")) {
            while (!mCanceled) {
                synchronized (mLock) {
                    try {
                        // Wait for 10 seconds or there is another batch
                        // of results to upload.
                        mLock.wait(10000L);
                    } catch (InterruptedException e) {
                        throw e;
                    }
                }
                uploadBatches(/* drain= */ false);
            }
            // Upload all remaining results in the queue.
            uploadBatches(/* drain= */ true);
            waitForFutures();
        } catch (InterruptedException e) {
            // A thread interruption represents a non-graceful exit for us.
            // Don't try to upload all remaining results, just exit.
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Uploads batches of test results from the queue.
     *
     * @param drain If true, upload all remaining results in the queue. If false, only uploads
     *            complete batches.
     */
    private void uploadBatches(boolean drain) throws InterruptedException {
        while (true) {
            Batch batch = null;
            synchronized (mLock) {
                if (mResultQueue.hasCompleteBatch() || (drain && !mResultQueue.isEmpty())) {
                    batch = mResultQueue.takeBatch();
                }
            }
            if (batch == null) {
                break;
            }
            var future = uploadBatch(batch);

            synchronized (mLock) {
                // Add the future to the list of futures to wait for.
                mFutures.add(future);

                // Clean-up completed futures.
                mFutures.removeIf(Future::isDone);
            }
        }
    }

    private static class QueuedResult {
        // v3Result. Required so that once the result is uploaded, we can propagate the
        // assigned test result ID back to this object (and thereby the caller).
        final TestResult v3Result;
        final com.google.internal.android.testresults.ants.v4.TestResult v4Result;
        final int size;
        final List<LogAssociation> logAssociations;

        QueuedResult(TestResultUploadRequest request) {
            TestResult v3Result = request.getTestResult();
            com.google.internal.android.testresults.ants.v4.TestResult v4Result = ConverterV3V4
                    .toTestResultV4(v3Result);
            this.v3Result = v3Result;
            this.v4Result = v4Result;
            this.logAssociations = request.getLogAssociations();
            this.size = v4Result.getSerializedSize();
            if (this.size > MAX_BATCH_BYTES) {
                throw new IllegalArgumentException(
                        "Size of test result (" + this.size + " bytes) exceeds " + MAX_BATCH_BYTES
                                + " bytes");
            }
        }
    }

    private class TestResultQueue {
        private final Queue<QueuedResult> mQueue = new ArrayDeque<>();
        // Total bytes of results currently in the queue.
        private long mTotalBytes = 0;

        private void enqueue(TestResultUploadRequest request) {
            QueuedResult queued = new QueuedResult(request);
            mQueue.add(queued);
            mTotalBytes += queued.size;
        }

        /**
         * Returns true if there is complete batch ready for upload. This is when there are at least
         * mMaxBatchSize items in the queue, or if the sum of the size of the items in the queue
         * exceeds MAX_BATCH_BYTES.
         */
        private boolean hasCompleteBatch() {
            return mQueue.size() >= mMaxBatchSize || mTotalBytes > MAX_BATCH_BYTES;
        }

        /**
         * Takes the next batch. The next batch is the largest number of items, subject to the dual
         * limits of: - not more than mMaxBatchSize items - not more than MAX_BATCH_BYTES bytes If
         * no batch is available, returns null.
         */
        private Batch takeBatch() {
            if (mQueue.isEmpty()) {
                return null;
            }
            List<TestResult> v3TestResults = new ArrayList<>();
            List<com.google.internal.android.testresults.ants.v4.TestResult> testResults = new ArrayList<>();
            List<List<LogAssociation>> logAssociationsList = new ArrayList<>();
            long batchBytes = 0;
            while (!mQueue.isEmpty() && v3TestResults.size() < mMaxBatchSize) {
                QueuedResult peeked = mQueue.peek();
                if (batchBytes + peeked.size > MAX_BATCH_BYTES && !v3TestResults.isEmpty()) {
                    break;
                }
                QueuedResult polled = mQueue.poll();
                v3TestResults.add(polled.v3Result);
                testResults.add(polled.v4Result);
                logAssociationsList.add(polled.logAssociations);
                batchBytes += polled.size;
                mTotalBytes -= polled.size;
            }
            Batch batch = new Batch();
            batch.v3TestResults = v3TestResults;
            batch.testResults = testResults;
            batch.logAssociationsList = logAssociationsList;
            return batch;
        }

        /** Returns true if the queue is empty. */
        private boolean isEmpty() {
            return mQueue.isEmpty();
        }
    }

    /**
     * Represents a batch of test results to be uploaded. A batch is constrained in two ways: - The
     * number of test results is between 1 and mMaxBatchSize. - The serialized size of all v4 test
     * results is no more than MAX_BATCH_BYTES.
     */
    private class Batch {
        // The v3 test results to upload. These must have the Test Result ID set on them
        // when upload is complete, so that these IDs propagate back to the caller.
        List<TestResult> v3TestResults;
        // The converted v4 test results to upload.
        List<com.google.internal.android.testresults.ants.v4.TestResult> testResults;
        // The log associations for each test result in the batch. Guaranteed to be
        // non-null.
        List<List<LogAssociation>> logAssociationsList;
    }

    /**
     * Uploads a single batch of test results to the Test Results API.
     *
     * @param batch The batch of test results to upload.
     */
    private Future<Void> uploadBatch(Batch batch)
            throws InterruptedException {
        List<BatchInsertEntry> entries = new ArrayList<>();
        String invocationId = batch.v3TestResults.get(0).getInvocationId();
        for (int i = 0; i < batch.v3TestResults.size(); i++) {
            TestResult v3Result = batch.v3TestResults.get(i);
            com.google.internal.android.testresults.ants.v4.TestResult v4Result = batch.testResults
                    .get(i);
            if (!invocationId.equals(v3Result.getInvocationId())) {
                throw new IllegalArgumentException(
                        "All test results in a batch must have the same invocation ID: got "
                                + v3Result.getInvocationId() + ", expected " + invocationId);
            }
            BatchInsertEntry entry = BatchInsertEntry.newBuilder()
                    .setTestResult(v4Result)
                    .setToken(i)
                    .build();
            entries.add(entry);
        }

        TestResultBatchInsertRequestBody.Builder bodyBuilder =
                TestResultBatchInsertRequestBody.newBuilder().addAllTestResults(entries);
        if (mInsertBatchSize > 0) {
            bodyBuilder.setInsertBatchSize(mInsertBatchSize);
        }
        TestResultBatchInsertRequestBody body = bodyBuilder.build();
        TestResultBatchInsertRequest request = TestResultBatchInsertRequest.newBuilder()
                .setInvocationId(invocationId)
                .setBody(body)
                .build();

        try {
            mConcurrentRequestsSemaphore.acquire();
        } catch (InterruptedException e) {
            throw e;
        }
        try {
            // Define a future for the upload.
            //
            // If the upload is successful, the future should complete normally.
            // If the upload is a partial success (handleResponse indicates some items to be
            // retried),
            // then items which are eligible to be retried are retried.
            // If the RPC encounters a permanent failure, then the exception is logged and
            // captured in mUncaughtException.
            CompletableFuture<Void> future =
                    CompletableFuture.supplyAsync(
                                    () ->
                                            mTestResultServiceClient
                                                    .batchInsertCallable()
                                                    .futureCall(request),
                                    mExecutorService)
                            .thenApplyAsync(
                                    (ApiFuture<TestResultBatchInsertResponse> responseFuture) -> {
                                        try {
                                            TestResultBatchInsertResponse response =
                                                    responseFuture.get();
                                            List<BatchInsertEntry> toRetry =
                                                    handleResponse(
                                                            response,
                                                            batch,
                                                            /* hasFurtherRetry= */ true);
                                            if (toRetry.size() > 0) {
                                                // The RPC produced granular failure information and
                                                // some test
                                                // results in the request are eligible to be
                                                // retried. Retry these
                                                // results once.
                                                // Note that the RPC as a whole can be retried too,
                                                // this is
                                                // configured when the TestResultServiceClient is
                                                // created. We let
                                                // that retry logic handle the case where the entire
                                                // batch insert
                                                // fails.

                                                TestResultBatchInsertRequestBody.Builder
                                                        retryBodyBuilder =
                                                                TestResultBatchInsertRequestBody
                                                                        .newBuilder()
                                                                        .addAllTestResults(toRetry);
                                                if (mInsertBatchSize > 0) {
                                                    retryBodyBuilder.setInsertBatchSize(
                                                            mInsertBatchSize);
                                                }
                                                TestResultBatchInsertRequestBody retryBody =
                                                        retryBodyBuilder.build();
                                                TestResultBatchInsertRequest retryRequest =
                                                        TestResultBatchInsertRequest.newBuilder()
                                                                .setInvocationId(invocationId)
                                                                .setBody(retryBody)
                                                                .build();
                                                // Make the retry call synchronously on the thread
                                                // pool, to keep
                                                // the semaphore permit alive for the duration of
                                                // the retry.
                                                TestResultBatchInsertResponse retryResponse =
                                                        mTestResultServiceClient.batchInsert(
                                                                retryRequest);

                                                // Handle the retry response, but do not further
                                                // retry errors.
                                                handleResponse(
                                                        retryResponse,
                                                        batch,
                                                        /* hasFurtherRetry= */ false);
                                            }
                                        } catch (Exception e) {
                                            // The first responseFuture.get() will throw an
                                            // ExecutionException
                                            // wrapping the APIException if the RPC fails, whereas
                                            // if the retry
                                            // fails, it may throw an ApiException directly.
                                            // Unwrap if necessary.
                                            Throwable cause =
                                                    e
                                                                    instanceof
                                                                    java.util.concurrent
                                                                            .ExecutionException
                                                            ? e.getCause()
                                                            : e;
                                            IOException wrappedException;
                                            if (cause instanceof ApiException) {
                                                ApiException apiException = (ApiException) cause;
                                                wrappedException =
                                                        new IOException(
                                                                String.format(
                                                                        "TestResultsService.BatchInsert"
                                                                            + " request for"
                                                                            + " invocation %s"
                                                                            + " failed, status"
                                                                            + " code: %s, reason:"
                                                                            + " %s",
                                                                        request.getInvocationId(),
                                                                        apiException
                                                                                .getStatusCode(),
                                                                        apiException.getReason()),
                                                                apiException);
                                            } else {
                                                wrappedException =
                                                        new IOException(
                                                                String.format(
                                                                        "Batch insert of test"
                                                                                + " results for"
                                                                                + " invocation %s"
                                                                                + " failed",
                                                                        request.getInvocationId()),
                                                                e);
                                            }
                                            CLog.e(wrappedException);
                                            // We did not insert all test results the user enqueued.
                                            // This is a
                                            // completeness issue and deserves to be bubbled up as
                                            // an error to an
                                            // enclosing work unit.
                                            // However, we don't need to abort the rest of the test
                                            // uploads for
                                            // this. Keep the exception for later and carry on.
                                            if (mUncaughtException == null) {
                                                // Keep only the first exception.
                                                mUncaughtException = wrappedException;
                                            }
                                            mDroppedTestResultCount.addAndGet(
                                                    batch.v3TestResults.size());
                                        } finally {
                                            mConcurrentRequestsSemaphore.release();

                                            // Ensure that log associations are still uploaded
                                            // where the test results failed to upload.
                                            // These logs will be associated with the work unit.
                                            enqueueLogAssociationsForUploadFailedResults(batch);
                                        }
                                        return null;
                                    },
                                    mExecutorService);
            return future;
        } catch (Exception e) {
            // Release permit if we failed to register the future listener.
            mConcurrentRequestsSemaphore.release();
            throw e;
        }
    }

    private void enqueueLogAssociationsForUploadFailedResults(Batch batch) {
        List<LogAssociation> toEnqueue = new ArrayList<>();
        for (int i = 0; i < batch.v3TestResults.size(); i++) {
            TestResult v3Result = batch.v3TestResults.get(i);
            List<LogAssociation> associations = batch.logAssociationsList.get(i);
            if (Strings.isNullOrEmpty(v3Result.getTestResultId())) {
                // For test results which failed to upload.
                for (LogAssociation assoc : associations) {
                    toEnqueue.add(assoc.toWorkUnitGranularity());
                }
            }
        }
        if (!toEnqueue.isEmpty()) {
            mLogAssociationUploader.enqueue(toEnqueue);
        }
    }

    /**
     * Handles a response from a batch insert test results request.
     *
     * @param response The response from the batch insert test results request.
     * @param batch The batch of test results that was uploaded.
     * @param hasFurtherRetry Whether there is further retry attempt for retryable insert errors in
     *     response.insert_errors.
     * @return A list of batch insert entries that failed and can be retried.
     */
    private List<BatchInsertEntry> handleResponse(
            TestResultBatchInsertResponse response, Batch batch, boolean hasFurtherRetry) {
        if (response.getTestResultsCount() > 0) {
            // Iterate over successfully uploaded test results.
            for (BatchInsertEntry entry : response.getTestResultsList()) {
                if (entry.getToken() < 0 || entry.getToken() >= batch.v3TestResults.size()) {
                    throw new IllegalStateException(
                            String.format("Received invalid token %d on batch of size %d",
                                    entry.getToken(),
                                    batch.testResults.size()));
                }
                TestResult result = batch.v3TestResults.get(entry.getToken());
                // Set the test result ID on each test result in the Batch.
                if (result.getTestResultId() != null) {
                    throw new IllegalStateException(
                            String.format("Test result %s already has a test result ID",
                                    result));
                }
                result.setTestResultId(entry.getTestResult().getTestResultId());

                // The log associations in this list will alias the same
                // TestResult as what we set the Result ID on above.
                var logAssociations = batch.logAssociationsList.get(entry.getToken());
                mLogAssociationUploader.enqueue(logAssociations);
            }
        }
        List<BatchInsertEntry> entriesToRetry = new ArrayList<>();
        if (response.getInsertErrorsCount() == 0) {
            return entriesToRetry;
        }

        Set<Integer> seenErrorCodes = new HashSet<Integer>();
        CLog.w("Failed to upload %d results from a V4 batch.", response.getInsertErrorsCount());
        for (BatchInsertError error : response.getInsertErrorsList()) {
            // Iterate over test results which failed to upload.
            int index = error.getToken();
            if (index < 0 || index >= batch.v3TestResults.size()) {
                CLog.w("Received error token %d with no matching result.", error.getToken());
                continue;
            }
            TestResult result = batch.v3TestResults.get(index);

            int errorCode = error.getErrorCode();
            if (!seenErrorCodes.contains(errorCode)) {
                // Only print one message per error code, so that we don't spam the log too
                // much.
                CLog.w("Upload error %d for test %s: %s", errorCode, result,
                        error.getErrorMessage());
            }
            seenErrorCodes.add(errorCode);
            if (errorCode == Code.DEADLINE_EXCEEDED_VALUE) {
                // Only retry encapsulated DEADLINE_EXCEEDED errors.
                // Other errors are unlikely to succeed on retry. Note that the RPC
                // as a whole may be retried if the RPC fails as a whole; this is
                // configured elsewhere.
                BatchInsertEntry entry =
                        BatchInsertEntry.newBuilder()
                                .setTestResult(batch.testResults.get(index))
                                .setToken(index)
                                .build();
                entriesToRetry.add(entry);
            }
            if (!hasFurtherRetry || errorCode != Code.DEADLINE_EXCEEDED_VALUE) {
                mDroppedTestResultCount.incrementAndGet();
                // For partial batch insert error that won't be retried, store it as uncaught
                // exception. Only keep the first exception.
                if (mUncaughtException == null) {
                    mUncaughtException =
                            new IOException(
                                    String.format(
                                            "Partial upload error %s: %s",
                                            Code.forNumber(errorCode), error.getErrorMessage()));
                }
            }
        }

        return entriesToRetry;
    }

    /**
     * Wait for all pending futures to complete. This method assumes mFutures is no longer being
     * modified.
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
                // Already logged in future listener
            }
        }
        synchronized (mLock) {
            mFutures.clear();
        }
    }
}
