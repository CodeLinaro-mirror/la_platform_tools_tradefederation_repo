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

import com.android.tradefed.build.IDeviceBuildInfo;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.error.InfraErrorIdentifier;
import com.android.tradefed.targetprep.TargetSetupError;

/**
 * An abstract base class for device flashers in AOSP.
 */
public abstract class DefaultDeviceFlasher extends FastbootDeviceFlasher {

    /**
     * Implementation should return a minimally supported bootloader version.
     */
    public abstract String getMinBootloaderVersion();

    /**
     * {@inheritDoc}
     */
    @Override
    protected String getBootPartitionName() {
        return "bootloader";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setUserDataFlashOption(UserDataFlashOption flashOption) {
        if (UserDataFlashOption.FLASH.equals(flashOption)) {
            CLog.w("Overriding userdata-flash to %s: current setting of %s is not supported",
                    UserDataFlashOption.TESTS_ZIP, UserDataFlashOption.FLASH);
            super.setUserDataFlashOption(UserDataFlashOption.TESTS_ZIP);
        } else {
            super.setUserDataFlashOption(flashOption);
        }
    }

    /**
     * This specialization of {@link #checkAndFlashBootloader} checks that we're only flashing
     * devices that aren't too old to be supported.
     * <p>
     * {@inheritDoc}
     * </p>
     */
    @Override
    protected boolean checkAndFlashBootloader(ITestDevice device, IDeviceBuildInfo deviceBuild)
            throws DeviceNotAvailableException, TargetSetupError {
        if (shouldSkipBootloaderVersionCheck()) {
            return super.checkAndFlashBootloader(device, deviceBuild);
        }
        String curVersion = getImageVersion(device, getBootPartitionName());
        String newVersion = deviceBuild.getBootloaderVersion();
        if (newVersion == null) {
            throw new TargetSetupError(String.format("Cannot find bootloader version for build %s",
                    deviceBuild.getBuildId()), device.getDeviceDescriptor());
        }

        if (newVersion.equals(curVersion)) {
            CLog.i("Device already has bootloader version %s; skipping flash.", curVersion);
            return false;  // false -> skipped bootloader flash
        }

        String minBootloaderVersion = getMinBootloaderVersion();
        if (minBootloaderVersion == null) {
            CLog.w("Subclass returned null for getMinBootloaderVersion(). Skipping bootloader check.");
            return super.checkAndFlashBootloader(device, deviceBuild);
        }
        CLog.i("minBootloaderVersion: %s, curVersion: %s, newVersion: %s",
                minBootloaderVersion, curVersion, newVersion);
        if (compareBootloaderVersion(newVersion, minBootloaderVersion) < 0) {
            throw new TargetSetupError(
                    String.format(
                            "The bootloader version to be flashed, %s, is lower than our minimum"
                                    + " supported version %s.  Try the flashstation, but this"
                                    + " downgrade likely isn't supported at all.",
                            newVersion, minBootloaderVersion),
                    device.getDeviceDescriptor(),
                    InfraErrorIdentifier.OPTION_CONFIGURATION_ERROR);
        }
        if (compareBootloaderVersion(curVersion, minBootloaderVersion) < 0) {
            throw new DeviceNotAvailableException(
                    String.format(
                            "The bootloader version currently on the device, %s, is lower than our"
                                    + " minimum supported version %s.  Take the device to a"
                                    + " flashstation.",
                            curVersion, minBootloaderVersion),
                    device.getSerialNumber(),
                    InfraErrorIdentifier.OPTION_CONFIGURATION_ERROR);
        }

        return super.checkAndFlashBootloader(device, deviceBuild);
    }

    /**
     * Compare two bootloader version strings, use the same convention as
     * {@link java.util.Comparator#compare(Object, Object)}.
     * <p>
     * Subclass may override for customized interpertation of bootloader version string
     * @param x version string to be compared
     * @param y version string to be compared
     * @return follow the same convention as {@link java.util.Comparator#compare(Object, Object)}
     */
    protected int compareBootloaderVersion(String x, String y) {
        return x.compareTo(y);
    }
}
