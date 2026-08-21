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
package com.android.tradefed.testtype.suite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Unit tests for {@link SubPlan}.
 *
 * <p>Originally adapted from {@code com.android.compatibility.common.tradefed.testtype.SubPlanTest}
 * in {@code platform/test/suite_harness}.
 *
 * <p>Changes from original:
 *
 * <ul>
 *   <li>Moved to package {@code com.android.tradefed.testtype.suite}.
 *   <li>Updated to JUnit 4 runner and assertions.
 *   <li>Uses UTF-8 string encoding for stream conversions.
 * </ul>
 */
@RunWith(JUnit4.class)
public class SubPlanTest {

    private SubPlan mSubPlan;

    @Before
    public void setUp() {
        mSubPlan = new SubPlan();
    }

    @Test
    public void testParseSubPlan_basicEntries() throws Exception {
        String xml =
                String.join(
                        "\n",
                        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
                        "<SubPlan version=\"2.0\">",
                        "  <Entry include=\"module1\" />",
                        "  <Entry include=\"module2 class#test\" />",
                        "  <Entry exclude=\"module3\" />",
                        "  <Entry exclude=\"arm64-v8a module4 class#testExclude\" />",
                        "</SubPlan>");

        InputStream is = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
        mSubPlan.parse(is);

        Set<String> includes = mSubPlan.getIncludeFilters();
        Set<String> excludes = mSubPlan.getExcludeFilters();

        assertEquals(2, includes.size());
        assertTrue(includes.contains("module1"));
        assertTrue(includes.contains("module2 class#test"));

        assertEquals(2, excludes.size());
        assertTrue(excludes.contains("module3"));
        assertTrue(excludes.contains("arm64-v8a module4 class#testExclude"));
    }

    @Test
    public void testParseSubPlan_legacyAttributes() throws Exception {
        String xml =
                String.join(
                        "\n",
                        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
                        "<SubPlan version=\"2.0\">",
                        "  <Entry name=\"CtsCameraTestCases\""
                                + " include=\"android.camera.cts.CameraTest#testPreview\""
                                + " abi=\"arm64-v8a\" />",
                        "  <Entry name=\"CtsDeqpTestCases\" include=\"dEQP-GLES3.info\" />",
                        "</SubPlan>");

        InputStream is = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
        mSubPlan.parse(is);

        Set<String> includes = mSubPlan.getIncludeFilters();
        assertEquals(2, includes.size());
        assertTrue(
                includes.contains(
                        "arm64-v8a CtsCameraTestCases"
                                + " android.camera.cts.CameraTest#testPreview"));
        assertTrue(includes.contains("CtsDeqpTestCases dEQP-GLES3.info"));
    }

    @Test
    public void testSerializeAndParseSubPlan() throws Exception {
        mSubPlan.addIncludeFilter("module1");
        mSubPlan.addIncludeFilter("module2 class#test");
        mSubPlan.addExcludeFilter("module3");

        ByteArrayOutputStream os = new ByteArrayOutputStream();
        mSubPlan.serialize(os);

        String serializedXml = new String(os.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(serializedXml.contains("<Entry include=\"module1\""));
        assertTrue(serializedXml.contains("<Entry include=\"module2 class#test\""));
        assertTrue(serializedXml.contains("<Entry exclude=\"module3\""));

        SubPlan parsedPlan = new SubPlan();
        parsedPlan.parse(new ByteArrayInputStream(os.toByteArray()));

        assertEquals(mSubPlan.getIncludeFilters(), parsedPlan.getIncludeFilters());
        assertEquals(mSubPlan.getExcludeFilters(), parsedPlan.getExcludeFilters());
    }
}
