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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.ConfigurationDescriptor;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.util.FileUtil;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Unit tests for {@link ResultDBLogSaver}. */
@RunWith(JUnit4.class)
public class ResultDBLogSaverTest {

    private static final String BUILD_ID = "123456";
    private static final String TEST_TAG = "stub_test";

    private File mReportDir;
    private IInvocationContext mContext;

    @Mock IBuildInfo mMockBuildInfo;
    @Mock IInvocationContext mMockModuleContext;
    @Mock ConfigurationDescriptor mMockConfigDescriptor;

    // A simple subclass of ResultDBLogSaver to override GCS upload operations.
    private static class ResultDBLogSaverTester extends ResultDBLogSaver {
        public final List<String> mUploadedGcsUris = new ArrayList<>();
        public final List<String> mUploadedLocalPaths = new ArrayList<>();

        @Override
        void uploadFileToGCS(String filePath, String gcsUri) throws IOException {
            mUploadedGcsUris.add(gcsUri);
            mUploadedLocalPaths.add(filePath);
        }
    }

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);

        mReportDir = FileUtil.createTempDir("tmp_resultdb_logsaver");

        when(mMockBuildInfo.getBuildBranch()).thenReturn("master");
        when(mMockBuildInfo.getBuildId()).thenReturn(BUILD_ID);
        when(mMockBuildInfo.getTestTag()).thenReturn(TEST_TAG);

        mContext = new InvocationContext();
        mContext.addDeviceBuildInfo("fakeDevice", mMockBuildInfo);
        mContext.setTestTag(TEST_TAG);
    }

    @After
    public void tearDown() throws Exception {
        FileUtil.recursiveDelete(mReportDir);
    }

    @Test
    public void testInit_disabledIfAttributeMissing() throws Exception {
        ResultDBLogSaverTester saver = new ResultDBLogSaverTester();
        saver.init(mContext);

        // Missing GCS base path attribute, should stage no files and return a dummy LogFile
        saver.invocationStarted(mContext);
        ByteArrayInputStream stream = new ByteArrayInputStream("data".getBytes());
        LogFile logFile = saver.saveLogData("test_log", LogDataType.TEXT, stream);

        assertNotNull(logFile);
        assertEquals("", logFile.getPath());
        assertEquals("", logFile.getUrl());
        saver.invocationEnded(100);
        assertTrue(saver.mUploadedGcsUris.isEmpty());
    }

    @Test
    public void testInit_enabledIfAttributePresent() throws Exception {
        mContext.addInvocationAttribute("resultdb_gcs_base_path", "gs://my-bucket/runs/");
        ResultDBLogSaverTester saver = new ResultDBLogSaverTester();
        saver.init(mContext);

        saver.invocationStarted(mContext);
        ByteArrayInputStream stream = new ByteArrayInputStream("data".getBytes());
        LogFile logFile = saver.saveLogData("test_log", LogDataType.TEXT, stream);

        assertNotNull(logFile);
        assertTrue(logFile.getPath().contains("stage-resultdb-api"));
        assertTrue(logFile.getUrl().startsWith("gs://my-bucket/runs/invocation/test_log_"));

        saver.invocationEnded(100);
        // The file was successfully uploaded
        assertEquals(1, saver.mUploadedGcsUris.size());
        assertTrue(
                saver.mUploadedGcsUris
                        .get(0)
                        .startsWith("gs://my-bucket/runs/invocation/test_log_"));
        // Local staging file was cleaned up after upload
        assertFalse(new File(logFile.getPath()).exists());
    }

    @Test
    public void testGcsUriCalculation_moduleContext() throws Exception {
        mContext.addInvocationAttribute("resultdb_gcs_base_path", "my-bucket/runs");
        ResultDBLogSaverTester saver = new ResultDBLogSaverTester();
        saver.init(mContext);

        saver.invocationStarted(mContext);

        // Simulate module transition
        when(mMockModuleContext.getConfigurationDescriptor()).thenReturn(mMockConfigDescriptor);
        when(mMockConfigDescriptor.getModuleName()).thenReturn("my_test_module");

        saver.testModuleStarted(mMockModuleContext);

        ByteArrayInputStream stream = new ByteArrayInputStream("module_log_contents".getBytes());
        LogFile logFile = saver.saveLogData("module_log", LogDataType.TEXT, stream);

        assertNotNull(logFile);
        assertTrue(logFile.getUrl().startsWith("gs://my-bucket/runs/my_test_module/module_log_"));

        saver.testModuleEnded();

        // After module ended, calculations fall back to invocation level
        ByteArrayInputStream invStream = new ByteArrayInputStream("inv_log_contents".getBytes());
        LogFile invLogFile = saver.saveLogData("inv_log", LogDataType.TEXT, invStream);

        assertTrue(invLogFile.getUrl().startsWith("gs://my-bucket/runs/invocation/inv_log_"));

        saver.invocationEnded(100);

        assertEquals(2, saver.mUploadedGcsUris.size());
        boolean foundModuleLog = false;
        boolean foundInvLog = false;
        for (String uri : saver.mUploadedGcsUris) {
            if (uri.startsWith("gs://my-bucket/runs/my_test_module/module_log_")) {
                foundModuleLog = true;
            } else if (uri.startsWith("gs://my-bucket/runs/invocation/inv_log_")) {
                foundInvLog = true;
            }
        }
        assertTrue("Could not find GCS URI for module log.", foundModuleLog);
        assertTrue("Could not find GCS URI for invocation log.", foundInvLog);
    }
}
