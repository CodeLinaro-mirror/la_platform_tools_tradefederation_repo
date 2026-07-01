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
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;

import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiCallContext;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.UnaryCallable;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.TestArtifactServiceClient;
import com.google.internal.android.testresults.ants.v4.TestArtifactUpdateRequest;
import com.google.internal.android.testresults.ants.v4.stub.TestArtifactServiceStub;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@RunWith(JUnit4.class)
public final class LogAssociationUploaderTest {

    private TestArtifactServiceClient mMockTestArtifactService;
    private FakeTestArtifactServiceStub mFakeStub;
    private LogAssociationUploader mUploader;

    @Before
    public void setUp() throws Exception {
        mMockTestArtifactService = mock(TestArtifactServiceClient.class);
        mFakeStub = new FakeTestArtifactServiceStub();
        injectStub(mMockTestArtifactService, TestArtifactServiceClient.class, mFakeStub);
        mUploader = new LogAssociationUploader(mMockTestArtifactService);
    }

    private void injectStub(Object client, Class<?> clientClass, Object stub) throws Exception {
        java.lang.reflect.Field stubField = clientClass.getDeclaredField("stub");
        stubField.setAccessible(true);
        stubField.set(client, stub);
    }

    @Test
    public void testUploadLogAssociations() throws Exception {
        Invocation invocation = new Invocation()
                .setInvocationId("I123")
                .setPrimaryBuild(new com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor()
                        .setBuildId("B123")
                        .setBuildTarget("T123"));
        TestResult testResult = new TestResult().setTestResultId("TR789");
        LogFile logFile1 = new LogFile("log1.txt", "https://android-build.googleplex.com/builds/I123/some/path/log1.txt", LogDataType.TEXT);
        LogFile logFile2 = new LogFile("log2.txt", "https://android-build.googleplex.com/builds/I123/some/path/log2.txt", LogDataType.TEXT);

        LogAssociation association1 = new LogAssociation(invocation, "W456", testResult, 1L, logFile1);
        LogAssociation association2 = new LogAssociation(invocation, "W456", testResult, 1L, logFile2);

        List<LogAssociation> list = new ArrayList<>();
        list.add(association1);
        list.add(association2);

        mUploader.enqueue(list);
        mUploader.waitForUploadsSucceeded();

        List<TestArtifactUpdateRequest> requests = mFakeStub.getUpdateCallable().getRequests();
        assertEquals(2, requests.size());

        TestArtifactUpdateRequest req1 = requests.get(0);
        assertEquals("I123", req1.getInvocationId());
        assertEquals("some/path/log1.txt", req1.getResourceId());
        assertEquals("W456", req1.getWorkUnitId());
        assertEquals("TR789", req1.getResultId());

        TestArtifactUpdateRequest req2 = requests.get(1);
        assertEquals("I123", req2.getInvocationId());
        assertEquals("some/path/log2.txt", req2.getResourceId());
        assertEquals("W456", req2.getWorkUnitId());
        assertEquals("TR789", req2.getResultId());
    }

    @Test
    public void testUploadFailurePropagated() throws Exception {
        Invocation invocation = new Invocation()
                .setInvocationId("I123")
                .setPrimaryBuild(new com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor()
                        .setBuildId("B123")
                        .setBuildTarget("T123"));
        LogFile logFile = new LogFile("log.txt", "https://android-build.googleplex.com/builds/I123/some/path/log.txt", LogDataType.TEXT);
        LogAssociation association = new LogAssociation(invocation, "W456", null, 1L, logFile);

        mFakeStub.getUpdateCallable().setThrowException(new RuntimeException("Simulated upload failure"));

        mUploader.enqueue(Collections.singletonList(association));

        try {
            mUploader.waitForUploadsSucceeded();
            fail("Expected StorageException was not thrown");
        } catch (IOException e) {
            assertEquals("Update of test artifact some/path/log.txt for invocation I123 failed", e.getMessage());
            assertNotNull(e.getCause());
            assertEquals("Simulated upload failure", e.getCause().getMessage());
        }
    }

    private static class FakeTestArtifactServiceStub extends TestArtifactServiceStub {
        private final FakeUpdateCallable mUpdateCallable = new FakeUpdateCallable();

        public FakeUpdateCallable getUpdateCallable() {
            return mUpdateCallable;
        }

        @Override
        public UnaryCallable<TestArtifactUpdateRequest, BuildArtifactMetadata> updateCallable() {
            return mUpdateCallable;
        }

        @Override
        public void close() {}

        @Override
        public void shutdown() {}

        @Override
        public boolean isShutdown() {
            return false;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public void shutdownNow() {}

        @Override
        public boolean awaitTermination(long duration, TimeUnit unit) {
            return true;
        }
    }

    private static class FakeUpdateCallable
            extends UnaryCallable<TestArtifactUpdateRequest, BuildArtifactMetadata> {
        private final List<TestArtifactUpdateRequest> mRequests = Collections.synchronizedList(new ArrayList<>());
        private Exception mThrowException;

        public void setThrowException(Exception e) {
            mThrowException = e;
        }

        public List<TestArtifactUpdateRequest> getRequests() {
            return mRequests;
        }

        @Override
        public ApiFuture<BuildArtifactMetadata> futureCall(
                TestArtifactUpdateRequest request, ApiCallContext context) {
            mRequests.add(request);
            if (mThrowException != null) {
                if (mThrowException instanceof RuntimeException) {
                    throw (RuntimeException) mThrowException;
                }
                throw new RuntimeException(mThrowException);
            }
            BuildArtifactMetadata response = BuildArtifactMetadata.newBuilder()
                    .setName(request.getResourceId())
                    .setInvocationId(request.getInvocationId())
                    .setWorkUnitId(request.getWorkUnitId())
                    .setTestResultId(request.getResultId())
                    .build();
            return new FakeFuture<>(response);
        }
    }

    private static class FakeFuture<T> implements ApiFuture<T> {
        private final T mValue;

        public FakeFuture(T value) {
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
}
