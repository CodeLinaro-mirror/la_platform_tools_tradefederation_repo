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
package com.android.tradefed.targetprep;

import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.StubDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;

/** A target preparer that verifies if the device is running a Generic System Image (GSI). */
@OptionClass(alias = "gsi-validity-preparer")
public class GsiValidityPreparer extends BaseTargetPreparer {

  static final String GSI_INIT_RC_PATH = "/system/system_ext/etc/init/init.gsi.rc";

  @Option(
      name = "skip-gsi-validation",
      description =
          "Whether to bypass the GSI validity check and allow suite execution on non-GSI builds.")
  private boolean mSkipGsiValidation = false;

  @Override
  public void setUp(TestInformation testInfo)
      throws TargetSetupError, BuildError, DeviceNotAvailableException {
    ITestDevice device = testInfo.getDevice();
    if (device.getIDevice() instanceof StubDevice) {
      return;
    }

    if (mSkipGsiValidation) {
      CLog.i(
          "GSI validity check bypassed due to --skip-gsi-validation option on device %s",
          device.getSerialNumber());
      return;
    }

    CLog.d("Checking GSI validity on device %s", device.getSerialNumber());
    if (!device.doesFileExist(GSI_INIT_RC_PATH)) {
      throw new TargetSetupError(
          "The device is not running a Generic System Image (GSI). VTS / CTS-on-GSI "
              + "testing requires GSI to be flashed. Aborting suite execution.",
          device.getDeviceDescriptor());
    }
    CLog.i("GSI validity check passed on device %s", device.getSerialNumber());
  }
}