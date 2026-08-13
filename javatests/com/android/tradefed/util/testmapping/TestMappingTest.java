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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.error.HarnessRuntimeException;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.Pair;
import com.android.tradefed.util.ZipUtil;

import com.google.common.collect.Sets;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Unit tests for {@link TestMapping}. */
@RunWith(JUnit4.class)
public class TestMappingTest {

    private static final String TEST_DATA_DIR = "testdata";
    private static final String TEST_MAPPING = "TEST_MAPPING";
    private static final String TEST_MAPPINGS_ZIP = "test_mappings.zip";
    private static final Set<String> NO_MATCHED_PATTERNS = new HashSet<>();
    private static final boolean IGNORE_IMPORTS = true;
    private TestMapping mTestMapping;

    @Before
    public void setUp() throws Exception {
        mTestMapping = new TestMapping();
    }

    /** Test for {@link TestMapping#getTests()} implementation. */
    @Test
    public void testparseTestMapping() throws Exception {
        File tempDir = null;
        File testMappingFile = null;

        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            File testMappingRootDir = FileUtil.createTempDir("subdir", tempDir);
            String rootDirName = testMappingRootDir.getName();
            testMappingFile =
                    FileUtil.saveResourceFile(resourceStream, testMappingRootDir, TEST_MAPPING);
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            true,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(1, tests.size());
            Set<String> names = new HashSet<String>();
            for (TestInfo test : tests) {
                names.add(test.getName());
            }
            assertTrue(names.contains("test1"));

            tests =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(1, tests.size());
            names = new HashSet<String>();
            for (TestInfo test : tests) {
                names.add(test.getName());
            }
            assertTrue(names.contains("suite/stub1"));

            tests =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    NO_MATCHED_PATTERNS,
                                    "postsubmit"),
                            "postsubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(2, tests.size());
            TestOption testOption =
                    new TestOption(
                            "instrumentation-arg",
                            "annotation=android.platform.test.annotations.Presubmit");
            names = new HashSet<String>();
            Set<TestOption> testOptions = new HashSet<TestOption>();
            for (TestInfo test : tests) {
                names.add(test.getName());
                testOptions.addAll(test.getOptions());
            }
            assertTrue(names.contains("test2"));
            assertTrue(names.contains("instrument"));
            assertTrue(testOptions.contains(testOption));

            tests =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    NO_MATCHED_PATTERNS,
                                    "othertype"),
                            "othertype",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(1, tests.size());
            names = new HashSet<String>();
            testOptions = new HashSet<TestOption>();
            Set<String> sources = new HashSet<String>();
            for (TestInfo test : tests) {
                names.add(test.getName());
                testOptions.addAll(test.getOptions());
                sources.addAll(test.getSources());
            }
            assertTrue(names.contains("test3"));
            assertEquals(1, testOptions.size());
            assertTrue(sources.contains(rootDirName));
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /** Test for {@link TestMapping#getTests()} throw exception for malformatted json file. */
    @Test(expected = RuntimeException.class)
    public void testparseTestMapping_BadJson() throws Exception {
        File tempDir = null;

        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File testMappingFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPING).toFile();
            FileUtil.writeToFile("bad format json file", testMappingFile);
            mTestMapping.getTests(
                    mTestMapping.getTestCollection(
                            testMappingFile.toPath(),
                            Paths.get(tempDir.getAbsolutePath()),
                            NO_MATCHED_PATTERNS,
                            "presubmit"),
                    "presubmit",
                    false,
                    null,
                    new HashSet<>(),
                    false);
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /** Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip. */
    @Test
    public void testGetTests() throws Exception {
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            List<File> filesToZip = Arrays.asList(srcDir);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            // Ensure the static variable doesn't have any relative path configured.
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo, "presubmit", false, null, new HashSet<String>(), false);
            assertEquals(2, tests.size());

            tests =
                    mTestMapping.getTests(
                            mockBuildInfo, "presubmit", true, null, new HashSet<String>(), false);
            assertEquals(2, tests.size());
            Set<String> names = new HashSet<String>();
            for (TestInfo test : tests) {
                names.add(test.getName());
                if (test.getName().equals("test1")) {
                    assertTrue(test.getHostOnly());
                } else {
                    assertFalse(test.getHostOnly());
                }
            }
            assertTrue(!names.contains("suite/stub1"));
            assertTrue(names.contains("test1"));
            verify(mockBuildInfo, times(2)).getFile(TEST_MAPPINGS_ZIP);
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords() throws Exception {
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            List<File> filesToZip = Arrays.asList(srcDir);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("key_1"),
                            new HashSet<>(),
                            false);
            assertEquals(1, tests.size());
            assertEquals("suite/stub2", tests.iterator().next().getName());
            verify(mockBuildInfo, times(1)).getFile(TEST_MAPPINGS_ZIP);
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    private Pair<File, IBuildInfo> setUpTestMappingsExactMatch() throws IOException {
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        File tempDir = FileUtil.createTempDir("test_mapping");

        File srcDir = FileUtil.createTempDir("src", tempDir);
        String srcFile =
                File.separator + TEST_DATA_DIR + File.separator + "test_mapping_exact_match";
        InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
        FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
        File subDir = FileUtil.createTempDir("sub_dir", srcDir);
        srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
        resourceStream = this.getClass().getResourceAsStream(srcFile);
        FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
        List<File> filesToZip = List.of(srcDir);

        File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
        ZipUtil.createZip(filesToZip, zipFile);
        when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

        return new Pair<>(tempDir, mockBuildInfo);
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_singleKeyword_noIgnoreKeywords()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[device], ignoreKeywords=[] -> [device]
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("device"),
                            new HashSet<>(),
                            true);
            assertEquals(1, tests.size());
            assertEquals("suite/device", tests.iterator().next().getName());

            // keywords=[desktop], ignoreKeywords=[] -> [desktop]
            tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("desktop"),
                            new HashSet<>(),
                            true);
            assertEquals(1, tests.size());
            assertEquals("suite/desktop", tests.iterator().next().getName());

        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_twoKeywords_noIgnoreKeywords()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[device, desktop], ignoreKeywords=[] -> [device, desktop]
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("device", "desktop"),
                            new HashSet<>(),
                            true);
            assertEquals(1, tests.size());
            assertEquals("suite/device_desktop", tests.iterator().next().getName());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_oneKeyword_oneIgnoreKeyword()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[device], ignoreKeywords=[desktop] -> [device], [device, desktop]
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("device"),
                            Sets.newHashSet("desktop"),
                            true);
            Iterator<String> testsIterator =
                    tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(2, tests.size());
            assertEquals("suite/device", testsIterator.next());
            assertEquals("suite/device_desktop", testsIterator.next());

            // keywords=[desktop], ignoreKeywords=[device] -> [desktop], [device, desktop]
            tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet("desktop"),
                            Sets.newHashSet("device"),
                            true);
            testsIterator = tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(2, tests.size());
            assertEquals("suite/desktop", testsIterator.next());
            assertEquals("suite/device_desktop", testsIterator.next());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_noKeyword_notIgnoreKeywords()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[], ignoreKeywords=[] -> []
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet(),
                            new HashSet<>(),
                            true);
            Iterator<String> testsIterator =
                    tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(2, tests.size());
            assertEquals("suite/aosp_cf", testsIterator.next());
            assertEquals("suite/stub1", testsIterator.next());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_noKeyword_oneIgnoreKeyword()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[], ignoreKeywords=[device] -> [device], []
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet(),
                            Sets.newHashSet("device"),
                            true);
            Iterator<String> testsIterator =
                    tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(3, tests.size());
            assertEquals("suite/aosp_cf", testsIterator.next());
            assertEquals("suite/device", testsIterator.next());
            assertEquals("suite/stub1", testsIterator.next());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_noKeyword_twoIgnoreKeywords()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=[], ignoreKeywords=[device, desktop] -> [device], [desktop], [device,
            // desktop], []
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            Sets.newHashSet(),
                            Sets.newHashSet("device", "desktop"),
                            true);
            Iterator<String> testsIterator =
                    tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(5, tests.size());
            assertEquals("suite/aosp_cf", testsIterator.next());
            assertEquals("suite/desktop", testsIterator.next());
            assertEquals("suite/device", testsIterator.next());
            assertEquals("suite/device_desktop", testsIterator.next());
            assertEquals("suite/stub1", testsIterator.next());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_matchKeywords_exactMatch_nullKeyword_twoIgnoreKeywords()
            throws Exception {
        Pair<File, IBuildInfo> setup = setUpTestMappingsExactMatch();
        File tempDir = setup.first;
        IBuildInfo mockBuildInfo = setup.second;
        try {
            // keywords=null, ignoreKeywords=[device, desktop] -> [device], [desktop], [device,
            // desktop], []
            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            null,
                            Sets.newHashSet("device", "desktop"),
                            true);
            Iterator<String> testsIterator =
                    tests.stream().map(TestInfo::getName).sorted().iterator();
            assertEquals(5, tests.size());
            assertEquals("suite/aosp_cf", testsIterator.next());
            assertEquals("suite/desktop", testsIterator.next());
            assertEquals("suite/device", testsIterator.next());
            assertEquals("suite/device_desktop", testsIterator.next());
            assertEquals("suite/stub1", testsIterator.next());

        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from test_mappings.zip for matching
     * keywords.
     */
    @Test
    public void testGetTests_withIgnoreKeywords() throws Exception {
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            List<File> filesToZip = Arrays.asList(srcDir);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            new HashSet<String>(),
                            Sets.newHashSet("key_1"),
                            false);
            assertEquals(3, tests.size());
            verify(mockBuildInfo, times(1)).getFile(TEST_MAPPINGS_ZIP);
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getAllTestMappingPaths(Path)} to get TEST_MAPPING files from
     * child directory.
     */
    @Test
    public void testGetAllTestMappingPaths_FromChildDirectory() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            Path testMappingsRootPath = Paths.get(tempDir.getAbsolutePath());
            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            List<String> testMappingRelativePaths = new ArrayList<>();
            Path relPath = testMappingsRootPath.relativize(Paths.get(subDir.getAbsolutePath()));
            testMappingRelativePaths.add(relPath.toString());
            TestMapping testMapping = new TestMapping(testMappingRelativePaths, true);
            Set<Path> paths = testMapping.getAllTestMappingPaths(testMappingsRootPath);
            assertEquals(2, paths.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getAllTestMappingPaths(Path)} to get TEST_MAPPING files from
     * parent directory.
     */
    @Test
    public void testGetAllTestMappingPaths_FromParentDirectory() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            Path testMappingsRootPath = Paths.get(tempDir.getAbsolutePath());
            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            List<String> testMappingRelativePaths = new ArrayList<>();
            Path relPath = testMappingsRootPath.relativize(Paths.get(srcDir.getAbsolutePath()));
            testMappingRelativePaths.add(relPath.toString());
            TestMapping testMapping = new TestMapping(testMappingRelativePaths, true);
            Set<Path> paths = testMapping.getAllTestMappingPaths(testMappingsRootPath);
            assertEquals(1, paths.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getAllTestMappingPaths(Path)} to fail when no TEST_MAPPING files
     * found.
     */
    @Test(expected = RuntimeException.class)
    public void testGetAllTestMappingPaths_NoFilesFound() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            Path testMappingsRootPath = Paths.get(tempDir.getAbsolutePath());
            File srcDir = FileUtil.createTempDir("src", tempDir);

            List<String> testMappingRelativePaths = new ArrayList<>();
            Path relPath = testMappingsRootPath.relativize(Paths.get(srcDir.getAbsolutePath()));
            testMappingRelativePaths.add(relPath.toString());
            TestMapping testMapping = new TestMapping(testMappingRelativePaths, true);
            // No TEST_MAPPING files should be found according to the srcDir, getAllTestMappingPaths
            // method shall raise RuntimeException.
            testMapping.getAllTestMappingPaths(testMappingsRootPath);
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects to fail when module names
     * are different.
     */
    @Test(expected = RuntimeException.class)
    public void testMergeFailByName() throws Exception {
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test2", "folder1", false);
        test1.merge(test2);
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects to fail when device
     * requirements are different.
     */
    @Test(expected = RuntimeException.class)
    public void testMergeFailByHostOnly() throws Exception {
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test2", "folder1", true);
        test1.merge(test2);
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects, one of which has no
     * option.
     */
    @Test
    public void testMergeSuccess() throws Exception {
        // Check that the test without any option should be the merge result.
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test1", "folder1", false);
        test2.addOption(new TestOption("include-filter", "value"));
        test1.merge(test2);
        assertTrue(test1.getOptions().isEmpty());
        assertFalse(test1.getHostOnly());

        test1 = new TestInfo("test1", "folder1", false);
        test2 = new TestInfo("test1", "folder1", false);
        test1.addOption(new TestOption("include-filter", "value"));
        test1.merge(test2);
        assertTrue(test1.getOptions().isEmpty());
        assertFalse(test1.getHostOnly());

        test1 = new TestInfo("test1", "folder1", true);
        test2 = new TestInfo("test1", "folder1", true);
        test1.addOption(new TestOption("include-filter", "value"));
        test1.merge(test2);
        assertTrue(test1.getOptions().isEmpty());
        assertTrue(test1.getHostOnly());
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects, each has a different
     * include-filter.
     */
    @Test
    public void testMergeSuccess_2Filters() throws Exception {
        // Check that the test without any option should be the merge result.
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test1", "folder2", false);
        TestOption option1 = new TestOption("include-filter", "value1");
        test1.addOption(option1);
        TestOption option2 = new TestOption("include-filter", "value2");
        test2.addOption(option2);
        test1.merge(test2);
        assertEquals(2, test1.getOptions().size());
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option1));
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option2));
        assertEquals(2, test1.getSources().size());
        assertTrue(test1.getSources().contains("folder1"));
        assertTrue(test1.getSources().contains("folder2"));
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects, each has mixed
     * include-filter and exclude-filter.
     */
    @Test
    public void testMergeSuccess_multiFilters() throws Exception {
        // Check that the test without any option should be the merge result.
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test1", "folder2", false);
        TestOption inclusiveOption1 = new TestOption("include-filter", "value1");
        test1.addOption(inclusiveOption1);
        TestOption exclusiveOption1 = new TestOption("exclude-filter", "exclude-value1");
        test1.addOption(exclusiveOption1);
        TestOption exclusiveOption2 = new TestOption("exclude-filter", "exclude-value2");
        test1.addOption(exclusiveOption2);
        TestOption otherOption1 = new TestOption("somefilter", "");
        test1.addOption(otherOption1);

        TestOption inclusiveOption2 = new TestOption("include-filter", "value2");
        test2.addOption(inclusiveOption2);
        // Same exclusive option as in test1.
        test2.addOption(exclusiveOption1);
        TestOption exclusiveOption3 = new TestOption("exclude-filter", "exclude-value1");
        test2.addOption(exclusiveOption3);
        TestOption otherOption2 = new TestOption("somefilter2", "value2");
        test2.addOption(otherOption2);

        test1.merge(test2);
        assertEquals(5, test1.getOptions().size());
        Set<TestOption> mergedOptions = new HashSet<TestOption>(test1.getOptions());
        // Options from test1.
        assertTrue(mergedOptions.contains(inclusiveOption1));
        assertTrue(mergedOptions.contains(otherOption1));
        // Shared exclusive option between test1 and test2.
        assertTrue(mergedOptions.contains(exclusiveOption1));
        // Options from test2.
        assertTrue(mergedOptions.contains(inclusiveOption2));
        assertTrue(mergedOptions.contains(otherOption2));
        // Both folders are in sources
        assertEquals(2, test1.getSources().size());
        assertTrue(test1.getSources().contains("folder1"));
        assertTrue(test1.getSources().contains("folder2"));
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects, each has a different
     * include-filter and include-annotation option.
     */
    @Test
    public void testMergeSuccess_MultiFilters_dropIncludeAnnotation() throws Exception {
        // Check that the test without all options except include-annotation option should be the
        // merge result.
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test1", "folder1", false);
        TestOption option1 = new TestOption("include-filter", "value1");
        test1.addOption(option1);
        TestOption optionIncludeAnnotation =
                new TestOption("include-annotation", "androidx.test.filters.FlakyTest");
        test1.addOption(optionIncludeAnnotation);
        TestOption option2 = new TestOption("include-filter", "value2");
        test2.addOption(option2);
        test1.merge(test2);
        assertEquals(2, test1.getOptions().size());
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option1));
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option2));
    }

    /**
     * Test for {@link TestInfo#merge()} for merging two TestInfo objects, each has a different
     * include-filter and exclude-annotation option.
     */
    @Test
    public void testMergeSuccess_MultiFilters_keepExcludeAnnotation() throws Exception {
        // Check that the test without all options including exclude-annotation option should be the
        // merge result.
        TestInfo test1 = new TestInfo("test1", "folder1", false);
        TestInfo test2 = new TestInfo("test1", "folder1", false);
        TestOption option1 = new TestOption("include-filter", "value1");
        test1.addOption(option1);
        TestOption optionExcludeAnnotation1 =
                new TestOption("exclude-annotation", "androidx.test.filters.FlakyTest");
        test1.addOption(optionExcludeAnnotation1);
        TestOption optionExcludeAnnotation2 =
                new TestOption("exclude-annotation", "another-annotation");
        test1.addOption(optionExcludeAnnotation2);
        TestOption option2 = new TestOption("include-filter", "value2");
        test2.addOption(option2);
        TestOption optionExcludeAnnotation3 =
                new TestOption("exclude-annotation", "androidx.test.filters.FlakyTest");
        test1.addOption(optionExcludeAnnotation3);
        test1.merge(test2);
        assertEquals(4, test1.getOptions().size());
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option1));
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(optionExcludeAnnotation1));
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(optionExcludeAnnotation2));
        assertTrue(new HashSet<TestOption>(test1.getOptions()).contains(option2));
    }

    /**
     * Test for {@link TestMapping#getAllTests()} for loading tests from test_mappings directory.
     */
    @Test
    public void testGetAllTests() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            Map<String, Set<TestInfo>> allTests = mTestMapping.getAllTests(tempDir);
            Set<TestInfo> tests = allTests.get("presubmit");
            assertEquals(6, tests.size());

            tests = allTests.get("postsubmit");
            assertEquals(4, tests.size());

            tests = allTests.get("othertype");
            assertEquals(1, tests.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /** Test for {@link TestMapping#extractTestMappingsZip()} for extracting test mappings zip. */
    @Test
    public void testExtractTestMappingsZip() throws Exception {
        File tempDir = null;
        File extractedFile = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            List<File> filesToZip = Arrays.asList(srcDir);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            extractedFile = TestMapping.extractTestMappingsZip(zipFile);
            Map<String, Set<TestInfo>> allTests = mTestMapping.getAllTests(tempDir);
            Set<TestInfo> tests = allTests.get("presubmit");
            assertEquals(6, tests.size());

            tests = allTests.get("postsubmit");
            assertEquals(4, tests.size());

            tests = allTests.get("othertype");
            assertEquals(1, tests.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
            FileUtil.recursiveDelete(extractedFile);
        }
    }

    /** Test for {@link TestMapping#getDisabledTests()} for getting disabled tests. */
    @Test
    public void testGetDisabledTests() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");

            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            File subDir = FileUtil.createTempDir("sub_dir", srcDir);
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);
            Path tempDirPath = Paths.get(tempDir.getAbsolutePath());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /** Test for {@link TestMapping#removeComments()} for removing comments in TEST_MAPPING file. */
    @Test
    public void testRemoveComments() throws Exception {
        String jsonString = getJsonStringByName("test_mapping_with_comments1");
        String goldenString = getJsonStringByName("test_mapping_golden1");
        assertEquals(mTestMapping.removeComments(jsonString), goldenString);
    }

    /** Test for {@link TestMapping#removeComments()} for removing comments in TEST_MAPPING file. */
    @Test
    public void testRemoveComments2() throws Exception {
        String jsonString = getJsonStringByName("test_mapping_with_comments2");
        String goldenString = getJsonStringByName("test_mapping_golden2");
        assertEquals(mTestMapping.removeComments(jsonString), goldenString);
    }

    /**
     * Test for {@link TestMapping#listTestMappingFiles()} for list TEST_MAPPING files, include
     * import TEST_MAPPING files.
     */
    @Test
    public void testIncludeImports() throws Exception {
        // Test directory structure:
        // ├── disabled-presubmit-tests
        // ├── path1
        // │   └── TEST_MAPPING
        // ├── path2
        // │   ├── path3
        // │   │  └── TEST_MAPPING
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File path1 = new File(tempDir.getAbsolutePath() + "/path1");
            path1.mkdir();
            String srcFile =
                    File.separator + TEST_DATA_DIR + File.separator + "test_mapping_with_import_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path1, TEST_MAPPING);

            File path2 = new File(tempDir.getAbsolutePath() + "/path2");
            path2.mkdir();
            srcFile =
                    File.separator + TEST_DATA_DIR + File.separator + "test_mapping_with_import_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path2, TEST_MAPPING);

            File path3 = new File(path2.getAbsolutePath() + "/path3");
            path3.mkdir();
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path3, TEST_MAPPING);

            List<File> filesToZip = Arrays.asList(path1, path2);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            Set<String> names = new HashSet<String>();
            TestMapping testMapping = new TestMapping(new ArrayList<>(), false);
            Set<TestInfo> testInfos =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    path3.toPath().resolve(TEST_MAPPING),
                                    tempDir.toPath(),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            true,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(3, testInfos.size());
            for (TestInfo test : testInfos) {
                names.add(test.getName());
                if (test.getName().equals("test1")) {
                    assertEquals(2, test.getImportPaths().size());
                    assertTrue(test.getImportPaths().contains("path1"));
                    assertTrue(test.getImportPaths().contains("path2"));
                }
            }
            assertTrue(names.contains("import-test1"));
            assertTrue(names.contains("import-test2"));
            assertTrue(names.contains("test1"));

            testInfos =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    path3.toPath().resolve(TEST_MAPPING),
                                    tempDir.toPath(),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            names.clear();
            for (TestInfo test : testInfos) {
                names.add(test.getName());
            }
            assertTrue(names.contains("suite/stub1"));
            assertTrue(names.contains("import-test3"));
            assertEquals(2, testInfos.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#listTestMappingFiles()} for list TEST_MAPPING files, ignore
     * import TEST_MAPPING files.
     */
    @Test
    public void testExcludeImports() throws Exception {
        // Test directory structure:
        // ├── disabled-presubmit-tests
        // ├── path1
        // │   └── TEST_MAPPING
        // ├── path2
        // │   ├── path3
        // │   │  └── TEST_MAPPING
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File path1 = new File(tempDir.getAbsolutePath() + "/path1");
            path1.mkdir();
            String srcFile =
                    File.separator + TEST_DATA_DIR + File.separator + "test_mapping_with_import_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path1, TEST_MAPPING);

            File path2 = new File(tempDir.getAbsolutePath() + "/path2");
            path2.mkdir();
            srcFile =
                    File.separator + TEST_DATA_DIR + File.separator + "test_mapping_with_import_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path2, TEST_MAPPING);

            File path3 = new File(path2.getAbsolutePath() + "/path3");
            path3.mkdir();
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, path3, TEST_MAPPING);

            List<File> filesToZip = Arrays.asList(path1, path2);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            Set<String> names = new HashSet<String>();
            Set<TestInfo> testInfos =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    path3.toPath().resolve(TEST_MAPPING),
                                    tempDir.toPath(),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            true,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(1, testInfos.size());
            for (TestInfo test : testInfos) {
                names.add(test.getName());
            }

            assertFalse(names.contains("import-test1"));
            assertFalse(names.contains("import-test2"));
            assertTrue(names.contains("test1"));
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTestCollection()} to support group-level imports.
     */
    @Test
    public void testGroupLevelImports() throws Exception {
        // Test directory structure:
        // ├── path1
        // │   └── TEST_MAPPING (contains local-test1, imports path2 for presubmit, path3 for postsubmit)
        // ├── path2
        // │   └── TEST_MAPPING (contains imported-presubmit-test)
        // ├── path3
        // │   └── TEST_MAPPING (contains imported-postsubmit-test)
        // └── test_mappings.zip
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File path1 = new File(tempDir.getAbsolutePath() + "/path1");
            path1.mkdir();
            File testMapping1Object = new File(path1, TEST_MAPPING);
            String jsonContent1 = "{\n"
                    + "  \"presubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"local-test1\",\n"
                    + "      \"host\": true\n"
                    + "    },\n"
                    + "    {\n"
                    + "      \"imports\": [\n"
                    + "        {\n"
                    + "          \"path\": \"path2\"\n"
                    + "        }\n"
                    + "      ]\n"
                    + "    }\n"
                    + "  ],\n"
                    + "  \"postsubmit\": [\n"
                    + "    {\n"
                    + "      \"imports\": [\n"
                    + "        {\n"
                    + "          \"path\": \"path3\"\n"
                    + "        }\n"
                    + "      ]\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";
            FileUtil.writeToFile(jsonContent1, testMapping1Object);

            File path2 = new File(tempDir.getAbsolutePath() + "/path2");
            path2.mkdir();
            File testMapping2Object = new File(path2, TEST_MAPPING);
            String jsonContent2 = "{\n"
                    + "  \"presubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"imported-presubmit-test\",\n"
                    + "      \"host\": true\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";
            FileUtil.writeToFile(jsonContent2, testMapping2Object);

            File path3 = new File(tempDir.getAbsolutePath() + "/path3");
            path3.mkdir();
            File testMapping3Object = new File(path3, TEST_MAPPING);
            String jsonContent3 = "{\n"
                    + "  \"postsubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"imported-postsubmit-test\",\n"
                    + "      \"host\": true\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";
            FileUtil.writeToFile(jsonContent3, testMapping3Object);

            List<File> filesToZip = Arrays.asList(path1, path2, path3);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            TestMapping testMapping = new TestMapping(new ArrayList<>(), false);

            // 1. Verify presubmit group (should get local-test1 and imported-presubmit-test)
            Set<TestInfo> testInfos =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    testMapping1Object.toPath(),
                                    tempDir.toPath(),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            true,
                            null,
                            new HashSet<>(),
                            false);

            assertEquals(2, testInfos.size());
            Set<String> names = new HashSet<>();
            for (TestInfo test : testInfos) {
                names.add(test.getName());
            }
            assertTrue(names.contains("local-test1"));
            assertTrue(names.contains("imported-presubmit-test"));

            // 2. Verify postsubmit group (should get imported-postsubmit-test)
            testInfos =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    testMapping1Object.toPath(),
                                    tempDir.toPath(),
                                    NO_MATCHED_PATTERNS,
                                    "postsubmit"),
                            "postsubmit",
                            true,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(1, testInfos.size());
            assertEquals("imported-postsubmit-test", testInfos.iterator().next().getName());

        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTestMappingSources()} for collecting paths of TEST_MAPPING
     * files
     */
    @Test
    public void testGetTestMappingSources() throws Exception {
        // Test directory structure:
        // ├── disabled-presubmit-tests
        // ├── src1
        // |   ├── sub_dir1
        // |   |  └── TEST_MAPPING
        // │   └── TEST_MAPPING
        // ├── src2
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);

            File subDir = FileUtil.createNamedTempDir(srcDir, "sub_dir1");
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            subDir = FileUtil.createNamedTempDir(tempDir, "src2");
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            List<File> filesToZip = Arrays.asList(srcDir, subDir);

            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            Set<String> sources = mTestMapping.getTestMappingSources(zipFile);
            assertEquals(3, sources.size());
            assertTrue(sources.contains("src1/TEST_MAPPING"));
            assertTrue(sources.contains("src1/sub_dir1/TEST_MAPPING"));
            assertTrue(sources.contains("src2/TEST_MAPPING"));
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTestMappingSources()} for collecting paths of TEST_MAPPING
     * files from a zip file and a directory.
     */
    @Test
    public void testGetTestMappingSources_Dir() throws Exception {
        // Test directory structure:
        // ├── disabled-presubmit-tests
        // ├── src1
        // |   ├── sub_dir1
        // |   |  └── TEST_MAPPING
        // │   └── TEST_MAPPING
        // ├── src2
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);

            File subDir = FileUtil.createNamedTempDir(srcDir, "sub_dir1");
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_2";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            subDir = FileUtil.createNamedTempDir(tempDir, "src2");
            srcFile = File.separator + TEST_DATA_DIR + File.separator + "test_mapping_1";
            resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, subDir, TEST_MAPPING);

            Set<String> sources = mTestMapping.getTestMappingSources(tempDir);
            assertEquals(3, sources.size());
            assertTrue(sources.contains("src1/TEST_MAPPING"));
            assertTrue(sources.contains("src1/sub_dir1/TEST_MAPPING"));
            assertTrue(sources.contains("src2/TEST_MAPPING"));
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#mergeTestMappingZips()} for merging a missed test_mappings.zip.
     */
    @Test
    public void testMergeMissedTestMappingZips() throws Exception {
        // Test directory1 structure:
        // ├── disabled-presubmit-tests
        // ├── src1
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        File baseDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            baseDir = FileUtil.createTempDir("base_directory");
            // Create 1 test_mappings.zip
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            createTestMapping(srcDir, "test_mapping_kernel1");
            List<File> filesToZip = Arrays.asList(srcDir);
            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);
            when(mockBuildInfo.getFile("extra-zip")).thenReturn(null);
            try {
                mTestMapping.mergeTestMappingZips(
                        mockBuildInfo, Arrays.asList("extra-zip"), zipFile, baseDir);
                fail("Should have thrown an exception.");
            } catch (HarnessRuntimeException expected) {
                // expected
                assertEquals(
                        "Missing extra-zip in the BuildInfo file.", expected.getMessage());
            }
        } finally {
            FileUtil.recursiveDelete(tempDir);
            FileUtil.recursiveDelete(baseDir);
        }
    }

    /**
     * Test for {@link TestMapping#mergeTestMappingZips()} to ensure no duplicated source of
     * TEST_MAPPING files.
     */
    @Test
    public void testMergeTestMappingZipsWithDuplicateSources() throws Exception {
        // 1 test_mappings.zip structure:
        // ├── disabled-presubmit-tests
        // ├── src1
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        //
        // another test_mappings.zip structure:
        // ├── disabled-presubmit-tests
        // ├── src1
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        File baseDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            baseDir = FileUtil.createTempDir("base_directory");
            // Create 1 test_mappings.zip
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            createTestMapping(srcDir, "test_mapping_kernel1");
            List<File> filesToZip = Arrays.asList(srcDir);
            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);
            when(mockBuildInfo.getFile("extra-zip")).thenReturn(zipFile);
            try {
                mTestMapping.mergeTestMappingZips(
                        mockBuildInfo, Arrays.asList("extra-zip"), zipFile, baseDir);
                fail("Should have thrown an exception.");
            } catch (HarnessRuntimeException expected) {
                // expected
                assertTrue(expected.getMessage().contains("Collision of Test Mapping file"));
            }
        } finally {
            FileUtil.recursiveDelete(tempDir);
            FileUtil.recursiveDelete(baseDir);
        }
    }

    /** Test for {@link TestMapping#getTests()} for loading tests from 2 test_mappings.zip. */
    @Test
    public void testGetTestsWithAdditionalTestMappingZips() throws Exception {
        // Test directory1 structure:
        // ├── src1
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        //
        // Test directory2 structure:
        // ├── src2
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        File tempDir = null;
        File tempDir2 = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            // Create 1 test_mappings.zip
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            createTestMapping(srcDir, "test_mapping_kernel1");
            List<File> filesToZip = Arrays.asList(srcDir);
            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            // Create another 1 test_mappings.zip
            tempDir2 = FileUtil.createTempDir("test_mapping");
            File srcDir2 = FileUtil.createNamedTempDir(tempDir2, "src2");
            createTestMapping(srcDir2, "test_mapping_kernel2");
            List<File> filesToZip2 = Arrays.asList(srcDir2);
            File zipFile2 = Paths.get(tempDir2.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip2, zipFile2);

            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);
            when(mockBuildInfo.getFile("extra-zip")).thenReturn(zipFile2);
            Set<TestInfo> results =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            null,
                            new HashSet<String>(),
                            false,
                            Arrays.asList("extra-zip"),
                            new HashSet<>());
            assertEquals(2, results.size());
            Set<String> names = new HashSet<String>();
            for (TestInfo test : results) {
                names.add(test.getName());
            }
            assertTrue(names.contains("test1"));
            assertTrue(names.contains("test2"));
        } finally {
            FileUtil.recursiveDelete(tempDir);
            FileUtil.recursiveDelete(tempDir2);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} for loading tests from a test_mappings.zip and a
     * directory
     */
    @Test
    public void testGetTestsWithAdditionalTestMappingDir() throws Exception {
        // Test directory1 structure:
        // ├── src1
        // │   └── TEST_MAPPING
        // └── test_mappings.zip
        //
        // Test directory2 structure:
        // ├── src2
        // │   └── TEST_MAPPING
        File tempDir = null;
        File tempDir2 = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            // Create 1 test_mappings.zip
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createNamedTempDir(tempDir, "src1");
            createTestMapping(srcDir, "test_mapping_kernel1");
            List<File> filesToZip = Arrays.asList(srcDir);
            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);

            // Create another 1 test_mappings.zip
            tempDir2 = FileUtil.createTempDir("test_mapping");
            File srcDir2 = FileUtil.createNamedTempDir(tempDir2, "src2");
            createTestMapping(srcDir2, "test_mapping_kernel2");

            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);
            when(mockBuildInfo.getFile("extra-zip")).thenReturn(tempDir2);
            Set<TestInfo> results =
                    mTestMapping.getTests(
                            mockBuildInfo,
                            "presubmit",
                            false,
                            null,
                            new HashSet<String>(),
                            false,
                            Arrays.asList("extra-zip"),
                            new HashSet<>());
            assertEquals(2, results.size());
            Set<String> names = new HashSet<String>();
            for (TestInfo test : results) {
                names.add(test.getName());
            }
            assertTrue(names.contains("test1"));
            assertTrue(names.contains("test2"));
        } finally {
            FileUtil.recursiveDelete(tempDir);
            FileUtil.recursiveDelete(tempDir2);
        }
    }

    /**
     * Test for {@link TestMapping#getTests(Map, String, Set, boolean, Set)} for parsing
     * TEST_MAPPING with checking file_patterns matched.
     */
    @Test
    public void testparseTestMappingWithFilePatterns() throws Exception {
        File tempDir = null;
        File testMappingFile = null;

        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            String srcFile =
                    File.separator
                            + TEST_DATA_DIR
                            + File.separator
                            + "test_mapping_with_file_patterns_java";
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            File testMappingRootDir = FileUtil.createTempDir("subdir", tempDir);
            String rootDirName = testMappingRootDir.getName();
            Set<String> matchedPatternPaths =
                    new HashSet<>(
                            Arrays.asList(
                                    rootDirName + File.separator + "a/b/c.java",
                                    rootDirName + File.separator + "b/c.java"));
            testMappingFile =
                    FileUtil.saveResourceFile(resourceStream, testMappingRootDir, TEST_MAPPING);
            List<String> testMappingPaths =
                    new ArrayList<String>(List.of(testMappingRootDir.toString()));
            TestMapping testMapping = new TestMapping(testMappingPaths, IGNORE_IMPORTS);
            Set<TestInfo> tests =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    matchedPatternPaths,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            Set<String> names = new HashSet<String>();
            for (TestInfo test : tests) {
                names.add(test.getName());
            }
            assertTrue(names.contains("test_java"));

            // test with matched file is TEST_MAPPING
            matchedPatternPaths.clear();
            matchedPatternPaths.add(rootDirName + File.separator + "a/TEST_MAPPING");
            tests =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    matchedPatternPaths,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(2, tests.size());

            // test with no matched file.
            matchedPatternPaths.clear();
            matchedPatternPaths.add(rootDirName + File.separator + "a/b/c.jar");
            tests =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    matchedPatternPaths,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(0, tests.size());

            // Test with no test mapping path passed from TMSR, skip the file patterns checking.
            TestMapping testMappingWithEmptyPath = new TestMapping();
            tests =
                    testMappingWithEmptyPath.getTests(
                            testMappingWithEmptyPath.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    matchedPatternPaths,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);
            assertEquals(2, tests.size());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /**
     * Test for {@link TestMapping#getTests()} checking that imports specified inside
     * test-groups themselves are traversed and tests are imported.
     */
    @Test
    public void testGetTests_withGroupNestedImports() throws Exception {
        File tempDir = null;
        IBuildInfo mockBuildInfo = mock(IBuildInfo.class);
        try {
            tempDir = FileUtil.createTempDir("test_mapping_groups");

            File path1 = new File(tempDir, "path1");
            path1.mkdir();
            File path2 = new File(tempDir, "path2");
            path2.mkdir();
            File path3 = new File(tempDir, "path3");
            path3.mkdir();

            String mainJson = "{\n"
                    + "  \"presubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"test1\",\n"
                    + "      \"imports\": [\n"
                    + "        {\n"
                    + "          \"path\": \"path2\"\n"
                    + "        }\n"
                    + "      ]\n"
                    + "    }\n"
                    + "  ],\n"
                    + "  \"postsubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"test2\",\n"
                    + "      \"imports\": [\n"
                    + "        {\n"
                    + "          \"path\": \"path3\"\n"
                    + "        }\n"
                    + "      ]\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";

            String importForPresubmitJson = "{\n"
                    + "  \"presubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"import-presubmit-test\"\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";

            String importForPostsubmitJson = "{\n"
                    + "  \"postsubmit\": [\n"
                    + "    {\n"
                    + "      \"name\": \"import-postsubmit-test\"\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}\n";

            FileUtil.writeToFile(mainJson, new File(path1, TEST_MAPPING));
            FileUtil.writeToFile(importForPresubmitJson, new File(path2, TEST_MAPPING));
            FileUtil.writeToFile(importForPostsubmitJson, new File(path3, TEST_MAPPING));

            List<File> filesToZip = Arrays.asList(path1, path2, path3);
            File zipFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPINGS_ZIP).toFile();
            ZipUtil.createZip(filesToZip, zipFile);
            when(mockBuildInfo.getFile(TEST_MAPPINGS_ZIP)).thenReturn(zipFile);

            TestMapping testMapping = new TestMapping(new ArrayList<>(), false);

            // Case A: Query "presubmit" tests.
            // path2 is imported within "presubmit" group element, so path2's "presubmit" tests
            // should be merged. path3 is under "postsubmit", so it shouldn't be processed.
            // We should get "test1" and "import-presubmit-test".
            Set<TestInfo> presubmitTests =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    path1.toPath().resolve(TEST_MAPPING),
                                    tempDir.toPath(),
                                    new HashSet<>(),
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);

            Set<String> names = new HashSet<>();
            for (TestInfo test : presubmitTests) {
                names.add(test.getName());
            }
            assertEquals(2, presubmitTests.size());
            assertTrue(names.contains("test1"));
            assertTrue(names.contains("import-presubmit-test"));

            // Case B: Query "postsubmit" tests.
            // path3 is imported within "postsubmit" group element, so path3's "postsubmit" tests
            // should be merged. path2 shouldn't be processed.
            // We should get "test2" and "import-postsubmit-test".
            Set<TestInfo> postsubmitTests =
                    testMapping.getTests(
                            testMapping.getTestCollection(
                                    path1.toPath().resolve(TEST_MAPPING),
                                    tempDir.toPath(),
                                    new HashSet<>(),
                                    "postsubmit"),
                            "postsubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);

            names.clear();
            for (TestInfo test : postsubmitTests) {
                names.add(test.getName());
            }
            assertEquals(2, postsubmitTests.size());
            assertTrue(names.contains("test2"));
            assertTrue(names.contains("import-postsubmit-test"));

        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    /** Test for parsing device_hint in TEST_MAPPING file. */
    @Test
    public void testParseDeviceHint() throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping_hint");
            String jsonContent =
                    "{\n"
                            + "  \"presubmit\": [\n"
                            + "    {\n"
                            + "      \"name\": \"testWithFullHint\",\n"
                            + "      \"device_hint\": {\n"
                            + "        \"device_type\": \"virtual\",\n"
                            + "        \"form_factor\": \"phone\",\n"
                            + "        \"flavor\": \"google\",\n"
                            + "        \"arch\": \"x86_64\"\n"
                            + "      }\n"
                            + "    },\n"
                            + "    {\n"
                            + "      \"name\": \"testWithPartialHint\",\n"
                            + "      \"device_hint\": {\n"
                            + "        \"form_factor\": \"desktop\"\n"
                            + "      }\n"
                            + "    },\n"
                            + "    {\n"
                            + "      \"name\": \"testWithCustomHint\",\n"
                            + "      \"device_hint\": {\n"
                            + "        \"soc\": \"tensor\"\n"
                            + "      }\n"
                            + "    },\n"
                            + "    {\n"
                            + "      \"name\": \"testWithoutHint\"\n"
                            + "    }\n"
                            + "  ]\n"
                            + "}";
            File testMappingFile = Paths.get(tempDir.getAbsolutePath(), TEST_MAPPING).toFile();
            FileUtil.writeToFile(jsonContent, testMappingFile);

            Set<TestInfo> tests =
                    mTestMapping.getTests(
                            mTestMapping.getTestCollection(
                                    testMappingFile.toPath(),
                                    Paths.get(tempDir.getAbsolutePath()),
                                    NO_MATCHED_PATTERNS,
                                    "presubmit"),
                            "presubmit",
                            false,
                            null,
                            new HashSet<>(),
                            false);

            assertEquals(4, tests.size());
            Map<String, TestInfo> testMap = new HashMap<>();
            for (TestInfo t : tests) {
                testMap.put(t.getName(), t);
            }

            TestInfo fullHintTest = testMap.get("testWithFullHint");
            assertNotNull(fullHintTest);
            assertNotNull(fullHintTest.getDeviceHint());
            assertEquals("virtual", fullHintTest.getDeviceHint().get("device_type"));
            assertEquals("phone", fullHintTest.getDeviceHint().get("form_factor"));
            assertEquals("google", fullHintTest.getDeviceHint().get("flavor"));
            assertEquals("x86_64", fullHintTest.getDeviceHint().get("arch"));

            TestInfo partialHintTest = testMap.get("testWithPartialHint");
            assertNotNull(partialHintTest);
            assertNotNull(partialHintTest.getDeviceHint());
            assertEquals("desktop", partialHintTest.getDeviceHint().get("form_factor"));
            assertEquals(1, partialHintTest.getDeviceHint().size());

            TestInfo customHintTest = testMap.get("testWithCustomHint");
            assertNotNull(customHintTest);
            assertNotNull(customHintTest.getDeviceHint());
            assertEquals("tensor", customHintTest.getDeviceHint().get("soc"));

            TestInfo noHintTest = testMap.get("testWithoutHint");
            assertNotNull(noHintTest);
            assertTrue(noHintTest.getDeviceHint() == null || noHintTest.getDeviceHint().isEmpty());
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    private void createTestMapping(File srcDir, String srcName) throws Exception {
        String srcFile = File.separator + TEST_DATA_DIR + File.separator + srcName;
        InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
        FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
    }

    private String getJsonStringByName(String fileName) throws Exception {
        File tempDir = null;
        try {
            tempDir = FileUtil.createTempDir("test_mapping");
            File srcDir = FileUtil.createTempDir("src", tempDir);
            String srcFile = File.separator + TEST_DATA_DIR + File.separator + fileName;
            InputStream resourceStream = this.getClass().getResourceAsStream(srcFile);
            FileUtil.saveResourceFile(resourceStream, srcDir, TEST_MAPPING);
            Path file = Paths.get(srcDir.getAbsolutePath(), TEST_MAPPING);
            return String.join("\n", Files.readAllLines(file, StandardCharsets.UTF_8));
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }
}
