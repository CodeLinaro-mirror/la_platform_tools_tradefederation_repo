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

import com.android.tradefed.log.LogUtil.CLog;

import java.io.File;

/** Utility class for running CIPD packages and managing their execution environment. */
public final class CipdUtil {

    public static final String CIPD_PACKAGES_PATH = "/tradefed/cipd_packages";
    private static IRunUtil sCipdRunUtil = null;

    private CipdUtil() {}

    /**
     * Gets the singleton {@link IRunUtil} instance configured for CIPD package execution.
     *
     * <p>The returned instance inherits the system environment and has the CIPD packages path
     * prepended to its PATH variable.
     *
     * @return a pre-configured {@link IRunUtil} instance.
     */
    public static synchronized IRunUtil defaultRunUtil() {
        if (sCipdRunUtil == null) {
            sCipdRunUtil = new RunUtil(true);
            addCipdPath(sCipdRunUtil);
        }
        return sCipdRunUtil;
    }

    /**
     * Prepends the CIPD packages path to the PATH environment variable of the given {@link
     * IRunUtil}.
     *
     * @param runUtil the {@link IRunUtil} to configure.
     */
    public static void addCipdPath(IRunUtil runUtil) {
        String oldPath = System.getenv("PATH");
        try {
            if (oldPath != null) {
                if (!oldPath.contains(CIPD_PACKAGES_PATH)) {
                    String separator = System.getProperty("path.separator");
                    runUtil.setEnvVariable("PATH", CIPD_PACKAGES_PATH + separator + oldPath);
                }
            } else {
                runUtil.setEnvVariable("PATH", CIPD_PACKAGES_PATH);
            }
        } catch (UnsupportedOperationException e) {
            CLog.w("Failed to set PATH on runUtil: %s", e.getMessage());
        }
    }

    /**
     * Helper to print the version of a CIPD package binary.
     *
     * <p>This method runs the binary with the "version" argument to retrieve and log its version.
     *
     * @param runUtil the {@link IRunUtil} to use.
     * @param binaryPath the {@link File} pointing to the binary.
     */
    public static void printVersion(IRunUtil runUtil, File binaryPath) {
        if (binaryPath == null) {
            return;
        }
        String path = binaryPath.getAbsolutePath();
        String name = binaryPath.getName();
        CLog.d("Checking %s version at %s", name, path);

        // Run with a timeout of 10 seconds in case it hangs
        CommandResult result = runUtil.runTimedCmd(10000, path, "version");

        if (CommandStatus.SUCCESS.equals(result.getStatus())) {
            CLog.i("%s version:\n%s", name, result.getStdout().trim());
        } else {
            CLog.w(
                    "Failed to get %s version. Status: %s, Stdout: %s, Stderr: %s",
                    name, result.getStatus(), result.getStdout(), result.getStderr());
        }
    }
}
