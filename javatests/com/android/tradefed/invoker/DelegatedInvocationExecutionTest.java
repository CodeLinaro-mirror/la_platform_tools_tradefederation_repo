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
package com.android.tradefed.invoker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.android.tradefed.command.CommandOptions;
import com.android.tradefed.config.ConfigurationDef;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.proxy.TradefedDelegator;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.proto.StreamProtoReceiver;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.IRunUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Unit tests for {@link DelegatedInvocationExecution}. */
@RunWith(JUnit4.class)
public class DelegatedInvocationExecutionTest {

    private DelegatedInvocationExecution mExecution;
    private TestInformation mTestInfo;
    private IInvocationContext mContext;
    private IConfiguration mConfig;
    private TradefedDelegator mDelegator;
    private IRunUtil mMockRunUtil;
    private ITestInvocationListener mMockListener;
    private List<String> mCapturedCmdLine;
    private List<String> mCapturedRawCmdLine;

    @Before
    public void setUp() throws Exception {
        mMockRunUtil = mock(IRunUtil.class);
        mMockListener = mock(ITestInvocationListener.class);
        mCapturedCmdLine = new ArrayList<>();
        mCapturedRawCmdLine = new ArrayList<>();

        mExecution =
                new DelegatedInvocationExecution() {
                    @Override
                    protected IRunUtil createRunUtil(
                            int port, IConfiguration config, TradefedDelegator delegator)
                            throws IOException {
                        return mMockRunUtil;
                    }

                    @Override
                    protected StreamProtoReceiver createReceiver(
                            ITestInvocationListener listener, IInvocationContext mainContext)
                            throws IOException {
                        StreamProtoReceiver mockReceiver = mock(StreamProtoReceiver.class);
                        when(mockReceiver.getSocketServerPort()).thenReturn(12345);
                        when(mockReceiver.joinReceiver(anyLong())).thenReturn(true);
                        return mockReceiver;
                    }
                };

        mContext = new InvocationContext();
        mTestInfo = TestInformation.newBuilder().setInvocationContext(mContext).build();

        mConfig = mock(IConfiguration.class);
        mDelegator = mock(TradefedDelegator.class);
        CommandOptions cmdOptions = new CommandOptions();
        when(mConfig.getCommandOptions()).thenReturn(cmdOptions);
        when(mConfig.getConfigurationObject(TradefedDelegator.DELEGATE_OBJECT))
                .thenReturn(mDelegator);

        File rootDir = mock(File.class);
        when(rootDir.exists()).thenReturn(true);
        when(rootDir.isDirectory()).thenReturn(true);
        when(mDelegator.getTfRootDir()).thenReturn(rootDir);
        when(mDelegator.createClasspath()).thenReturn("fake_classpath");

        CommandResult result = new CommandResult(CommandStatus.SUCCESS);
        when(mMockRunUtil.runTimedCmd(anyLong(), any(), any(), any()))
                .thenAnswer(
                        invocation -> {
                            Object[] args = invocation.getArguments();
                            List<String> raw = new ArrayList<>();
                            if (args[3] instanceof String[]) {
                                raw.addAll(Arrays.asList((String[]) args[3]));
                            } else {
                                for (int i = 3; i < args.length; i++) {
                                    raw.add((String) args[i]);
                                }
                            }
                            mCapturedRawCmdLine.addAll(raw);
                            mCapturedCmdLine.addAll(
                                    Arrays.asList(expandArgFiles(raw.toArray(new String[0]))));
                            return result;
                        });
    }

    @Test
    public void testRunTests_cleansSerialsAndPassesNamespaced() throws Throwable {
        // Setup devices in the parent context: device1 (S1) and device2 (S2)
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Setup the delegator command line containing global serials and incorrect namespaced
        // serials
        String[] originalCmd =
                new String[] {
                    "cts",
                    "--serial",
                    "S1",
                    "--serial",
                    "S2",
                    "--{device1}serial",
                    "wrong_serial",
                    "--some-other-option",
                    "value"
                };
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify the captured command line has:
        // - NO global "--serial S1" or "--serial S2"
        // - HAS correct namespaced serials: "--{device1}serial S1" and "--{device2}serial S2"
        // - HAS the other options preserved

        assertFalse(mCapturedCmdLine.contains("--serial"));

        int idxDevice1Serial = mCapturedCmdLine.indexOf("--{device1}serial");
        assertTrue(idxDevice1Serial != -1);
        assertEquals("S1", mCapturedCmdLine.get(idxDevice1Serial + 1));

        int idxDevice2Serial = mCapturedCmdLine.indexOf("--{device2}serial");
        assertTrue(idxDevice2Serial != -1);
        assertEquals("S2", mCapturedCmdLine.get(idxDevice2Serial + 1));

        int idxOtherOption = mCapturedCmdLine.indexOf("--some-other-option");
        assertTrue(idxOtherOption != -1);
        assertEquals("value", mCapturedCmdLine.get(idxOtherOption + 1));
    }

    @Test
    public void testRunTests_defaultDeviceUsesGlobalSerial() throws Throwable {
        ITestDevice defaultDevice = mock(ITestDevice.class);
        when(defaultDevice.getSerialNumber()).thenReturn("DEFAULT_S1");
        when(defaultDevice.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice(ConfigurationDef.DEFAULT_DEVICE_NAME, defaultDevice);
        mContext.addAllocatedDevice("device2", device2);

        String[] originalCmd = new String[] {"cts", "--some-option", "val"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        assertFalse(mCapturedCmdLine.contains("--{DEFAULT_DEVICE}serial"));
        assertFalse(mCapturedCmdLine.contains("--{DEFAULT_DEVICE}:serial"));

        int idxDefaultSerial = mCapturedCmdLine.indexOf("--serial");
        assertTrue(idxDefaultSerial != -1);
        assertEquals("DEFAULT_S1", mCapturedCmdLine.get(idxDefaultSerial + 1));

        int idxDevice2Serial = mCapturedCmdLine.indexOf("--{device2}serial");
        assertTrue(idxDevice2Serial != -1);
        assertEquals("S2", mCapturedCmdLine.get(idxDevice2Serial + 1));
    }

    @Test
    public void testRunTests_cleansSerialsWithEqualSignAndShortOptions() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Setup command line with --serial=S1 and -s S2 format
        String[] originalCmd =
                new String[] {
                    "cts",
                    "--serial=S1",
                    "-s",
                    "S2",
                    "--{device1}serial=wrong_serial",
                    "--some-other-option",
                    "value"
                };
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify serials are correctly cleared and namespaced
        assertFalse(mCapturedCmdLine.contains("--serial=S1"));
        assertFalse(mCapturedCmdLine.contains("-s"));
        assertFalse(mCapturedCmdLine.contains("--{device1}serial=wrong_serial"));

        int s1Count = 0;
        int s2Count = 0;
        for (String arg : mCapturedCmdLine) {
            if ("S1".equals(arg)) {
                s1Count++;
            }
            if ("S2".equals(arg)) {
                s2Count++;
            }
        }
        assertEquals(1, s1Count);
        assertEquals(1, s2Count);

        int idxDevice1Serial = mCapturedCmdLine.indexOf("--{device1}serial");
        assertTrue(idxDevice1Serial != -1);
        assertEquals("S1", mCapturedCmdLine.get(idxDevice1Serial + 1));

        int idxDevice2Serial = mCapturedCmdLine.indexOf("--{device2}serial");
        assertTrue(idxDevice2Serial != -1);
        assertEquals("S2", mCapturedCmdLine.get(idxDevice2Serial + 1));

        int idxOtherOption = mCapturedCmdLine.indexOf("--some-other-option");
        assertTrue(idxOtherOption != -1);
        assertEquals("value", mCapturedCmdLine.get(idxOtherOption + 1));
    }

    @Test
    public void testRunTests_cleansCurlyBraceNamespacedSerials() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Setup command line containing curly brace namespace options: --{device1}serial S1 and
        // --{device2}serial=S2
        String[] originalCmd =
                new String[] {
                    "cts",
                    "--{device1}serial",
                    "wrong_serial_1",
                    "--{device2}serial=wrong_serial_2",
                    "--some-other-option",
                    "value"
                };
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify curly brace namespaced options are cleared
        assertFalse(mCapturedCmdLine.contains("wrong_serial_1"));
        assertFalse(mCapturedCmdLine.contains("--{device2}serial=wrong_serial_2"));

        // Verify correct namespaced options are added
        int idxDevice1Serial = mCapturedCmdLine.indexOf("--{device1}serial");
        assertTrue(idxDevice1Serial != -1);
        assertEquals("S1", mCapturedCmdLine.get(idxDevice1Serial + 1));

        int idxDevice2Serial = mCapturedCmdLine.indexOf("--{device2}serial");
        assertTrue(idxDevice2Serial != -1);
        assertEquals("S2", mCapturedCmdLine.get(idxDevice2Serial + 1));
    }

    @Test
    public void testUserLogCommandLineCleaning() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("3B231FDAP00019");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("63241FDDV0005C");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device3 = mock(ITestDevice.class);
        when(device3.getSerialNumber()).thenReturn("53081FDCR000G8");
        when(device3.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device4 = mock(ITestDevice.class);
        when(device4.getSerialNumber()).thenReturn("29201FDGH00005");
        when(device4.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);
        mContext.addAllocatedDevice("device3", device3);
        mContext.addAllocatedDevice("device4", device4);

        // Exact relevant command line from the user log
        String[] originalCmd =
                new String[] {
                    "google/suite/pts-usb/acroname-hub-4.xml",
                    "--cts-params",
                    "--{device1}serial 3B231FDAP00019",
                    "--cts-params",
                    "--{device2}serial 63241FDDV0005C",
                    "--cts-params",
                    "--{device3}serial 53081FDCR000G8",
                    "--cts-params",
                    "--{device4}serial 29201FDGH00005",
                    "--{device1}serial",
                    "3B231FDAP00019",
                    "--{device2}serial",
                    "63241FDDV0005C",
                    "--{device3}serial",
                    "53081FDCR000G8",
                    "--{device4}serial",
                    "29201FDGH00005",
                    "--serial",
                    "3B231FDAP00019",
                    "--serial",
                    "63241FDDV0005C",
                    "--serial",
                    "53081FDCR000G8",
                    "--serial",
                    "29201FDGH00005"
                };
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify global --serial are removed
        assertFalse(mCapturedCmdLine.contains("--serial"));
        // Verify that namespaced serial options only appear once in the command line
        int device1SerialCount = 0;
        int device2SerialCount = 0;
        int device3SerialCount = 0;
        int device4SerialCount = 0;
        for (String arg : mCapturedCmdLine) {
            if ("--{device1}serial".equals(arg)) {
                device1SerialCount++;
            }
            if ("--{device2}serial".equals(arg)) {
                device2SerialCount++;
            }
            if ("--{device3}serial".equals(arg)) {
                device3SerialCount++;
            }
            if ("--{device4}serial".equals(arg)) {
                device4SerialCount++;
            }
        }
        assertEquals(1, device1SerialCount);
        assertEquals(1, device2SerialCount);
        assertEquals(1, device3SerialCount);
        assertEquals(1, device4SerialCount);

        // Verify correct namespaced options are added with correct values
        int idxDevice1Serial = mCapturedCmdLine.indexOf("--{device1}serial");
        assertTrue(idxDevice1Serial != -1);
        assertEquals("3B231FDAP00019", mCapturedCmdLine.get(idxDevice1Serial + 1));

        int idxDevice4Serial = mCapturedCmdLine.indexOf("--{device4}serial");
        assertTrue(idxDevice4Serial != -1);
        assertEquals("29201FDGH00005", mCapturedCmdLine.get(idxDevice4Serial + 1));

        // Verify that the --cts-params values are NOT removed (they are preserved)
        assertTrue(mCapturedCmdLine.contains("--{device1}serial 3B231FDAP00019"));
    }

    @Test
    public void testRunTests_singleDeviceDoesNotCleanSerials() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);

        // Setup command line for single device: --serial S1 and some other option
        String[] originalCmd =
                new String[] {"cts", "--serial", "S1", "--some-other-option", "value"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify the command line has been passed as is (not cleaned)
        int idxSerial = mCapturedCmdLine.indexOf("--serial");
        assertTrue(idxSerial != -1);
        assertEquals("S1", mCapturedCmdLine.get(idxSerial + 1));

        int idxOtherOption = mCapturedCmdLine.indexOf("--some-other-option");
        assertTrue(idxOtherOption != -1);
        assertEquals("value", mCapturedCmdLine.get(idxOtherOption + 1));

        assertFalse(mCapturedCmdLine.contains("--{device1}serial"));
    }

    @Test
    public void testRunTests_fallbackToGlobalSerials() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Setup command line with device-config template mapping
        String[] originalCmd =
                new String[] {
                    "cts",
                    "--template:map",
                    "device-config=three-devices",
                    "--serial",
                    "wrong_serial_1",
                    "--serial",
                    "wrong_serial_2",
                    "--some-other-option",
                    "value"
                };
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify that:
        // - Wrong serials are removed
        // - Global serials with correct values are added: "--serial S1" and "--serial S2"
        // - NO namespaced serials are added

        assertFalse(mCapturedCmdLine.contains("wrong_serial_1"));
        assertFalse(mCapturedCmdLine.contains("wrong_serial_2"));
        assertFalse(mCapturedCmdLine.contains("--{device1}serial"));
        assertFalse(mCapturedCmdLine.contains("--{device2}serial"));

        // Verify both serials are present as global serials
        List<String> actualCopy = new ArrayList<>(mCapturedCmdLine);
        int idx = 0;
        List<String> serials = new ArrayList<>();
        while ((idx = actualCopy.indexOf("--serial")) != -1) {
            serials.add(actualCopy.remove(idx + 1));
            actualCopy.remove(idx); // remove "--serial"
        }
        assertEquals(2, serials.size());
        assertTrue(serials.contains("S1"));
        assertTrue(serials.contains("S2"));
    }

    @Test
    public void testRunTests_replicatedSetupUsesGlobalSerials() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Enable replicated setup in command options
        mConfig.getCommandOptions().setReplicateSetup(true);

        String[] originalCmd = new String[] {"cts", "--some-option", "val"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Should fallback to global serials because of replicated setup
        assertFalse(mCapturedCmdLine.contains("--{device1}serial"));
        assertFalse(mCapturedCmdLine.contains("--{device2}serial"));

        // Verify both serials are present as global serials
        List<String> actualCopy = new ArrayList<>(mCapturedCmdLine);
        int idx = 0;
        List<String> serials = new ArrayList<>();
        while ((idx = actualCopy.indexOf("--serial")) != -1) {
            serials.add(actualCopy.remove(idx + 1));
            actualCopy.remove(idx); // remove "--serial"
        }
        assertEquals(2, serials.size());
        assertTrue(serials.contains("S1"));
        assertTrue(serials.contains("S2"));
    }

    @Test
    public void testRunTests_replicateParentSetupArgUsesGlobalSerials() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));
        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        when(device2.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        // Command options does not explicitly have it, but command line arg has
        // --replicate-parent-setup
        mConfig.getCommandOptions().setReplicateSetup(false);

        String[] originalCmd =
                new String[] {"cts", "--replicate-parent-setup", "--some-option", "val"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Should fallback to global serials because of --replicate-parent-setup in args
        assertFalse(mCapturedCmdLine.contains("--{device1}serial"));
        assertFalse(mCapturedCmdLine.contains("--{device2}serial"));

        // Verify both serials are present as global serials
        List<String> actualCopy = new ArrayList<>(mCapturedCmdLine);
        int idx = 0;
        List<String> serials = new ArrayList<>();
        while ((idx = actualCopy.indexOf("--serial")) != -1) {
            serials.add(actualCopy.remove(idx + 1));
            actualCopy.remove(idx); // remove "--serial"
        }
        assertEquals(2, serials.size());
        assertTrue(serials.contains("S1"));
        assertTrue(serials.contains("S2"));
    }

    @Test
    public void testRunTests_fallbackToGlobalSerials_withStubDevice() throws Throwable {
        ITestDevice device1 = mock(ITestDevice.class);
        when(device1.getSerialNumber()).thenReturn("S1");
        when(device1.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        ITestDevice device2 = mock(ITestDevice.class);
        when(device2.getSerialNumber()).thenReturn("S2");
        com.android.tradefed.device.StubDevice mockStub =
                mock(com.android.tradefed.device.StubDevice.class);
        when(device2.getIDevice()).thenReturn(mockStub);

        mContext.addAllocatedDevice("device1", device1);
        mContext.addAllocatedDevice("device2", device2);

        String[] originalCmd = new String[] {"cts", "--some-option", "val"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Should fallback to global serials because device2 is a stub
        assertFalse(mCapturedCmdLine.contains("--{device1}serial"));
        assertFalse(mCapturedCmdLine.contains("--{device2}serial"));

        // Verify both serials are present as global serials
        List<String> actualCopy = new ArrayList<>(mCapturedCmdLine);
        int idx = 0;
        List<String> serials = new ArrayList<>();
        while ((idx = actualCopy.indexOf("--serial")) != -1) {
            serials.add(actualCopy.remove(idx + 1));
            actualCopy.remove(idx); // remove "--serial"
        }
        assertEquals(2, serials.size());
        assertTrue(serials.contains("S1"));
        assertTrue(serials.contains("S2"));
    }

    @Test
    public void testRunTests_usesArgFile() throws Throwable {
        ITestDevice defaultDevice = mock(ITestDevice.class);
        when(defaultDevice.getSerialNumber()).thenReturn("DEFAULT_S1");
        when(defaultDevice.getIDevice()).thenReturn(mock(com.android.ddmlib.IDevice.class));

        mContext.addAllocatedDevice(ConfigurationDef.DEFAULT_DEVICE_NAME, defaultDevice);

        String[] originalCmd = new String[] {"cts", "--some-option", "val"};
        when(mDelegator.getCommandLine()).thenReturn(originalCmd);

        mExecution.runTests(mTestInfo, mConfig, mMockListener);

        // Verify that java was invoked with @<argFile>
        assertEquals(2, mCapturedRawCmdLine.size());
        assertTrue(mCapturedRawCmdLine.get(0).endsWith("java"));
        assertTrue(mCapturedRawCmdLine.get(1).startsWith("@"));

        // Verify the content inside the argfile
        File argFile = new File(mCapturedRawCmdLine.get(1).substring(1));
        assertTrue(argFile.exists());
        String content = FileUtil.readStringFromFile(argFile);
        assertTrue(content.contains("-cp"));
        assertTrue(content.contains("fake_classpath"));
        assertTrue(content.contains("com.android.tradefed.command.CommandRunner"));
        assertTrue(content.contains("cts"));
        assertTrue(content.contains("--some-option"));
        assertTrue(content.contains("val"));
        assertTrue(content.contains("-Djdk.util.zip.disableZip64ExtraFieldValidation=true"));
        assertTrue(content.contains("-Djdk.xml.entityExpansionLimit=10000"));
    }

    private static String[] expandArgFiles(String[] cmd) throws IOException {
        List<String> expanded = new ArrayList<>();
        for (String arg : cmd) {
            if (arg.startsWith("@")) {
                File argFile = new File(arg.substring(1));
                if (argFile.exists()) {
                    String content = FileUtil.readStringFromFile(argFile);
                    String[] lines = content.split("\r?\n");
                    for (String line : lines) {
                        if (!line.isEmpty()) {
                            if (line.startsWith("\"") && line.endsWith("\"")) {
                                line = line.substring(1, line.length() - 1);
                            }
                            line = line.replace("\\\"", "\"").replace("\\\\", "\\");
                            expanded.add(line);
                        }
                    }
                } else {
                    expanded.add(arg);
                }
            } else {
                expanded.add(arg);
            }
        }
        return expanded.toArray(new String[0]);
    }
}
