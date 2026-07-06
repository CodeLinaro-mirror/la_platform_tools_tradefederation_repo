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
package com.google.android.tradefed.result;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.when;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.invoker.TestInvocation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.StreamUtil;

import com.google.android.tradefed.build.RemoteBuildInfo;
import com.google.android.tradefed.result.teststorage.ClientV4;
import com.google.android.tradefed.result.teststorage.LogAssociation;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.FileContent;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException.Builder;
import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Unit tests for {@link AndroidBuildApiLogSaver}.
 *
 * <p>Depends on filesystem I/O.
 */
@RunWith(JUnit4.class)
public class AndroidBuildApiLogSaverTest {
    private static final String BUILD_ID = "88888";
    private static final String TRAIN_BUILD_ID = "T3136476";
    private static final String BRANCH = "somebranch";
    private static final String TEST_TAG = "sometest";
    private static final String BUILD_FLAVOR = "someflavor";
    private static final String BUILD_ATTEMPT_ID = "attempt_id";
    private static final String BUILD_TYPE = RemoteBuildInfo.BuildType.SUBMITTED.toString();
    private static final String TRAIN_BUILD_TYPE = RemoteBuildInfo.BuildType.TRAIN.toString();
    private static final String BUILD_TARGET = "build_target";
    private static final String TEST_RESULT_ID_KEY = "test_result_id";
    private static final Long TEST_RESULT_ID = 12345L;
    private static final String REMOTE_PATH_PATTERN = "somebranch/88888/sometest/inv_.*";
    private static final String REMOTE_PATH_PATTERN_TRAIN = "somebranch/T3136476/sometest/inv_.*";

    private AndroidBuildApiLogSaver mSaver;
    private IBuildInfo mMockBuild = null;
    private IBuildInfo mMockTrainBuild = null;
    private IInvocationContext mContext = null;
    private IInvocationContext mContextTrainBuild = null;
    private File mLogRootDir;
    private final List<String> mUploadedFiles = new LinkedList<>();
    private Boolean mShouldUpload;
    private Map<String, String> mBuildAttributes = new HashMap<String, String>();
    private Map<String, String> mTrainBuildAttributes = new HashMap<String, String>();
    private Boolean mAllowUpload;
    private boolean mBuildExist = true;
    private boolean mTestResultExist = true;
    private OptionSetter mSetter;

    @Before
    public void setUp() throws Exception {

        mMockBuild = Mockito.mock(IBuildInfo.class);
        when(mMockBuild.getBuildBranch()).thenReturn(BRANCH);
        when(mMockBuild.getBuildId()).thenReturn(BUILD_ID);
        when(mMockBuild.getTestTag()).thenReturn(TEST_TAG);
        when(mMockBuild.getBuildFlavor()).thenReturn(BUILD_FLAVOR);
        mBuildAttributes.put("build_attempt_id", BUILD_ATTEMPT_ID);
        mBuildAttributes.put("build_type", BUILD_TYPE);
        mBuildAttributes.put("build_target", BUILD_TARGET);
        when(mMockBuild.getBuildAttributes()).thenReturn(mBuildAttributes);
        mContext = new InvocationContext();
        mContext.addDeviceBuildInfo("Device", mMockBuild);
        mContext.addInvocationAttribute("invocation_id", "I9999");
        mContext.addInvocationAttribute("work_unit_id", "W8888");

        mMockTrainBuild = Mockito.mock(IBuildInfo.class);
        when(mMockTrainBuild.getBuildBranch()).thenReturn(BRANCH);
        when(mMockTrainBuild.getBuildId()).thenReturn(TRAIN_BUILD_ID);
        when(mMockTrainBuild.getTestTag()).thenReturn(TEST_TAG);
        when(mMockTrainBuild.getBuildFlavor()).thenReturn(BUILD_FLAVOR);
        mTrainBuildAttributes.put("build_attempt_id", BUILD_ATTEMPT_ID);
        mTrainBuildAttributes.put("build_type", TRAIN_BUILD_TYPE);
        mTrainBuildAttributes.put("build_target", BUILD_TARGET);
        when(mMockTrainBuild.getBuildAttributes()).thenReturn(mTrainBuildAttributes);
        mContextTrainBuild = new InvocationContext();
        mContextTrainBuild.addDeviceBuildInfo("Device", mMockTrainBuild);

        mShouldUpload = false;
        mAllowUpload = true;

        mLogRootDir = FileUtil.createTempDir("AndroidBuildApiLogSaverTest");
        mSaver = new TestableAndroidBuildApiLogSaver();
    }

    public class TestableAndroidBuildApiLogSaver extends AndroidBuildApiLogSaver {
        private ClientV4 mMockClientV4 = null;

        public void setMockClientV4(ClientV4 mockClientV4) {
            mMockClientV4 = mockClientV4;
        }

        @Override
        ClientV4 getClientV4() throws IOException {
            if (mMockClientV4 == null) {
                throw new IOException(
                        "AnTS v4 client test double not specified; did you need to call"
                                + " setMockClientV4()?");
            }
            return mMockClientV4;
        }

        @Override
        public void invocationStarted(IInvocationContext context) {
            super.invocationStarted(context);
            // simulate the context getting locked after invocation started.
            ((InvocationContext) context).lockAttributes();
        }

        @Override
        synchronized com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                getV3Client() {
            return Mockito.mock(
                    com.google.api.services.androidbuildinternal.v3.Androidbuildinternal.class,
                    Mockito.RETURNS_DEEP_STUBS);
        }

        @Override
        boolean checkBuildExist(String buildId, String buildTarget) {
            return mBuildExist;
        }

        @Override
        protected void runUpdate(
                com.google.api.services.androidbuildinternal.v3.Androidbuildinternal client,
                String filePath,
                String resourceId,
                String md5,
                FileContent fileContent,
                LogDataType type,
                String contentType)
                throws IOException {
            if (mAllowUpload) {
                mUploadedFiles.add(filePath);
            } else {
                throw new GoogleJsonResponseException(
                        new Builder(409, "error message", new HttpHeaders()), null);
            }
        }

        @Override
        boolean shouldUpload() {
            return mShouldUpload;
        }

        @Override
        File getLogRootPath() {
            return mLogRootDir;
        }

        @Override
        boolean isSandbox() {
            return false;
        }
    }

    @After
    public void tearDown() throws Exception {
        FileUtil.recursiveDelete(mLogRootDir);
    }

    @Test
    public void testGenerateAndroidBuildApiPath() {
        String remotePath =
                mSaver.generateAndroidBuildApiPath(Arrays.asList(new String[] {"a", "b", "c"}));
        assertThat(remotePath).isEqualTo("a/b/c");
    }

    /**
     * Test {@link AndroidBuildApiLogSaver#invocationStarted(IInvocationContext)} that use test's
     * build info to create test result.
     */
    @Test
    public void testInvocationStarted() throws Exception {
        mSaver.invocationStarted(mContext);

        assertThat(mSaver.getBuildInfo()).isEqualTo(mMockBuild);
        assertThat(mSaver.getRemotePath()).matches(REMOTE_PATH_PATTERN);
        assertThat(mSaver.getLogStagingDir().getPath())
                .matches(mLogRootDir.getPath() + "/" + REMOTE_PATH_PATTERN);
    }

    /**
     * Test {@link AndroidBuildApiLogSaver#invocationStarted(IInvocationContext)} that use test's
     * build info for train build to create test result.
     */
    @Test
    public void testInvocationStarted_trainBuild() throws Exception {
        mSaver.invocationStarted(mContextTrainBuild);

        assertThat(mSaver.getBuildInfo()).isEqualTo(mMockTrainBuild);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildType)
                .isEqualTo(RemoteBuildInfo.BuildType.TRAIN);
        assertThat(mSaver.getRemotePath()).matches(REMOTE_PATH_PATTERN_TRAIN);
        assertThat(mSaver.getLogStagingDir().getPath())
                .matches(mLogRootDir.getPath() + "/" + REMOTE_PATH_PATTERN_TRAIN);
    }

    /**
     * Test {@link AndroidBuildApiLogSaver#invocationStarted(IInvocationContext)} that use test's
     * stub build info to create test result.
     */
    @Test
    public void testInvocationStarted_stubBuild() throws Exception {
        mSaver.setUseStubBuild(true);
        mSaver.invocationStarted(mContext);

        assertThat(mSaver.getTestResultIdentity().mTestResultBuildId)
                .isEqualTo(AndroidBuildApiLogSaver.DEFAULT_STUB_BUILD_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildTarget)
                .isEqualTo(AndroidBuildApiLogSaver.DEFAULT_STUB_BUILD_TARGET);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildAttemptId)
                .isEqualTo(AndroidBuildApiLogSaver.DEFAULT_STUB_BUILD_ATTEMPT_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildType)
                .isEqualTo(RemoteBuildInfo.BuildType.SUBMITTED);
        assertThat(mSaver.getRemotePath()).matches(REMOTE_PATH_PATTERN);
        assertThat(mSaver.getLogStagingDir().getPath())
                .matches(mLogRootDir.getPath() + "/" + REMOTE_PATH_PATTERN);
    }

    /**
     * Test {@link AndroidBuildApiLogSaver#invocationStarted(IInvocationContext)} that use test
     * result id in context.
     */
    @Test
    public void testInvocationStarted_withContext_withTestResultId() throws Exception {
        mSaver.invocationStarted(mContext);

        assertThat(mSaver.getTestResultIdentity().mTestResultBuildId).isEqualTo(BUILD_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildTarget).isEqualTo(BUILD_TARGET);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildAttemptId)
                .isEqualTo(BUILD_ATTEMPT_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildType)
                .isEqualTo(RemoteBuildInfo.BuildType.SUBMITTED);

        assertThat(mSaver.getBuildInfo()).isEqualTo(mMockBuild);
        assertThat(mSaver.getRemotePath()).matches(REMOTE_PATH_PATTERN);
        assertThat(mSaver.getLogStagingDir().getPath())
                .matches(mLogRootDir.getPath() + "/" + REMOTE_PATH_PATTERN);
    }

    /**
     * Test {@link AndroidBuildApiLogSaver#invocationStarted(IInvocationContext)} that with invalid
     * test result id in context.
     */
    @Test
    public void testInvocationStarted_withContext_withWrongTestResultId() throws Exception {
        mContext.addInvocationAttribute(TEST_RESULT_ID_KEY, "-1"); // Will not use this id.
        mTestResultExist = false;
        mSaver.invocationStarted(mContext);

        assertThat(mSaver.getTestResultIdentity().mTestResultBuildId).isEqualTo(BUILD_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildTarget).isEqualTo(BUILD_TARGET);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildAttemptId)
                .isEqualTo(BUILD_ATTEMPT_ID);
        assertThat(mSaver.getTestResultIdentity().mTestResultBuildType)
                .isEqualTo(RemoteBuildInfo.BuildType.SUBMITTED);

        assertThat(mSaver.getBuildInfo()).isEqualTo(mMockBuild);
        assertThat(mSaver.getRemotePath()).matches(REMOTE_PATH_PATTERN);
        assertThat(mSaver.getLogStagingDir().getPath())
                .matches(mLogRootDir.getPath() + "/" + REMOTE_PATH_PATTERN);
    }

    @Test
    public void testGetPath() throws Exception {
        mSaver.invocationStarted(mContext);
        String path = mSaver.getRemoteFilePath("filename");
        assertThat(path).matches(REMOTE_PATH_PATTERN + "/filename");
    }

    @Test
    public void testGetUrl() throws Exception {
        mSaver.invocationStarted(mContext);
        String url = mSaver.getRemoteFileUrl("filename");
        assertThat(url)
                .matches(
                        "https://android-build.googleplex.com/builds/I9999/"
                                + REMOTE_PATH_PATTERN
                                + "/filename");
    }

    @Test
    public void testGetBuildTarget() throws Exception {
        mSaver.invocationStarted(mContext);
        String build_target = mSaver.getBuildTarget();
        assertThat(build_target).isEqualTo(BUILD_TARGET);
    }

    @Test
    public void testGetBuildTarget_noBuildTarget() throws Exception {
        mSaver.invocationStarted(mContext);
        mBuildAttributes.remove("build_target");
        String build_target = mSaver.getBuildTarget();
        assertThat(build_target).isEqualTo(BUILD_FLAVOR);
    }

    @Test
    public void testSaveLogData() throws Exception {
        mShouldUpload = true;
        String[] uploadedResourceId = new String[1];
        mSaver =
                new TestableAndroidBuildApiLogSaver() {
                    @Override
                    protected void runUpdate(
                            com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                                    client,
                            String filePath,
                            String resourceId,
                            String md5,
                            FileContent fileContent,
                            LogDataType type,
                            String contentType)
                            throws IOException {
                        uploadedResourceId[0] = resourceId;
                    }
                };
        mSaver.setUsePeriodicUpload(false);
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mSaver.setCompressFiles(false);
        mSaver.invocationStarted(mContext);
        LogFile logFile = mSaver.saveLogData("dataname", LogDataType.TEXT, input);
        assertThat(logFile.isText()).isTrue();
        assertThat(logFile.isCompressed()).isFalse();
        assertThat(logFile.getPath()).matches(".*/dataname_.*\\.txt");
        assertThat(logFile.getUrl())
                .matches(
                        "https://android-build.googleplex.com/builds/I9999/somebranch/88888/sometest/.*/dataname_.*\\.txt");
        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        File loggedFile = logs[0];
        assertThat(FileUtil.readStringFromFile(loggedFile)).isEqualTo("test");
        assertThat(loggedFile.getName()).isEqualTo(new File(logFile.getPath()).getName());
        mSaver.invocationEnded(0L);
        // Verify that uploaded log resource id matched logFile one
        LogAssociation verifObject =
                new LogAssociation(
                        new Invocation().setInvocationId("invocation-001"),
                        "work-unit-001",
                        new TestResult().setTestResultId("test-result-001"),
                        1337429000L,
                        logFile);
        assertThat(uploadedResourceId[0]).isEqualTo(verifObject.getResourceId());
    }

    @Test
    public void testSaveLogFile() throws Exception {
        mShouldUpload = true;
        String[] uploadedResourceId = new String[1];
        mSaver =
                new TestableAndroidBuildApiLogSaver() {
                    @Override
                    protected void runUpdate(
                            com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                                    client,
                            String filePath,
                            String resourceId,
                            String md5,
                            FileContent fileContent,
                            LogDataType type,
                            String contentType)
                            throws IOException {
                        uploadedResourceId[0] = resourceId;
                    }
                };
        mSaver.setUsePeriodicUpload(false);

        File log = FileUtil.createTempFile("dataname_", ".txt");
        try {
            FileUtil.writeToFile("test", log);
            mSaver.setCompressFiles(false);
            mSaver.invocationStarted(mContext);
            LogFile logFile = mSaver.saveLogFile(log.getName(), LogDataType.TEXT, log);
            assertThat(logFile.isText()).isTrue();
            assertThat(logFile.isCompressed()).isFalse();
            assertThat(logFile.getPath()).matches(".*/dataname_.*\\.txt");
            assertThat(logFile.getUrl())
                    .matches(
                            "https://android-build.googleplex.com/builds/I9999/somebranch/88888/sometest/.*/dataname_.*\\.txt");
            File[] logs = mSaver.getLogStagingDir().listFiles();
            assertThat(logs.length).isEqualTo(1);
            File loggedFile = logs[0];
            assertThat(FileUtil.readStringFromFile(loggedFile)).isEqualTo("test");
            assertThat(loggedFile.getName()).isEqualTo(new File(logFile.getPath()).getName());
            mSaver.invocationEnded(0L);
            // Verify that uploaded log resource id matched logFile one
            LogAssociation verifObject =
                    new LogAssociation(
                            new Invocation().setInvocationId("invocation-001"),
                            "work-unit-001",
                            new TestResult().setTestResultId("test-result-001"),
                            1337429000L,
                            logFile);
            assertThat(uploadedResourceId[0]).isEqualTo(verifObject.getResourceId());
        } finally {
            FileUtil.deleteFile(log);
        }
    }

    @Test
    public void testSaveLogData_sandboxed() throws Exception {
        mShouldUpload = true;
        String[] uploadedResourceId = new String[1];
        mSaver =
                new TestableAndroidBuildApiLogSaver() {
                    @Override
                    protected void runUpdate(
                            com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                                    client,
                            String filePath,
                            String resourceId,
                            String md5,
                            FileContent fileContent,
                            LogDataType type,
                            String contentType)
                            throws IOException {
                        CLog.i("resourceId %s", resourceId);
                        uploadedResourceId[0] = resourceId;
                    }

                    @Override
                    boolean isSandbox() {
                        return true;
                    }
                };
        mSaver.setUsePeriodicUpload(false);
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mSaver.setCompressFiles(false);
        mSaver.invocationStarted(mContext);
        LogFile logFile = mSaver.saveLogData("dataname", LogDataType.TEXT, input);
        assertThat(logFile.isText()).isTrue();
        assertThat(logFile.isCompressed()).isFalse();
        assertThat(logFile.getPath()).matches(".*/sandbox-dataname_.*\\.txt");
        assertThat(logFile.getUrl())
                .matches(
                        "https://android-build.googleplex.com/builds/I9999/somebranch/88888/sometest/.*/sandbox-dataname_.*\\.txt");
        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        File loggedFile = logs[0];
        assertThat(FileUtil.readStringFromFile(loggedFile)).isEqualTo("test");
        assertThat(loggedFile.getName()).isEqualTo(new File(logFile.getPath()).getName());
        mSaver.invocationEnded(0L);
        // Verify that uploaded log resource id matched logFile one
        LogAssociation verifObject =
                new LogAssociation(
                        new Invocation().setInvocationId("invocation-001"),
                        "work-unit-001",
                        new TestResult().setTestResultId("test-result-001"),
                        1337429000L,
                        logFile);
        assertThat(uploadedResourceId[0]).isEqualTo(verifObject.getResourceId());
    }

    @Test
    public void testSaveLogFile_sandboxed() throws Exception {
        mShouldUpload = true;
        String[] uploadedResourceId = new String[1];
        mSaver =
                new TestableAndroidBuildApiLogSaver() {
                    @Override
                    protected void runUpdate(
                            com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                                    client,
                            String filePath,
                            String resourceId,
                            String md5,
                            FileContent fileContent,
                            LogDataType type,
                            String contentType)
                            throws IOException {
                        uploadedResourceId[0] = resourceId;
                    }

                    @Override
                    boolean isSandbox() {
                        return true;
                    }
                };
        mSaver.setUsePeriodicUpload(false);

        File log = FileUtil.createTempFile("dataname_", ".txt");
        try {
            FileUtil.writeToFile("test", log);
            mSaver.setCompressFiles(false);
            mSaver.invocationStarted(mContext);
            LogFile logFile = mSaver.saveLogFile(log.getName(), LogDataType.TEXT, log);
            assertThat(logFile.isText()).isTrue();
            assertThat(logFile.isCompressed()).isFalse();
            assertThat(logFile.getPath()).matches(".*/sandbox-dataname_.*\\.txt");
            assertThat(logFile.getUrl())
                    .matches(
                            "https://android-build.googleplex.com/builds/I9999/somebranch/88888/sometest/.*/sandbox-dataname_.*\\.txt");
            File[] logs = mSaver.getLogStagingDir().listFiles();
            assertThat(logs.length).isEqualTo(1);
            File loggedFile = logs[0];
            assertThat(FileUtil.readStringFromFile(loggedFile)).isEqualTo("test");
            assertThat(loggedFile.getName()).isEqualTo(new File(logFile.getPath()).getName());
            mSaver.invocationEnded(0L);
            // Verify that uploaded log resource id matched logFile one
            LogAssociation verifObject =
                    new LogAssociation(
                            new Invocation().setInvocationId("invocation-001"),
                            "work-unit-001",
                            new TestResult().setTestResultId("test-result-001"),
                            1337429000L,
                            logFile);
            assertThat(uploadedResourceId[0]).isEqualTo(verifObject.getResourceId());
        } finally {
            FileUtil.deleteFile(log);
        }
    }

    /**
     * When logging the host_log and end_host_log, append to the original host_log instead of
     * logging a separate file. This always to complete the host_log that is already tracked by
     * other result_reporters like Sponge.
     */
    @Test
    public void testSaveLogData_host_log_end() throws Exception {
        InputStream hostLogOriginal = new ByteArrayInputStream("test\n".getBytes());
        File endHostLogFile = FileUtil.createTempFile("testSaveLogData_host_log_end", ".txt");
        try {
            FileUtil.writeToFile("end\n", endHostLogFile);
            InputStream endHostLog = new FileInputStream(endHostLogFile);

            mSaver.setCompressFiles(false);
            mSaver.invocationStarted(mContext);
            LogFile hostLog =
                    mSaver.saveLogData(
                            TestInvocation.TRADEFED_LOG_NAME, LogDataType.TEXT, hostLogOriginal);
            assertThat(hostLog.isText()).isTrue();
            assertThat(hostLog.isCompressed()).isFalse();
            assertThat(hostLog.getPath()).matches(".*host_log.*\\.txt");
            File[] logs = mSaver.getLogStagingDir().listFiles();
            assertThat(logs.length).isEqualTo(1);
            assertThat(FileUtil.readStringFromFile(logs[0])).isEqualTo("test\n");

            mSaver.saveLogData(TestInvocation.TRADEFED_END_HOST_LOG, LogDataType.TEXT, endHostLog);
            logs = mSaver.getLogStagingDir().listFiles();
            // We did always save an actual file for end_log.
            List<File> sortedFiles = Arrays.asList(logs);
            Collections.sort(sortedFiles);
            assertThat(sortedFiles.size()).isEqualTo(2);
            assertThat(FileUtil.readStringFromFile(sortedFiles.get(1))).isEqualTo("test\nend\n");
            assertThat(FileUtil.readStringFromFile(sortedFiles.get(0))).isEqualTo("end\n");
        } finally {
            FileUtil.deleteFile(endHostLogFile);
        }
    }

    @Test
    public void testSaveLogData_filenameWithHash() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mSaver.setCompressFiles(false);
        mSaver.invocationStarted(mContext);
        LogFile logFile = mSaver.saveLogData("log#dataname", LogDataType.TEXT, input);
        assertThat(logFile.isText()).isTrue();
        assertThat(logFile.isCompressed()).isFalse();
        // Direct convertion is done.
        assertThat(logFile.getPath()).matches(".*/log#dataname_.*\\.txt");
        // Via the logger it will keep the '.'
        assertThat(logFile.getUrl()).matches("http.*/log\\%23dataname_.*\\.txt");
        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        assertThat(FileUtil.readStringFromFile(logs[0])).isEqualTo("test");
    }

    @Test
    public void testSaveLogData_filenameWithSpace() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mSaver.setCompressFiles(false);
        mSaver.invocationStarted(mContext);
        LogFile logFile = mSaver.saveLogData("log dataname", LogDataType.TEXT, input);
        assertThat(logFile.isText()).isTrue();
        assertThat(logFile.isCompressed()).isFalse();
        assertThat(logFile.getPath()).matches(".*log dataname_.*\\.txt");

        assertThat(logFile.getUrl()).matches(".*/log%20dataname_.*\\.txt");
        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        assertThat(FileUtil.readStringFromFile(logs[0])).isEqualTo("test");
    }

    @Test
    public void testSaveLogData_compress() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mSaver.setCompressFiles(true);
        mSaver.invocationStarted(mContext);
        LogFile logFile = mSaver.saveLogData("dataname", LogDataType.TEXT, input);

        assertThat(logFile.isText()).isTrue();
        assertThat(logFile.isCompressed()).isTrue();
        assertThat(logFile.getPath()).matches(".*dataname_.*\\.gz");

        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        GZIPInputStream inputStream = new GZIPInputStream(new FileInputStream(logs[0]));
        String uncompressed = StreamUtil.getStringFromStream(inputStream);
        assertThat(uncompressed).isEqualTo("test");
    }

    @Test
    public void testSaveLogData_withRemoveStagedFilesFalse() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());
        mSetter = new OptionSetter(mSaver);
        mSetter.setOptionValue("remove-staged-files", "false");
        mSaver.setCompressFiles(false);
        mSaver.setUsePeriodicUpload(false);
        mSaver.invocationStarted(mContext);
        mShouldUpload = true;
        mSaver.invocationEnded(0L);

        mSaver.saveLogData("dataname", LogDataType.TEXT, input);

        assertThat(mSaver.getLogStagingDir().exists()).isTrue();
    }

    @Test
    public void testSaveLogData_withRemoveStagedFilesTrue() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());
        mSetter = new OptionSetter(mSaver);
        mSetter.setOptionValue("remove-staged-files", "true");
        mSaver.setCompressFiles(false);
        mSaver.setUsePeriodicUpload(false);
        mSaver.invocationStarted(mContext);
        mShouldUpload = true;
        mSaver.invocationEnded(0L);

        mSaver.saveLogData("dataname", LogDataType.TEXT, input);

        assertThat(mSaver.getLogStagingDir().exists()).isFalse();
    }

    @Test
    public void testInvocationEnded() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mShouldUpload = true;
        mSaver.setCompressFiles(false);
        mSaver.setUsePeriodicUpload(false);
        mSaver.invocationStarted(mContext);
        mSaver.saveLogData("dataname", LogDataType.TEXT, input);
        mSaver.invocationEnded(0L);

        assertThat(mUploadedFiles.size()).isEqualTo(1);
        assertThat(mUploadedFiles.get(0)).matches(mSaver.getLogStagingDir() + "/dataname_.*\\.txt");
        // Uploaded file should be deleted.
        assertThat(new File(mUploadedFiles.get(0)).exists()).isFalse();
    }

    @Test
    public void testInvocationEnded_notUpload() throws Exception {
        InputStream input = new ByteArrayInputStream("test".getBytes());

        mShouldUpload = false;

        mSaver.setCompressFiles(false);
        mSaver.invocationStarted(mContext);
        mSaver.saveLogData("dataname", LogDataType.TEXT, input);
        mSaver.invocationEnded(0L);

        assertThat(mUploadedFiles).isEmpty();
        // Non-uploaded files should still be there in the local folder.
        File[] logs = mSaver.getLogStagingDir().listFiles();
        assertThat(logs.length).isEqualTo(1);
        assertThat(FileUtil.readStringFromFile(logs[0])).isEqualTo("test");
    }

    @Test
    public void testSaveLogData_useAnTSV4() throws Exception {
        mShouldUpload = true;
        ClientV4 mockClientV4 = Mockito.mock(ClientV4.class);
        ((TestableAndroidBuildApiLogSaver) mSaver).setMockClientV4(mockClientV4);

        mSetter = new OptionSetter(mSaver);
        mSetter.setOptionValue("use-ants-v4", "true");

        mSaver.setCompressFiles(false);
        mSaver.setUsePeriodicUpload(false);
        mSaver.invocationStarted(mContext);

        InputStream input = new ByteArrayInputStream("test".getBytes());
        LogFile logFile = mSaver.saveLogData("dataname", LogDataType.TEXT, input);

        mSaver.invocationEnded(0L);

        // Verify uploadTestArtifact was called on ClientV4 with correct arguments
        Mockito.verify(mockClientV4).uploadTestArtifact(
                Mockito.argThat(
                        (BuildArtifactMetadata metadata) -> "I9999".equals(metadata.getInvocationId())
                                && "W8888".equals(metadata.getWorkUnitId())
                                && mSaver.getRemoteFilePath(new File(logFile.getPath()).getName())
                                        .equals(metadata.getName())
                                && "text/plain".equals(metadata.getContentType())
                                && "TEXT".equals(metadata.getArtifactType())),
                Mockito.any(FileContent.class));

    }

    @Test
    public void testSaveLogData_capturesException() throws Exception {
        mShouldUpload = true;
        ClientV4 mockClientV4 = Mockito.mock(ClientV4.class);
        WorkUnit workUnit = new WorkUnit();
        when(mockClientV4.getWorkUnit("W8888")).thenReturn(workUnit);

        IOException exception = new IOException("upload failure");
        Mockito.doThrow(exception)
                .when(mockClientV4)
                .uploadTestArtifact(Mockito.any(), Mockito.any());

        mSaver =
                new TestableAndroidBuildApiLogSaver() {

                    @Override
                    protected void runUpdate(
                            com.google.api.services.androidbuildinternal.v3.Androidbuildinternal
                                    client,
                            String filePath,
                            String resourceId,
                            String md5,
                            FileContent fileContent,
                            LogDataType type,
                            String contentType)
                            throws IOException {
                        throw exception;
                    }
                };
        ((TestableAndroidBuildApiLogSaver) mSaver).setMockClientV4(mockClientV4);

        mSetter = new OptionSetter(mSaver);
        mSetter.setOptionValue("use-ants-v4", "true");

        mSaver.invocationStarted(mContext);

        mSaver.setCompressFiles(false);
        mSaver.setUsePeriodicUpload(false);
        mSaver.invocationStarted(mContext);

        InputStream input = new ByteArrayInputStream("test".getBytes());
        mSaver.saveLogData("dataname", LogDataType.TEXT, input);

        mSaver.invocationEnded(0L);

        // Verify the exception was caught and stored, and updateWorkUnit was called
        // with ERRORED status.
        Mockito.verify(mockClientV4)
                .updateWorkUnit(
                        Mockito.argThat(
                                wu -> {
                                    if (wu == null || wu.getProperties() == null) {
                                        return false;
                                    }
                                    boolean hasStatus =
                                            wu.getProperties().stream()
                                                    .anyMatch(
                                                            p ->
                                                                    "ants_artifact_upload_status"
                                                                                    .equals(
                                                                                            p
                                                                                                    .getName())
                                                                            && "ERRORED"
                                                                                    .equals(
                                                                                            p
                                                                                                    .getValue()));
                                    boolean hasError =
                                            wu.getProperties().stream()
                                                    .anyMatch(
                                                            p ->
                                                                    "ants_artifact_upload_error"
                                                                                    .equals(
                                                                                            p
                                                                                                    .getName())
                                                                            && "upload failure"
                                                                                    .equals(
                                                                                            p
                                                                                                    .getValue()));
                                    return hasStatus && hasError;
                                }));
    }
}
