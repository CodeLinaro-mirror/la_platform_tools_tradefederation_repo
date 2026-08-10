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

/** Unit tests for {@link BatteryAndDozeStateResetChecker} */
@RunWith(JUnit4.class)
public class BatteryAndDozeStateResetCheckerTest {

    private BatteryAndDozeStateResetChecker mChecker;
    @Mock private ITestDevice mMockDevice;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mChecker = new BatteryAndDozeStateResetChecker();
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
        verify(mMockDevice).executeShellCommand("cmd battery reset");
        verify(mMockDevice).executeShellCommand("dumpsys deviceidle unforce");
    }

    @Test
    public void testPostExecutionCheck_fails() throws Exception {
        when(mMockDevice.executeShellCommand("cmd battery reset"))
                .thenThrow(new RuntimeException("error"));
        StatusCheckerResult result = mChecker.postExecutionCheck(mMockDevice);
        assertEquals(CheckStatus.FAILED, result.getStatus());
        assertEquals("error", result.getErrorMessage());
    }
}
