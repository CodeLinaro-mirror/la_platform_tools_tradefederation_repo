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
package com.android.tradefed.suite.checker;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.suite.checker.StatusCheckerResult.CheckStatus;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/** Unit tests for {@link DefaultDisplaySettingsChecker} */
@RunWith(JUnit4.class)
public class DefaultDisplaySettingsCheckerTest {

    private DefaultDisplaySettingsChecker mChecker;
    @Mock private ITestDevice mMockDevice;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mChecker = new DefaultDisplaySettingsChecker();
    }

    @Test
    public void testPreExecutionCheck() throws Exception {
        StatusCheckerResult result = mChecker.preExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.SUCCESS, result.getStatus());
    }

    @Test
    public void testPostExecutionCheck() throws Exception {
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.SUCCESS, result.getStatus());
        verify(mMockDevice).executeShellCommand("settings put system screen_brightness_mode 0");
        verify(mMockDevice).executeShellCommand("settings put secure screensaver_enabled 0");
        verify(mMockDevice).executeShellCommand("cmd statusbar low-light disable");
    }

    @Test
    public void testPostExecutionCheck_fails() throws Exception {
        org.mockito.Mockito.when(
                        mMockDevice.executeShellCommand(
                                "settings put system screen_brightness_mode 0"))
                .thenThrow(new RuntimeException("error"));
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.FAILED, result.getStatus());
        assertEquals("error", result.getErrorMessage());
    }
}
