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

import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.GCSFileUploader;
import com.android.tradefed.util.net.HttpHelper;
import com.android.tradefed.util.net.IHttpHelper;

import com.google.android.tradefed.util.androidbuildapi.AndroidBuildAPIHelper;
import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.services.androidbuildinternal.v3.model.Build;
import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestArtifactListResponse;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableList;
import com.google.internal.android.testresults.ants.shadow.auth.oauth2.GoogleCredentials;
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

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Client for interacting with Test Storage V4 API.
 *
 * <p>This class implements {@link ITestStorageClient} (which extends {@link AutoCloseable}). It is
 * important to call {@link #close()} when this client is no longer needed to ensure that
 * underlying resources (like gRPC channels) are properly released.
 */
public class ClientV4 implements ITestStorageClient {
    private final InvocationServiceClient mInvocationServiceClient;
    private final WorkUnitServiceClient mWorkUnitServiceClient;
    private final TestResultServiceClient mTestResultServiceClient;
    private final TestArtifactServiceClient mTestArtifactServiceClient;
    private final IHttpHelper mHttpHelper;
    private final LogAssociationUploader mLogAssociationUploader;
    private final TestResultUploader mResultUploader;
    private final WorkUnitsCreator mWorkUnitsCreator;
    private volatile ILogAssociationListener mListener;
    private volatile boolean mUploadsFinalized;
    private final GCSFileUploader mGCSFileUploader;
    private static final long RESUMABLE_UPLOAD_CUTOFF_BYTES = 100 * 1024L * 1024L; // 100 MiB

    public ClientV4(
            InvocationServiceClient invocationService,
            WorkUnitServiceClient workUnitService,
            TestResultServiceClient testResultService,
            TestArtifactServiceClient testArtifactService,
            GoogleCredentials gcsCredentials,
            IHttpHelper httpHelper) {
        mInvocationServiceClient = invocationService;
        mWorkUnitServiceClient = workUnitService;
        mTestResultServiceClient = testResultService;
        mTestArtifactServiceClient = testArtifactService;
        mHttpHelper = httpHelper;
        mLogAssociationUploader = new LogAssociationUploader(testArtifactService);
        mResultUploader = new TestResultUploader(testResultService, mLogAssociationUploader);
        mWorkUnitsCreator = new WorkUnitsCreator(workUnitService);
        mGCSFileUploader = createGCSFileUploader();
    }

    public ClientV4(
            InvocationServiceClient invocationService,
            WorkUnitServiceClient workUnitService,
            TestResultServiceClient testResultService,
            TestArtifactServiceClient testArtifactService,
            GoogleCredentials gcsCredentials,
            IHttpHelper httpHelper,
            int maxConcurrentBatchInserts,
            int maxBatchSize,
            int insertBatchSize) {
        mInvocationServiceClient = invocationService;
        mWorkUnitServiceClient = workUnitService;
        mTestResultServiceClient = testResultService;
        mTestArtifactServiceClient = testArtifactService;
        mHttpHelper = httpHelper;
        mLogAssociationUploader = new LogAssociationUploader(testArtifactService);
        mResultUploader =
                new TestResultUploader(
                        testResultService,
                        mLogAssociationUploader,
                        maxConcurrentBatchInserts,
                        maxBatchSize,
                        insertBatchSize);
        mWorkUnitsCreator = new WorkUnitsCreator(workUnitService);
        mGCSFileUploader = createGCSFileUploader();
    }

    public static ITestStorageClient create(String buildEnvironment) throws IOException {
        return new ClientV4(
                AndroidBuildAPIHelper.getV4InvocationClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4WorkUnitClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestResultClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestArtifactClient(buildEnvironment),
                AndroidBuildAPIHelper.createAnTSV4Credential(),
                new HttpHelper());
    }

    public static ITestStorageClient create(
            String buildEnvironment,
            int maxConcurrentBatchInserts,
            int maxBatchSize,
            int insertBatchSize)
            throws IOException {
        return new ClientV4(
                AndroidBuildAPIHelper.getV4InvocationClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4WorkUnitClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestResultClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestArtifactClient(buildEnvironment),
                AndroidBuildAPIHelper.createAnTSV4Credential(),
                new HttpHelper(),
                maxConcurrentBatchInserts,
                maxBatchSize,
                insertBatchSize);
    }

    @Override
    public void close() {
        if (mResultUploader != null) {
            mResultUploader.close();
        }
        if (mLogAssociationUploader != null) {
            mLogAssociationUploader.close();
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
        var resp = mInvocationServiceClient
                .insert(InvocationInsertRequest.newBuilder().setBody(toInsert).build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    @Override
    public Invocation updateInvocation(Invocation invocation) throws IOException {
        var toUpdate = ConverterV3V4.toInvocationV4(invocation);
        var resp = mInvocationServiceClient.update(
                InvocationUpdateRequest.newBuilder().setResourceId(toUpdate.getInvocationId())
                        .setBody(toUpdate)
                        .build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    @Override
    public Invocation getInvocation(String invocationId) throws IOException {
        var resp = mInvocationServiceClient
                .get(InvocationGetRequest.newBuilder().setResourceId(invocationId).build());
        return ConverterV3V4.toInvocationV3(resp);
    }

    /**
     * Uploads the given test result and related log associations to AnTS, asynchronously. A
     * side-effect of this method is that TestResult.setTestResultId will be called on the test
     * result if it is successfully uploaded. To avoid race conditions and ensure all results which
     * can be successfully uploaded are successfully uploaded, the caller should call
     * finalizeTestResults() before checking TestResult.getTestResultId().
     */
    @Override
    public void uploadResult(TestResultUploadRequest request) {
        if (mUploadsFinalized) {
            throw new IllegalStateException(
                    "Cannot upload test results after finalizeUploads has been called");
        }
        mResultUploader.enqueue(request);
    }

    /**
     * Called when the client has finished calling uploadResult(...) for all test results and wants
     * to ensure all not-yet-uploaded test results are flushed to the server at the end of an
     * invocation.
     */
    @Override
    public void finalizeUploads() throws IOException {
        try {
            mUploadsFinalized = true;
            mResultUploader.waitForUploadsSucceeded();
        } finally {
            // Make sure that the log associations are awaited even if there
            // were errors uploading test results.
            // Log associations must be wound up only once all test results
            // are uploaded, as some log associations will not be enqueued
            // for upload until all test results are uploaded.
            mLogAssociationUploader.waitForUploadsSucceeded();
        }
    }

    @Override
    public WorkUnit createWorkUnit(WorkUnit workUnit) throws IOException {
        var toInsert = ConverterV3V4.toWorkUnitV4(workUnit);
        var resp = mWorkUnitServiceClient
                .insert(WorkUnitInsertRequest.newBuilder().setBody(toInsert).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public WorkUnit updateWorkUnit(WorkUnit workUnit) throws IOException {
        var toUpdate = ConverterV3V4.toWorkUnitV4(workUnit);
        var resp = mWorkUnitServiceClient
                .update(WorkUnitUpdateRequest.newBuilder().setBody(toUpdate).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public WorkUnit getWorkUnit(String workUnitId) throws IOException {
        var resp = mWorkUnitServiceClient
                .get(WorkUnitGetRequest.newBuilder().setResourceId(workUnitId).build());
        return ConverterV3V4.toWorkUnitV3(resp);
    }

    @Override
    public ImmutableList<WorkUnit> createWorkUnits(List<WorkUnit> workUnits) throws IOException {
        return mWorkUnitsCreator.createWorkUnits(workUnits);
    }

    @Override
    public Build createLocalBuild(Build localBuild) throws IOException {
        // This method is never called by ResultReporter if Build API v4 is enabled.
        throw new UnsupportedOperationException(
                "createLocalBuild not supported with AnTS API v4; to resolve, enable Build API"
                        + " v4.");
    }

    @Override
    public TestArtifactListResponse listTestArtifact(String invocationId, String artifactType)
            throws IOException {
        var resp = mTestArtifactServiceClient.list(
                TestArtifactListRequest.newBuilder().setInvocationId(invocationId)
                        .setArtifactType(artifactType)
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
        var req = com.google.internal.android.testresults.ants.v4.TestArtifactGetRequest
                .newBuilder()
                .setInvocationId(invocationId)
                .setResourceId(resourceId)
                .build();
        var resp = mTestArtifactServiceClient.get(req);
        return ConverterV3V4.toBuildArtifactMetadataV3(resp);
    }

    @Override
    public File fetchTestArtifact(String invocationId, String resourceId) throws IOException {
        var req = com.google.internal.android.testresults.ants.v4.TestArtifactGetDownloadUrlRequest
                .newBuilder()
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
        // Only deal with work unit log associations here, as the test result log
        // associations are already dealt with in uploadResult().
        java.util.List<LogAssociation> workUnitAssociations = new java.util.ArrayList<>();
        for (LogAssociation association : associations) {
            if (association.isWorkUnitScoped()) {
                workUnitAssociations.add(association);
            }
        }

        if (mUploadsFinalized) {
            // Unfortunately, the parent ResultReporter does not have a callback
            // from Tradefed to say things are really done, so it instead wraps
            // things up on the invocation end callback. Unfortunately, there can be
            // straggling log associations that need to be are reported after that.
            // We deal with those here by a synchronous upload step.
            // TODO: Get tradefed to make a new callback, so we don't have to do this,
            // and so that we have a chance for errors at this stage of the upload
            // process to propagate up to the root work unit for the TF invocation.
            LogAssociationUploader uploader =
                    new LogAssociationUploader(mTestArtifactServiceClient);
            uploader.setListener(mListener);
            uploader.enqueue(associations);
            uploader.waitForUploadsSucceeded();
            return;
        }
        // Normal path: log associations upload asynchronously.
        if (!workUnitAssociations.isEmpty()) {
            mLogAssociationUploader.enqueue(workUnitAssociations);
        }
    }

    /**
     * Sets the listener to be notified once log associations have been uploaded successfully.
     *
     * @param listener The listener to register.
     */
    @Override
    public void setAssociationListener(ILogAssociationListener listener) {
        mLogAssociationUploader.setListener(listener);
        mListener = listener;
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
     * Uploads the content of a test artifact to AnTS. The artifact will be associated with a test
     * result separately.
     */
    @Override
    public BuildArtifactMetadata updateTestArtifact(
            BuildArtifactMetadata artifact, long legacyId, AbstractInputStreamContent content)
            throws IOException {
        // This method has been replaced by uploadTestArtifact().
        throw new UnsupportedOperationException(
                "Not implemented, use uploadTestArtifact() instead.");
    }

    @com.google.common.annotations.VisibleForTesting
    GCSFileUploader createGCSFileUploader() {
        return new GCSFileUploader();
    }

    /**
     * Uploads the content of a test artifact using the AnTS v4 API.
     */
    public com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata uploadTestArtifact(
            BuildArtifactMetadata artifact, AbstractInputStreamContent content)
            throws IOException {
        String invocationId = artifact.getInvocationId();
        String workUnitId = artifact.getWorkUnitId();
        String testResultId = artifact.getTestResultId();
        String resourceId = artifact.getName();
        if (Strings.isNullOrEmpty(invocationId)) {
            throw new IllegalArgumentException("artifact.invocation_id is required");
        }
        if (Strings.isNullOrEmpty(workUnitId)) {
            throw new IllegalArgumentException("artifact.work_unit_id is required");
        }
        var getUploadUrlRequestBuilder =
                com.google.internal.android.testresults.ants.v4.TestArtifactGetUploadUrlRequest
                        .newBuilder()
                        .setResourceId(resourceId)
                        .setInvocationId(invocationId)
                        .setWorkUnitId(workUnitId)
                        .setResourceId(resourceId);
        if (!Strings.isNullOrEmpty(testResultId)) {
            // This is not required right now, it can be associated later via
            // uploadAssociations(...).
            getUploadUrlRequestBuilder.setResultId(testResultId);
        }
        if (content.getLength() > RESUMABLE_UPLOAD_CUTOFF_BYTES) {
            getUploadUrlRequestBuilder.setIsResumableUpload(true);
        }

        var getUploadUrlResponse =
                mTestArtifactServiceClient.getUploadUrl(getUploadUrlRequestBuilder.build());
        // Only one of sessionUrl and signedUrl should be set by the server.
        String signedUrl = getUploadUrlResponse.getSignedUrl();
        String sessionUrl = getUploadUrlResponse.getSessionUrl();
        String uploadToken = getUploadUrlResponse.getUploadToken();

        if (!Strings.isNullOrEmpty(signedUrl)) {
            mGCSFileUploader.uploadWithSignedUrl(signedUrl, content);
        } else if (!Strings.isNullOrEmpty(sessionUrl)) {
            mGCSFileUploader.resumableUploadWithSessionUrl(sessionUrl, content);
        } else {
            throw new IOException("No signedUrl or sessionUrl returned from server.");
        }

        var bodyBuilder = com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata
                .newBuilder();
        if (!Strings.isNullOrEmpty(artifact.getArtifactType())) {
            bodyBuilder.setArtifactType(artifact.getArtifactType());
        }
        if (!Strings.isNullOrEmpty(artifact.getContentType())) {
            bodyBuilder.setContentType(artifact.getContentType());
        }

        var cloneRequestBuilder =
                com.google.internal.android.testresults.ants.v4.TestArtifactCloneRequest
                        .newBuilder()
                        .setInvocationId(invocationId)
                        .setWorkUnitId(workUnitId)
                        .setResourceId(resourceId)
                        .setUploadToken(uploadToken)
                        .setBody(bodyBuilder);
        if (!Strings.isNullOrEmpty(testResultId)) {
            cloneRequestBuilder.setResultId(testResultId);
        }

        var clonedMetadataV4 = mTestArtifactServiceClient.clone(cloneRequestBuilder.build());
        return ConverterV3V4.toBuildArtifactMetadataV3(clonedMetadataV4);
    }
}
