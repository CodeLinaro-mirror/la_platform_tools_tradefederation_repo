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
package com.android.tradefed.util;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.io.File;

/** Unit tests for {@link CipdUtil}. */
@RunWith(JUnit4.class)
public class CipdUtilTest {

    @Mock IRunUtil mMockRunUtil;
    @Mock CommandResult mMockResult;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);
        when(mMockRunUtil.runTimedCmd(anyLong(), any())).thenReturn(mMockResult);
    }

    @Test
    public void testDefaultRunUtil() {
        IRunUtil runUtil = CipdUtil.defaultRunUtil();
        assertNotNull(runUtil);
        assertTrue(runUtil instanceof RunUtil);
        assertSame(runUtil, CipdUtil.defaultRunUtil());
    }

    @Test
    public void testAddCipdPath() {
        String oldPath = System.getenv("PATH");
        CipdUtil.addCipdPath(mMockRunUtil);

        if (oldPath != null) {
            if (oldPath.contains(CipdUtil.CIPD_PACKAGES_PATH)) {
                verify(mMockRunUtil, never()).setEnvVariable(eq("PATH"), anyString());
            } else {
                String separator = System.getProperty("path.separator");
                verify(mMockRunUtil)
                        .setEnvVariable("PATH", CipdUtil.CIPD_PACKAGES_PATH + separator + oldPath);
            }
        } else {
            verify(mMockRunUtil).setEnvVariable("PATH", CipdUtil.CIPD_PACKAGES_PATH);
        }
    }

    @Test
    public void testPrintVersion_success() {
        when(mMockResult.getStatus()).thenReturn(CommandStatus.SUCCESS);
        when(mMockResult.getStdout()).thenReturn("version 1.0");
        File binary = new File("/path/to/binary");

        CipdUtil.printVersion(mMockRunUtil, binary);

        verify(mMockRunUtil).runTimedCmd(10000, binary.getAbsolutePath(), "version");
    }

    @Test
    public void testPrintVersion_failure() {
        when(mMockResult.getStatus()).thenReturn(CommandStatus.FAILED);
        when(mMockResult.getStdout()).thenReturn("");
        when(mMockResult.getStderr()).thenReturn("error");
        File binary = new File("/path/to/binary");

        CipdUtil.printVersion(mMockRunUtil, binary);

        verify(mMockRunUtil).runTimedCmd(10000, binary.getAbsolutePath(), "version");
    }

    @Test
    public void testPrintVersion_nullBinary() {
        CipdUtil.printVersion(mMockRunUtil, null);
        verify(mMockRunUtil, never()).runTimedCmd(anyLong(), any());
    }
}
