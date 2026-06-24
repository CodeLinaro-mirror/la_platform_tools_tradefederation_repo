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

import com.android.tradefed.util.net.HttpHelper;
import com.android.tradefed.util.net.IHttpHelper;
import com.google.android.tradefed.util.androidbuildapi.AndroidBuildAPIHelper;
import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.services.androidbuildinternal.v3.model.Build;
import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestArtifactListResponse;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.collect.ImmutableList;
import com.google.internal.android.testresults.ants.v4.InvocationGetRequest;
import com.google.internal.android.testresults.ants.v4.InvocationInsertRequest;
import com.google.internal.android.testresults.ants.v4.InvocationServiceClient;
import com.google.internal.android.testresults.ants.v4.InvocationUpdateRequest;
import com.google.internal.android.testresults.ants.v4.TestArtifactListRequest;
import com.google.internal.android.testresults.ants.v4.TestArtifactServiceClient;
import com.google.internal.android.testresults.ants.v4.TestResultServiceClient;
import com.google.internal.android.testresults.ants.v4.WorkUnitGetRequest;
import com.google.internal.android.testresults.ants.v4.WorkUnitInsertRequest;
import com.google.internal.android.testresults.ants.v4.WorkUnitServiceClient;
import com.google.internal.android.testresults.ants.v4.WorkUnitUpdateRequest;
import com.android.tradefed.util.FileUtil;

import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

/**
 * Client for interacting with Test Storage V4 API.
 *
 * <p>This class implements {@link AutoCloseable}. It is important to call {@link #close()} when
 * this client is no longer needed to ensure that underlying resources (like gRPC channels) are
 * properly released.
 */
public final class ClientV4 implements ITestStorageClient, AutoCloseable {
    private final InvocationServiceClient mInvocationServiceClient;
    private final WorkUnitServiceClient mWorkUnitServiceClient;
    private final TestResultServiceClient mTestResultServiceClient;
    private final TestArtifactServiceClient mTestArtifactServiceClient;
    private final IHttpHelper mHttpHelper;
    private final TestResultUploader mResultUploader;

    ClientV4(
            InvocationServiceClient invocationService,
            WorkUnitServiceClient workUnitService,
            TestResultServiceClient testResultService,
            TestArtifactServiceClient testArtifactService,
            IHttpHelper httpHelper) {
        mInvocationServiceClient = invocationService;
        mWorkUnitServiceClient = workUnitService;
        mTestResultServiceClient = testResultService;
        mTestArtifactServiceClient = testArtifactService;
        mHttpHelper = httpHelper;
        mResultUploader = new TestResultUploader(testResultService);
    }

    public static ITestStorageClient create(String buildEnvironment)
            throws IOException, GeneralSecurityException {
        return new ClientV4(
                AndroidBuildAPIHelper.getV4InvocationClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4WorkUnitClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestResultClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestArtifactClient(buildEnvironment),
                new HttpHelper());
    }

    @Override
    public void close() {
        if (mResultUploader != null) {
            mResultUploader.close();
        }
        if (mInvocationServiceClient != null) {
            mInvocationServiceClient.close();
        }
        if (mWorkUnitServiceClient != null) {
            mWorkUnitServiceClient.close();
        }
        if (mTestResultServiceClient != null) {
            mTestResultServiceClient.close();
        }
        if (mTestArtifactServiceClient != null) {
            mTestArtifactServiceClient.close();
        }
    }

    @Override
    public Invocation createInvocation(Invocation invocation) throws IOException {
        var toInsert = ConverterV3V4.toInvocationV4(invocation);
        var resp = mInvocationServiceClient.insert(InvocationInsertRequest.newBuilder().setBody(toInsert).build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    @Override
    public Invocation updateInvocation(Invocation invocation) throws IOException {
        var toUpdate = ConverterV3V4.toInvocationV4(invocation);
        var resp = mInvocationServiceClient.update(
                InvocationUpdateRequest.newBuilder().setResourceId(toUpdate.getInvocationId()).setBody(toUpdate)
                        .build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    @Override
    public Invocation getInvocation(String invocationId) throws IOException {
        var resp = mInvocationServiceClient.get(InvocationGetRequest.newBuilder().setResourceId(invocationId).build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    /**
     * Uploads the given test result to AnTS, asynchronously. A side-effect of this
     * method is that TestResult.setTestResultId will be called on the test result
     * if it is successfully uploaded.
     *
     * To avoid race conditions and ensure all results which can be successfully
     * uploaded are successfully uploaded, the caller should call
     * finalizeTestResults() before checking TestResult.getTestResultId().
     */
    @Override
    public void uploadResult(TestResult result) {
        mResultUploader.enqueue(result);
    }

    /**
     * Called when the client has finished calling uploadResult(...) for all test
     * results and wants to ensure all not-yet-uploaded test results are flushed
     * to the server at the end of an invocation.
     */
    @Override
    public void finalizeTestResults() throws IOException {
        mResultUploader.waitForUploadsSucceeded();
    }

    @Override
    public WorkUnit createWorkUnit(WorkUnit workUnit) throws IOException {
        var toInsert = ConverterV3V4.toWorkUnitV4(workUnit);
        var resp = mWorkUnitServiceClient.insert(WorkUnitInsertRequest.newBuilder().setBody(toInsert).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public WorkUnit updateWorkUnit(WorkUnit workUnit) throws IOException {
        var toUpdate = ConverterV3V4.toWorkUnitV4(workUnit);
        var resp = mWorkUnitServiceClient.update(WorkUnitUpdateRequest.newBuilder().setBody(toUpdate).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public WorkUnit getWorkUnit(String workUnitId) throws IOException {
        var resp = mWorkUnitServiceClient.get(WorkUnitGetRequest.newBuilder().setResourceId(workUnitId).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public ImmutableList<WorkUnit> createWorkUnits(List<WorkUnit> workUnits) throws IOException {
        // TODO(b/489257195): As AnTS v4 GAPIC client does not support OnePlatform
        // HTTP Batch, we will perform multiple calls asynchronously instead.
        // Under the hood, AnTS v4 client should use gRPC over HTTP/2 which
        // multiplexes multiple requests over the same connection.
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public Build createLocalBuild(Build localBuild) throws IOException {
        throw new UnsupportedOperationException(
                "createLocalBuild not supported with AnTS API v4; to resolve, enable Build API v4.");
    }

    @Override
    public TestArtifactListResponse listTestArtifact(String invocationId, String artifactType)
            throws IOException {
        var resp = mTestArtifactServiceClient.list(
                TestArtifactListRequest.newBuilder().setInvocationId(invocationId).setArtifactType(artifactType)
                        .build());
        var result = new TestArtifactListResponse();
        if (resp.hasNextPageToken()) {
            result.setNextPageToken(resp.getNextPageToken());
        }
        if (resp.hasPreviousPageToken()) {
            result.setPreviousPageToken(resp.getPreviousPageToken());
        }
        if (resp.getTestArtifactsCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata> list = new java.util.ArrayList<>();
            for (com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata m : resp
                    .getTestArtifactsList()) {
                var converted = ConverterV3V4.toBuildArtifactMetadataV3(m);
                list.add(converted);
            }
            result.setTestArtifacts(list);
        }
        return result;
    }

    @Override
    public BuildArtifactMetadata getTestArtifact(String invocationId, String resourceId)
            throws IOException {
        var req = com.google.internal.android.testresults.ants.v4.TestArtifactGetRequest.newBuilder()
                .setInvocationId(invocationId)
                .setResourceId(resourceId)
                .build();
        var resp = mTestArtifactServiceClient.get(req);
        return ConverterV3V4.toBuildArtifactMetadataV3(resp);
    }

    @Override
    public File fetchTestArtifact(String invocationId, String resourceId) throws IOException {
        var req = com.google.internal.android.testresults.ants.v4.TestArtifactGetDownloadUrlRequest.newBuilder()
                .setInvocationId(invocationId)
                .setResourceId(resourceId)
                .build();
        var resp = mTestArtifactServiceClient.getDownloadUrl(req);
        String signedUrl = resp.getSignedUrl();
        File f = FileUtil.createTempFile("tmp-fetch-artifact", "");
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(f)) {
            mHttpHelper.doGet(signedUrl, fos);
        } catch (IOException e) {
            FileUtil.deleteFile(f);
            throw e;
        }
        return f;
    }

    @Override
    public void uploadAssociations(List<LogAssociation> associations, int poolSize)
            throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public BuildArtifactMetadata updateTestArtifact(
            String invocationId,
            String workUnitId,
            String testResultId,
            BuildArtifactMetadata artifact,
            long legacyId)
            throws IOException {
        // TODO(b/489257195): Rather than implement this method, define specialised
        // methods for (1) uploading artifact contents and (2) associating an artifact
        // with a test result, and update the callers (i.e. AndroidBuildApiLogSaver).
        // This will be easier to follow and reflects the actual capabilities of the
        // AnTS v4 API.
        throw new UnsupportedOperationException("Not implemented.");
    }

    /**
     * Uploads the content of a test artifact to AnTS. The artifact will be
     * associated with
     * a test result separately.
     */
    @Override
    public BuildArtifactMetadata updateTestArtifact(
            BuildArtifactMetadata artifact, long legacyId, AbstractInputStreamContent content)
            throws IOException {
        // TODO(b/489257195): Rather than implement this method, define specialised
        // methods for (1) uploading artifact contents and (2) associating an artifact
        // with a test result, and update the callers (i.e. AndroidBuildApiLogSaver).
        // This will be easier to follow and reflects the actual capabilities of the
        // AnTS v4 API.
        throw new UnsupportedOperationException("Not implemented.");
    }
}
