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

import com.google.android.tradefed.util.androidbuildapi.AndroidBuildAPIHelper;
import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.services.androidbuildinternal.v3.model.Build;
import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestArtifactListResponse;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.collect.ImmutableList;
import com.google.internal.android.testresults.ants.v4.InvocationServiceClient;
import com.google.internal.android.testresults.ants.v4.TestArtifactServiceClient;
import com.google.internal.android.testresults.ants.v4.TestResultServiceClient;
import com.google.internal.android.testresults.ants.v4.WorkUnitServiceClient;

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

    private ClientV4(
            InvocationServiceClient invocationService,
            WorkUnitServiceClient workUnitService,
            TestResultServiceClient testResultService,
            TestArtifactServiceClient testArtifactService) {
        mInvocationServiceClient = invocationService;
        mWorkUnitServiceClient = workUnitService;
        mTestResultServiceClient = testResultService;
        mTestArtifactServiceClient = testArtifactService;
    }

    public static ITestStorageClient create(String buildEnvironment)
            throws IOException, GeneralSecurityException {
        return new ClientV4(
                AndroidBuildAPIHelper.getV4InvocationClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4WorkUnitClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestResultClient(buildEnvironment),
                AndroidBuildAPIHelper.getV4TestArtifactClient(buildEnvironment));
    }

    @Override
    public void close() {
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
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public Invocation updateInvocation(Invocation invocation) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public Invocation getInvocation(String invocationId) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public void uploadResult(TestResult result) {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public void uploadAssociations(List<LogAssociation> associations, int poolSize)
            throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public WorkUnit createWorkUnit(WorkUnit workUnit) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public WorkUnit updateWorkUnit(WorkUnit workUnit) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public WorkUnit getWorkUnit(String workUnitId) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public ImmutableList<WorkUnit> createWorkUnits(List<WorkUnit> workUnits) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public void finalizeTestResults() {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public Build createLocalBuild(Build localBuild) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public TestArtifactListResponse listTestArtifact(String invocationId, String artifactType)
            throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public BuildArtifactMetadata getTestArtifact(String invocationId, String resourceId)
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
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public File fetchTestArtifact(String invocationId, String resourceId) throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }

    @Override
    public BuildArtifactMetadata updateTestArtifact(
            BuildArtifactMetadata artifact, long legacyId, AbstractInputStreamContent content)
            throws IOException {
        throw new UnsupportedOperationException("Not implemented yet.");
    }
}
