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

/** Redirects device to the home screen after tests. */
@OptionClass(alias = "device-in-home-screen-checker")
public class DeviceInHomeScreenChecker implements ISystemStatusChecker {
    @Override
    public StatusCheckerResult preExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        // Enforce baseline at the end of the module for accurate test attribution
        return new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
    }

    @Override
    public StatusCheckerResult postExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        StatusCheckerResult result =
                new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
        try {
            device.executeShellCommand(
                    "am start -a android.intent.action.MAIN -c android.intent.category.HOME");
            CLog.i("DeviceInHomeScreenChecker: successfully returned device to home screen.");
        } catch (DeviceNotAvailableException e) {
            throw e; // We still bubble up device unavailability
        } catch (Exception e) {
            CLog.e(e);
            result.setStatus(StatusCheckerResult.CheckStatus.FAILED);
            result.setErrorMessage(e.getMessage());
            return result;
        }
        return result;
    }
}
