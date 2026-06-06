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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.android.resultdb.proto.Artifact;
import com.android.resultdb.proto.TestIdentifier;
import com.android.resultdb.proto.TestResult;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.lang.reflect.Method;

/** Unit tests for {@link TestArtifactHandler}. */
@RunWith(JUnit4.class)
public class TestArtifactHandlerTest {

    private TestArtifactHandler mHandler;

    @Mock private IRecorderClient mMockRecorder;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mHandler = new TestArtifactHandler();
    }

    @Test
    public void testLogAssociationForAnTS_addsToCacheByResourceId() {
        LogFile logFile =
                new LogFile(
                        "/path/to/test.log",
                        "https://android-build.googleplex.com/builds/I123456/test.log",
                        LogDataType.TEXT);

        mHandler.handleLogAssociationForAnTSLogSaver("test-log", logFile, "work_unit_01", null);

        // Legacy AnTS correctly caches the item to wait for the GCS storage path callback
        RecorderClient.ArtifactItem cached = mHandler.getTestArtifactItems().get("test.log");
        assertNotNull(cached);
        assertEquals("work_unit_01", cached.getWorkUnitId());
        assertEquals("test.log", cached.getArtifact().getArtifactId());
    }

    @Test
    public void testLogAssociationForResultDB_bypassesCacheEntirely() {
        LogFile logFile =
                new LogFile(
                        "/path/to/test.log",
                        "gs://my-bucket/runs/example-module/test_1234.log",
                        false,
                        LogDataType.TEXT,
                        500L);

        mHandler.handleLogAssociationForResultDBLogSaver(
                "test-log", logFile, "work_unit_01", null, mMockRecorder);

        // Statles uploader should completely bypass caching items in memory!
        assertTrue(mHandler.getTestArtifactItems().isEmpty());

        // Verify immediately enqueued to recorder
        ArgumentCaptor<Artifact> artifactCaptor = ArgumentCaptor.forClass(Artifact.class);
        verify(mMockRecorder).enqueueArtifact(eq("work_unit_01"), artifactCaptor.capture());

        Artifact artifact = artifactCaptor.getValue();
        assertEquals("my-bucket/runs/example-module/test_1234.log", artifact.getArtifactId());
        assertEquals("gs://my-bucket/runs/example-module/test_1234.log", artifact.getGcsUri());
        assertEquals("text/plain", artifact.getContentType());
        assertEquals(500L, artifact.getSizeBytes());
    }

    @Test
    public void testGcsArtifactIdCalculation_testLevel() throws Exception {
        TestResult testResult =
                TestResult.newBuilder()
                        .setTestIdStructured(
                                TestIdentifier.newBuilder()
                                        .setModuleName("example-module")
                                        .setCoarseName("com.google")
                                        .setFineName("MyClass")
                                        .setCaseName("testMethod"))
                        .build();

        Method getGcsArtifactId =
                TestArtifactHandler.class.getDeclaredMethod(
                        "getGcsArtifactId", String.class, TestResult.class);
        getGcsArtifactId.setAccessible(true);

        String gcsUri = "gs://my-bucket/runs/example-module/test_1234.log";
        String calculatedId = (String) getGcsArtifactId.invoke(mHandler, gcsUri, testResult);

        // Structured GCS id: {base}/{module}/{class}/{method}/{case}/{name}
        assertEquals(
                "my-bucket/runs/example-module/com.google/MyClass/testMethod/test_1234.log",
                calculatedId);
    }

    @Test
    public void testGcsArtifactIdCalculation_moduleLevel() throws Exception {
        Method getGcsArtifactId =
                TestArtifactHandler.class.getDeclaredMethod(
                        "getGcsArtifactId", String.class, TestResult.class);
        getGcsArtifactId.setAccessible(true);

        String gcsUri = "gs://my-bucket/runs/example-module/module_5678.log";
        // Passes null testResult -> module-level log file
        String calculatedId = (String) getGcsArtifactId.invoke(mHandler, gcsUri, null);

        // Simple GCS id: {base}/{module}/{name}
        assertEquals("my-bucket/runs/example-module/module_5678.log", calculatedId);
    }

    @Test
    public void testGcsArtifactIdCalculation_invocationLevel() throws Exception {
        Method getGcsArtifactId =
                TestArtifactHandler.class.getDeclaredMethod(
                        "getGcsArtifactId", String.class, TestResult.class);
        getGcsArtifactId.setAccessible(true);

        String gcsUri = "gs://my-bucket/runs/invocation/host_log.txt";
        // Passes null testResult -> invocation-level log file
        String calculatedId = (String) getGcsArtifactId.invoke(mHandler, gcsUri, null);

        // Grouped under invocation folder
        assertEquals("my-bucket/runs/invocation/host_log.txt", calculatedId);
    }

    @Test
    public void testLogAssociationForResultDB_uploadsImmediately_whenQueueFinalized() {
        LogFile logFile =
                new LogFile(
                        "/path/to/test.log",
                        "gs://my-bucket/runs/example-module/test_1234.log",
                        false,
                        LogDataType.TEXT,
                        1000L); // 1000 bytes

        // Finalize the queue
        mHandler.setUploadQueueFinalized();

        mHandler.handleLogAssociationForResultDBLogSaver(
                "test-log", logFile, "work_unit_01", null, mMockRecorder);

        // Assert uploaded directly and synchronously because queue is finalized
        ArgumentCaptor<Artifact> artifactCaptor = ArgumentCaptor.forClass(Artifact.class);
        verify(mMockRecorder).uploadArtifact(eq("work_unit_01"), artifactCaptor.capture());
        verify(mMockRecorder, never()).enqueueArtifact(any(), any());

        Artifact artifact = artifactCaptor.getValue();
        assertEquals("my-bucket/runs/example-module/test_1234.log", artifact.getArtifactId());
        assertEquals("gs://my-bucket/runs/example-module/test_1234.log", artifact.getGcsUri());
        assertEquals("text/plain", artifact.getContentType());
        assertEquals(1000L, artifact.getSizeBytes());
    }
}
