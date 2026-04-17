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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.ITestInvocationListener;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.util.Arrays;
import java.util.List;

/** Unit tests for {@link PythonTestBase}. */
@RunWith(JUnit4.class)
public final class PythonTestBaseTest {

    private PythonTestBase mTestBase;

    @Before
    public void setUp() {
        mTestBase =
                new PythonTestBase() {
                    @Override
                    public void run(TestInformation testInfo, ITestInvocationListener listener)
                            throws DeviceNotAvailableException {
                        // Empty implementation for testing base class logic
                    }
                };
    }

    @Test
    public void testGetIncludeFilterArguments_empty() {
        assertTrue(mTestBase.getIncludeFilterArguments().isEmpty());
    }

    @Test
    public void testGetIncludeFilterArguments_classNameOnly() {
        mTestBase.addIncludeFilter("MyClass");
        mTestBase.addIncludeFilter("pkg.module.AnotherClass");

        List<String> expected = Arrays.asList("-k", "MyClass", "-k", "pkg.module.AnotherClass");
        assertEquals(expected, mTestBase.getIncludeFilterArguments());
    }

    @Test
    public void testGetIncludeFilterArguments_withMethodName() {
        mTestBase.addIncludeFilter("MyClass#testMethod");
        mTestBase.addIncludeFilter("pkg.AnotherClass#test_logic");

        List<String> expected = Arrays.asList("-k", "testMethod", "-k", "test_logic");
        assertEquals(expected, mTestBase.getIncludeFilterArguments());
    }

    @Test
    public void testGetIncludeFilterArguments_mixed() {
        mTestBase.addIncludeFilter("ClassOnly");
        mTestBase.addIncludeFilter("Class#method");

        List<String> expected = Arrays.asList("-k", "ClassOnly", "-k", "method");
        assertEquals(expected, mTestBase.getIncludeFilterArguments());
    }
}
