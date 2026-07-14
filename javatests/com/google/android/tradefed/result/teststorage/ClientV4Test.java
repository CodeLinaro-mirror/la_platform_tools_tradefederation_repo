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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.android.tradefed.util.GCSFileUploader;
import com.android.tradefed.util.net.IHttpHelper;

import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.client.http.ByteArrayContent;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.UnaryCallable;
import com.google.internal.android.testresults.ants.shadow.auth.oauth2.GoogleCredentials;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.InvocationServiceClient;
import com.google.internal.android.testresults.ants.v4.TestArtifactCloneRequest;
import com.google.internal.android.testresults.ants.v4.TestArtifactGetUploadUrlRequest;
import com.google.internal.android.testresults.ants.v4.TestArtifactGetUploadUrlResponse;
import com.google.internal.android.testresults.ants.v4.TestArtifactServiceClient;
import com.google.internal.android.testresults.ants.v4.TestResultServiceClient;
import com.google.internal.android.testresults.ants.v4.WorkUnitServiceClient;
import com.google.internal.android.testresults.ants.v4.stub.TestArtifactServiceStub;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/** Unit tests for {@link ClientV4}. */
@RunWith(JUnit4.class)
public final class ClientV4Test {

    private InvocationServiceClient mMockInvocationService;
    private WorkUnitServiceClient mMockWorkUnitService;
    private TestResultServiceClient mMockTestResultService;
    private TestArtifactServiceClient mMockTestArtifactService;
    private IHttpHelper mMockHttpHelper;
    private FakeTestArtifactServiceStub mFakeStub;
    private ClientV4 mClient;

    @Before
    public void setUp() throws Exception {
        mMockInvocationService = mock(InvocationServiceClient.class);
        injectStub(mMockInvocationService, InvocationServiceClient.class, mock(com.google.internal.android.testresults.ants.v4.stub.InvocationServiceStub.class));

        mMockWorkUnitService = mock(WorkUnitServiceClient.class);
        injectStub(mMockWorkUnitService, WorkUnitServiceClient.class, mock(com.google.internal.android.testresults.ants.v4.stub.WorkUnitServiceStub.class));

        mMockTestResultService = mock(TestResultServiceClient.class);
        injectStub(mMockTestResultService, TestResultServiceClient.class, mock(com.google.internal.android.testresults.ants.v4.stub.TestResultServiceStub.class));

        mMockTestArtifactService = mock(TestArtifactServiceClient.class);
        mMockHttpHelper = mock(IHttpHelper.class);

        mFakeStub = new FakeTestArtifactServiceStub();
        injectStub(mMockTestArtifactService, TestArtifactServiceClient.class, mFakeStub);

        mClient =
                new ClientV4(
                        mMockInvocationService,
                        mMockWorkUnitService,
                        mMockTestResultService,
                        mMockTestArtifactService,
                        mock(GoogleCredentials.class),
                        mMockHttpHelper) {
                    @Override
                    GCSFileUploader createGCSFileUploader() {
                        return new GCSFileUploader() {
                            @Override
                            protected HttpURLConnection createConnection(String urlStr)
                                    throws java.io.IOException {
                                HttpURLConnection conn =
                                        mMockHttpHelper.createConnection(
                                                URI.create(urlStr).toURL(), "PUT", "");
                                return conn;
                            }
                        };
                    }
                };
    }

    private void injectStub(Object client, Class<?> clientClass, Object stub) throws Exception {
        java.lang.reflect.Field stubField = clientClass.getDeclaredField("stub");
        stubField.setAccessible(true);
        stubField.set(client, stub);
    }

    @org.junit.After
    public void tearDown() throws Exception {
        if (mClient != null) {
            mClient.close();
        }
    }

    @Test
    public void testUploadTestArtifact() throws Exception {
        String invocationId = "I123";
        String workUnitId = "W456";
        String testResultId = "TR789";
        String resourceId = "somebranch/123/sometest/inv_1/log.txt";
        String contentText = "log content";
        String contentType = "text/plain";
        String artifactType = "TEXT";

        AbstractInputStreamContent content = new ByteArrayContent(contentType, contentText.getBytes());

        HttpURLConnection mockConnection = mock(HttpURLConnection.class);
        ByteArrayOutputStream uploadStream = new ByteArrayOutputStream();
        when(mMockHttpHelper.createConnection(any(URL.class), eq("PUT"), eq("")))
                .thenReturn(mockConnection);
        when(mockConnection.getOutputStream()).thenReturn(uploadStream);
        when(mockConnection.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata artifact = new com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata()
                .setInvocationId(invocationId)
                .setWorkUnitId(workUnitId)
                .setTestResultId(testResultId)
                .setName(resourceId)
                .setContentType(contentType)
                .setArtifactType(artifactType);

        com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata result =
                mClient.uploadTestArtifact(artifact, content);

        // Verify result metadata
        assertNotNull(result);
        assertEquals(invocationId, result.getInvocationId());
        assertEquals(workUnitId, result.getWorkUnitId());
        assertEquals(testResultId, result.getTestResultId());
        assertEquals(resourceId, result.getName());
        assertEquals(contentType, result.getContentType());
        assertEquals(artifactType, result.getArtifactType());

        // Verify HTTP upload content
        assertEquals(contentText, uploadStream.toString());

        // Verify getUploadUrl request
        TestArtifactGetUploadUrlRequest getUploadUrlReq = mFakeStub.getGetUploadUrlCallable().getLastRequest();
        assertNotNull(getUploadUrlReq);
        assertEquals(invocationId, getUploadUrlReq.getInvocationId());
        assertEquals(workUnitId, getUploadUrlReq.getWorkUnitId());
        assertEquals(testResultId, getUploadUrlReq.getResultId());
        assertEquals(resourceId, getUploadUrlReq.getResourceId());

        // Verify clone request
        TestArtifactCloneRequest cloneReq = mFakeStub.getCloneCallable().getLastRequest();
        assertNotNull(cloneReq);
        assertEquals(invocationId, cloneReq.getInvocationId());
        assertEquals(workUnitId, cloneReq.getWorkUnitId());
        assertEquals(testResultId, cloneReq.getResultId());
        assertEquals(resourceId, cloneReq.getResourceId());
        assertEquals("fake-upload-token", cloneReq.getUploadToken());
    }

    // =========================================================================
    // Fakes and Stubs
    // =========================================================================

    private static class FakeTestArtifactServiceStub extends TestArtifactServiceStub {
        private final FakeGetUploadUrlCallable mGetUploadUrlCallable = new FakeGetUploadUrlCallable();
        private final FakeCloneCallable mCloneCallable = new FakeCloneCallable();

        public FakeGetUploadUrlCallable getGetUploadUrlCallable() {
            return mGetUploadUrlCallable;
        }

        public FakeCloneCallable getCloneCallable() {
            return mCloneCallable;
        }

        @Override
        public UnaryCallable<TestArtifactGetUploadUrlRequest, TestArtifactGetUploadUrlResponse> getUploadUrlCallable() {
            return mGetUploadUrlCallable;
        }

        @Override
        public UnaryCallable<TestArtifactCloneRequest, BuildArtifactMetadata> cloneCallable() {
            return mCloneCallable;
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

    private static class FakeGetUploadUrlCallable
            extends UnaryCallable<TestArtifactGetUploadUrlRequest, TestArtifactGetUploadUrlResponse> {
        private final String mSignedUrl = "http://fake-signed-url";
        private final String mUploadToken = "fake-upload-token";
        private TestArtifactGetUploadUrlRequest mLastRequest;

        public TestArtifactGetUploadUrlRequest getLastRequest() {
            return mLastRequest;
        }

        @Override
        public ApiFuture<TestArtifactGetUploadUrlResponse> futureCall(
                TestArtifactGetUploadUrlRequest request,
                com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiCallContext context) {
            mLastRequest = request;
            TestArtifactGetUploadUrlResponse response = TestArtifactGetUploadUrlResponse.newBuilder()
                    .setSignedUrl(mSignedUrl)
                    .setUploadToken(mUploadToken)
                    .build();
            return new FakeFuture<>(response);
        }
    }

    private static class FakeCloneCallable
            extends UnaryCallable<TestArtifactCloneRequest, BuildArtifactMetadata> {
        private BuildArtifactMetadata mMetadata;
        private TestArtifactCloneRequest mLastRequest;

        public TestArtifactCloneRequest getLastRequest() {
            return mLastRequest;
        }

        @Override
        public ApiFuture<BuildArtifactMetadata> futureCall(
                TestArtifactCloneRequest request,
                com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiCallContext context) {
            mLastRequest = request;
            if (mMetadata == null) {
                // Ignore key fields set in the body, take them from the request.
                var metadataBuilder = request.getBody().toBuilder()
                        .setInvocationId(request.getInvocationId())
                        .setWorkUnitId(request.getWorkUnitId())
                        .clearTestResultId()
                        .setName(request.getResourceId());
                if (request.getResultId() != null) {
                    metadataBuilder.setTestResultId(request.getResultId());
                }
                mMetadata = metadataBuilder.build();
            }
            return new FakeFuture<>(mMetadata);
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
