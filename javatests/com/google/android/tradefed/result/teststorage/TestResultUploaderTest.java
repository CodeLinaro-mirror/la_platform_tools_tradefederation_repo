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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.api.services.androidbuildinternal.v3.model.Property;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiCallContext;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiException;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.StatusCode;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.UnaryCallable;
import com.google.internal.android.testresults.ants.shadow.rpc.Code;
import com.google.internal.android.testresults.ants.v4.BatchInsertEntry;
import com.google.internal.android.testresults.ants.v4.BatchInsertError;
import com.google.internal.android.testresults.ants.v4.TestResultBatchInsertRequest;
import com.google.internal.android.testresults.ants.v4.TestResultBatchInsertResponse;
import com.google.internal.android.testresults.ants.v4.TestResultServiceClient;
import com.google.internal.android.testresults.ants.v4.stub.TestResultServiceStub;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Unit tests for {@link TestResultUploader}. */
@RunWith(JUnit4.class)
public final class TestResultUploaderTest {

    private TestResultServiceClient mMockClient;
    private FakeTestResultServiceStub mFakeStub;
    private ILogAssociationUploader mMockLogUploader;
    private TestResultUploader mUploader;

    @Before
    public void setUp() throws Exception {
        mMockClient = mock(TestResultServiceClient.class);
        mFakeStub = new FakeTestResultServiceStub();
        mMockLogUploader = mock(ILogAssociationUploader.class);

        // Inject the fake stub into the client's internal "stub" field because
        // batchInsertCallable() is final.
        java.lang.reflect.Field stubField = TestResultServiceClient.class.getDeclaredField("stub");
        stubField.setAccessible(true);
        stubField.set(mMockClient, mFakeStub);

        // Initialize TestResultUploader with a concurrency of 1 for testing.
        // This should ensure a deterministic upload order.
        mUploader = new TestResultUploader(mMockClient, mMockLogUploader, 1, 1024, 0);
    }

    private void enqueue(TestResult result) {
        mUploader.enqueue(new TestResultUploadRequest(result, new ArrayList<>()));
    }

    @After
    public void tearDown() throws Exception {
        if (mUploader != null) {
            mUploader.close();
        }
    }

    @Test
    public void testUploadSingleResult_success() throws Exception {
        TestResult result = new TestResult();
        result.setInvocationId("inv-123");

        enqueue(result);
        mUploader.waitForUploadsSucceeded();

        List<TestResultBatchInsertRequest> requests = mFakeStub.getBatchInsertCallable()
                .getRequests();
        assertEquals(1, requests.size());
        assertEquals("inv-123", requests.get(0).getInvocationId());
        assertEquals(1, requests.get(0).getBody().getTestResultsCount());

        // Verify ID propagation
        assertNotNull(result.getTestResultId());
        assertTrue(result.getTestResultId().startsWith("fake-id-"));
    }

    @Test
    public void testUploadMultipleResults_batchedByNameLimit() throws Exception {
        // Enqueue 1025 results (limit is 1024)
        List<TestResult> results = new ArrayList<>();
        for (int i = 0; i < 1025; i++) {
            TestResult r = new TestResult();
            r.setInvocationId("inv-123");
            results.add(r);
            enqueue(r);
        }
        mUploader.waitForUploadsSucceeded();

        List<TestResultBatchInsertRequest> requests = mFakeStub.getBatchInsertCallable()
                .getRequests();
        assertEquals(2, requests.size());
        assertEquals(1024, requests.get(0).getBody().getTestResultsCount());
        assertEquals(1, requests.get(1).getBody().getTestResultsCount());

        // Verify IDs for all enqueued results are updated
        for (TestResult r : results) {
            assertNotNull(r.getTestResultId());
        }
    }

    @Test
    public void testUploadMultipleResults_batchedByByteSizeLimit() throws Exception {
        // MAX_BATCH_BYTES is ~8MB. Let's create two results of 4.5MB each.
        // Serialized size will exceed the batch bytes limit, resulting in 2 batches.
        int largeSize = 4500000;
        TestResult result1 = createLargeResult("inv-123", largeSize);
        TestResult result2 = createLargeResult("inv-123", largeSize);

        enqueue(result1);
        enqueue(result2);
        mUploader.waitForUploadsSucceeded();

        List<TestResultBatchInsertRequest> requests = mFakeStub.getBatchInsertCallable()
                .getRequests();
        assertEquals(2, requests.size());
        assertEquals(1, requests.get(0).getBody().getTestResultsCount());
        assertEquals(1, requests.get(1).getBody().getTestResultsCount());

        assertNotNull(result1.getTestResultId());
        assertNotNull(result2.getTestResultId());
    }

    @Test
    public void testRetryDeadlineExceeded() throws Exception {
        // Enqueue 3 results
        TestResult r0 = new TestResult().setInvocationId("inv-123");
        TestResult r1 = new TestResult().setInvocationId("inv-123");
        TestResult r2 = new TestResult().setInvocationId("inv-123");

        mFakeStub.getBatchInsertCallable()
                .setHandler(
                        new Function<TestResultBatchInsertRequest, TestResultBatchInsertResponse>() {
                            private int callCount = 0;

                            @Override
                            public TestResultBatchInsertResponse apply(
                                    TestResultBatchInsertRequest request) {
                                callCount++;
                                if (callCount == 1) {
                                    // First call: return success for token 0 and 1, but
                                    // DEADLINE_EXCEEDED for token 2.
                                    return TestResultBatchInsertResponse.newBuilder()
                                            .addTestResults(BatchInsertEntry.newBuilder()
                                                    .setToken(0)
                                                    .setTestResult(request.getBody()
                                                            .getTestResults(0).getTestResult()
                                                            .toBuilder().setTestResultId("id-0")
                                                            .build())
                                                    .build())
                                            .addTestResults(BatchInsertEntry.newBuilder()
                                                    .setToken(1)
                                                    .setTestResult(request.getBody()
                                                            .getTestResults(1).getTestResult()
                                                            .toBuilder().setTestResultId("id-1")
                                                            .build())
                                                    .build())
                                            .addInsertErrors(BatchInsertError.newBuilder()
                                                    .setToken(2)
                                                    .setErrorCode(Code.DEADLINE_EXCEEDED_VALUE)
                                                    .setErrorMessage("Deadline exceeded")
                                                    .build())
                                            .build();
                                } else {
                                    // Second call (retry): return success for token 2
                                    return TestResultBatchInsertResponse.newBuilder()
                                            .addTestResults(BatchInsertEntry.newBuilder()
                                                    .setToken(2)
                                                    .setTestResult(request.getBody()
                                                            .getTestResults(0).getTestResult()
                                                            .toBuilder()
                                                            .setTestResultId("id-2-retry").build())
                                                    .build())
                                            .build();
                                }
                            }
                        });

        enqueue(r0);
        enqueue(r1);
        enqueue(r2);
        mUploader.waitForUploadsSucceeded();

        assertEquals("id-0", r0.getTestResultId());
        assertEquals("id-1", r1.getTestResultId());
        assertEquals("id-2-retry", r2.getTestResultId());

        // Verify that 2 requests were made (1 original and 1 retry)
        List<TestResultBatchInsertRequest> requests = mFakeStub.getBatchInsertCallable()
                .getRequests();
        assertEquals(2, requests.size());
    }

    @Test
    public void testPermanentErrorCausesUploadFailure() throws Exception {
        mFakeStub.getBatchInsertCallable().setHandler(request -> {
            StatusCode mockStatusCode = mock(StatusCode.class);
            when(mockStatusCode.getCode()).thenReturn(StatusCode.Code.INTERNAL);
            when(mockStatusCode.toString()).thenReturn("INTERNAL");
            throw new ApiException("Injected permanent error", null, mockStatusCode, false);
        });

        TestResult result = new TestResult().setInvocationId("inv-123");
        enqueue(result);

        try {
            mUploader.waitForUploadsSucceeded();
            fail("Expected IOException");
        } catch (IOException e) {
            assertEquals(
                    "dropped 1 test results: TestResultsService.BatchInsert request for invocation"
                            + " inv-123 failed, status code: INTERNAL, reason: null",
                    e.getMessage());
            assertTrue(e.getCause() instanceof ApiException);
        }
    }

    @Test
    public void testGranularRetryableErrorFailedRepeatedly() throws Exception {
        TestResult r0 = new TestResult().setInvocationId("inv-123");

        mFakeStub
                .getBatchInsertCallable()
                .setHandler(
                        request -> {
                            return TestResultBatchInsertResponse.newBuilder()
                                    .addInsertErrors(
                                            BatchInsertError.newBuilder()
                                                    .setToken(0)
                                                    .setErrorCode(Code.DEADLINE_EXCEEDED_VALUE)
                                                    .setErrorMessage("Deadline exceeded")
                                                    .build())
                                    .build();
                        });

        enqueue(r0);
        try {
            mUploader.waitForUploadsSucceeded();
            fail("Expected IOException due to repeated retryable partial failure");
        } catch (IOException e) {
            assertEquals(
                    "dropped 1 test results: Partial upload error DEADLINE_EXCEEDED: Deadline"
                            + " exceeded",
                    e.getMessage());
        }

        assertNull(r0.getTestResultId());

        // Verify that 2 requests were made (1 original and 1 retry)
        List<TestResultBatchInsertRequest> requests =
                mFakeStub.getBatchInsertCallable().getRequests();
        assertEquals(2, requests.size());
    }

    @Test
    public void testGranularNonRetryableErrorIsLoggedButDoesNotFailRPC() throws Exception {
        TestResult r0 = new TestResult().setInvocationId("inv-123");
        TestResult r1 = new TestResult().setInvocationId("inv-123");

        mFakeStub.getBatchInsertCallable().setHandler(request -> {
            // Return INVALID_ARGUMENT (non-retryable) error for token 1
            return TestResultBatchInsertResponse.newBuilder()
                    .addTestResults(BatchInsertEntry.newBuilder()
                            .setToken(0)
                            .setTestResult(
                                    request.getBody().getTestResults(0).getTestResult().toBuilder()
                                            .setTestResultId("id-0").build())
                            .build())
                    .addInsertErrors(BatchInsertError.newBuilder()
                            .setToken(1)
                            .setErrorCode(Code.INVALID_ARGUMENT_VALUE)
                            .setErrorMessage("Bad argument")
                            .build())
                    .build();
        });

        enqueue(r0);
        enqueue(r1);

        try {
            mUploader.waitForUploadsSucceeded();
            fail("Expected IOException due to non-retryable partial failure");
        } catch (IOException e) {
            assertEquals(
                    "dropped 1 test results: Partial upload error INVALID_ARGUMENT: Bad argument",
                    e.getMessage());
        }

        assertEquals("id-0", r0.getTestResultId());
        assertNull(r1.getTestResultId()); // Failed and not updated

        // Verify only 1 request was made (no retry for INVALID_ARGUMENT)
        List<TestResultBatchInsertRequest> requests = mFakeStub.getBatchInsertCallable()
                .getRequests();
        assertEquals(1, requests.size());
    }

    private static TestResult createLargeResult(String invocationId, int sizeInBytes) {
        TestResult tr = new TestResult();
        tr.setInvocationId(invocationId);
        Property p = new Property();
        p.setName("large-prop");
        p.setValue("a".repeat(sizeInBytes));
        tr.setProperties(Collections.singletonList(p));
        return tr;
    }

    @Test
    public void testUpload_enqueuesAssociationsCorrectly() throws Exception {
        java.util.List<LogAssociation> captured = new ArrayList<>();
        mMockLogUploader = new ILogAssociationUploader() {
            @Override
            public void enqueue(List<LogAssociation> logAssociations) {
                captured.addAll(logAssociations);
            }
        };
        TestResultUploader uploader =
                new TestResultUploader(mMockClient, mMockLogUploader, 1, 1024, 0);

        com.google.api.services.androidbuildinternal.v3.model.Invocation inv =
                new com.google.api.services.androidbuildinternal.v3.model.Invocation()
                        .setInvocationId("inv-123")
                        .setPrimaryBuild(
                                new com.google.api.services.androidbuildinternal.v3.model
                                                .BuildDescriptor()
                                        .setBuildId("build-123")
                                        .setBuildTarget("target-123"));

        com.android.tradefed.result.LogFile log =
                new com.android.tradefed.result.LogFile(
                        "log1",
                        "https://android-build.googleplex.com/builds/I123/log1",
                        com.android.tradefed.result.LogDataType.TEXT);

        TestResult successResult = new TestResult().setInvocationId("inv-123");
        LogAssociation successAssoc = new LogAssociation(inv, "wu-123", successResult, 999L, log);
        TestResultUploadRequest successRequest =
                new TestResultUploadRequest(successResult, Collections.singletonList(successAssoc));

        TestResult failResult = new TestResult().setInvocationId("inv-123");
        LogAssociation failAssoc = new LogAssociation(inv, "wu-123", failResult, 999L, log);
        TestResultUploadRequest failRequest =
                new TestResultUploadRequest(failResult, Collections.singletonList(failAssoc));

        mFakeStub.getBatchInsertCallable().setHandler(request -> {
            return TestResultBatchInsertResponse.newBuilder()
                    .addTestResults(BatchInsertEntry.newBuilder()
                            .setToken(0)
                            .setTestResult(request.getBody().getTestResults(0).getTestResult().toBuilder()
                                    .setTestResultId("id-success").build())
                            .build())
                    .addInsertErrors(BatchInsertError.newBuilder()
                            .setToken(1)
                            .setErrorCode(Code.INVALID_ARGUMENT_VALUE)
                            .setErrorMessage("Bad argument")
                            .build())
                    .build();
        });

        uploader.enqueue(successRequest);
        uploader.enqueue(failRequest);
        try {
            uploader.waitForUploadsSucceeded();
            fail("Expected IOException due to non-retryable partial failure");
        } catch (IOException e) {
            assertEquals(
                    "dropped 1 test results: Partial upload error INVALID_ARGUMENT: Bad argument",
                    e.getMessage());
        }

        assertEquals(2, captured.size());

        assertEquals("id-success", successResult.getTestResultId());
        assertEquals("id-success", captured.get(0).getTestResultId());

        assertNull(failResult.getTestResultId());
        assertEquals("", captured.get(1).getTestResultId());
    }

    // =========================================================================
    // Fakes and Stubs
    // =========================================================================

    private static class FakeTestResultServiceStub extends TestResultServiceStub {
        private final FakeBatchInsertCallable mBatchInsertCallable = new FakeBatchInsertCallable();

        public FakeBatchInsertCallable getBatchInsertCallable() {
            return mBatchInsertCallable;
        }

        @Override
        public UnaryCallable<TestResultBatchInsertRequest, TestResultBatchInsertResponse> batchInsertCallable() {
            return mBatchInsertCallable;
        }

        @Override
        public void close() {
        }

        @Override
        public void shutdown() {
        }

        @Override
        public boolean isShutdown() {
            return false;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public void shutdownNow() {
        }

        @Override
        public boolean awaitTermination(long duration, TimeUnit unit) {
            return true;
        }
    }

    private static class FakeBatchInsertCallable
            extends UnaryCallable<TestResultBatchInsertRequest, TestResultBatchInsertResponse> {

        private final List<TestResultBatchInsertRequest> mRequests = new ArrayList<>();
        private Function<TestResultBatchInsertRequest, TestResultBatchInsertResponse> mHandler = null;

        public void setHandler(
                Function<TestResultBatchInsertRequest, TestResultBatchInsertResponse> handler) {
            mHandler = handler;
        }

        public List<TestResultBatchInsertRequest> getRequests() {
            return mRequests;
        }

        @Override
        public ApiFuture<TestResultBatchInsertResponse> futureCall(
                TestResultBatchInsertRequest request, ApiCallContext context) {
            mRequests.add(request);
            if (mHandler != null) {
                try {
                    return new FakeSuccessFuture<>(mHandler.apply(request));
                } catch (Exception e) {
                    return new FakeFailureFuture<>(e);
                }
            }
            // Default success response
            var body = request.getBody();
            var responseBuilder = TestResultBatchInsertResponse.newBuilder();
            for (var entry : body.getTestResultsList()) {
                responseBuilder.addTestResults(
                        BatchInsertEntry.newBuilder()
                                .setToken(entry.getToken())
                                .setTestResult(entry.getTestResult().toBuilder()
                                        .setTestResultId("fake-id-" + entry.getToken()).build())
                                .build());
            }
            return new FakeSuccessFuture<>(responseBuilder.build());
        }
    }

    private static class FakeSuccessFuture<T> implements ApiFuture<T> {
        private final T mValue;

        public FakeSuccessFuture(T value) {
            mValue = value;
        }

        @Override
        public void addListener(Runnable listener, Executor executor) {
            executor.execute(listener);
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            return false;
        }

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public boolean isDone() {
            return true;
        }

        @Override
        public T get() {
            return mValue;
        }

        @Override
        public T get(long timeout, TimeUnit unit) {
            return mValue;
        }
    }

    private static class FakeFailureFuture<T> implements ApiFuture<T> {
        private final Exception mException;

        public FakeFailureFuture(Exception exception) {
            mException = exception;
        }

        @Override
        public void addListener(Runnable listener, Executor executor) {
            executor.execute(listener);
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            return false;
        }

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public boolean isDone() {
            return true;
        }

        @Override
        public T get() throws ExecutionException {
            throw new ExecutionException(mException);
        }

        @Override
        public T get(long timeout, TimeUnit unit) throws ExecutionException {
            throw new ExecutionException(mException);
        }
    }
}
