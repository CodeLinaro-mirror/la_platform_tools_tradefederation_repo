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

/** Ensures user_setup_complete is set to 1 before test module and warns if altered. */
@OptionClass(alias = "user-setup-complete-checker")
public class UserSetupCompleteChecker implements ISystemStatusChecker {

    @Override
    public StatusCheckerResult preExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        StatusCheckerResult result =
                new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
        try {
            device.executeShellCommand("settings put secure user_setup_complete 1");
            CLog.i("UserSetupCompleteChecker: set user_setup_complete=1 on device.");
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

    @Override
    public StatusCheckerResult postExecutionCheck(ITestDevice device)
            throws DeviceNotAvailableException {
        StatusCheckerResult result =
                new StatusCheckerResult(StatusCheckerResult.CheckStatus.SUCCESS);
        try {
            String output = device.executeShellCommand("settings get secure user_setup_complete");
            if (output != null && !output.trim().equals("1")) {
                CLog.e(
                        "user_setup_complete was changed during the test module! Expected: 1,"
                            + " Actual: %s",
                        output.trim());
                result.setStatus(StatusCheckerResult.CheckStatus.FAILED);
                result.setErrorMessage("user_setup_complete was changed to: " + output.trim());
                return result;
            }
            CLog.i("UserSetupCompleteChecker: verified user_setup_complete=1 on device.");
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
