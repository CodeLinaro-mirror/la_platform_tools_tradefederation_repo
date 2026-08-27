/*
 * Copyright (C) 2016 The Android Open Source Project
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
package com.android.tradefed.device;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.android.ddmlib.IDevice;
import com.android.ddmlib.IShellOutputReceiver;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.RunUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Unit Tests for {@link BackgroundDeviceAction}. */
@RunWith(JUnit4.class)
public class BackgroundDeviceActionTest {

    private static final String MOCK_DEVICE_SERIAL = "serial";
    private static final int SHORT_WAIT_TIME_MS = 100;
    private static final int LONG_WAIT_TIME_MS = 200;
    private static final long JOIN_WAIT_TIME_MS = 5000;

    @Mock IShellOutputReceiver mMockReceiver;
    @Mock ITestDevice mMockTestDevice;

    private BackgroundDeviceAction mBackgroundAction;

    private TestDeviceState mDeviceState = TestDeviceState.ONLINE;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);

        mDeviceState = TestDeviceState.ONLINE;

        when(mMockTestDevice.getSerialNumber()).thenReturn(MOCK_DEVICE_SERIAL);
    }

    /**
     * test {@link BackgroundDeviceAction#run()} should properly run and stop following the thread
     * life cycle
     */
    @Test
    public void testBackgroundActionComplete() throws Exception {
        String action = "";
        when(mMockTestDevice.getDeviceState()).thenReturn(TestDeviceState.ONLINE);

        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0);
        mBackgroundAction.start();
        RunUtil.getDefault().sleep(SHORT_WAIT_TIME_MS);
        assertTrue(mBackgroundAction.isAlive());
        mBackgroundAction.cancel();
        mBackgroundAction.join(JOIN_WAIT_TIME_MS);
        assertFalse(mBackgroundAction.isAlive());
        mBackgroundAction.interrupt();
    }

    /**
     * test {@link BackgroundDeviceAction#run()} if shell throw an exception, thread will not
     * terminate but will go through {@link BackgroundDeviceAction#waitForDeviceRecovery(String)}
     */
    @Test
    public void testBackgroundAction_shellException() throws Exception {
        String action = "";
        when(mMockTestDevice.getDeviceState()).thenReturn(mDeviceState);
        doThrow(new IOException())
                .when(mMockTestDevice)
                .executeShellV2CommandNoRecovery(
                        Mockito.eq(action),
                        Mockito.same(mMockReceiver),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS));

        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0) {
                    @Override
                    protected void waitForDeviceRecovery(String exceptionType) {
                        mDeviceState = TestDeviceState.NOT_AVAILABLE;
                    }

                    @Override
                    public synchronized boolean isCancelled() {
                        return super.isCancelled();
                    }
                };
        mBackgroundAction.start();
        RunUtil.getDefault().sleep(LONG_WAIT_TIME_MS);
        assertTrue(mBackgroundAction.isAlive());
        mBackgroundAction.cancel();
        mBackgroundAction.join(JOIN_WAIT_TIME_MS);
        assertFalse(mBackgroundAction.isAlive());
        assertEquals(TestDeviceState.NOT_AVAILABLE, mDeviceState);
        mBackgroundAction.interrupt();
    }

    /**
     * test {@link BackgroundDeviceAction#waitForDeviceRecovery(String)} should not block if device
     * is online.
     */
    @Test
    public void testwaitForDeviceRecovery_online() throws Exception {
        String action = "";
        when(mMockTestDevice.getDeviceState()).thenReturn(mDeviceState);

        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0);
        Thread test =
                new Thread(
                        new Runnable() {
                            @Override
                            public void run() {
                                mBackgroundAction.waitForDeviceRecovery("IOException");
                            }
                        });
        test.setName(getClass().getCanonicalName() + "#testwaitForDeviceRecovery_online");
        test.start();
        // Specify a timeout for join, not to be stuck if broken.
        test.join(JOIN_WAIT_TIME_MS);
        assertFalse(test.isAlive());
        test.interrupt();
    }

    /**
     * test {@link BackgroundDeviceAction#waitForDeviceRecovery(String)} should block if device is
     * offline.
     */
    @Test
    public void testwaitForDeviceRecovery_blockOffline() throws Exception {
        String action = "";
        mDeviceState = TestDeviceState.NOT_AVAILABLE;
        when(mMockTestDevice.getDeviceState()).thenReturn(mDeviceState);

        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0);
        Thread test =
                new Thread(
                        new Runnable() {
                            @Override
                            public void run() {
                                mBackgroundAction.waitForDeviceRecovery("IOException");
                            }
                        });
        test.setName(getClass().getCanonicalName() + "#testwaitForDeviceRecovery_blockOffline");
        test.start();
        // Specify a timeout for join, not to be stuck.
        test.join(LONG_WAIT_TIME_MS);
        // Thread should still be alive.
        assertTrue(test.isAlive());
        mBackgroundAction.cancel();
        test.interrupt();
    }

    /**
     * Test that if the background action is cancelled before its thread runs allowInterrupt(true),
     * it exits gracefully without propagating an uncaught RunInterruptedException.
     */
    @Test
    public void testBackgroundActionCancelledBeforeStart() throws Exception {
        String action = "";
        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0);
        mBackgroundAction.cancel();
        mBackgroundAction.start();
        mBackgroundAction.join(JOIN_WAIT_TIME_MS);
        assertFalse(mBackgroundAction.isAlive());
    }

    /** Test that createSeparator includes command and started at timestamp on first attempt. */
    @Test
    public void testCreateSeparator_firstAttempt() {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all -v threadtime", "logcat", mMockTestDevice, mMockReceiver, 0);
        String separator = mBackgroundAction.createSeparator(true);
        assertTrue(
                "Separator should contain 'started at'",
                separator.contains("started at "));
        assertTrue(
                "Separator should contain command string",
                separator.contains("cmd: 'logcat -b all -v threadtime'"));
    }

    /** Test that createSeparator includes interruption timestamp, resume timestamp, gap, and note. */
    @Test
    public void testCreateSeparator_resumedWithInterruption() {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        long now = System.currentTimeMillis();
        mBackgroundAction.setLastInterruptionTime(now - 5000);
        String separator = mBackgroundAction.createSeparator(false);
        assertTrue(
                "Separator should contain command string",
                separator.contains("cmd: 'logcat -b all'"));
        assertTrue(
                "Separator should contain 'interrupted at'",
                separator.contains("interrupted at "));
        assertTrue(
                "Separator should contain 'resumed at'",
                separator.contains(", resumed at "));
        assertTrue(
                "Separator should contain 'gap: 5s'",
                separator.contains(", gap: 5s"));
        assertTrue(
                "Separator should contain note about potential duplicate logs",
                separator.contains("note: logs may contain duplicate buffer content"));
        assertEquals(
                "Interruption timestamp should be reset to 0 after consumption",
                0,
                mBackgroundAction.getLastInterruptionTime());
    }

    /** Test that createSeparator includes device uptime when available upon reconnection. */
    @Test
    public void testCreateSeparator_resumedWithUptime() throws Exception {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        IDevice mockIDevice = Mockito.mock(IDevice.class);
        when(mMockTestDevice.getIDevice()).thenReturn(mockIDevice);
        CommandResult uptimeResult = new CommandResult(CommandStatus.SUCCESS);
        uptimeResult.setStdout("125.5 500.0\n");
        when(mMockTestDevice.executeShellV2CommandNoRecovery(
                        Mockito.eq("cat /proc/uptime"),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS)))
                .thenReturn(uptimeResult);

        long now = System.currentTimeMillis();
        mBackgroundAction.setLastInterruptionTime(now - 3000);
        String separator = mBackgroundAction.createSeparator(false);
        assertTrue(
                "Separator should contain device uptime",
                separator.contains(", device uptime: 2m 5s"));
        assertTrue(
                "Separator should contain gap",
                separator.contains("gap: 3s"));
    }

    /** Test that createSeparator gracefully handles missing or invalid uptime output. */
    @Test
    public void testCreateSeparator_resumedWithUptime_uptimeUnavailable() throws Exception {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        IDevice mockIDevice = Mockito.mock(IDevice.class);
        when(mMockTestDevice.getIDevice()).thenReturn(mockIDevice);
        CommandResult failureResult = new CommandResult(CommandStatus.FAILED);
        failureResult.setStdout("");
        when(mMockTestDevice.executeShellV2CommandNoRecovery(
                        Mockito.eq("cat /proc/uptime"),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS)))
                .thenReturn(failureResult);

        long now = System.currentTimeMillis();
        mBackgroundAction.setLastInterruptionTime(now - 3000);
        String separator = mBackgroundAction.createSeparator(false);
        assertFalse(
                "Separator should not contain device uptime on failure",
                separator.contains("device uptime"));
        assertTrue(
                "Separator should still contain gap",
                separator.contains("gap: 3s"));
    }

    /** Test that createSeparator skips querying uptime for StubDevice. */
    @Test
    public void testCreateSeparator_resumedWithUptime_stubDevice() throws Exception {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        StubDevice stubDevice = Mockito.mock(StubDevice.class);
        when(mMockTestDevice.getIDevice()).thenReturn(stubDevice);

        long now = System.currentTimeMillis();
        mBackgroundAction.setLastInterruptionTime(now - 3000);
        String separator = mBackgroundAction.createSeparator(false);
        assertFalse(
                "Separator should not contain device uptime for StubDevice",
                separator.contains("device uptime"));
        Mockito.verify(mMockTestDevice, Mockito.never())
                .executeShellV2CommandNoRecovery(
                        Mockito.eq("cat /proc/uptime"),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS));
    }

    /** Test that createSeparator gracefully handles exceptions thrown when querying uptime. */
    @Test
    public void testCreateSeparator_resumedWithUptime_exceptionThrown() throws Exception {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        IDevice mockIDevice = Mockito.mock(IDevice.class);
        when(mMockTestDevice.getIDevice()).thenReturn(mockIDevice);
        when(mMockTestDevice.executeShellV2CommandNoRecovery(
                        Mockito.eq("cat /proc/uptime"),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS)))
                .thenThrow(new IOException("ADB connection reset"));

        long now = System.currentTimeMillis();
        mBackgroundAction.setLastInterruptionTime(now - 3000);
        String separator = mBackgroundAction.createSeparator(false);
        assertFalse(
                "Separator should not contain device uptime on exception",
                separator.contains("device uptime"));
        assertTrue(
                "Separator should still contain gap",
                separator.contains("gap: 3s"));
    }

    /** Test that createSeparator includes note about duplicate logs even without interruption timestamp. */
    @Test
    public void testCreateSeparator_resumedWithoutInterruption() {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all", "logcat", mMockTestDevice, mMockReceiver, 0);
        String separator = mBackgroundAction.createSeparator(false);
        assertTrue(
                "Separator should contain command string",
                separator.contains("cmd: 'logcat -b all'"));
        assertTrue(
                "Separator should contain 'resumed at'",
                separator.contains("resumed at "));
        assertFalse(
                "Separator should not contain 'interrupted at'",
                separator.contains("interrupted at "));
        assertTrue(
                "Separator should contain note about potential duplicate logs",
                separator.contains("note: logs may contain duplicate buffer content"));
    }

    /** Test that createSeparator accurately reflects subsequent command on resume. */
    @Test
    public void testCreateSeparator_subsequentCommand() {
        mBackgroundAction =
                new BackgroundDeviceAction(
                        "logcat -b all -T 150", "logcat", mMockTestDevice, mMockReceiver, 0);
        mBackgroundAction.setSubsequentCommand("logcat -b all");

        String initialSeparator = mBackgroundAction.createSeparator(true);
        assertTrue(
                "Initial separator should contain initial command",
                initialSeparator.contains("cmd: 'logcat -b all -T 150'"));

        String resumeSeparator = mBackgroundAction.createSeparator(false);
        assertTrue(
                "Resume separator should contain subsequent command",
                resumeSeparator.contains("cmd: 'logcat -b all'"));
    }

    /** Test that running the background action records the interruption timestamp on exception. */
    @Test
    public void testRun_recordsInterruptionTimestampOnException() throws Exception {
        String action = "";
        when(mMockTestDevice.getDeviceState()).thenReturn(mDeviceState);
        doThrow(new IOException())
                .when(mMockTestDevice)
                .executeShellV2CommandNoRecovery(
                        Mockito.eq(action),
                        Mockito.same(mMockReceiver),
                        Mockito.anyLong(),
                        Mockito.eq(TimeUnit.MILLISECONDS));

        final long[] interruptionTimeInRecovery = new long[1];
        mBackgroundAction =
                new BackgroundDeviceAction(action, "desc", mMockTestDevice, mMockReceiver, 0) {
                    @Override
                    protected void waitForDeviceRecovery(String exceptionType) {
                        if (interruptionTimeInRecovery[0] == 0) {
                            interruptionTimeInRecovery[0] = getLastInterruptionTime();
                        }
                        mDeviceState = TestDeviceState.NOT_AVAILABLE;
                    }
                };
        assertEquals(0, mBackgroundAction.getLastInterruptionTime());
        mBackgroundAction.start();
        RunUtil.getDefault().sleep(SHORT_WAIT_TIME_MS);
        mBackgroundAction.cancel();
        mBackgroundAction.join(JOIN_WAIT_TIME_MS);
        mBackgroundAction.interrupt();
        assertTrue(
                "Interruption time should be recorded when command fails",
                interruptionTimeInRecovery[0] > 0);
    }

}
