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

import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import static java.util.stream.Collectors.toList;

import com.android.tradefed.build.BuildInfo;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Configuration;
import com.android.tradefed.config.ConfigurationDescriptor;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IGlobalConfiguration;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.config.proxy.TradefedDelegator;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.metrics.proto.MetricMeasurement;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ILogSaverListener;
import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.result.TestSummary;
import com.android.tradefed.result.error.InfraErrorIdentifier;
import com.android.tradefed.result.proto.TestRecordProto;
import com.android.tradefed.retry.BaseRetryDecision;
import com.android.tradefed.testtype.suite.ITestSuite;
import com.android.tradefed.testtype.suite.ModuleDefinition;
import com.android.tradefed.util.MultiMap;
import com.android.tradefed.util.proto.TfMetricProtoUtil;

import com.google.api.services.androidbuildinternal.v3.model.AconfigFlag;
import com.google.api.services.androidbuildinternal.v3.model.AconfigFlags;
import com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor;
import com.google.api.services.androidbuildinternal.v3.model.DebugInfo;
import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.ModuleInfo;
import com.google.api.services.androidbuildinternal.v3.model.Property;
import com.google.api.services.androidbuildinternal.v3.model.TestDefinition;
import com.google.api.services.androidbuildinternal.v3.model.TestIdentifier;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import com.google.api.services.androidbuildinternal.v3.model.Timing;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.collect.ImmutableList;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mockito;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Unit tests for {@link ResultReporter}. */
@RunWith(JUnit4.class)
public class ResultReporterTest {

    private static final String FLAG_OVERRIDE_STRING = "namespace/com.example.package.flag=true";

    private class ResultReporterTester extends ResultReporter {
        public StubClient mClient = StubClient.create();
        public String mVersion = "";
        private String mUser = null;
        private String mHostName = null;
        public boolean mIsDelegatedChild = false;

        public ResultReporterTester() {
            super();
        }

        @Override
        protected ITestStorageClient createTestStorageClient(IInvocationContext context) {
            return mClient;
        }

        @Override
        long currentTimestamp() {
            return 1000000000L;
        }

        @Override
        protected String getVersion() {
            return mVersion;
        }

        @Override
        String getUser() {
            return mUser;
        }

        @Override
        String getHostName() {
            return mHostName;
        }

        @Override
        IGlobalConfiguration getGlobalConfig() {
            return Mockito.mock(IGlobalConfiguration.class);
        }

        @Override
        boolean isDelegatedChild() {
            return mIsDelegatedChild;
        }
    }

    private class TestMetricFileUtil extends MetricFileUtil {

        private Set<String> mMetricFilterRegex;

        public TestMetricFileUtil() {}

        @Override
        public void testRunStarted(String runName) {}

        @Override
        public void testEnded(
                TestDescription test, HashMap<String, MetricMeasurement.Metric> testMetrics) {}

        @Override
        public void testRunEnded(HashMap<String, MetricMeasurement.Metric> runMetrics) {}

        @Override
        public boolean isMetricAvailable() {
            return true;
        }

        @Override
        public void invocationEnded(Set<String> metricFilterRegex) {
            mMetricFilterRegex = metricFilterRegex;
        }

        public Set<String> getMetricFilterRegex() {
            return mMetricFilterRegex;
        }
    }

    private ResultReporterTester mReporter;
    private InvocationSimulator mSimulator;
    private IConfiguration mConfig;
    private OptionSetter mOption;
    private TestMetricFileUtil mMockfileUtil = Mockito.spy(new TestMetricFileUtil());

    private TestResult newTestResult() {
        return new TestResult()
                .setInvocationId("invocation_001")
                .setWorkUnitId("work-unit-001")
                .setTestIdentifier(
                        new TestIdentifier()
                                .setModule("example-module")
                                .setModuleParameters(Collections.emptyList())
                                .setTestClass("com.google.ExampleClass")
                                .setMethod("testExampleMethod"))
                .setTiming(
                        new Timing()
                                .setCreationTimestamp(1536333825L)
                                .setCompleteTimestamp(1536333925L))
                .setTestStatus(TestStatus.PASS.toString());
    }

    @Before
    public void setUp() throws Exception {
        mReporter = new ResultReporterTester();
        mConfig = new Configuration("name", "description");
        mReporter.setConfiguration(mConfig);
        mOption = new OptionSetter(mReporter);
        mOption.setOptionValue("create-local-invocation", "true");
        mOption.setOptionValue("disable-associations", "false");
        mOption.setOptionValue("enable-error-types", "true");
        mOption.setOptionValue("enable-sponge", "false");
        mOption.setOptionValue("parallel-update-actions", "false");
        mSimulator =
                InvocationSimulator.create()
                        .withModule("example-module")
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("workunit_invocation_001")
                        .setLegacyResultId("123456");
    }

    @Test
    public void uploadFunctionalResults() {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
    }

    @Test
    public void uploadResultsWithoutModule() {
        mSimulator
                .withoutModules()
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-000",
                        new WorkUnit()
                                .setId("work-unit-000")
                                .setParentId("workunit_invocation_001")
                                .setType(WorkUnitType.TF_MODULE.name())
                                .setState(SchedulerState.COMPLETED.toString())
                                .setInvocationId("invocation_001")
                                .setModuleInfo(new ModuleInfo())
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000000000L)));
        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-001",
                        new WorkUnit()
                                .setId("work-unit-001")
                                .setParentId("work-unit-000")
                                .setName("TestRun1")
                                .setType(WorkUnitType.TF_TEST_RUN.name())
                                .setState(SchedulerState.COMPLETED.toString())
                                .setInvocationId("invocation_001")
                                .setProperties(
                                        Arrays.asList(
                                                new Property().setName("attempt").setValue("1")))
                                .setChildAttemptNumber(1)
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000001000L)));

        assertThat(mReporter.mClient.getTestResults())
                .containsExactly(
                        newTestResult()
                                .setWorkUnitId("work-unit-001")
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testExampleMethod")));
    }

    @Test
    public void uploadResultsWithoutModule_disabledEmptyModuleReporting() throws Exception {
        mOption.setOptionValue("enable-empty-module-reporting", "false");
        mSimulator
                .withoutModules()
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-000",
                        new WorkUnit()
                                .setId("work-unit-000")
                                .setParentId("workunit_invocation_001")
                                .setName("TestRun1")
                                .setType(WorkUnitType.TF_TEST_RUN.name())
                                .setState(SchedulerState.COMPLETED.toString())
                                .setInvocationId("invocation_001")
                                .setProperties(
                                        Arrays.asList(
                                                new Property().setName("attempt").setValue("1")))
                                .setChildAttemptNumber(1)
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000001000L)));

        assertThat(mReporter.mClient.getTestResults())
                .containsExactly(
                        newTestResult()
                                .setWorkUnitId("work-unit-000")
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testExampleMethod")));
    }

    @Test
    public void verifyMetricFileCreationWorkFlow() throws Exception {
        mOption.setOptionValue("save-metric-file", "true");
        mReporter.setMetricFileUtil(mMockfileUtil);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
        verify(mMockfileUtil, times(1)).testRunStarted(Mockito.any());
        verify(mMockfileUtil, times(1)).testEnded(Mockito.any(), Mockito.any());
        verify(mMockfileUtil, times(1)).testRunEnded(Mockito.any());
        verify(mMockfileUtil, times(1)).invocationEnded(Mockito.any());
    }

    @Test
    public void verifyMetricRegexOption() throws Exception {
        TestMetricFileUtil mFileUtil = Mockito.spy(new TestMetricFileUtil());

        mOption.setOptionValue("save-metric-file", "true");
        mOption.setOptionValue("metric-filter-regex", "ABC.*");
        mReporter.setMetricFileUtil(mFileUtil);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
        verify(mFileUtil, times(1)).testRunStarted(Mockito.any());
        verify(mFileUtil, times(1)).testEnded(Mockito.any(), Mockito.any());
        verify(mFileUtil, times(1)).testRunEnded(Mockito.any());
        verify(mFileUtil, times(1)).invocationEnded(Mockito.any());

        assertTrue(mFileUtil.getMetricFilterRegex().contains("ABC.*"));
    }

    private Property newProperty(String key, String value) {
        return new Property().setName(key).setValue(value);
    }

    @Test
    public void uploadVariousResultTypes() {
        mSimulator
                .withTest("com.google.ExampleClass", "testMethodPassed", TestStatus.PASS)
                .withTest("com.google.ExampleClass", "testMethodFailed", TestStatus.FAIL)
                .withTest(
                        "com.google.ExampleClass",
                        "testMethodAssumption",
                        TestStatus.ASSUMPTION_FAILURE)
                .withTest("com.google.ExampleClass", "testMethodIgnored", TestStatus.IGNORED);
        mSimulator.simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getTestResults())
                .contains(
                        newTestResult()
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModule("example-module")
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testMethodPassed")));
        assertThat(mReporter.mClient.getTestResults())
                .contains(
                        newTestResult()
                                .setProperties(Collections.emptyList())
                                .setTestStatus("fail")
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModule("example-module")
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testMethodFailed"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1536334025L)
                                                .setCompleteTimestamp(1536334125L))
                                .setDebugInfo(
                                        new DebugInfo()
                                                .setTrace("Fail Trace")
                                                .setErrorMessage("Fail Trace")));
        assertThat(mReporter.mClient.getTestResults())
                .contains(
                        newTestResult()
                                .setTestStatus("assumptionFailure")
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModule("example-module")
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testMethodAssumption"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1536334225L)
                                                .setCompleteTimestamp(1536334325L))
                                .setDebugInfo(
                                        new DebugInfo()
                                                .setTrace("Assumption Fail Trace")
                                                .setErrorMessage("Assumption Fail Trace")));
        assertThat(mReporter.mClient.getTestResults())
                .contains(
                        newTestResult()
                                .setTestStatus("ignored")
                                .setTestIdentifier(
                                        new TestIdentifier()
                                                .setModule("example-module")
                                                .setModuleParameters(Collections.emptyList())
                                                .setTestClass("com.google.ExampleClass")
                                                .setMethod("testMethodIgnored"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1536334425L)
                                                .setCompleteTimestamp(1536334525L)));
    }

    @Test
    public void uploadFailureDescription() {
        mSimulator
                .withTestFailure(
                        "com.google.ExampleClass",
                        "testExampleMethod",
                        FailureDescription.create(
                                "Failure Message", TestRecordProto.FailureStatus.INFRA_FAILURE))
                .simulateInvocation(mReporter);
        TestResult expected = newTestResult();
        expected.setTestStatus(TestStatus.TEST_ERROR.toString())
                .setProperties(Collections.emptyList());
        expected.setDebugInfo(
                new DebugInfo()
                        .setTrace("Failure Message")
                        .setErrorMessage("Failure Message")
                        .setErrorType(ErrorType.INFRA_ERROR.toString()));
        assertThat(mReporter.mClient.getTestResults()).containsExactly(expected);
    }

    @Test
    public void uploadFailureDescription_failureMessageIncludesException() {
        mSimulator
                .withTestFailure(
                        "com.google.ExampleClass",
                        "testExampleMethod",
                        FailureDescription.create(
                                "java.lang.RuntimeException: Failure Message",
                                TestRecordProto.FailureStatus.INFRA_FAILURE))
                .simulateInvocation(mReporter);
        TestResult expected = newTestResult();
        expected.setTestStatus(TestStatus.TEST_ERROR.toString())
                .setProperties(Collections.emptyList());
        expected.setDebugInfo(
                new DebugInfo()
                        .setTrace("java.lang.RuntimeException: Failure Message")
                        .setErrorMessage("java.lang.RuntimeException: Failure Message")
                        .setErrorType(ErrorType.INFRA_ERROR.toString()));
        assertThat(mReporter.mClient.getTestResults()).containsExactly(expected);
    }

    @Test
    public void uploadFailureDescription_nullFailureStatus() {
        mSimulator
                .withTestFailure(
                        "com.google.ExampleClass",
                        "testExampleMethod",
                        FailureDescription.create("Failure Message", null))
                .simulateInvocation(mReporter);
        TestResult expected =
                newTestResult()
                        .setTestStatus(TestStatus.FAIL.toString())
                        .setProperties(Collections.emptyList())
                        .setDebugInfo(
                                new DebugInfo()
                                        .setTrace("Failure Message")
                                        .setErrorMessage("Failure Message"));
        assertThat(mReporter.mClient.getTestResults()).containsExactly(expected);
    }

    @Test
    public void uploadCompleteTestRunWorkUnit() {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-001",
                        new WorkUnit()
                                .setName("TestRun1")
                                .setId("work-unit-001")
                                .setParentId("work-unit-000")
                                .setInvocationId("invocation_001")
                                .setProperties(
                                        Arrays.asList(
                                                new Property().setName("attempt").setValue("1")))
                                .setChildAttemptNumber(1)
                                .setType(WorkUnitType.TF_TEST_RUN.name())
                                .setState(SchedulerState.COMPLETED.toString())
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000001000L)));
    }

    @Test
    public void uploadTestRunFailureWorkUnit() {
        mSimulator.withTestRunFailure("Test Run Failed").simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-001",
                        new WorkUnit()
                                .setName("TestRun1")
                                .setId("work-unit-001")
                                .setParentId("work-unit-000")
                                .setInvocationId("invocation_001")
                                .setProperties(
                                        Arrays.asList(
                                                new Property().setName("attempt").setValue("1")))
                                .setChildAttemptNumber(1)
                                .setType(WorkUnitType.TF_TEST_RUN.name())
                                .setState(SchedulerState.ERROR.toString())
                                .setDebugInfo(new DebugInfo().setErrorMessage("Test Run Failed"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000001000L)));
    }

    @Test
    public void uploadTestRunFailureWithDescription() {
        mSimulator
                .withTestRunFailure(
                        FailureDescription.create(
                                        "Test Run Failed",
                                        TestRecordProto.FailureStatus.INFRA_FAILURE)
                                .setErrorIdentifier(InfraErrorIdentifier.ARTIFACT_DOWNLOAD_ERROR)
                                .setOrigin("origin"))
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-001",
                        new WorkUnit()
                                .setName("TestRun1")
                                .setId("work-unit-001")
                                .setParentId("work-unit-000")
                                .setInvocationId("invocation_001")
                                .setProperties(
                                        Arrays.asList(
                                                new Property().setName("attempt").setValue("1")))
                                .setChildAttemptNumber(1)
                                .setType(WorkUnitType.TF_TEST_RUN.name())
                                .setState(SchedulerState.ERROR.toString())
                                .setDebugInfo(
                                        new DebugInfo()
                                                .setErrorMessage(
                                                        "[ARTIFACT_DOWNLOAD_ERROR|500503|DEPENDENCY_ISSUE]"
                                                            + " Test Run Failed")
                                                .setErrorType(ErrorType.INFRA_ERROR.toString())
                                                .setErrorCode(
                                                        InfraErrorIdentifier.ARTIFACT_DOWNLOAD_ERROR
                                                                .code())
                                                .setErrorName(
                                                        InfraErrorIdentifier.ARTIFACT_DOWNLOAD_ERROR
                                                                .name())
                                                .setErrorOrigin("origin"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000001000L)));
    }

    @Test
    public void uploadModuleWorkUnit() {
        mSimulator
                .withModule("test-module")
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-000",
                        new WorkUnit()
                                .setName("test-module")
                                .setId("work-unit-000")
                                .setParentId("workunit_invocation_001")
                                .setInvocationId("invocation_001")
                                .setType(WorkUnitType.TF_MODULE.name())
                                .setProperties(Collections.emptyList())
                                .setState(SchedulerState.COMPLETED.toString())
                                .setModuleInfo(new ModuleInfo().setName("test-module"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000000000L)));
    }

    @Test
    public void uploadSparseModuleWorkUnit() throws Exception {
        mOption.setOptionValue("enable-sparse-modules-batching", "true");
        mSimulator
                .withModule("test-module")
                .withModuleAttribute("sparse-module", "true")
                .skipTestRuns()
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-000",
                        new WorkUnit()
                                .setName("test-module")
                                .setId("work-unit-000")
                                .setParentId("workunit_invocation_001")
                                .setInvocationId("invocation_001")
                                .setType(WorkUnitType.TF_MODULE.name())
                                .setProperties(
                                        Arrays.asList(
                                                new Property()
                                                        .setName("sparse-module")
                                                        .setValue("true")))
                                .setState(SchedulerState.COMPLETED.toString())
                                .setModuleInfo(new ModuleInfo().setName("test-module"))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000000000L)));
    }

    @Test
    public void testUploadingFlagOverrides_flagOverridesInModuleAttribute() throws Exception {
        List<Property> flagPropertyList =
                Arrays.asList(
                        new Property()
                                .setName(
                                        ModuleDefinition
                                                .MODULE_INVOCATION_ATTRIBUTE_FLAG_OVERRIDES_KEY)
                                .setValue(FLAG_OVERRIDE_STRING));
        mSimulator
                .withModule("test-module")
                .withModuleAttribute(
                        ModuleDefinition.MODULE_INVOCATION_ATTRIBUTE_FLAG_OVERRIDES_KEY,
                        FLAG_OVERRIDE_STRING)
                .skipTestRuns()
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnits())
                .containsEntry(
                        "work-unit-000",
                        new WorkUnit()
                                .setName("test-module")
                                .setId("work-unit-000")
                                .setParentId("workunit_invocation_001")
                                .setInvocationId("invocation_001")
                                .setType(WorkUnitType.TF_MODULE.name())
                                .setProperties(flagPropertyList)
                                .setState(SchedulerState.COMPLETED.toString())
                                .setModuleInfo(new ModuleInfo().setName("test-module"))
                                .setAconfigFlagOverrides(
                                        new AconfigFlags()
                                                .setAconfigFlags(
                                                        ImmutableList.of(
                                                                new AconfigFlag()
                                                                        .setFlagNamespace(
                                                                                "namespace")
                                                                        .setFlagPackage(
                                                                                "com.example.package")
                                                                        .setFlagName("flag")
                                                                        .setState("enabled"))))
                                .setTiming(
                                        new Timing()
                                                .setCreationTimestamp(1000000000L)
                                                .setCompleteTimestamp(1000000000L)));
    }

    @Test
    public void testUploadingFlagOverrides_flagOverridesInInvocationBuildInfo() throws IOException {
        BuildInfo info = new BuildInfo("1", "target_1");
        info.addBuildAttribute(ITestSuite.BUILD_ATTRIBUTE_FLAG_OVERRIDES_KEY, FLAG_OVERRIDE_STRING);
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withBuildInfo(info)
                .simulateInvocation(mReporter);

        assertThat(
                        mReporter
                                .mClient
                                .getInvocation("stub-invocation-id")
                                .getAconfigFlagOverrides()
                                .getAconfigFlags())
                .contains(
                        new AconfigFlag()
                                .setFlagNamespace("namespace")
                                .setFlagPackage("com.example.package")
                                .setFlagName("flag")
                                .setState("enabled"));
    }

    @Test
    public void testUploadingFlagOverrides_multipleFlagOverridesInInvocationBuildInfo()
            throws IOException {
        BuildInfo info = new BuildInfo("1", "target_1");
        info.addBuildAttribute(
                ITestSuite.BUILD_ATTRIBUTE_FLAG_OVERRIDES_KEY,
                FLAG_OVERRIDE_STRING
                        + " other_namespace/other.com.example.package.other_flag=false");
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withBuildInfo(info)
                .simulateInvocation(mReporter);

        assertThat(
                        mReporter
                                .mClient
                                .getInvocation("stub-invocation-id")
                                .getAconfigFlagOverrides()
                                .getAconfigFlags())
                .contains(
                        new AconfigFlag()
                                .setFlagNamespace("namespace")
                                .setFlagPackage("com.example.package")
                                .setFlagName("flag")
                                .setState("enabled"));

        assertThat(
                        mReporter
                                .mClient
                                .getInvocation("stub-invocation-id")
                                .getAconfigFlagOverrides()
                                .getAconfigFlags())
                .contains(
                        new AconfigFlag()
                                .setFlagNamespace("other_namespace")
                                .setFlagPackage("other.com.example.package")
                                .setFlagName("other_flag")
                                .setState("disabled"));
    }

    @Test
    public void setTradefedVersion() throws IOException {
        mReporter.mVersion = "test_version";
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("tradefed_version").setValue("test_version"));
    }

    @Test
    public void setTradefedVersion_alreadyExists() throws IOException {
        mReporter.mVersion = "test_version";
        WorkUnit topWorkUnit = new WorkUnit();
        topWorkUnit.setProperties(
                Arrays.asList(
                        new Property().setName("tradefed_version").setValue("first_version")));
        mReporter.mClient.createWorkUnit(topWorkUnit);
        mSimulator
                .setWorkUnitId("work-unit-000")
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("tradefed_version").setValue("first_version"));
    }

    @Test
    public void setUser() throws IOException {
        mReporter.mUser = "a_user";
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("user").setValue("a_user"));
    }

    @Test
    public void setHostname() throws IOException {
        mReporter.mHostName = "hostname.mtv";
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("hostname").setValue("hostname.mtv"));
    }

    @Test
    public void testTagIsSet() throws IOException {
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("test_tag").setValue("test tag"));
    }

    @Test
    public void transponderLinkIsSet() throws IOException {
        BuildInfo info = new BuildInfo("1", "target_1");
        info.addBuildAttribute("Transponder", "www.example.com");
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withBuildInfo(info)
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getWorkUnit("work-unit-000").getProperties())
                .contains(new Property().setName("Transponder").setValue("www.example.com"));
    }

    @Test
    public void testRecordTestMappingSources() throws IOException {
        List<String> testMappingSources = Arrays.asList("path1", "path2");
        HashMap<String, MetricMeasurement.Metric> testMetrics = new HashMap<>();
        testMetrics.put(
                "test_mapping_source",
                TfMetricProtoUtil.stringToMetric(testMappingSources.toString()));
        mSimulator
                .withTest(
                        "com.google.ExampleClass",
                        "testExampleMethod",
                        TestStatus.PASS,
                        testMetrics)
                .simulateInvocation(mReporter);
        TestResult expected =
                newTestResult()
                        .setProperties(
                                ImmutableList.of(
                                        newProperty("test_mapping_source", "path1"),
                                        newProperty("test_mapping_source", "path2")));
        assertThat(mReporter.mClient.getTestResults()).contains(expected);
    }

    @Test
    public void createInvocationWithMultipleDevices() throws Exception {
        OptionSetter setCommand = new OptionSetter(mConfig.getCommandOptions());
        setCommand.setOptionValue("filter-previous-passed", "false");
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withBuildInfo(new BuildInfo("1", "target_1"))
                .withBuildInfo(new BuildInfo("2", "target_2"))
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation())
                .isEqualTo(
                        new Invocation()
                                .setInvocationId("stub-invocation-id")
                                .setTest(new TestDefinition().setName("test tag"))
                                .setRunner("tradefed")
                                .setSchedulerState("completed")
                                .setTiming(new Timing().setCreationTimestamp(1000000000L))
                                .setTags(Arrays.asList("tf_invocation"))
                                .setPrimaryBuild(
                                        new BuildDescriptor()
                                                .setBuildId("1")
                                                .setBuildProvider("androidbuild"))
                                .setExtraBuilds(
                                        Arrays.asList(
                                                new BuildDescriptor()
                                                        .setBuildId("2")
                                                        .setBuildProvider("androidbuild"))));
    }

    @Test
    public void invocationNotCreated() throws Exception {
        mOption.setOptionValue("create-local-invocation", "false");
        mSimulator.setInvocationId(null).setWorkUnitId(null).simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getInvocation()).isNull();
    }

    @Test
    public void createLogAssociations() {
        LogFile testLog = new LogFile("/tmp/test.log", getLogUrl("test.log"), LogDataType.TEXT);
        LogFile testRunLog =
                new LogFile("/tmp/test-run.log", getLogUrl("test-run.log"), LogDataType.TEXT);
        LogFile invocationLog =
                new LogFile("/tmp/invocation.log", getLogUrl("invocation.log"), LogDataType.TEXT);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withTestLog(testLog)
                .withTestRunLog(testRunLog)
                .withInvocationLog(invocationLog)
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getAssociations())
                .contains(
                        new LogAssociation(
                                new Invocation().setInvocationId("invocation_001"),
                                "work-unit-001",
                                new TestResult().setTestResultId("test-result-000"),
                                123456L,
                                testLog));
        assertThat(mReporter.mClient.getAssociations())
                .contains(
                        new LogAssociation(
                                new Invocation().setInvocationId("invocation_001"),
                                "work-unit-001",
                                null,
                                123456L,
                                testRunLog));
        assertThat(mReporter.mClient.getAssociations())
                .contains(
                        new LogAssociation(
                                new Invocation().setInvocationId("invocation_001"),
                                "workunit_invocation_001",
                                null,
                                123456L,
                                invocationLog));
    }

    @Test
    public void logAssociationShouldUseUnencodedPath() {
        LogFile invocationLog =
                new LogFile(
                        "/tmp/invocation#123.log",
                        getLogUrl("invocation#123.log"),
                        LogDataType.TEXT);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationLog(invocationLog)
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getAssociations().get(0).getResourceId())
                .isEqualTo("18274/stub/inv_9000/invocation#123.log_9000.dat");
    }

    @Test
    public void parametrizedTestShouldSaveParameters() {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod[Parametrized]")
                .simulateInvocation(mReporter);
        TestResult expected = newTestResult();
        expected.getTestIdentifier().setMethod("testExampleMethod[Parametrized]");
        assertThat(mReporter.mClient.getTestResults()).contains(expected);
    }

    @Test
    public void getAtiUrlSummary() throws Exception {
        mOption.setOptionValue("enable-sponge", "false");
        mSimulator
                .setWorkUnitId("work-unit-000")
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        assertThat(mReporter.getSummary().getSummary().toString())
                .startsWith(
                        "URI: https://android-build.googleplex.com/builds/tests/view?"
                            + "invocationId=invocation_001&tab=artifacts&workunit_id=work-unit-000");
    }

    @Test
    public void setSpongeIdPropertyWithTopWorkUnitByTFC() throws Exception {
        mOption.setOptionValue("enable-sponge", "true");
        WorkUnit topWorkUnit = new WorkUnit();
        topWorkUnit.setProperties(
                Arrays.asList(new Property().setName("sponge_invocation_id").setValue("mock_id")));
        mReporter.mClient.createWorkUnit(topWorkUnit);
        mSimulator
                .setWorkUnitId("work-unit-000")
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        int count = 0;
        String spongeInvocationId = "";
        for (Property property : workUnit.getProperties()) {
            if (property.getName().equals("sponge_invocation_id")) {
                count += 1;
                spongeInvocationId = property.getValue();
            }
        }
        assertThat(count).isEqualTo(1);
        assertThat(spongeInvocationId).isEqualTo("mock_id");
        assertThat(mReporter.getSpongeV2InvocationId()).isEqualTo("mock_id");
    }

    @Test
    public void setSpongeIdPropertyWithTopWorkUnitByTF() throws Exception {
        mOption.setOptionValue("enable-sponge", "true");
        mReporter.mClient.createWorkUnit(new WorkUnit());
        mSimulator
                .setWorkUnitId("work-unit-000")
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        int count = 0;
        for (Property property : workUnit.getProperties()) {
            if (property.getName().equals("sponge_invocation_id")) {
                count += 1;
            }
        }
        assertThat(count).isEqualTo(1);
    }

    @Test
    public void setSpongeIdPropertyWithoutTopWorkUnit() throws Exception {
        mOption.setOptionValue("enable-sponge", "true");
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);
        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<String> propertyNames = new ArrayList<>();
        for (Property property : workUnit.getProperties()) {
            propertyNames.add(property.getName());
        }
        assertThat(propertyNames).contains("sponge_invocation_id");
    }

    private String getLogUrl(String log) {
        try {
            return String.format(
                    "https://android-build.googleplex.com/builds/I1111111/18274/stub/inv_9000/%s_9000.dat",
                    URLEncoder.encode(log, StandardCharsets.UTF_8.name()));
        } catch (UnsupportedEncodingException e) {
            // ignore
        }
        return "";
    }

    @Test
    public void shouldReportLocalInstructions() {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod", TestStatus.FAIL)
                .withInvocationAttribute("local-test-runner", "atest")
                .simulateInvocation(mReporter);
        Property instruction =
                newProperty(
                        "local_repro_instruction",
                        "atest example-module:com.google.ExampleClass#testExampleMethod --");
        assertThat(mReporter.mClient.getTestResults().get(0).getProperties()).contains(instruction);
    }

    @Test
    public void shouldSetLocalRunner() {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute("local-test-runner", "atest")
                .simulateInvocation(mReporter);

        Property localRunner = newProperty("local_test_runner", "atest");
        assertThat(mReporter.mClient.getInvocation().getProperties()).contains(localRunner);
    }

    @Test
    public void shouldSetInvocationProperties() throws Exception {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute("local-test-runner", "atest")
                .withInvocationAttribute("invocation-property", "propName:propValue")
                .setWorkUnitId("work-unit-000")
                .simulateInvocation(mReporter);

        Property prop = newProperty("propName", "propValue");
        assertThat(mReporter.mClient.getInvocation().getProperties()).contains(prop);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<String> propertyNames =
                workUnit.getProperties().stream()
                        .map((Property p) -> p.getName())
                        .collect(toList());
        assertThat(propertyNames).doesNotContain("invocation-property");
    }

    @Test
    public void verifyCrystalballIngestAndCrystalballHasData() throws Exception {
        mOption.setOptionValue("save-metric-file", "true");
        mReporter.setMetricFileUtil(mMockfileUtil);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute("invocation-property", "crystalball_ingest:yes")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
        Property crystalballHasData = newProperty("crystalball_has_data", "yes");
        assertThat(mReporter.mClient.getInvocation().getProperties()).contains(crystalballHasData);
    }

    @Test
    public void verifyNoCrytalballIngestAndNoCrystalballHasData() throws Exception {
        mOption.setOptionValue("save-metric-file", "true");
        mReporter.setMetricFileUtil(mMockfileUtil);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute("invocation-property", "crystalball_ingest:no")
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
        Property crystalballHasData = newProperty("crystalball_has_data", "yes");
        assertThat(mReporter.mClient.getInvocation().getProperties())
                .doesNotContain(crystalballHasData);
    }

    @Test
    public void verifyEmptyCrystalballIngestAndNoCrystalballHasData() throws Exception {
        mOption.setOptionValue("save-metric-file", "true");
        mReporter.setMetricFileUtil(mMockfileUtil);
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute("local-test-runner", "atest") // Some other attribute
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults()).containsExactly(newTestResult());
        Property crystalballHasData = newProperty("crystalball_has_data", "yes");
        assertThat(mReporter.mClient.getInvocation().getProperties())
                .doesNotContain(crystalballHasData);
    }

    @Test
    public void testReadIgnoredProperty() throws Exception {
        mReporter.enableFilterProperty(true);
        Property p1 = newProperty("ignored", "class#test");
        Property p2 = newProperty("ignored", "class#test2");
        Invocation invocation = new Invocation().setProperties(Arrays.asList(p1, p2));
        invocation = mReporter.mClient.createInvocation(invocation);
        mSimulator =
                InvocationSimulator.create()
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("work-unit-000")
                        .withTest("com.google.ExampleClass", "testExampleMethod")
                        .withInvocationAttribute("invocation-property", "propName:propValue");
        mSimulator.simulateInvocation(mReporter);

        assertThat(
                        ((BaseRetryDecision) mReporter.getConfiguration().getRetryDecision())
                                .getSkipRetrySet())
                .containsExactly("class#test", "class#test2");
    }

    @Test
    public void shouldSetExtraBuilds() throws Exception {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute(
                        "extra_builds",
                        "[{\"build_id\": \"6336825\", \"build_platform\": null, \"branch\":"
                            + " \"git_rvc-dev\", \"build_flavor\": \"test_suites_arm64\","
                            + " \"build_os\": \"linux\", \"build_target\": \"test_suites_arm64\","
                            + " \"build_type\": \"submitted\", \"build_alias\": null,"
                            + " \"attempt_id\": \"latest\"}, {\"build_id\": \"6336825\","
                            + " \"build_platform\": null, \"branch\": \"git_rvc-dev\","
                            + " \"build_flavor\": \"blueline-userdebug\", \"build_os\": \"linux\","
                            + " \"build_target\": \"blueline-userdebug\", \"build_type\":"
                            + " \"submitted\", \"build_alias\": null, \"attempt_id\": \"latest\"}]")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getExtraBuilds())
                .containsExactly(
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("test_suites_arm64")
                                .setBuildProvider("androidbuild"),
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("blueline-userdebug")
                                .setBuildProvider("androidbuild"));
    }

    @Test
    public void shouldEscapeExtraBuilds() throws Exception {
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute(
                        "extra_builds",
                        "[{\\\"build_id\\\": \\\"6336825\\\", \\\"build_platform\\\": null,"
                            + " \\\"branch\\\": \\\"git_rvc-dev\\\", \\\"build_flavor\\\":"
                            + " \\\"test_suites_arm64\\\", \\\"build_os\\\": \\\"linux\\\","
                            + " \\\"build_target\\\": \\\"test_suites_arm64\\\","
                            + " \\\"build_type\\\": \\\"submitted\\\", \\\"build_alias\\\": null,"
                            + " \\\"attempt_id\\\": \\\"latest\\\"}, {\\\"build_id\\\":"
                            + " \\\"6336825\\\", \\\"build_platform\\\": null, \\\"branch\\\":"
                            + " \\\"git_rvc-dev\\\", \\\"build_flavor\\\":"
                            + " \\\"blueline-userdebug\\\", \\\"build_os\\\": \\\"linux\\\","
                            + " \\\"build_target\\\": \\\"blueline-userdebug\\\","
                            + " \\\"build_type\\\": \\\"submitted\\\", \\\"build_alias\\\": null,"
                            + " \\\"attempt_id\\\": \\\"latest\\\"}]")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getExtraBuilds())
                .containsExactly(
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("test_suites_arm64")
                                .setBuildProvider("androidbuild"),
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("blueline-userdebug")
                                .setBuildProvider("androidbuild"));
    }

    @Test
    public void shouldUpdateExtraBuilds() throws Exception {
        // Create initial invocation with one extra build set.
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .withInvocationAttribute(
                        "extra_builds",
                        "[{\"build_id\": \"6336825\", \"build_platform\": null, \"branch\":"
                            + " \"git_rvc-dev\", \"build_flavor\": \"test_suites_arm64\","
                            + " \"build_os\": \"linux\", \"build_target\": \"test_suites_arm64\","
                            + " \"build_type\": \"submitted\", \"build_alias\": null,"
                            + " \"attempt_id\": \"latest\"}]")
                .simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getExtraBuilds())
                .containsExactly(
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("test_suites_arm64")
                                .setBuildProvider("androidbuild"));

        StubClient client = mReporter.mClient;

        // Setup reporter and simulator for an update.
        mReporter = new ResultReporterTester();
        mReporter.setConfiguration(new Configuration("name", "description"));
        mReporter.mClient = client;
        mOption = new OptionSetter(mReporter);
        mOption.setOptionValue("enable-sponge", "false");
        mOption.setOptionValue("disable-associations", "false");
        mSimulator =
                InvocationSimulator.create()
                        .withModule("example-module")
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("workunit_invocation_001")
                        .setLegacyResultId("123456")
                        .withTest("com.google.ExampleClass", "testExampleMethod")
                        .withInvocationAttribute(
                                "extra_builds",
                                "[{\"build_id\": \"6336825\", \"build_platform\": null, \"branch\":"
                                    + " \"git_rvc-dev\", \"build_flavor\": \"test_suites_arm64\","
                                    + " \"build_os\": \"linux\", \"build_target\":"
                                    + " \"test_suites_arm64\", \"build_type\": \"submitted\","
                                    + " \"build_alias\": null, \"attempt_id\": \"latest\"},"
                                    + " {\"build_id\": \"6336825\", \"build_platform\": null,"
                                    + " \"branch\": \"git_rvc-dev\", \"build_flavor\":"
                                    + " \"blueline-userdebug\", \"build_os\": \"linux\","
                                    + " \"build_target\": \"blueline-userdebug\", \"build_type\":"
                                    + " \"submitted\", \"build_alias\": null, \"attempt_id\":"
                                    + " \"latest\"}]");
        mSimulator.simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getExtraBuilds())
                .containsExactly(
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("test_suites_arm64")
                                .setBuildProvider("androidbuild"),
                        new BuildDescriptor()
                                .setBranch("git_rvc-dev")
                                .setBuildId("6336825")
                                .setBuildTarget("blueline-userdebug")
                                .setBuildProvider("androidbuild"));
    }

    @Test
    public void shouldOnlyUpdateCreatedWorkUnits() throws Exception {
        mOption.setOptionValue("create-local-invocation", "false");
        mReporter.mClient =
                new StubClient() {
                    @Override
                    public WorkUnit createWorkUnit(WorkUnit wu) throws IOException {
                        throw new IOException("Example create work unit exception");
                    }
                };
        mSimulator
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .ignoreExceptions()
                .simulateInvocation(mReporter);
        assertThat(mReporter.mClient.getTestResults().get(0).getWorkUnitId())
                .isEqualTo("workunit_invocation_001");
        assertThat(mReporter.mClient.getWorkUnits()).isEmpty();
    }

    @Test
    public void updateMainlinePropertiesTest() throws Exception {
        BuildInfo info = new BuildInfo("mainline", "mainline_build_target");
        info.addBuildAttribute("com.google.android.test_version_used", "100");
        Invocation invocation =
                new Invocation()
                        .setProperties(
                                Arrays.asList(
                                        new Property()
                                                .setName("module_installed")
                                                .setValue(
                                                        "com.google.android.test_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test.apex")));
        invocation = mReporter.mClient.createInvocation(invocation);
        mSimulator =
                InvocationSimulator.create()
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("work-unit-000")
                        .withTest("com.google.ExampleClass", "testExampleMethod")
                        .withInvocationAttribute("invocation-property", "propName:propValue")
                        .withBuildInfo(info);
        mSimulator.simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getProperties())
                .contains(
                        new Property()
                                .setName("module_installed")
                                .setValue(
                                        "[100]"
                                            + " com.google.android.test_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test.apex"));
    }

    @Test
    public void updateMainlinePropertiesTest_multipleAttributes() throws Exception {
        BuildInfo info = new BuildInfo("mainline", "mainline_build_target");
        info.addBuildAttribute("com.google.android.test1_version_used", "100");
        info.addBuildAttribute("com.google.android.test2_version_used", "100");
        Property p1 =
                newProperty(
                        "module_installed",
                        "com.google.android.test1_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test1.apex");
        Property p2 =
                newProperty(
                        "module_installed",
                        "com.google.android.test2_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test2.apex");
        Invocation invocation = new Invocation().setProperties(Arrays.asList(p1, p2));
        invocation = mReporter.mClient.createInvocation(invocation);
        mSimulator =
                InvocationSimulator.create()
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("work-unit-000")
                        .withTest("com.google.ExampleClass", "testExampleMethod")
                        .withInvocationAttribute("invocation-property", "propName:propValue")
                        .withBuildInfo(info);
        mSimulator.simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getProperties())
                .contains(
                        new Property()
                                .setName("module_installed")
                                .setValue(
                                        "[100]"
                                            + " com.google.android.test1_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test1.apex"));
        assertThat(mReporter.mClient.getInvocation().getProperties())
                .contains(
                        new Property()
                                .setName("module_installed")
                                .setValue(
                                        "[100]"
                                            + " com.google.android.test2_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test2.apex"));
    }

    @Test
    public void updateMainlinePropertiesTest_multipleAttributesWithRepeatedAttributes()
            throws Exception {
        BuildInfo info = new BuildInfo("mainline", "mainline_build_target");
        info.addBuildAttribute("com.google.android.test1_version_used", "100");
        info.addBuildAttribute("com.google.android.test1_version_used", "100");
        info.addBuildAttribute("com.google.android.test2_version_used", "100");
        Property p1 =
                newProperty(
                        "module_installed",
                        "com.google.android.test1_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test1.apex");
        Property p2 =
                newProperty(
                        "module_installed",
                        "com.google.android.test2_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test2.apex");
        Invocation invocation = new Invocation().setProperties(Arrays.asList(p1, p2));
        invocation = mReporter.mClient.createInvocation(invocation);
        mSimulator =
                InvocationSimulator.create()
                        .setInvocationId("invocation_001")
                        .setWorkUnitId("work-unit-000")
                        .withTest("com.google.ExampleClass", "testExampleMethod")
                        .withInvocationAttribute("invocation-property", "propName:propValue")
                        .withBuildInfo(info);
        mSimulator.simulateInvocation(mReporter);

        assertThat(mReporter.mClient.getInvocation().getProperties())
                .contains(
                        new Property()
                                .setName("module_installed")
                                .setValue(
                                        "[100]"
                                            + " com.google.android.test1_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test1.apex"));
        assertThat(mReporter.mClient.getInvocation().getProperties())
                .contains(
                        new Property()
                                .setName("module_installed")
                                .setValue(
                                        "[100]"
                                            + " com.google.android.test2_version=ab://git_fake_branch/fake_userdebug/123/fake_arm64/com.google.android.test2.apex"));
    }

    @Test
    public void testStatusProperties_regular_success() throws Exception {
        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status", "SUCCEEDED"));
        assertThat(properties).contains(newProperty("ants_upload_version", "3"));
    }

    @Test
    public void testStatusProperties_regular_error() throws Exception {
        mReporter.mClient =
                new StubClient() {
                    @Override
                    public void finalizeUploads() throws IOException {
                        throw new IOException("finalizeUploads failed");
                    }
                };

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status", "ERRORED"));
        assertThat(properties).contains(newProperty("ants_upload_error", "finalizeUploads failed"));
        assertThat(properties).contains(newProperty("ants_upload_version", "3"));
    }

    @Test
    public void testStatusProperties_delegatingParent_success() throws Exception {
        mConfig.setConfigurationObject(TradefedDelegator.DELEGATE_OBJECT, new TradefedDelegator());

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status_parent", "SUCCEEDED"));
        assertThat(properties).contains(newProperty("ants_upload_version_parent", "3"));
    }

    @Test
    public void testStatusProperties_delegatingParent_error() throws Exception {
        mConfig.setConfigurationObject(TradefedDelegator.DELEGATE_OBJECT, new TradefedDelegator());
        mReporter.mClient =
                new StubClient() {
                    @Override
                    public void finalizeUploads() throws IOException {
                        throw new IOException("finalizeUploads failed");
                    }
                };

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status_parent", "ERRORED"));
        assertThat(properties)
                .contains(newProperty("ants_upload_error_parent", "finalizeUploads failed"));
        assertThat(properties).contains(newProperty("ants_upload_version_parent", "3"));
    }

    @Test
    public void testStatusProperties_delegatedChild_success() throws Exception {
        mReporter.mIsDelegatedChild = true;

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status_child", "SUCCEEDED"));
        assertThat(properties).contains(newProperty("ants_upload_version_child", "3"));
    }

    @Test
    public void testStatusProperties_delegatedChild_error() throws Exception {
        mReporter.mIsDelegatedChild = true;
        mReporter.mClient =
                new StubClient() {
                    @Override
                    public void finalizeUploads() throws IOException {
                        throw new IOException("finalizeUploads failed");
                    }
                };

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status_child", "ERRORED"));
        assertThat(properties)
                .contains(newProperty("ants_upload_error_child", "finalizeUploads failed"));
        assertThat(properties).contains(newProperty("ants_upload_version_child", "3"));
    }

    @Test
    public void testWorkUnitStatusProperties_createWorkUnit_error() throws Exception {
        mReporter.mClient =
                new StubClient() {
                    @Override
                    public WorkUnit createWorkUnit(WorkUnit workUnit) throws IOException {
                        if (getWorkUnits().size() > 0) {
                            throw new IOException("createWorkUnit failed");
                        }
                        return super.createWorkUnit(workUnit);
                    }
                };

        mSimulator
                .setInvocationId(null)
                .setWorkUnitId(null)
                .ignoreExceptions()
                .withTest("com.google.ExampleClass", "testExampleMethod")
                .simulateInvocation(mReporter);

        WorkUnit workUnit = mReporter.mClient.getWorkUnit("work-unit-000");
        List<Property> properties = workUnit.getProperties();
        assertThat(properties).contains(newProperty("ants_upload_status", "ERRORED"));
        assertThat(properties).contains(newProperty("ants_upload_error", "createWorkUnit failed"));
    }

    private static class InvocationSimulator {

        private String mModuleName = "example-module";
        private MultiMap<String, String> mModuleMetadata = new MultiMap<>();
        private Map<String, String> mModuleAttributes = new HashMap<>();
        private List<TestDescription> mTests;
        private List<TestStatus> mTestOutcomes;
        private List<HashMap<String, MetricMeasurement.Metric>> mTestMetricsList;
        private Map<TestDescription, FailureDescription> mFailureDescriptions;
        private String mSummary = "";
        private String mTestRunError = "";
        private FailureDescription mTestRunDescription;
        private HashMap<String, MetricMeasurement.Metric> mTestRunMetrics;
        private String mInvocationId;
        private String mWorkUnitId;
        private String mLegacyResultId;
        private Map<String, String> mInvocationAttributes;
        private List<IBuildInfo> mBuildInfos;
        private List<LogFile> mTestLogs;
        private List<LogFile> mTestRunLogs;
        private List<LogFile> mInvocationLogs;
        private boolean mIgnoreExceptions = false;
        private boolean mSkipTestRuns = false;

        private static InvocationSimulator create() {
            return new InvocationSimulator();
        }

        private InvocationSimulator() {
            mTests = new ArrayList<>();
            mTestOutcomes = new ArrayList<>();
            mTestMetricsList = new ArrayList<>();
            mFailureDescriptions = new HashMap<>();
            mTestRunMetrics = new HashMap<>();
            mBuildInfos = new ArrayList<>();
            mTestLogs = new ArrayList<>();
            mTestRunLogs = new ArrayList<>();
            mInvocationLogs = new ArrayList<>();
            mInvocationAttributes = new HashMap<>();
        }

        public InvocationSimulator setInvocationId(String invocationId) {
            mInvocationId = invocationId;
            return this;
        }

        public InvocationSimulator setWorkUnitId(String workUnitId) {
            mWorkUnitId = workUnitId;
            return this;
        }

        public InvocationSimulator setLegacyResultId(String id) {
            mLegacyResultId = id;
            return this;
        }

        public InvocationSimulator withBuildInfo(IBuildInfo info) {
            mBuildInfos.add(info);
            return this;
        }

        public InvocationSimulator withInvocationAttribute(String name, String value) {
            mInvocationAttributes.put(name, value);
            return this;
        }

        private IInvocationContext getModule() {
            ConfigurationDescriptor module = new ConfigurationDescriptor();
            module.setModuleName(mModuleName);
            if (!mModuleMetadata.isEmpty()) {
                module.setMetaData(mModuleMetadata);
            }
            InvocationContext moduleContext = createInvocation();
            moduleContext.setConfigurationDescriptor(module);
            for (Map.Entry<String, String> attribute : mModuleAttributes.entrySet()) {
                moduleContext.addInvocationAttribute(attribute.getKey(), attribute.getValue());
            }
            return moduleContext;
        }

        private long getStartTime() {
            String in = "2018-09-07 15:23:45";
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            ZonedDateTime date = formatter.parse(in, LocalDateTime::from).atZone(ZoneId.of("UTC"));
            return date.toEpochSecond();
        }

        public InvocationSimulator withTest(String clazz, String method) {
            return withTest(clazz, method, TestStatus.PASS);
        }

        public InvocationSimulator withTest(String clazz, String method, TestStatus outcome) {
            return withTest(
                    clazz, method, outcome, new HashMap<String, MetricMeasurement.Metric>());
        }

        public InvocationSimulator withTestFailure(
                String clazz, String method, FailureDescription failure) {
            mFailureDescriptions.put(new TestDescription(clazz, method), failure);
            return this;
        }

        public InvocationSimulator withTest(
                String clazz,
                String method,
                TestStatus outcome,
                HashMap<String, MetricMeasurement.Metric> metrics) {
            mTests.add(new TestDescription(clazz, method));
            mTestOutcomes.add(outcome);
            mTestMetricsList.add(metrics);
            return this;
        }

        public InvocationSimulator withModule(String module) {
            mModuleName = module;
            return this;
        }

        public InvocationSimulator withModuleMetadata(String name, String value) {
            mModuleMetadata.put(name, value);
            return this;
        }

        public InvocationSimulator withModuleAttribute(String name, String value) {
            mModuleAttributes.put(name, value);
            return this;
        }

        public InvocationSimulator withoutModules() {
            mModuleName = "";
            return this;
        }

        public InvocationSimulator withSummary(String summary) {
            mSummary = summary;
            return this;
        }

        public InvocationSimulator withTestRunMetrics(
                HashMap<String, MetricMeasurement.Metric> runMetrics) {
            mTestRunMetrics = runMetrics;
            return this;
        }

        public InvocationSimulator withTestRunFailure(String message) {
            mTestRunError = message;
            return this;
        }

        public InvocationSimulator withTestRunFailure(FailureDescription failure) {
            mTestRunDescription = failure;
            return this;
        }

        public InvocationSimulator withTestLog(LogFile log) {
            mTestLogs.add(log);
            return this;
        }

        public InvocationSimulator withTestRunLog(LogFile log) {
            mTestRunLogs.add(log);
            return this;
        }

        public InvocationSimulator withInvocationLog(LogFile log) {
            mInvocationLogs.add(log);
            return this;
        }

        public InvocationSimulator ignoreExceptions() {
            mIgnoreExceptions = true;
            return this;
        }

        public InvocationSimulator skipTestRuns() {
            mSkipTestRuns = true;
            return this;
        }

        public void simulateInvocation(ResultReporter reporter) {
            if (!mSummary.isEmpty()) {
                reporter.putEarlySummary(Arrays.asList(new TestSummary(mSummary)));
            }
            try {
                reporter.invocationStarted(createInvocation());
            } catch (Exception e) {
                if (!mIgnoreExceptions) {
                    throw e;
                }
            }
            try {
                if (!mModuleName.isEmpty()) {
                    reporter.testModuleStarted(getModule());
                }
            } catch (Exception e) {
                if (!mIgnoreExceptions) {
                    throw e;
                }
            }
            try {
                if (!mSkipTestRuns) {
                    reporter.testRunStarted("TestRun1", 1, 1);
                }
            } catch (Exception e) {
                if (!mIgnoreExceptions) {
                    throw e;
                }
            }

            simulateTests(reporter);
            if (!mTestRunError.isEmpty()) {
                reporter.testRunFailed(mTestRunError);
            }
            if (mTestRunDescription != null) {
                reporter.testRunFailed(mTestRunDescription);
            }
            simulateLogs("test-run-", mTestRunLogs, reporter);
            if (!mSkipTestRuns) {
                reporter.testRunEnded(1000L, mTestRunMetrics);
            }
            if (!mModuleName.isEmpty()) {
                reporter.testModuleEnded();
            }
            simulateLogs("invocation-log-", mInvocationLogs, reporter);
            reporter.invocationEnded(100);
        }

        private InvocationContext createInvocation() {
            InvocationContext context = new InvocationContext();
            context.setTestTag("test tag");
            context.addInvocationAttribute("invocation_id", mInvocationId);
            context.addInvocationAttribute("work_unit_id", mWorkUnitId);
            context.addInvocationAttribute("test_result_id", mLegacyResultId);
            for (int i = 0; i < mBuildInfos.size(); i++) {
                context.addDeviceBuildInfo(String.format("device_%d", i), mBuildInfos.get(i));
            }
            for (Map.Entry<String, String> attr : mInvocationAttributes.entrySet()) {
                context.addInvocationAttribute(attr.getKey(), attr.getValue());
            }
            return context;
        }

        private void simulateTests(ResultReporter reporter) {
            long startTime = getStartTime();
            for (int i = 0; i < mTests.size(); i++) {
                reporter.testStarted(mTests.get(i), startTime);
                startTime += 100;
                switch (mTestOutcomes.get(i)) {
                    case FAIL:
                        reporter.testFailed(mTests.get(i), "Fail Trace");
                        break;
                    case ASSUMPTION_FAILURE:
                        reporter.testAssumptionFailure(mTests.get(i), "Assumption Fail Trace");
                        break;
                    case IGNORED:
                        reporter.testIgnored(mTests.get(i));
                        break;
                    default:
                        break;
                }
                simulateLogs("test-log-", mTestLogs, reporter);
                reporter.testEnded(mTests.get(i), startTime, mTestMetricsList.get(i));
                startTime += 100;
            }
            for (Map.Entry<TestDescription, FailureDescription> entry :
                    mFailureDescriptions.entrySet()) {
                reporter.testStarted(entry.getKey(), startTime);
                startTime += 100;
                reporter.testFailed(entry.getKey(), entry.getValue());
                reporter.testEnded(entry.getKey(), startTime, Collections.emptyMap());
                startTime += 100;
            }
        }

        private void simulateLogs(String prefix, List<LogFile> logs, ILogSaverListener reporter) {
            for (int i = 0; i < logs.size(); i++) {
                String dataName = String.format("%s%d", prefix, i);
                reporter.logAssociation(dataName, logs.get(i));
            }
        }
    }
}
