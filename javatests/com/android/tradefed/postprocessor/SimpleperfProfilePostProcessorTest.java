/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may
 * obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.tradefed.postprocessor;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.ZipUtil;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.MockitoJUnitRunner;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Arrays;
import java.util.List;

/** Unit tests for {@link SimpleperfProfilePostProcessor}. */
@RunWith(MockitoJUnitRunner.class)
public class SimpleperfProfilePostProcessorTest {

    private SimpleperfProfilePostProcessor mProcessor;
    private File mProcessingDir;

    @Mock private ITestInvocationListener mMockListener;
    @Mock private IRunUtil mMockRunUtil;

    private static final TestDescription FAKE_TEST_DESCRIPTION =
            new TestDescription("class", "test");

    @Before
    public void setUp() throws Exception {
        mProcessor = spy(new SimpleperfProfilePostProcessor());
        new OptionSetter(mProcessor).setOptionValue("run-binary-cache-builder", "false");
        mProcessor.init(mMockListener);
        mProcessingDir = FileUtil.createTempDir("simpleperf_processing");
        doReturn(mProcessingDir).when(mProcessor).createProcessingDir();
        doReturn(mMockRunUtil).when(mProcessor).createRunUtil();
    }

    @After
    public void tearDown() throws Exception {
        if (mProcessingDir != null) {
            FileUtil.recursiveDelete(mProcessingDir);
        }
    }

    /** Sets up the mock for the binary_cache_builder binary. */
    private void setUpBinaryCacheBuilder() {
        File mockCacheBuilder = mock(File.class);
        when(mockCacheBuilder.exists()).thenReturn(true);
        when(mockCacheBuilder.getAbsolutePath()).thenReturn("/path/to/binary_cache_builder");
        doReturn(mockCacheBuilder)
                .when(mProcessor)
                .getFileFromTestArtifacts(Mockito.eq("binary_cache_builder"));
    }

    /** Sets up the mock for the pprof_proto_generator binary. */
    private void setUpPprofGenerator() {
        File mockPprofGenerator = mock(File.class);
        when(mockPprofGenerator.exists()).thenReturn(true);
        when(mockPprofGenerator.getAbsolutePath()).thenReturn("/path/to/pprof_proto_generator");
        doReturn(mockPprofGenerator)
                .when(mProcessor)
                .getFileFromTestArtifacts(Mockito.eq("pprof_proto_generator"));
    }

    /** Creates a map of test logs containing a simpleperf profiling file. */
    private Map<String, LogFile> createTestLogs(File profilingFile, String logName) {
        Map<String, LogFile> testLogs = new HashMap<>();
        LogFile logFile =
                new LogFile(profilingFile.getAbsolutePath(), "url", false, LogDataType.DATA, 0L);
        testLogs.put(logName, logFile);
        return testLogs;
    }

    /** Test that processing fails if the pprof_proto_generator cannot be found. */
    @Test
    public void testProcess_noPprofProtoGenerator() throws Exception {
        // Arrange
        doReturn(null).when(mProcessor).getFileFromTestArtifacts("pprof_proto_generator");
        File profilingDataFile = File.createTempFile("simpleperf_profiling", ".data");
        try {
            Map<String, LogFile> testLogs =
                    createTestLogs(profilingDataFile, "simpleperf_profiling_data");
            // Act
            mProcessor.processTestMetricsAndLogs(FAKE_TEST_DESCRIPTION, new HashMap<>(), testLogs);
            // Assert
            verify(mMockRunUtil, never())
                    .runTimedCmd(Mockito.anyLong(), Mockito.any(String[].class));
            verify(mMockListener, never())
                    .testLog(Mockito.anyString(), Mockito.any(), Mockito.any());
        } finally {
            FileUtil.deleteFile(profilingDataFile);
        }
    }

    /** Test that no processing occurs if no simpleperf profiling file is found. */
    @Test
    public void testProcess_noProfilingFile() throws Exception {
        // Arrange
        File otherFile = File.createTempFile("other", ".data");
        try {
            Map<String, LogFile> testLogs = createTestLogs(otherFile, "other_file");
            // Act
            mProcessor.processTestMetricsAndLogs(FAKE_TEST_DESCRIPTION, new HashMap<>(), testLogs);
            // Assert
            verify(mProcessor, never()).getFileFromTestArtifacts(Mockito.anyString());
            verify(mProcessor, never()).createRunUtil();
            verify(mMockListener, never())
                    .testLog(Mockito.anyString(), Mockito.any(), Mockito.any());
        } finally {
            FileUtil.deleteFile(otherFile);
        }
    }

    /** Test the successful processing of a simpleperf profiling file. */
    @Test
    public void testProcess_success() throws Exception {
        // Arrange
        setUpPprofGenerator();
        File profilingDataFile = File.createTempFile("simpleperf_profiling", ".data");
        File simpleperfDataCopy = new File(mProcessingDir, "simpleperf_data_copy.data");
        File pprofOutputFile = new File(mProcessingDir, "pprof_class_test");
        when(mMockRunUtil.runTimedCmd(Mockito.anyLong(), Mockito.<String>any()))
                .thenReturn(new CommandResult(CommandStatus.SUCCESS));
        try {
            Map<String, LogFile> testLogs =
                    createTestLogs(profilingDataFile, "simpleperf_profiling_12345");
            // Act
            mProcessor.processTestMetricsAndLogs(FAKE_TEST_DESCRIPTION, new HashMap<>(), testLogs);
            // Assert
            ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
            verify(mMockRunUtil).runTimedCmd(Mockito.anyLong(), commandCaptor.capture());
            List<String> expected =
                    Arrays.asList(
                            "/path/to/pprof_proto_generator",
                            "-i",
                            simpleperfDataCopy.getAbsolutePath(),
                            "-o",
                            pprofOutputFile.getAbsolutePath());
            Assert.assertEquals(expected, commandCaptor.getAllValues());
            verify(mMockListener)
                    .testLog(
                            Mockito.eq(pprofOutputFile.getName()),
                            Mockito.eq(LogDataType.PB),
                            Mockito.any());
        } finally {
            FileUtil.deleteFile(profilingDataFile);
        }
    }

    /** Test that the temporary output file cleanup works when the command fails. */
    @Test
    public void testProcess_commandFails() throws Exception {
        // Arrange
        setUpPprofGenerator();
        File profilingDataFile = File.createTempFile("simpleperf_profiling", ".data");
        File simpleperfDataCopy = new File(mProcessingDir, "simpleperf_data_copy.data");
        File pprofOutputFile = new File(mProcessingDir, "pprof_class_test");
        when(mMockRunUtil.runTimedCmd(Mockito.anyLong(), Mockito.<String>any()))
                .thenReturn(new CommandResult(CommandStatus.FAILED));
        try {
            Map<String, LogFile> testLogs =
                    createTestLogs(profilingDataFile, "simpleperf_profiling_12345");
            // Act
            mProcessor.processTestMetricsAndLogs(FAKE_TEST_DESCRIPTION, new HashMap<>(), testLogs);
            // Assert
            ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
            verify(mMockRunUtil).runTimedCmd(Mockito.anyLong(), commandCaptor.capture());
            List<String> expected =
                    Arrays.asList(
                            "/path/to/pprof_proto_generator",
                            "-i",
                            simpleperfDataCopy.getAbsolutePath(),
                            "-o",
                            pprofOutputFile.getAbsolutePath());
            Assert.assertEquals(expected, commandCaptor.getAllValues());
            verify(mMockListener, never())
                    .testLog(Mockito.anyString(), Mockito.any(), Mockito.any());
        } finally {
            FileUtil.deleteFile(profilingDataFile);
        }
    }

    /** Test successful processing for run-level logs. */
    @Test
    public void testProcessRunMetricsAndLogs_success() throws Exception {
        // Arrange
        setUpPprofGenerator();
        File profilingDataFile = File.createTempFile("simpleperf_profiling", ".data");
        File simpleperfDataCopy = new File(mProcessingDir, "simpleperf_data_copy.data");
        File pprofOutputFile = new File(mProcessingDir, "pprof_run");
        when(mMockRunUtil.runTimedCmd(Mockito.anyLong(), Mockito.<String>any()))
                .thenReturn(new CommandResult(CommandStatus.SUCCESS));
        try {
            Map<String, LogFile> runLogs =
                    createTestLogs(profilingDataFile, "simpleperf_profiling_run");

            // Act
            mProcessor.processRunMetricsAndLogs(new HashMap<>(), runLogs);

            // Assert
            ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
            verify(mMockRunUtil).runTimedCmd(Mockito.anyLong(), commandCaptor.capture());
            List<String> expected =
                    Arrays.asList(
                            "/path/to/pprof_proto_generator",
                            "-i",
                            simpleperfDataCopy.getAbsolutePath(),
                            "-o",
                            pprofOutputFile.getAbsolutePath());
            Assert.assertEquals(expected, commandCaptor.getAllValues());

            verify(mMockListener)
                    .testLog(
                            Mockito.eq(pprofOutputFile.getName()),
                            Mockito.eq(LogDataType.PB),
                            Mockito.any());
        } finally {
            FileUtil.deleteFile(profilingDataFile);
        }
    }

    /** Test successful execution with binary_cache_builder enabled. */
    @Test
    public void testProcess_withBinaryCacheBuilder_success() throws Exception {
        // Arrange
        new OptionSetter(mProcessor).setOptionValue("run-binary-cache-builder", "true");
        setUpPprofGenerator();
        setUpBinaryCacheBuilder();

        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        doReturn(mockBuildInfo).when(mProcessor).getBuildInfo();

        File symbolsZipDir = FileUtil.createTempDir("symbols_zip_dir");
        File symbolsDir = new File(symbolsZipDir, "symbols");
        symbolsDir.mkdirs();
        File dummySymbol = new File(symbolsDir, "libc.so");
        dummySymbol.createNewFile();
        File symbolsZip = null;

        File profilingDataFile = File.createTempFile("simpleperf_profiling", ".data");
        File simpleperfDataCopy = new File(mProcessingDir, "simpleperf_data_copy.data");
        File pprofOutputFile = new File(mProcessingDir, "pprof_class_test");

        when(mMockRunUtil.runTimedCmd(Mockito.anyLong(), Mockito.<String>any()))
                .thenReturn(new CommandResult(CommandStatus.SUCCESS));
        try {
            symbolsZip = ZipUtil.createZip(symbolsZipDir);
            when(mockBuildInfo.getFile("symbols-zip")).thenReturn(symbolsZip);

            Map<String, LogFile> testLogs =
                    createTestLogs(profilingDataFile, "simpleperf_profiling_12345");

            // Act
            mProcessor.processTestMetricsAndLogs(FAKE_TEST_DESCRIPTION, new HashMap<>(), testLogs);

            // Assert
            ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
            verify(mMockRunUtil, Mockito.times(2))
                    .runTimedCmd(Mockito.anyLong(), commandCaptor.capture());

            File unzippedSymbolsDir = new File(mProcessingDir, "unzipped_symbols");
            File expectedLibPath = FileUtil.findDirectory("symbols", unzippedSymbolsDir);

            List<String> allCapturedValues = commandCaptor.getAllValues();
            List<String> expectedCacheBuilderCmd =
                    Arrays.asList(
                            "/path/to/binary_cache_builder",
                            "-lib",
                            expectedLibPath.getAbsolutePath(),
                            "-i",
                            simpleperfDataCopy.getAbsolutePath());
            List<String> expectedPprofCmd =
                    Arrays.asList(
                            "/path/to/pprof_proto_generator",
                            "-i",
                            simpleperfDataCopy.getAbsolutePath(),
                            "-o",
                            pprofOutputFile.getAbsolutePath());

            Assert.assertEquals(
                    expectedCacheBuilderCmd,
                    allCapturedValues.subList(0, expectedCacheBuilderCmd.size()));
            Assert.assertEquals(
                    expectedPprofCmd,
                    allCapturedValues.subList(
                            expectedCacheBuilderCmd.size(),
                            expectedCacheBuilderCmd.size() + expectedPprofCmd.size()));

            verify(mMockListener)
                    .testLog(
                            Mockito.eq(pprofOutputFile.getName()),
                            Mockito.eq(LogDataType.PB),
                            Mockito.any());
        } finally {
            FileUtil.deleteFile(profilingDataFile);
            FileUtil.recursiveDelete(symbolsZipDir);
            if (symbolsZip != null) {
                FileUtil.deleteFile(symbolsZip);
            }
        }
    }
}
