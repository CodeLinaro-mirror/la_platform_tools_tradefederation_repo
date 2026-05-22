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
package com.android.tradefed.testtype.suite.params;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.android.tradefed.config.Configuration;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.targetprep.RunOnPccSandboxTargetPreparer;
import com.android.tradefed.targetprep.suite.SuiteApkInstaller;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.File;
import java.util.List;

/** Unit tests for {@link RunOnPccSandboxHandler}. */
@RunWith(JUnit4.class)
public class RunOnPccSandboxHandlerTest {

    private RunOnPccSandboxHandler mHandler;
    private IConfiguration mConfiguration;

    @Before
    public void setUp() {
        mHandler = new RunOnPccSandboxHandler();
        mConfiguration = new Configuration("test", "test");
    }

    @Test
    public void testAddParameterSpecificConfig() {

        SuiteApkInstaller installer = new SuiteApkInstaller();
        installer.addTestFileName("test.apk");
        mConfiguration.getDeviceConfig().get(0).getTargetPreparers().add(installer);

        mHandler.addParameterSpecificConfig(mConfiguration);

        assertTrue(
                mConfiguration.getTargetPreparers().get(1)
                        instanceof RunOnPccSandboxTargetPreparer);

        List<File> apks = installer.getTestsFileName();
        assertEquals(1, apks.size());
        assertEquals("test-pcc.apk", apks.get(0).getName());
    }

    @Test
    public void testApplySetup() {
        TestFilterable test = new TestFilterable();
        assertEquals(0, test.getExcludeAnnotations().size());
        mConfiguration.setTest(test);
        mHandler.applySetup(mConfiguration);

        assertEquals(1, test.getExcludeAnnotations().size());
        assertTrue(
                test.getExcludeAnnotations()
                        .contains("android.platform.test.annotations.AppModeNonPccSandbox"));
    }
}
