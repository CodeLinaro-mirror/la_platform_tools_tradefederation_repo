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
import static org.mockito.Mockito.when;

import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.suite.checker.StatusCheckerResult.CheckStatus;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/** Unit tests for {@link UserSetupCompleteChecker} */
@RunWith(JUnit4.class)
public class UserSetupCompleteCheckerTest {

    private UserSetupCompleteChecker mChecker;
    @Mock private ITestDevice mMockDevice;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mChecker = new UserSetupCompleteChecker();
    }

    @Test
    public void testPreExecutionCheck() throws Exception {
        StatusCheckerResult result = mChecker.preExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.SUCCESS, result.getStatus());
        verify(mMockDevice).executeShellCommand("settings put secure user_setup_complete 1");
    }

    @Test
    public void testPreExecutionCheck_fails() throws Exception {
        when(mMockDevice.executeShellCommand("settings put secure user_setup_complete 1"))
                .thenThrow(new RuntimeException("error"));
        StatusCheckerResult result = mChecker.preExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.FAILED, result.getStatus());
        assertEquals("error", result.getErrorMessage());
    }

    @Test
    public void testPostExecutionCheck_changed() throws Exception {
        when(mMockDevice.executeShellCommand("settings get secure user_setup_complete"))
                .thenReturn("0\n");
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.FAILED, result.getStatus());
        assertEquals("user_setup_complete was changed to: 0", result.getErrorMessage());
        verify(mMockDevice).executeShellCommand("settings get secure user_setup_complete");
    }

    @Test
    public void testPostExecutionCheck_unchanged() throws Exception {
        when(mMockDevice.executeShellCommand("settings get secure user_setup_complete"))
                .thenReturn("1\n");
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.SUCCESS, result.getStatus());
        verify(mMockDevice).executeShellCommand("settings get secure user_setup_complete");
    }

    @Test
    public void testPostExecutionCheck_fails() throws Exception {
        when(mMockDevice.executeShellCommand("settings get secure user_setup_complete"))
                .thenThrow(new RuntimeException("error"));
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.FAILED, result.getStatus());
        assertEquals("error", result.getErrorMessage());
    }
}
