/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.tradefed.util.testmapping;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Unit tests for {@link TestInfo}. */
@RunWith(JUnit4.class)
public class TestInfoTest {

    /** Test for {@link TestInfo#addOption()} implementation. */
    @Test
    public void testAddOption() throws Exception {
        Set<String> keywords = new HashSet<>();
        keywords.add("key1");
        keywords.add("key2");
        TestInfo info = new TestInfo("test1", "folder1", false, keywords);
        info.addOption(new TestOption("option2", "value2"));
        info.addOption(new TestOption("option1", "value1"));
        // Confirm the options are sorted.
        assertEquals("option1", info.getOptions().get(0).getName());
        assertEquals("value1", info.getOptions().get(0).getValue());
        assertEquals("option2", info.getOptions().get(1).getName());
        assertEquals("value2", info.getOptions().get(1).getValue());
        assertEquals(
                "test1\n\t" +
                "Options: option1:value1,option2:value2\n\t" +
                "Keywords: key1,key2\n\t" +
                "Sources: folder1\n\t" +
                "Host: false",
                info.toString());
        assertEquals("test1 - false", info.getNameAndHostOnly());
        assertEquals("test1[option1:value1, option2:value2]", info.getNameOption());
    }

    /** Test that getNameOption and toString reflect device hints when present. */
    @Test
    public void testDeviceHint_getAndSet() {
        TestInfo info = new TestInfo("test1", "folder1", false);
        Map<String, String> hint = new HashMap<>();
        hint.put("form_factor", "phone");
        hint.put("device_type", "virtual");
        info.setDeviceHint(hint);

        assertEquals(hint, info.getDeviceHint());
        assertEquals("virtual", info.getDeviceHint().get("device_type"));
        assertEquals("phone", info.getDeviceHint().get("form_factor"));
        assertTrue(info.getNameOption().contains("{"));
        assertTrue(info.getNameOption().contains("form_factor=phone"));
        assertTrue(info.toString().contains("Device Hint: "));
    }

    /** Test that TestInfo with identical device hints produce matching getNameOption keys. */
    @Test
    public void testMerge_exactSameHints_sameKey() {
        TestInfo info1 = new TestInfo("moduleA", "folder1", false);
        Map<String, String> hint1 = new HashMap<>();
        hint1.put("form_factor", "phone");
        info1.setDeviceHint(hint1);

        TestInfo info2 = new TestInfo("moduleA", "folder2", false);
        Map<String, String> hint2 = new HashMap<>();
        hint2.put("form_factor", "phone");
        info2.setDeviceHint(hint2);

        assertEquals(info1.getNameOption(), info2.getNameOption());

        info1.merge(info2);
        assertEquals(hint1, info1.getDeviceHint());
        assertTrue(info1.getSources().contains("folder1"));
        assertTrue(info1.getSources().contains("folder2"));
    }

    /** Test that TestInfo with different device hints produce distinct getNameOption keys. */
    @Test
    public void testMerge_differentHints_distinctKeys() {
        TestInfo infoPhone = new TestInfo("moduleA", "folder1", false);
        Map<String, String> hintPhone = new HashMap<>();
        hintPhone.put("form_factor", "phone");
        infoPhone.setDeviceHint(hintPhone);

        TestInfo infoDesktop = new TestInfo("moduleA", "folder2", false);
        Map<String, String> hintDesktop = new HashMap<>();
        hintDesktop.put("form_factor", "desktop");
        infoDesktop.setDeviceHint(hintDesktop);

        assertNotEquals(infoPhone.getNameOption(), infoDesktop.getNameOption());
    }

    /** Test that merging complementary hints preserves all specified dimensions. */
    @Test
    public void testMerge_complementaryHints_merges() {
        TestInfo info1 = new TestInfo("moduleA", "folder1", false);
        Map<String, String> hint1 = new HashMap<>();
        hint1.put("form_factor", "phone");
        info1.setDeviceHint(hint1);

        TestInfo info2 = new TestInfo("moduleA", "folder2", false);
        Map<String, String> hint2 = new HashMap<>();
        hint2.put("device_type", "physical");
        info2.setDeviceHint(hint2);

        info1.merge(info2);
        assertNotNull(info1.getDeviceHint());
        assertEquals("phone", info1.getDeviceHint().get("form_factor"));
        assertEquals("physical", info1.getDeviceHint().get("device_type"));
    }
}
