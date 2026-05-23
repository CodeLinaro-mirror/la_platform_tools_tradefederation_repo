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

import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.StubDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.log.LogUtil.CLog;

/** Module controller to not run tests when device default system driver is ANGLE. */
public class SkipSystemDriverANGLEModuleController extends BaseModuleController {

    private static final String RO_HARDWARE_EGL = "ro.hardware.egl";
    private static final String PERSIST_GRAPHICS_EGL = "persist.graphics.egl";

    @Override
    public RunStrategy shouldRun(IInvocationContext context) throws DeviceNotAvailableException {
        for (ITestDevice device : context.getDevices()) {
            if (device.getIDevice() instanceof StubDevice) {
                continue;
            }
            String nativeDriverSuffix = device.getProperty(RO_HARDWARE_EGL);
            String overrideDriverSuffix = device.getProperty(PERSIST_GRAPHICS_EGL);

            // if persist.graphics.egl is set, it overrides the ro.hardware.egl
            if (overrideDriverSuffix != null && !overrideDriverSuffix.isEmpty()) {
                if ("angle".equals(overrideDriverSuffix)) {
                    CLog.i(
                            "Bypassing test module because device %s is using ANGLE as the system"
                                    + " driver.",
                            device.getSerialNumber());
                    return RunStrategy.FULL_MODULE_BYPASS;
                }
            } else {
                if ("angle".equals(nativeDriverSuffix)) {
                    CLog.i(
                            "Bypassing test module because device %s is using ANGLE as the system"
                                    + " driver.",
                            device.getSerialNumber());
                    return RunStrategy.FULL_MODULE_BYPASS;
                }
            }
        }
        return RunStrategy.RUN;
    }
}
