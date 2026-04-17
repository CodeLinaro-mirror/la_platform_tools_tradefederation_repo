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
package com.android.tradefed.testtype.python;

import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;

import java.util.HashMap;

/** Unit tests for {@link PythonBinaryTargetTest}. */
@RunWith(JUnit4.class)
public final class PythonBinaryTargetTestTest {

    private PythonBinaryTargetTest mTest;
    @Mock private ITestDevice mMockDevice;
    @Mock private ITestInvocationListener mMockListener;
    private TestInformation mTestInfo;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);

        mTest = new PythonBinaryTargetTest();
        mTest.setDevice(mMockDevice);
        mTestInfo = TestInformation.newBuilder().build();
    }

    @Test(expected = IllegalArgumentException.class)
    public void testRun_noDevice() throws Exception {
        mTest.setDevice(null);
        mTest.run(mTestInfo, mMockListener);
    }

    @Test
    public void testRun_noBinaries() throws Exception {
        mTest.run(mTestInfo, mMockListener);
        verify(mMockDevice, never()).doesFileExist(any());
    }

    @Test
    public void testRun_binaryDoesNotExist() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(false);

        mTest.run(mTestInfo, mMockListener);

        verify(mMockListener).testRunStarted(eq("/data/local/tmp/test.py"), eq(0));
        verify(mMockListener).testRunFailed(any(FailureDescription.class));
        verify(mMockListener).testRunEnded(anyLong(), Mockito.<HashMap<String, Metric>>any());
    }

    @Test
    public void testRun_success() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(true);

        CommandResult res = new CommandResult();
        res.setStatus(CommandStatus.SUCCESS);
        res.setExitCode(0);
        String output =
                "test_1 (__main__.Class1)\n"
                        + "run first test. ... ok\n"
                        + "test_2 (__main__.Class1)\n"
                        + "run second test. ... ok\n"
                        + "----------------------------------------------------------------------\n"
                        + "Ran 2 tests in 1s\n";
        res.setStderr(output);
        when(mMockDevice.executeShellV2Command(
                        eq("cd '/data/local/tmp' && '/data/local/tmp/test.py'"),
                        anyLong(),
                        any(),
                        anyInt()))
                .thenReturn(res);

        mTest.run(mTestInfo, mMockListener);

        verify(mMockListener).testRunStarted(eq("test.py"), eq(2));
        verify(mMockListener, times(2)).testStarted(any(TestDescription.class));
        verify(mMockListener, times(2))
                .testEnded(any(TestDescription.class), Mockito.<HashMap<String, Metric>>any());
        verify(mMockListener).testRunEnded(anyLong(), Mockito.<HashMap<String, Metric>>any());
    }

    @Test
    public void testRun_deviceNotAvailable() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(true);

        when(mMockDevice.executeShellV2Command(any(), anyLong(), any(), anyInt()))
                .thenThrow(new DeviceNotAvailableException("DNAE", "serial"));

        try {
            mTest.run(mTestInfo, mMockListener);
            fail("Expected DeviceNotAvailableException");
        } catch (DeviceNotAvailableException expected) {
            // expected
        }

        verify(mMockListener).testRunStarted(eq("test.py"), eq(0));
        verify(mMockListener).testRunFailed(any(FailureDescription.class));
        verify(mMockListener).testRunEnded(anyLong(), Mockito.<HashMap<String, Metric>>any());
    }

    @Test
    public void testRun_parserError() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(true);

        CommandResult res = new CommandResult();
        res.setStatus(CommandStatus.SUCCESS);
        res.setExitCode(0);
        // Invalid output format for unittest, which shouldn't necessarily crash the parser,
        // but let's fake a runtime exception by returning bad status or simulating a crash if
        // possible.
        // Actually PythonUnitTestResultParser doesn't easily throw RuntimeException just from bad
        // output
        // unless it's in a bad state when finalizeParser is called.
        res.setStderr("TEST_CASE"); // This leaves it in TEST_CASE state and causes exception on
        // finalizeParser

        when(mMockDevice.executeShellV2Command(any(), anyLong(), any(), anyInt())).thenReturn(res);

        mTest.run(mTestInfo, mMockListener);

        verify(mMockListener).testRunStarted(eq("test.py"), eq(0));
        verify(mMockListener).testRunFailed(any(FailureDescription.class));
        verify(mMockListener).testRunEnded(anyLong(), Mockito.<HashMap<String, Metric>>any());
    }

    @Test
    public void testRun_withIncludeFilters() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        mTest.addIncludeFilter("Class1#test_1");
        mTest.addIncludeFilter("filter2");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(true);

        CommandResult res = new CommandResult();
        res.setStatus(CommandStatus.SUCCESS);
        res.setExitCode(0);
        res.setStderr(
                "----------------------------------------------------------------------\n"
                        + "Ran 0 tests in 0s\n");
        when(mMockDevice.executeShellV2Command(
                        eq(
                                "cd '/data/local/tmp' && '/data/local/tmp/test.py' '-k' 'test_1'"
                                        + " '-k' 'filter2'"),
                        anyLong(),
                        any(),
                        anyInt()))
                .thenReturn(res);

        mTest.run(mTestInfo, mMockListener);

        verify(mMockDevice)
                .executeShellV2Command(
                        eq(
                                "cd '/data/local/tmp' && '/data/local/tmp/test.py' '-k' 'test_1'"
                                        + " '-k' 'filter2'"),
                        anyLong(),
                        any(),
                        anyInt());
    }

    @Test
    public void testRun_withExcludeFilters() throws Exception {
        OptionSetter setter = new OptionSetter(mTest);
        setter.setOptionValue("python-binaries", "/data/local/tmp/test.py");
        mTest.addExcludeFilter("__main__.Class1#test_1");
        when(mMockDevice.doesFileExist("/data/local/tmp/test.py")).thenReturn(true);

        CommandResult res = new CommandResult();
        res.setStatus(CommandStatus.SUCCESS);
        res.setExitCode(0);
        String output =
                "test_1 (__main__.Class1)\n"
                        + "run first test. ... ok\n"
                        + "test_2 (__main__.Class1)\n"
                        + "run second test. ... ok\n"
                        + "----------------------------------------------------------------------\n"
                        + "Ran 2 tests in 1s\n";
        res.setStderr(output);
        when(mMockDevice.executeShellV2Command(
                        eq("cd '/data/local/tmp' && '/data/local/tmp/test.py'"),
                        anyLong(),
                        any(),
                        anyInt()))
                .thenReturn(res);

        mTest.run(mTestInfo, mMockListener);

        verify(mMockListener).testRunStarted(eq("test.py"), eq(2));
        verify(mMockListener, times(2)).testStarted(any(TestDescription.class));
        verify(mMockListener).testIgnored(Mockito.<TestDescription>any());
        verify(mMockListener, times(2))
                .testEnded(any(TestDescription.class), Mockito.<HashMap<String, Metric>>any());
        verify(mMockListener).testRunEnded(anyLong(), Mockito.<HashMap<String, Metric>>any());
    }
}
