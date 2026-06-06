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
package com.android.tradefed.testtype.suite.module;

import com.android.tradefed.config.Option;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.StubDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.log.LogUtil.CLog;

import java.util.HashSet;
import java.util.Set;

/** A module controller to run tests only when specific SDK libraries are present. */
public class SdkLibraryPresentModuleController extends BaseModuleController {

    @Option(
            name = "required-sdk-library",
            description = "The system SDK libraries that are required to run this module.")
    private Set<String> mRequiredSdkLibraries = new HashSet<>();

    @Override
    public RunStrategy shouldRun(IInvocationContext context) throws DeviceNotAvailableException {
        for (ITestDevice device : context.getDevices()) {
            if (device.getIDevice() instanceof StubDevice) {
                continue;
            }

            Set<String> systemLibraries = device.getSystemSdkLibraries();

            for (String library : mRequiredSdkLibraries) {
                if (!systemLibraries.contains(library)) {
                    CLog.d(
                            "Skipping module %s because the device does not have the required SDK"
                                    + " library %s.",
                            getModuleName(), library);
                    return RunStrategy.FULL_MODULE_BYPASS;
                }
            }
        }
        return RunStrategy.RUN;
    }
}
