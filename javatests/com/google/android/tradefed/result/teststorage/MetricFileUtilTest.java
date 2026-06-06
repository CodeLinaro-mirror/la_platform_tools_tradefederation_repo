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

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.metrics.proto.MetricMeasurement.DataType;
import com.android.tradefed.metrics.proto.MetricMeasurement.Measurements;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric.Builder;
import com.android.tradefed.result.ILogSaver;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.util.StreamUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mockito;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

/** Unit tests for {@link MetricFileUtil}. */
@RunWith(JUnit4.class)
public class MetricFileUtilTest {

    MetricFileUtil mMetricfileUtil = new MetricFileUtil();
    TestLogSaver mLogSaver = Mockito.spy(new TestLogSaver());

    private static final String OUTPUT_1 = "case_1";
    private static final String OUTPUT_2 = "case_2";
    private static final String OUTPUT_3 = "case_3";
    private static final String OUTPUT_4 = "case_4";
    private static final String OUTPUT_5 = "case_5";
    private static final String OUTPUT_6 = "case_6";
    private static final String OUTPUT_7 = "case_7";

    @Before
    public void setUp() throws Exception {
        mMetricfileUtil.setLogSaver(mLogSaver);
    }

    @Test
    public void testWithRunMetricAndTestMetric() throws IOException {
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);
        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_1));
    }

    @Test
    public void testWithTwoTestMetric() throws IOException {
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestEnded("class2", "test2", true);
        simulateTestRunEnded(true);
        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_2));
    }

    @Test
    public void testWithTwoTestRunAndOneTestMetricEach() throws IOException {
        // Test run 1
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);

        // Test run 2
        simulateTestRunStarted("run2");
        simulateTestEnded("class2", "test2", true);
        simulateTestRunEnded(true);

        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_3));
    }

    @Test
    public void testWithRerun() throws IOException {
        // Test run 1
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);

        // Test run 2
        simulateTestRunStarted("run1");
        simulateTestEnded("class2", "test2", true);
        simulateTestRunEnded(true);

        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_6));
    }

    @Test
    public void testWithOnlyRunMetric() throws IOException {
        // Test run 1
        simulateTestRunStarted("run1");
        simulateTestRunEnded(true);

        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_4));
    }

    @Test
    public void testWithOnlyTestMetric() throws IOException {
        // Test run 1
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(false);

        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_5));
    }

    @Test
    public void testValidMetricFilter() throws IOException {
        Set<String> metricFilterRegex = new HashSet<>();
        metricFilterRegex.add("do.*");
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);
        mMetricfileUtil.invocationEnded(metricFilterRegex);
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_7));
    }

    @Test
    public void testValidAndInvalidMetricFilter() throws IOException {
        Set<String> metricFilterRegex = new HashSet<>();
        metricFilterRegex.add("do.*");
        // Invalid metric filter option should be just ignored.
        metricFilterRegex.add("[");
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);
        mMetricfileUtil.invocationEnded(metricFilterRegex);
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_7));
    }

    @Test
    public void testWithOnlyInvalidMetricFilter() throws IOException {
        Set<String> metricFilterRegex = new HashSet<>();
        metricFilterRegex.add("[");
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", true);
        simulateTestRunEnded(true);
        mMetricfileUtil.invocationEnded(metricFilterRegex);
        verify(mLogSaver, times(1)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        // Result file will contain all the metric and ignore the invalid filter regex.
        assertThat(mLogSaver.getFileContent().trim()).isEqualTo(getSampleOutput(OUTPUT_1));
    }

    @Test
    public void testWithNullTestAndRunMetric() throws IOException {
        simulateTestRunStarted("run1");
        simulateTestEnded("class1", "test1", false);
        simulateTestRunEnded(false);
        mMetricfileUtil.invocationEnded(new HashSet<String>());
        verify(mLogSaver, times(0)).saveLogData(Mockito.any(), Mockito.any(), Mockito.any());
        assertNull(mLogSaver.getFileContent());
    }

    private void simulateTestRunStarted(String runName) {
        mMetricfileUtil.testRunStarted(runName);
    }

    private void simulateTestEnded(String className, String testName, boolean populateMetric) {
        TestDescription desc = new TestDescription(className, testName);
        mMetricfileUtil.testEnded(desc, getSampleMetrics(populateMetric));
    }

    private void simulateTestRunEnded(boolean populateMetric) {
        mMetricfileUtil.testRunEnded(getSampleMetrics(populateMetric));
    }

    /**
     * Used to populate the sample test run and test metrics.
     *
     * @param populateMetric
     * @return mock metrics.
     */
    private HashMap<String, Metric> getSampleMetrics(boolean populateMetric) {

        if (!populateMetric) {
            return null;
        }

        HashMap<String, Metric> tfMetrics = new LinkedHashMap<>();

        Measurements measure_double = Measurements.newBuilder().setSingleDouble(5.5d).build();
        Builder metricBuilder_double =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_double);
        tfMetrics.put("double", metricBuilder_double.build());

        Measurements measure_int = Measurements.newBuilder().setSingleInt(5).build();
        Builder metricBuilder =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_int);
        tfMetrics.put("integer", metricBuilder.build());

        return tfMetrics;
    }

    /**
     * Log saver for testing purpose. This saves the log content to a string which will be used to
     * verify the output.
     */
    private class TestLogSaver implements ILogSaver {

        private String fileContent;

        public String getFileContent() {
            return fileContent;
        }

        @Override
        public void invocationStarted(IInvocationContext context) {}

        @Override
        public void invocationEnded(long elapsedTime) {}

        @Override
        public LogFile saveLogData(String dataName, LogDataType dataType, InputStream dataStream)
                throws IOException {
            fileContent = StreamUtil.getStringFromStream(dataStream);
            StreamUtil.close(dataStream);
            return null;
        }

        @Override
        public LogFile saveLogDataRaw(String dataName, LogDataType type, InputStream dataStream)
                throws IOException {
            return null;
        }

        @Override
        public LogFile getLogReportDir() {
            return null;
        }
    }

    /**
     * Method to get the sample output based on the give test cases.
     *
     * @param outputType
     * @return sample output in string format.
     */
    private String getSampleOutput(String outputType) {
        switch (outputType) {
            case OUTPUT_1:
                return "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class1#test1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5";
            case OUTPUT_2:
                return "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class1#test1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class2#test2\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5";
            case OUTPUT_3:
                return "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class1#test1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "run2\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class2#test2\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5";
            case OUTPUT_4:
                return "run1\n" + "\n" + "double:5.5\n" + "integer:5";
            case OUTPUT_5:
                return "class1#test1\n" + "\n" + "double:5.5\n" + "integer:5";
            case OUTPUT_6:
                return "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class1#test1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5\n"
                        + "\n"
                        + "\n"
                        + "class2#test2\n"
                        + "\n"
                        + "double:5.5\n"
                        + "integer:5";
            case OUTPUT_7:
                return "run1\n"
                        + "\n"
                        + "double:5.5\n"
                        + "\n"
                        + "\n"
                        + "class1#test1\n"
                        + "\n"
                        + "double:5.5";
            default:
                return null;
        }
    }
}
