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
package com.android.tradefed.testtype.pandora;

import com.android.tradefed.config.OptionClass;
import com.android.tradefed.error.HarnessRuntimeException;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.testtype.mobly.MoblyBinaryHostTest;
import com.android.tradefed.util.Pair;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Host test meant to run the PTS-bot Mobly python script from Tradefed or AOSP presubmits.
 *
 * <p>Extends {@link MoblyBinaryHostTest} to provide first-class options for PTS setup executables,
 * matching Windows embedded Python zip, configuration JSONs, and test profiles without requiring
 * raw mobly-extra-files string manipulation. Also injects --config during --list_tests query.
 */
@OptionClass(alias = "pts-bot-mobly-test")
public class PtsBotMoblyTest extends MoblyBinaryHostTest {

    private String mResolvedConfigPath;

    @Override
    protected MoblyBinaryHostTest createInstance() {
        return new PtsBotMoblyTest();
    }

    private String getProfile() {
        if (mExtraParams.containsKey("profile") && mExtraParams.get("profile") != null) {
            return mExtraParams.get("profile");
        }
        var includeFilters = getIncludeFilters();
        if (!includeFilters.isEmpty()) {
            String filter = includeFilters.iterator().next();
            int hashIdx = filter.indexOf('#');
            return hashIdx != -1 ? filter.substring(0, hashIdx) : filter;
        }
        return null;
    }

    @Override
    protected String updateTemplateConfigFile(File configFile) throws HarnessRuntimeException {
        String profile = getProfile();
        if (profile != null && !profile.isEmpty()) {
            mExtraParams.put("profile", profile);
        }

        mResolvedConfigPath = super.updateTemplateConfigFile(configFile);
        return mResolvedConfigPath;
    }

    @Override
    protected String[] buildCommandLineForListTests(String filePath) {
        List<String> commandLine = new ArrayList<>();
        commandLine.add(filePath);
        if (!mNoDoubleDash) {
            commandLine.add("--");
        }
        // In shard mode, it may list tests without config file.
        if (mResolvedConfigPath == null) {
            mResolvedConfigPath = updateTemplateConfigFile(null);
        }
        commandLine.add("--config=" + mResolvedConfigPath);
        commandLine.add("--list_tests");
        return commandLine.toArray(new String[0]);
    }

    @Override
    protected Optional<Pair<List<String>, List<String>>> filterTests(
            String[] testListLines, String runName, ITestInvocationListener listener) {
        List<String> allTests = new ArrayList<>();
        List<String> includedTests = new ArrayList<>();
        String topTestClassName = "";
        for (String line : testListLines) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("==========> ") && line.endsWith(" <==========")) {
                topTestClassName = line.substring(12, line.length() - 12);
                continue;
            }
            String testName = line;
            if (testName.startsWith(topTestClassName + ".")) {
                testName = testName.substring(topTestClassName.length() + 1);
            }
            allTests.add(testName);

            var includeFilters = getIncludeFilters();
            var excludeFilters = getExcludeFilters();
            boolean included = includeFilters.isEmpty() || matchesFilter(includeFilters, testName);
            boolean excluded = matchesFilter(excludeFilters, testName);

            if (included && !excluded) {
                includedTests.add(topTestClassName + "." + testName);
            }
        }
        return Optional.of(new Pair<>(allTests, includedTests));
    }

    private boolean matchesFilter(Set<String> filters, String testName) {
        return filters.stream()
                .anyMatch(
                        filter -> {
                            int hashIdx = filter.indexOf('#');
                            String filterMethod =
                                    hashIdx != -1 ? filter.substring(hashIdx + 1) : "";
                            return filterMethod.isEmpty() || filterMethod.equals(testName);
                        });
    }

    @Override
    protected long getListTestTimeout() {
        return 300_000L;
    }
}
