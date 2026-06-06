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

package com.google.android.tradefed.result.teststorage;

import static com.google.common.truth.Truth.assertThat;

import com.android.tradefed.result.LogDataType;
import com.android.tradefed.result.LogFile;

import com.google.api.services.androidbuildinternal.v3.model.Invocation;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Unit test for {@link LogAssociation}. */
@RunWith(JUnit4.class)
public class LogAssociationTest {

    @Test
    public void createAssociations() {
        String urls[] = {
            "https://android-build.googleplex.com/builds/I9876543210/18274/stub/inv_9000/log_9000.dat",
            "https://android-build.googleplex.com/builds/I9876543210/18274/stub/inv_9000/log_9000.dat"
        };

        for (String url : urls) {
            LogAssociation association =
                    new LogAssociation(
                            new Invocation().setInvocationId("invocation-001"),
                            "work-unit-001",
                            new TestResult().setTestResultId("test-result-001"),
                            1337429000L,
                            new LogFile("/tmp/log", url, LogDataType.TEXT));

            assertThat(association.getInvocationId()).isEqualTo("invocation-001");
            assertThat(association.getWorkUnitId()).isEqualTo("work-unit-001");
            assertThat(association.getLegacyResultId()).isEqualTo(1337429000L);
            assertThat(association.getTestResultId()).isEqualTo("test-result-001");
            assertThat(association.getResourceId()).isEqualTo("18274/stub/inv_9000/log_9000.dat");
        }
    }

    @Test
    public void urlDecode() {
        final String url =
                "https://android-build.googleplex.com/builds/I1234567890/git_rvc-arc-dev/6661735/arc++/tast-informational-x86/inv_5057016474608876491/adb-connect-logs_14655557611138397390.txt";

        final LogAssociation association =
                new LogAssociation(
                        new Invocation().setInvocationId("invocation-001"),
                        "work-unit-001",
                        new TestResult().setTestResultId("test-result-001"),
                        1337429000L,
                        new LogFile("/tmp/log", url, LogDataType.TEXT));

        assertThat(association.getResourceId())
                .isEqualTo(
                        "git_rvc-arc-dev/6661735/arc++/tast-informational-x86/inv_5057016474608876491/adb-connect-logs_14655557611138397390.txt");
    }
}
