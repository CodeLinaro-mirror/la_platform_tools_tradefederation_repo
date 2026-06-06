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
import com.android.tradefed.device.TestDeviceState;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;

import java.util.Map;


/**
 * Target preparer for the Base System Test Environment (Bestie).
 * Additional information can be found in go/howto-bestie.
 */
@OptionClass(alias = "base-system-test-env-preparer")
public class BaseSystemTestEnvPreparer extends BaseTargetPreparer {

    @Option(
        name = "mount-vendor-partitions",
        description = "Mount the vendor partitions if set to true.")
    private boolean mMountVendorPartitions = true;

    @Option(
        name = "mount-system-partition",
        description = "Mount the system partition if set to true.")
    private boolean mMountSystemPartition = true;

    /**
     * Sets whether to mount the vendor partitions during setup.
     *
     * @param mountVendorPartitions Whether to mount the vendor partitions.
     */
    public void setMountVendorPartitions(boolean mountVendorPartitions) {
        mMountVendorPartitions = mountVendorPartitions;
    }

    /**
     * Sets whether to mount the system partition during setup.
     *
     * @param mountSystemPartition Whether to mount the system partition.
     */
    public void setMountSystemPartition(boolean mountSystemPartition) {
        mMountSystemPartition = mountSystemPartition;
    }

    /**
     * Sets up the device for base system test environment by rebooting the device into recovery
     * mode, switching adb to root mode, stopping the recovery service, and mounting the vendor and
     * system partitions using bestie.
     *
     * @param testInfo The test information to get the device from.
     * @throws TargetSetupError If the setup fails.
     * @throws BuildError If there is an error with the build.
     * @throws DeviceNotAvailableException If the device is not available.
     */
    @Override
    public void setUp(TestInformation testInfo)
            throws TargetSetupError, BuildError, DeviceNotAvailableException {
        long startTime = System.currentTimeMillis();
        ITestDevice device = testInfo.getDevice();

        rebootToRecovery(device);

        // We can't use device.enableAdbRoot() because it expects the device to come
        // back online but it comes back as recovery (since we are in recovery).
        // Also, adb root in recovery can time out causing an error to be returned
        // by executeAdbCommand. (see b/444742481)
        switchAdbRoot(device);

        CLog.i("Stop recovery");
        CommandResult ret = device.executeShellV2Command("stop recovery");
        if (ret.getExitCode() != 0) {
            CLog.e("Failed to stop recovery: %s", ret.getStderr());
            device.reboot();
            throw new TargetSetupError("Failed to stop recovery");
        }

        if (mMountVendorPartitions) {
            CLog.i("Mounting vendor partitions");
            Map<String, String> vendorPartitions = Map.of(
                "/vendor", "/vendor",
                "/vendor_dlkm", "/vendor_dlkm"
            );
            for (Map.Entry<String, String> entry : vendorPartitions.entrySet()) {
                mountPartition(device, entry.getKey(), entry.getValue());
            }
        }
        if (mMountSystemPartition) {
            CLog.i("Mounting system partition");
            mountPartition(device, "/system", "/mnt/system");
        }

        CLog.i(
                "BaseSystemTestEnvPreparer setUp took %d ms.",
                (System.currentTimeMillis() - startTime));
    }

    /**
     * Reboots the device into recovery mode.
     *
     * @param device The device to reboot into recovery mode.
     * @throws DeviceNotAvailableException If the device is not available.
     */
    protected void rebootToRecovery(ITestDevice device) throws DeviceNotAvailableException {
        if (TestDeviceState.RECOVERY.equals(device.getDeviceState())) {
            CLog.i("Device is already in RECOVERY.");
            return;
        }
        CLog.i("Rebooting device into recovery.");
        device.rebootIntoRecovery();
        CLog.i("Device is now in RECOVERY.");
    }

    /**
     * Switches the device to root mode.
     *
     * @param device The device to switch to root mode.
     * @throws DeviceNotAvailableException If the device is not available.
     */
    protected void switchAdbRoot(ITestDevice device) throws DeviceNotAvailableException {
        CLog.i("Switching adb to root mode.");
        int retryAttempts = 2;
        CommandResult res = device.executeAdbV2Command("root");
        while (res.getStatus() != CommandStatus.SUCCESS && retryAttempts > 0) {
            CLog.i("Switch to root failed, retrying...");
            res = device.executeAdbV2Command("root");
            retryAttempts--;
        }
        if (res.getStatus() != CommandStatus.SUCCESS) {
            throw new DeviceNotAvailableException(
                    String.format("Failed to switch to root: %s", res.getStderr()));
        }
        CLog.i("Adb was successfully switched to root mode.");
    }

    /**
     * Mounts the given partition using bestie.
     *
     * @param device The device to mount the partition on.
     * @param source The source partition to mount.
     * @param destination The destination partition to mount on.
     * @throws TargetSetupError If the mounting fails.
     * @throws DeviceNotAvailableException If the device is not available.
     */
    protected void mountPartition(ITestDevice device, String source, String destination)
            throws TargetSetupError, DeviceNotAvailableException {
        CLog.i("Mounting %s partition to %s", source, destination);
        CommandResult ret = device.executeShellV2Command(
                String.format("bestie -m %s %s", source, destination));
        if (ret.getExitCode() != 0) {
            device.reboot();
            throw new TargetSetupError(
                    String.format("Failed to mount %s partition", source));
        }
        CLog.i("Successfully mounted %s partition", source);
    }

    /**
     * Reboots the device to the base system test environment.
     *
     * @param testInfo The test information to get the device from.
     * @throws DeviceNotAvailableException If the device is not available.
     */
    @Override
    public void tearDown(TestInformation testInfo, Throwable e) throws DeviceNotAvailableException {
        long startTime = System.currentTimeMillis();
        ITestDevice device = testInfo.getDevice();
        device.reboot();
        CLog.i(
                "BaseSystemTestEnvPreparer tearDown took %d ms.",
                (System.currentTimeMillis() - startTime));
    }
}
