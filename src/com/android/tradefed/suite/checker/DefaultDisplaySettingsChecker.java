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
package com.android.tradefed.suite.checker;

import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;

/** Disables low-light dreams, adaptive brightness, and screen savers. */
@OptionClass(alias = "default-display-settings-checker")
public class DefaultDisplaySettingsChecker implements ISystemStatusChecker {
    @Override
    public StatusCheckerResult preExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        return new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
    }

    @Override
    public StatusCheckerResult postExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        StatusCheckerResult result =
                new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
        try {
            device.executeShellCommand("settings put system screen_brightness_mode 0");
            device.executeShellCommand("settings put secure screensaver_enabled 0");
            device.executeShellCommand("cmd statusbar low-light disable");
            CLog.i(
                    "DefaultDisplaySettingsChecker: successfully reset display settings"
                            + " (brightness mode, screensaver, low-light).");
        } catch (DeviceNotAvailableException e) {
            throw e;
        } catch (Exception e) {
            CLog.e(e);
            result.setStatus(StatusCheckerResult.CheckStatus.FAILED);
            result.setErrorMessage(e.getMessage());
            return result;
        }
        return result;
    }
}
