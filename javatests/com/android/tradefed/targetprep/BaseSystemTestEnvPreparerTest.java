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

import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.TestDeviceState;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;


/**
 * Unit tests for {@link BaseSystemTestEnvPreparer}.
 *
 * <p>Tests for mounting vendor and system partitions using bestie and rebooting the device to the
 * base system test environment.
 */
@RunWith(JUnit4.class)
public class BaseSystemTestEnvPreparerTest {

    private BaseSystemTestEnvPreparer mPreparer;
    private TestInformation mTestInfo;

    private static final CommandResult SUCCESS_RESULT = new CommandResult(CommandStatus.SUCCESS);
    private static final CommandResult FAILURE_RESULT = new CommandResult(CommandStatus.FAILED);

    static {
        SUCCESS_RESULT.setExitCode(0);
        FAILURE_RESULT.setExitCode(1);
    }

    private static final String ROOT_COMMAND = "root";
    private static final String MOUNT_SYSTEM_COMMAND = "bestie -m /system /mnt/system";
    private static final String MOUNT_VENDOR_COMMAND = "bestie -m /vendor /vendor";
    private static final String MOUNT_VENDOR_DLKM_COMMAND = "bestie -m /vendor_dlkm /vendor_dlkm";
    private static final String STOP_RECOVERY_COMMAND = "stop recovery";

    @Mock private ITestDevice mMockDevice;

    /** Setup the test environment by initializing the mock device and test information. */
    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mPreparer = new BaseSystemTestEnvPreparer();
        IInvocationContext context = new InvocationContext();
        context.addAllocatedDevice("device", mMockDevice);
        mTestInfo = TestInformation.newBuilder().setInvocationContext(context).build();
    }

    /** Tests that the device is not rebooted into recovery if it is already in recovery mode. */
    @Test
    public void rebootToRecovery_alreadyInRecovery_doesNotReboot() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(TestDeviceState.RECOVERY);

        mPreparer.rebootToRecovery(mMockDevice);

        verify(mMockDevice, never()).rebootIntoRecovery();
    }

    /**
     * Tests that the device is rebooted into recovery mode if it is not already in recovery mode.
     */
    @Test
    public void rebootToRecovery_notAlreadyInRecovery_reboots() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(
            TestDeviceState.ONLINE,
            TestDeviceState.RECOVERY
        );

        mPreparer.rebootToRecovery(mMockDevice);

        verify(mMockDevice).rebootIntoRecovery();
    }

    /**
     * Tests that a {@link DeviceNotAvailableException} is thrown if the device does not reach
     * recovery mode after rebooting.
     */
    @Test
    public void rebootToRecovery_failure_throwsException() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(TestDeviceState.ONLINE);
        doThrow(DeviceNotAvailableException.class).when(mMockDevice).rebootIntoRecovery();

        Assert.assertThrows(
                DeviceNotAvailableException.class, () -> mPreparer.rebootToRecovery(mMockDevice));
    }

    /** Tests that the adb root mode is switched successfully. */
    @Test
    public void switchAdbRoot_success_switches() throws Exception {
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND))).thenReturn(SUCCESS_RESULT);

        mPreparer.switchAdbRoot(mMockDevice);

        verify(mMockDevice).executeAdbV2Command(eq(ROOT_COMMAND));
    }

    /** Tests that the adb root mode is switched successfully after multiple retries. */
    @Test
    public void switchAdbRoot_successWithRetries_switches() throws Exception {
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND)))
                .thenReturn(FAILURE_RESULT, FAILURE_RESULT, SUCCESS_RESULT);

        mPreparer.switchAdbRoot(mMockDevice);

        verify(mMockDevice, times(3)).executeAdbV2Command(eq(ROOT_COMMAND));
    }

    /**
     * Tests that a {@link DeviceNotAvailableException} is thrown if the adb root mode is not
     * switched successfully after multiple retries.
     */
    @Test
    public void switchAdbRoot_failure_throwsException() throws Exception {
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND)))
                .thenReturn(FAILURE_RESULT, FAILURE_RESULT, FAILURE_RESULT);

        Assert.assertThrows(
            DeviceNotAvailableException.class,
            () -> mPreparer.switchAdbRoot(mMockDevice)
        );
    }

    /** Tests that the system partition is mounted successfully. */
    @Test
    public void mountPartition_success_mounts() throws Exception {
        when(mMockDevice.executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND)))
                .thenReturn(SUCCESS_RESULT);

        mPreparer.mountPartition(mMockDevice, "/system", "/mnt/system");

        verify(mMockDevice).executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND));
        verify(mMockDevice, never()).reboot();
    }

    /**
     * Tests that a {@link TargetSetupError} is thrown if the system partition is not mounted
     * successfully.
     */
    @Test
    public void mountPartition_failure_throwsException() throws Exception {
        when(mMockDevice.executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND)))
                .thenReturn(FAILURE_RESULT);

        Assert.assertThrows(
            TargetSetupError.class,
            () -> mPreparer.mountPartition(mMockDevice, "/system", "/mnt/system")
        );
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND));
        verify(mMockDevice).reboot();
    }

    /**
     * Tests that during the {@link BaseSystemTestEnvPreparer#setUp} the system and vendor
     * partitions are mounted successfully. The device is not rebooted in this case, because no
     * errors are thrown during the setup process.
     */
    @Test
    public void setUp_withVendorAndSystemPartitions_mountsAll() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(TestDeviceState.RECOVERY);
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND))).thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_VENDOR_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_VENDOR_DLKM_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(STOP_RECOVERY_COMMAND)))
                .thenReturn(SUCCESS_RESULT);

        mPreparer.setUp(mTestInfo);

        verify(mMockDevice).executeAdbV2Command(eq(ROOT_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_VENDOR_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_VENDOR_DLKM_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(STOP_RECOVERY_COMMAND));
        verify(mMockDevice, never()).reboot();
    }

    /**
     * Tests that during the {@link BaseSystemTestEnvPreparer#setUp} the vendor partitions are not
     * mounted if the {@link BaseSystemTestEnvPreparer#mMountVendorPartitions} option is set to
     * false.
     */
    @Test
    public void setUp_withoutVendorPartitions_mountsSystemOnly() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(TestDeviceState.RECOVERY);
        mPreparer.setMountVendorPartitions(false);
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND))).thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(STOP_RECOVERY_COMMAND)))
                .thenReturn(SUCCESS_RESULT);

        mPreparer.setUp(mTestInfo);

        verify(mMockDevice).executeAdbV2Command(eq(ROOT_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_SYSTEM_COMMAND));
        verify(mMockDevice, never()).executeShellV2Command(
            eq(MOUNT_VENDOR_COMMAND)
        );
        verify(mMockDevice, never()).executeShellV2Command(
            eq(MOUNT_VENDOR_DLKM_COMMAND)
        );
        verify(mMockDevice).executeShellV2Command(eq(STOP_RECOVERY_COMMAND));
        verify(mMockDevice, never()).reboot();
    }

    /**
     * Tests that during the {@link BaseSystemTestEnvPreparer#setUp} the system partition is not
     * mounted if the {@link BaseSystemTestEnvPreparer#mMountSystemPartition} option is set to
     * false.
     */
    @Test
    public void setUp_withoutSystemPartition_mountsVendorOnly() throws Exception {
        when(mMockDevice.getDeviceState()).thenReturn(TestDeviceState.RECOVERY);
        mPreparer.setMountSystemPartition(false);
        when(mMockDevice.executeAdbV2Command(eq(ROOT_COMMAND))).thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_VENDOR_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(MOUNT_VENDOR_DLKM_COMMAND)))
                .thenReturn(SUCCESS_RESULT);
        when(mMockDevice.executeShellV2Command(eq(STOP_RECOVERY_COMMAND)))
                .thenReturn(SUCCESS_RESULT);

        mPreparer.setUp(mTestInfo);

        verify(mMockDevice).executeAdbV2Command(eq(ROOT_COMMAND));
        verify(mMockDevice, never()).executeShellV2Command(
            eq(MOUNT_SYSTEM_COMMAND)
        );
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_VENDOR_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(MOUNT_VENDOR_DLKM_COMMAND));
        verify(mMockDevice).executeShellV2Command(eq(STOP_RECOVERY_COMMAND));
        verify(mMockDevice, never()).reboot();
    }

    /** Tests that during the {@link BaseSystemTestEnvPreparer#tearDown} the device is rebooted. */
    @Test
    public void tearDown_always_reboots() throws Exception {
        mPreparer.tearDown(mTestInfo, null);

        verify(mMockDevice).reboot();
    }
}
