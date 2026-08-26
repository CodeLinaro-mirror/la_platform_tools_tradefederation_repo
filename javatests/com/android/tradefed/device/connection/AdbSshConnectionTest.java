/*
 * Copyright (C) 2023 The Android Open Source Project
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
package com.android.tradefed.device.connection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.android.ddmlib.IDevice;
import com.android.ddmlib.IDevice.DeviceState;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Configuration;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.GlobalConfiguration;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.IConfigurableVirtualDevice;
import com.android.tradefed.device.IDeviceStateMonitor;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.NullDevice;
import com.android.tradefed.device.RemoteAvdIDevice;
import com.android.tradefed.device.TestDevice;
import com.android.tradefed.device.TestDeviceOptions;
import com.android.tradefed.device.cloud.AbstractTunnelMonitor;
import com.android.tradefed.device.cloud.GceAvdInfo;
import com.android.tradefed.device.cloud.GceAvdInfo.GceStatus;
import com.android.tradefed.device.cloud.GceLHPTunnelMonitor;
import com.android.tradefed.device.cloud.GceManager;
import com.android.tradefed.device.cloud.GceSshTunnelMonitor;
import com.android.tradefed.device.connection.DefaultConnection.ConnectionBuilder;
import com.android.tradefed.log.ITestLogger;
import com.android.tradefed.result.error.DeviceErrorIdentifier;
import com.android.tradefed.targetprep.TargetSetupError;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.MultiMap;
import com.android.tradefed.util.avd.HostOrchestratorUtil;
import com.android.tradefed.util.avd.OxygenClient;

import com.google.common.net.HostAndPort;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/** Unit tests for {@link AdbSshConnection}. */
@RunWith(JUnit4.class)
public class AdbSshConnectionTest {

    private static final String MOCK_DEVICE_SERIAL = "localhost:1234";
    private static final long WAIT_FOR_TUNNEL_TIMEOUT = 10;

    private AdbSshConnection mConnection;

    private TestDeviceOptions mOptions;
    @Mock TestDevice mMockDevice;
    @Mock TestableConfigurableVirtualDevice mMockIDevice;
    @Mock IDeviceStateMonitor mMockMonitor;
    @Mock IRunUtil mMockRunUtil;
    @Mock IBuildInfo mMockBuildInfo;
    @Mock ITestLogger mMockLogger;
    @Mock GceManager mGceHandler;
    @Mock GceSshTunnelMonitor mGceSshMonitor;
    @Mock GceLHPTunnelMonitor mGceLhpMonitor;
    @Mock ITestDevice mMockTestDevice;
    @Mock GceAvdInfo mMockAvdInfo;
    @Mock File mMockFile;
    @Mock File mMockBugReport;
    @Mock HostOrchestratorUtil mMockHOUtil;
    @Mock OxygenClient mMockClient;
    @Mock Process mMockProcess;

    public static interface TestableConfigurableVirtualDevice
            extends IDevice, IConfigurableVirtualDevice {}

    @BeforeClass
    public static void setUpClass() throws ConfigurationException {
        try {
            GlobalConfiguration.createGlobalConfiguration(new String[] {"empty"});
        } catch (IllegalStateException ignore) {
            // ignore
        }
    }

    @Before
    public void setUp() throws Exception {
        mMockFile = Mockito.mock(File.class);
        mMockBugReport = Mockito.mock(File.class);
        MockitoAnnotations.initMocks(this);
        mOptions = new TestDeviceOptions();
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue(TestDeviceOptions.INSTANCE_TYPE_OPTION, "CUTTLEFISH");
        when(mMockDevice.getSerialNumber()).thenReturn(MOCK_DEVICE_SERIAL);
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        when(mMockDevice.getMonitor()).thenReturn(mMockMonitor);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }
                };
    }

    @After
    public void tearDown() {
        if (mConnection.getGceTunnelMonitor() != null) {
            mConnection.getGceTunnelMonitor().shutdown();
            if (mConnection.getGceTunnelMonitor() instanceof GceSshTunnelMonitor) {
                ((GceSshTunnelMonitor) mConnection.getGceTunnelMonitor()).cleanUp();
            }
        }
    }

    /** Run powerwash() but GceAvdInfo = null. */
    @Test
    public void testPowerwashNoAvdInfo() throws Exception {
        final String expectedException = "Can not get GCE AVD Info. launch GCE first?";

        try {
            mConnection.powerwashGce(null, null);
            fail("Should have thrown an exception");
        } catch (TargetSetupError expected) {
            assertEquals(expectedException, expected.getMessage());
        }
    }

    /** Test powerwash GCE command */
    @Test
    public void testPowerwashGce() throws Exception {
        String instanceUser = "user1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        String powerwashCommand = String.format("/home/%s/bin/powerwash_cvd", instanceUser);
        String avdConnectHost = String.format("%s@127.0.0.1", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(powerwashCommand)))
                .thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, null);
    }

    @Test
    public void testPowerwashGce_minBootTimeout() throws Exception {
        String instanceUser = "user1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        setter.setOptionValue("gce-boot-timeout", "1m");
        String powerwashCommand = String.format("/home/%s/bin/powerwash_cvd", instanceUser);
        String avdConnectHost = String.format("%s@127.0.0.1", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.eq(300000L),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(powerwashCommand)))
                .thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, null);
    }

    @Test
    public void testPowerwashOxygenationDevice() throws Exception {
        String instanceUser = "user1";
        TestDeviceOptions options = Mockito.spy(new TestDeviceOptions());
        OptionSetter setter = new OptionSetter(options);
        setter.setOptionValue("instance-user", instanceUser);
        doReturn(true).when(options).useOxygenationDevice();
        doReturn(false).when(options).useHO();
        when(mMockDevice.getOptions()).thenReturn(options);

        String powerwashCommand = String.format("/home/%s/bin/powerwash_cvd", instanceUser);
        String avdConnectHost = String.format("%s@localhost", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(powerwashCommand),
                        Mockito.eq("--boot_timeout=1800")))
                .thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, null);
    }

    /** Test powerwash cvd in oxygen command */
    @Test
    public void testPowerwashCvdOxygen() throws Exception {
        String instanceUser = "user1";
        mOptions.setAvdDriverBinary(mMockFile);
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        setter.setOptionValue("extra-oxygen-args", "use_cvd", "");
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public HostOrchestratorUtil createHostOrchestratorUtil(GceAvdInfo gceAvdInfo) {
                        return mMockHOUtil;
                    }
                };
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        when(mMockFile.exists()).thenReturn(true);
        when(mMockFile.canExecute()).thenReturn(true);
        when(mMockFile.getAbsolutePath()).thenReturn("a/b/c/script");
        when(mMockAvdInfo.instanceName()).thenReturn("instance");
        when(mMockAvdInfo.getOxygenationDeviceId()).thenReturn("device_id");
        when(mMockAvdInfo.hostAndPort()).thenReturn(HostAndPort.fromString("127.0.0.1"));
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockHOUtil.powerwashGce()).thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, null);
        verify(mMockHOUtil, times(1)).powerwashGce();
    }

    @Test
    public void testPowerwashOxygenGce() throws Exception {
        String instanceUser = "user1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        setter.setOptionValue("use-oxygen", "true");
        String avdConnectHost = String.format("%s@127.0.0.1", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult locateCmdResult = new CommandResult(CommandStatus.SUCCESS);
        locateCmdResult.setStdout("/tmp/cf_dir/bin/powerwash_cvd");
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq("toybox"),
                        Mockito.eq("find"),
                        Mockito.eq("/tmp"),
                        Mockito.eq("-name"),
                        Mockito.eq("powerwash_cvd")))
                .thenReturn(locateCmdResult);
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq("HOME=/tmp/cf_dir"),
                        Mockito.eq("/tmp/cf_dir/bin/powerwash_cvd")))
                .thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, null);
    }

    @Test
    public void testPowerwashMultiInstance() throws Exception {
        String instanceUser = "vsoc-1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        String avdConnectHost = String.format("%s@127.0.0.1", instanceUser);
        String powerwashCvdBinaryPath = "acloud_cf_3/bin/powerwash_cvd";
        String cvdHomeDir = "HOME=/home/vsoc-1/acloud_cf_3";

        when(mMockIDevice.getKnownDeviceIp()).thenReturn("127.0.0.1");
        when(mMockIDevice.getKnownUser()).thenReturn(instanceUser);
        when(mMockIDevice.getDeviceNumOffset()).thenReturn(2);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };

        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromString("127.0.0.1:6922"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.eq("127.0.0.1"),
                        Mockito.eq(instanceUser),
                        Mockito.eq(2),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult powerwashCmdResult = new CommandResult(CommandStatus.SUCCESS);

        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(cvdHomeDir),
                        Mockito.eq(powerwashCvdBinaryPath),
                        Mockito.eq("-instance_num"),
                        Mockito.eq("3")))
                .thenReturn(powerwashCmdResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before powerwash.
        mConnection.initializeConnection();
        mConnection.powerwashGce(instanceUser, 2);
    }

    @Test
    public void testGetRemoteTombstone() throws Exception {
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    boolean fetchRemoteDir(File localDir, String remotePath) {
                        try {
                            FileUtil.createTempFile("tombstone_00", "", localDir);
                            FileUtil.createTempFile("tombstone_01", "", localDir);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                        return true;
                    }
                };
        List<File> tombstones = mConnection.getTombstones();
        try {
            assertEquals(2, tombstones.size());
        } finally {
            for (File f : tombstones) {
                FileUtil.deleteFile(f);
            }
        }
    }

    /**
     * Test that an exception thrown in the parser should be propagated to the top level and should
     * not be caught.
     */
    @Test
    public void testExceptionFromParser() throws Exception {
        final String expectedException =
                "acloud errors: Could not get a valid instance name, check the gce driver's "
                        + "output.The instance may not have booted up at all.\nGCE driver stderr: ";

        String echoFilePath = null;
        try {
            final File echoFile = FileUtil.createTempFile("echo", ".sh");
            echoFilePath = echoFile.getAbsolutePath();
            FileUtil.writeToFile("#!/bin/bash\necho $#", echoFile);
            FileUtil.chmodGroupRWX(echoFile);
            mConnection =
                    new AdbSshConnection(
                            new ConnectionBuilder(
                                    mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                        @Override
                        GceManager getGceHandler() {
                            TestDeviceOptions deviceOptions = new TestDeviceOptions();
                            // Make the command line a no-op.
                            deviceOptions.setAvdDriverBinary(echoFile);
                            return new GceManager(
                                    getDevice().getDeviceDescriptor(),
                                    deviceOptions,
                                    mMockBuildInfo) {};
                        }
                    };

            mConnection.initializeConnection();
            fail("A TargetSetupError should have been thrown");
        } catch (TargetSetupError expected) {
            assertTrue(expected.getMessage().startsWith(expectedException));
        } finally {
            FileUtil.deleteFile(new File(echoFilePath));
        }
    }

    /** Test that in case of BOOT_FAIL, RemoteAndroidVirtualDevice choose to throw exception. */
    @Test
    public void testLaunchGce_bootFail() throws Exception {
        String instanceUser = "user1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        "acloud error",
                        GceStatus.BOOT_FAIL);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));

        try {
            mConnection.initializeConnection();
            fail("Should have thrown an exception");
        } catch (TargetSetupError expected) {
            // expected
        }
    }

    /**
     * Test {@link AdbSshConnection#initializeConnection()} when device is launched and mGceAvdInfo
     * is set.
     */
    @Test
    public void testPreInvocationLaunchedDeviceSetup() throws Exception {
        GceAvdInfo mockGceAvdInfo = Mockito.mock(GceAvdInfo.class);
        ConnectionBuilder builder =
                new ConnectionBuilder(mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger);
        builder.setExistingAvdInfo(mockGceAvdInfo);
        when(mockGceAvdInfo.getStatus()).thenReturn(GceStatus.SUCCESS);
        mConnection =
                new AdbSshConnection(builder) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    protected void launchGce(
                            IBuildInfo buildInfo, MultiMap<String, String> attributes)
                            throws TargetSetupError {
                        fail("Should not launch a Gce because the device should already launched");
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        // Ignore
                    }
                };
        doReturn(true).when(mGceSshMonitor).isTunnelAlive();
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        mConnection.initializeConnection();
        assertEquals(mockGceAvdInfo, mConnection.getAvdInfo());
    }

    /**
     * Test {@link AdbSshConnection#waitForTunnelOnline(long)} return without exception when tunnel
     * is online.
     */
    @Test
    public void testWaitForTunnelOnline() throws Exception {
        doReturn(true).when(mGceSshMonitor).isTunnelAlive();

        mConnection.waitForTunnelOnline(WAIT_FOR_TUNNEL_TIMEOUT);
    }

    /**
     * Test {@link AdbSshConnection#waitForTunnelOnline(long)} throws an exception when the tunnel
     * returns not alive.
     */
    @Test
    public void testWaitForTunnelOnline_notOnline() throws Exception {
        doReturn(false).when(mGceSshMonitor).isTunnelAlive();

        try {
            mConnection.waitForTunnelOnline(WAIT_FOR_TUNNEL_TIMEOUT);
            fail("Should have thrown an exception.");
        } catch (DeviceNotAvailableException expected) {
            // expected.
        }
    }

    /**
     * Test {@link AdbSshConnection#waitForTunnelOnline(long)} throws an exception when the tunnel
     * object is null, meaning something went wrong during its setup.
     */
    @Test
    public void testWaitForTunnelOnline_tunnelTerminated() throws Exception {
        mGceSshMonitor = null;

        try {
            mConnection.waitForTunnelOnline(WAIT_FOR_TUNNEL_TIMEOUT);
            fail("Should have thrown an exception.");
        } catch (DeviceNotAvailableException expected) {
            assertEquals(
                    String.format(
                            "Tunnel did not come back online after %sms", WAIT_FOR_TUNNEL_TIMEOUT),
                    expected.getMessage());
        }
    }

    /** Test snapshot restore GCE command */
    @Test
    public void testSnapshotGce() throws Exception {
        String instanceUser = "user1";
        String snapshotId = "snapshot_user1";
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("instance-user", instanceUser);
        String snapshotPath = String.format("/tmp/%s/snapshots/%s", instanceUser, snapshotId);
        String snapshotCommandPath = String.format("--snapshot_path=%s", snapshotPath);
        String restoreSnapshotCommandPath = String.format("--snapshot_path=%s", snapshotPath);
        String avdConnectHost = String.format("%s@127.0.0.1", instanceUser);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        null,
                        GceStatus.SUCCESS);
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        // Ignore
                    }
                };
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult successCmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(String.format("/home/%s/bin/snapshot_util_cvd", instanceUser)),
                        Mockito.eq("--subcmd=snapshot_take"),
                        Mockito.eq("--force"),
                        Mockito.eq("--auto_suspend"),
                        Mockito.eq(snapshotCommandPath)))
                .thenReturn(successCmdResult);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(String.format("/home/%s/bin/stop_cvd", instanceUser))))
                .thenReturn(successCmdResult);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq(avdConnectHost),
                        Mockito.eq(String.format("/home/%s/bin/launch_cvd", instanceUser)),
                        Mockito.eq(restoreSnapshotCommandPath)))
                .thenReturn(successCmdResult);
        CommandResult adbResult = new CommandResult();
        adbResult.setStatus(CommandStatus.SUCCESS);
        adbResult.setStdout("connected to");
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq("adb"),
                        Mockito.eq("connect"),
                        Mockito.eq(MOCK_DEVICE_SERIAL)))
                .thenReturn(adbResult);
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        // Launch GCE before snapshot restore.
        mConnection.initializeConnection();
        mConnection.snapshotGce(instanceUser, null, snapshotId);
        // TODO: replace "snapshot" with the snapshot_id.
        // TODO: enable restore when restoreSnapshotGce is implemented
        mConnection.restoreSnapshotGce(instanceUser, null, snapshotId);
    }

    /** Test device launched with right kernel when --kernel-build-id is passed. */
    @Test
    public void testVerifyKernel_rightKernel() throws Exception {
        MockitoAnnotations.initMocks(this);
        mOptions = new TestDeviceOptions();
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue(TestDeviceOptions.INSTANCE_TYPE_OPTION, "CUTTLEFISH");
        setter.setOptionValue("gce-driver-param", "--kernel-build-id");
        setter.setOptionValue("gce-driver-param", "10465484");
        when(mMockDevice.getSerialNumber()).thenReturn(MOCK_DEVICE_SERIAL);
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        when(mMockDevice.getMonitor()).thenReturn(mMockMonitor);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }
                };

        when(mMockDevice.executeShellCommand(Mockito.eq("uname -r")))
                .thenReturn("5.15.110-android14-11-00096-g2a75568a6b9d-ab10465484");
        mConnection.verifyKernel();
    }

    /** Test that in case of wrong kernel, RemoteAndroidVirtualDevice choose to throw exception. */
    @Test
    public void testVerifyKernel_wrongKernel() throws Exception {
        MockitoAnnotations.initMocks(this);
        mOptions = new TestDeviceOptions();
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue(TestDeviceOptions.INSTANCE_TYPE_OPTION, "CUTTLEFISH");
        setter.setOptionValue("gce-driver-param", "--kernel-build-id");
        setter.setOptionValue("gce-driver-param", "1234567");
        when(mMockDevice.getSerialNumber()).thenReturn(MOCK_DEVICE_SERIAL);
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        when(mMockDevice.getMonitor()).thenReturn(mMockMonitor);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }
                };

        when(mMockDevice.executeShellCommand(Mockito.eq("uname -r")))
                .thenReturn("5.15.110-android14-11-00096-g2a75568a6b9d-ab10465484");

        try {
            mConnection.verifyKernel();
            fail("A TargetSetupError should have been thrown");
        } catch (TargetSetupError expected) {
            // expected
        }
    }

    /** Test SSH tunnel monitor will be initialized when use-oxygenation-device is False */
    @Test
    public void testCreateGceTunnelMonitor_SSHTunnel() throws Exception {
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };
        mOptions = new TestDeviceOptions();
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue(TestDeviceOptions.INSTANCE_TYPE_OPTION, "CUTTLEFISH");
        setter.setOptionValue("use-oxygenation-device", "false");
        doReturn(HostAndPort.fromHost("127.0.0.1")).when(mMockAvdInfo).hostAndPort();
        mOptions.setSshPrivateKeyPath(mMockFile);
        when(mMockFile.canRead()).thenReturn(true);

        mConnection.createGceTunnelMonitor(mMockTestDevice, mMockBuildInfo, mMockAvdInfo, mOptions);
        assertTrue(mConnection.getGceTunnelMonitor() instanceof GceSshTunnelMonitor);
        GceSshTunnelMonitor sshTunnel = (GceSshTunnelMonitor) mConnection.getGceTunnelMonitor();
        sshTunnel.shutdown();
        sshTunnel.cleanUp();
    }

    /** Test host orchestrator will not be initialized for neither Oxygenation nor Oxygen. */
    @Test
    public void testNoHOCreated() throws Exception {
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }
                };
        mOptions = new TestDeviceOptions();
        mOptions.setAvdDriverBinary(mMockFile);
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue(TestDeviceOptions.INSTANCE_TYPE_OPTION, "CUTTLEFISH");
        setter.setOptionValue("use-oxygenation-device", "false");
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        when(mMockFile.exists()).thenReturn(true);
        when(mMockFile.canExecute()).thenReturn(true);
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        "user", HostAndPort.fromHost("127.0.0.1"), null, null, GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);
        mConnection.initializeConnection();
        assertNull(mConnection.createHostOrchestratorUtil(gceAvd));
    }

    /**
     * Test closeTunnelConnection should not be executed when HostOrchestratorUtil isn't
     * initialized.
     */
    @Test
    public void testCloseTunnelConnectionNoHOCreated() throws Exception {
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };
        mOptions = new TestDeviceOptions();
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("use-oxygenation-device", "true");
        when(mMockDevice.getOptions()).thenReturn(mOptions);
        mConnection.tearDownConnection();
    }

    /** Test device inspection when device fails to boot. */
    @Test
    public void testDeviceInspectionOxygenation() throws Exception {
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    OxygenClient createOxygenClient() {
                        return mMockClient;
                    }
                };
        String instanceUser = "user1";
        mOptions.setAvdDriverBinary(mMockFile);
        OptionSetter setter = new OptionSetter(mOptions);
        setter.setOptionValue("use-oxygenation-device", "true");
        setter.setOptionValue("instance-user", instanceUser);
        when(mMockFile.exists()).thenReturn(true);
        when(mMockFile.canExecute()).thenReturn(true);
        when(mMockFile.getAbsolutePath()).thenReturn("test.jar");
        Mockito.doReturn(1111).when(mMockClient).createServerSocket();
        Mockito.doReturn(true).when(mMockProcess).isAlive();
        Mockito.doReturn(mMockProcess)
                .when(mMockClient)
                .createTunnelViaLHP(
                        Mockito.eq(OxygenClient.LHPTunnelMode.SSH),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any());
        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        instanceUser,
                        HostAndPort.fromHost("127.0.0.1"),
                        null,
                        "acloud error",
                        GceStatus.BOOT_FAIL);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.isNull(),
                        Mockito.isNull(),
                        Mockito.eq(0),
                        Mockito.anyInt(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        OutputStream stdout = null;
        OutputStream stderr = null;
        CommandResult cmdResult = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq("user1@localhost"),
                        Mockito.eq("-p"),
                        Mockito.eq("1111"),
                        Mockito.eq("exit")))
                .thenReturn(cmdResult);
        CommandResult diskSpaceRes = new CommandResult(CommandStatus.SUCCESS);
        diskSpaceRes.setStdout(
                "Filesystem 1024-blocks Used Available Capacity Mounted on\n "
                        + "/dev/sda1 61679704 16567560 41956596 29% /\n");
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq("user1@localhost"),
                        Mockito.eq("-p"),
                        Mockito.eq("1111"),
                        Mockito.eq("df"),
                        Mockito.eq("-P"),
                        Mockito.eq("/")))
                .thenReturn(diskSpaceRes);

        CommandResult processes = new CommandResult(CommandStatus.SUCCESS);
        processes.setStdout(
                "PID USER PR NI VIRT RES SHR S %CPU %MEM TIME+ COMMAND \n"
                    + "1 root 20 0 168240 12880 9196 S 0.0 0.1 0:13.64 /sbin/init\n"
                    + "40 _cvd-ex+ 20 0 168 60 48 S 0.0 0.0 0:00.00 /run_cvd --image_dir=/path/\n"
                    + "40 _cvd-ex+ 20 0 199 26 20 S 0.0 0.2 4:09.24 /netsimd -s"
                    + " {\"dev\":[{\"name\":145+\n"
                    + "40 _cvd-ex+ 20 0 330 14 13 S 0.0 0.1 0:04.34 /openwrt_control_server"
                    + " --grpc_uds_path=/path\n"
                    + "40 _cvd-ex+ 20 0 330 14 13 S 0.0 0.1 0:04.34 /webRTC -group_id=cvd_1\n"
                    + "40 _cvd-ex+ 20 0 330 14 13 S 0.0 0.1 0:04.34 /crosvm --extended-status run\n"
                    + "10 root 20 0 105 1324 0 S 0.0 0.0 0:00.00 nginx: master process"
                    + " /usr/sbin/nginx -g\n");

        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq("user1@localhost"),
                        Mockito.eq("-p"),
                        Mockito.eq("1111"),
                        Mockito.eq("top"),
                        Mockito.eq("-bcn1"),
                        Mockito.eq("-w"),
                        Mockito.eq("512")))
                .thenReturn(processes);

        // Collect syslog
        CommandResult syslogRes = new CommandResult(CommandStatus.SUCCESS);
        syslogRes.setStdout("some random log");
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq("user1@localhost"),
                        Mockito.eq("-p"),
                        Mockito.eq("1111"),
                        Mockito.eq("journalctl"),
                        Mockito.eq("--since"),
                        Mockito.eq("\"30"),
                        Mockito.eq("minutes"),
                        Mockito.eq("ago\"")))
                .thenReturn(syslogRes);

        CommandResult adbRes = new CommandResult(CommandStatus.SUCCESS);
        adbRes.setStdout(
                "List of devices attached\n"
                        + "127.0.0.1:42115 device\n"
                        + "127.0.0.1:42116 device\n"
                        + "127.0.0.1:42117 device\n");
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(),
                        Mockito.eq(stdout),
                        Mockito.eq(stderr),
                        Mockito.eq("ssh"),
                        Mockito.eq("-o"),
                        Mockito.eq("LogLevel=ERROR"),
                        Mockito.eq("-o"),
                        Mockito.eq("UserKnownHostsFile=/dev/null"),
                        Mockito.eq("-o"),
                        Mockito.eq("StrictHostKeyChecking=no"),
                        Mockito.eq("-o"),
                        Mockito.eq("ServerAliveInterval=10"),
                        Mockito.eq("-i"),
                        Mockito.any(),
                        Mockito.eq("user1@localhost"),
                        Mockito.eq("-p"),
                        Mockito.eq("1111"),
                        Mockito.eq("adb"),
                        Mockito.eq("start-server"),
                        Mockito.eq("&&"),
                        Mockito.eq("sleep"),
                        Mockito.eq("5"),
                        Mockito.eq("&&"),
                        Mockito.eq("adb"),
                        Mockito.eq("devices")))
                .thenReturn(adbRes);
        try {
            mConnection.initializeConnection();
            fail("Should have thrown an exception");
        } catch (TargetSetupError expected) {
            // expected
        }
    }

    @Test
    public void testTearDownConnection_preservesHostOrchestratorPort() throws Exception {
        when(mMockIDevice.getHostOrchestratorPort()).thenReturn(17000);
        when(mMockIDevice.getKnownDeviceIp()).thenReturn("127.0.0.1");
        when(mMockIDevice.getDeviceNumOffset()).thenReturn(50);

        AdbSshConnection connection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };

        connection.tearDownConnection();

        ArgumentCaptor<IDevice> captor = ArgumentCaptor.forClass(IDevice.class);
        verify(mMockDevice).setIDevice(captor.capture());

        assertTrue(captor.getValue() instanceof RemoteAvdIDevice);
        RemoteAvdIDevice restoredDevice = (RemoteAvdIDevice) captor.getValue();
        assertEquals(Integer.valueOf(17000), restoredDevice.getHostOrchestratorPort());
    }

    @Test
    public void testInitializeConnection_adbConnectRetrySuccess() throws Exception {
        GceAvdInfo mockGceAvdInfo = Mockito.mock(GceAvdInfo.class);
        ConnectionBuilder builder =
                new ConnectionBuilder(mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger);
        builder.setExistingAvdInfo(mockGceAvdInfo);
        when(mockGceAvdInfo.getStatus()).thenReturn(GceStatus.SUCCESS);
        final int[] adbConnectAttempts = new int[] {0};
        mConnection =
                new AdbSshConnection(builder) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        adbConnectAttempts[0]++;
                        if (adbConnectAttempts[0] == 1) {
                            throw new DeviceNotAvailableException(
                                    "No adb connection after 120000ms.",
                                    serial,
                                    DeviceErrorIdentifier.FAILED_TO_CONNECT_TO_TCP_DEVICE);
                        }
                    }
                };
        doReturn(true).when(mGceSshMonitor).isTunnelAlive();
        // First wait fails (returns null), second wait succeeds (returns mMockIDevice).
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong()))
                .thenReturn(null)
                .thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        mConnection.initializeConnection();
        assertEquals(1, adbConnectAttempts[0]);
    }

    @Test
    public void testInitializeConnection_adbConnectRetryExhausted() throws Exception {
        GceAvdInfo mockGceAvdInfo = Mockito.mock(GceAvdInfo.class);
        ConnectionBuilder builder =
                new ConnectionBuilder(mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger);
        builder.setExistingAvdInfo(mockGceAvdInfo);
        when(mockGceAvdInfo.getStatus()).thenReturn(GceStatus.SUCCESS);
        final int[] adbConnectAttempts = new int[] {0};
        mConnection =
                new AdbSshConnection(builder) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        adbConnectAttempts[0]++;
                        throw new DeviceNotAvailableException(
                                "No adb connection after 120000ms.",
                                serial,
                                DeviceErrorIdentifier.FAILED_TO_CONNECT_TO_TCP_DEVICE);
                    }
                };
        doReturn(true).when(mGceSshMonitor).isTunnelAlive();
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(null);

        try {
            mConnection.initializeConnection();
            fail("Should have thrown DeviceNotAvailableException");
        } catch (DeviceNotAvailableException e) {
            assertEquals("No adb connection after 120000ms.", e.getMessage());
            assertEquals(4, adbConnectAttempts[0]);
        }
    }

    @Test
    public void testInitializeConnection_devicelessRemoteExec() throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockIDevice.getKnownDeviceIp()).thenReturn("10.0.16.199");
        when(mMockIDevice.getKnownUser()).thenReturn("vsoc-50");
        when(mMockIDevice.getDeviceNumOffset()).thenReturn(49);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };

        mConnection.initializeConnection();

        GceAvdInfo avdInfo = mConnection.getAvdInfo();
        assertNotNull(avdInfo);
        assertEquals(GceStatus.SUCCESS, avdInfo.getStatus());
        assertEquals("10.0.16.199", avdInfo.hostAndPort().getHost());
        assertEquals("vsoc-50", avdInfo.getInstanceUser());
        assertEquals(Integer.valueOf(49), avdInfo.getDeviceOffset());
        assertTrue(avdInfo.getSkipDeviceLogCollection());
        assertEquals("vsoc-50", mOptions.getInstanceUser());
        verify(mGceHandler, Mockito.never())
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any());
    }

    @Test
    public void testInitializeConnection_devicelessRemoteExec_nullDeviceWithGceSerial()
            throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockDevice.getSerialNumber()).thenReturn("gce-device-10.0.16.203-17-vsoc-18");
        when(mMockDevice.getIDevice())
                .thenReturn(new NullDevice("gce-device-10.0.16.203-17-vsoc-18"));

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };

        mConnection.initializeConnection();

        GceAvdInfo avdInfo = mConnection.getAvdInfo();
        assertNotNull(avdInfo);
        assertEquals(GceStatus.SUCCESS, avdInfo.getStatus());
        assertEquals("10.0.16.203", avdInfo.hostAndPort().getHost());
        assertEquals("vsoc-18", avdInfo.getInstanceUser());
        assertEquals(Integer.valueOf(17), avdInfo.getDeviceOffset());
        assertTrue(avdInfo.getSkipDeviceLogCollection());
        assertEquals("vsoc-18", mOptions.getInstanceUser());
        verify(mGceHandler, Mockito.never())
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any());
    }

    @Test
    public void testInitializeConnection_devicelessRemoteExec_unparseableSerial_launchesGce()
            throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockDevice.getSerialNumber())
                .thenReturn("avdi-acloud-device-staging-set0-1:gce-device-0");
        RemoteAvdIDevice mockRemoteAvdIDevice = Mockito.mock(RemoteAvdIDevice.class);
        when(mockRemoteAvdIDevice.getState()).thenReturn(DeviceState.ONLINE);
        when(mMockDevice.getIDevice()).thenReturn(mockRemoteAvdIDevice);

        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        "ins-1", HostAndPort.fromHost("127.0.0.1"), null, null, GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        // Ignore
                    }
                };

        mConnection.initializeConnection();

        verify(mGceHandler, times(1))
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
    }

    @Test
    public void testInitializeConnection_devicelessRemoteExec_gcePlaceholderSerial_launchesGce()
            throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockDevice.getSerialNumber()).thenReturn("gce-device-0");
        RemoteAvdIDevice mockRemoteAvdIDevice = Mockito.mock(RemoteAvdIDevice.class);
        when(mockRemoteAvdIDevice.getState()).thenReturn(DeviceState.ONLINE);
        when(mMockDevice.getIDevice()).thenReturn(mockRemoteAvdIDevice);

        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        "ins-1", HostAndPort.fromHost("127.0.0.1"), null, null, GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        // Ignore
                    }
                };

        mConnection.initializeConnection();

        verify(mGceHandler, times(1))
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
    }

    @Test
    public void testTearDownConnection_devicelessRemoteExec() throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockIDevice.getKnownDeviceIp()).thenReturn("10.0.16.199");
        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }
                };

        mConnection.tearDownConnection();

        verify(mGceHandler, Mockito.never()).shutdownGce();
    }

    @Test
    public void testTearDownConnection_devicelessRemoteExec_unparseableSerial_shutsDownGce()
            throws Exception {
        IConfiguration config = new Configuration("test", "test");
        config.getCommandOptions().setRemoteInvocationDeviceless(true);
        when(mMockDevice.getConfiguration()).thenReturn(config);
        when(mMockDevice.getSerialNumber())
                .thenReturn("avdi-acloud-device-staging-set0-1:gce-device-0");
        RemoteAvdIDevice mockRemoteAvdIDevice = Mockito.mock(RemoteAvdIDevice.class);
        when(mockRemoteAvdIDevice.getState()).thenReturn(DeviceState.ONLINE);
        when(mMockDevice.getIDevice()).thenReturn(mockRemoteAvdIDevice);

        GceAvdInfo gceAvd =
                new GceAvdInfo(
                        "ins-1", HostAndPort.fromHost("127.0.0.1"), null, null, GceStatus.SUCCESS);
        doReturn(gceAvd)
                .when(mGceHandler)
                .startGce(
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.any(),
                        Mockito.eq(mMockLogger));
        when(mMockMonitor.waitForDeviceAvailable(Mockito.anyLong())).thenReturn(mMockIDevice);
        when(mMockIDevice.getState()).thenReturn(DeviceState.ONLINE);
        CommandResult cmdFailed = new CommandResult(CommandStatus.FAILED);
        when(mMockRunUtil.runTimedCmd(
                        Mockito.anyLong(), Mockito.any(), Mockito.any(), (String[]) Mockito.any()))
                .thenReturn(cmdFailed);
        when(mMockRunUtil.runTimedCmd(Mockito.anyLong(), (String[]) Mockito.any()))
                .thenReturn(cmdFailed);

        mConnection =
                new AdbSshConnection(
                        new ConnectionBuilder(
                                mMockRunUtil, mMockDevice, mMockBuildInfo, mMockLogger)) {
                    @Override
                    GceManager getGceHandler() {
                        return mGceHandler;
                    }

                    @Override
                    public AbstractTunnelMonitor getGceTunnelMonitor() {
                        return mGceSshMonitor;
                    }

                    @Override
                    void createGceTunnelMonitor(
                            ITestDevice device,
                            IBuildInfo buildInfo,
                            GceAvdInfo gceAvdInfo,
                            TestDeviceOptions deviceOptions) {
                        // Ignore
                    }

                    @Override
                    protected void waitForAdbConnect(String serial, long waitTime)
                            throws DeviceNotAvailableException {
                        // Ignore
                    }
                };

        mConnection.initializeConnection();
        mConnection.tearDownConnection();

        verify(mGceHandler, times(1)).shutdownGce();
    }
}
