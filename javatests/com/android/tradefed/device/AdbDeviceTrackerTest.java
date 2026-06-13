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

package com.android.tradefed.device;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.android.tradefed.util.IRunUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Unit tests for {@link AdbDeviceTracker}. */
@RunWith(JUnit4.class)
public class AdbDeviceTrackerTest {

    private AdbDeviceTracker mTracker;
    @Mock private IAdbDeviceChangeListener mMockListener;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mTracker = new AdbDeviceTracker("adb");
        mTracker.addListener(mMockListener);
    }

    @Test
    public void testProcessDeviceList_protoText_connected() {
        mTracker.setUseProtoText(true);
        String protoText =
                "device {\n" + "  serial: \"serial1\"\n" + "  state: \"DEVICE\"\n" + "}\n";
        mTracker.processDeviceList(protoText);
        verify(mMockListener).deviceConnected("serial1", "DEVICE");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testProcessDeviceList_protoText_stateChanged() {
        mTracker.setUseProtoText(true);
        // First connect
        String protoText1 =
                "device {\n" + "  serial: \"serial1\"\n" + "  state: \"DEVICE\"\n" + "}\n";
        mTracker.processDeviceList(protoText1);
        verify(mMockListener).deviceConnected("serial1", "DEVICE");

        // Then change state
        String protoText2 =
                "device {\n" + "  serial: \"serial1\"\n" + "  state: \"OFFLINE\"\n" + "}\n";
        mTracker.processDeviceList(protoText2);
        verify(mMockListener).deviceChanged("serial1", "OFFLINE");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testProcessDeviceList_protoText_disconnected() {
        mTracker.setUseProtoText(true);
        // First connect
        String protoText1 =
                "device {\n" + "  serial: \"serial1\"\n" + "  state: \"DEVICE\"\n" + "}\n";
        mTracker.processDeviceList(protoText1);
        verify(mMockListener).deviceConnected("serial1", "DEVICE");

        // Then disconnect (empty update)
        mTracker.processDeviceList("");
        verify(mMockListener).deviceDisconnected("serial1");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testProcessDeviceList_plainText_connected() {
        mTracker.setUseProtoText(false);
        String plainText = "serial1\tdevice\n";
        mTracker.processDeviceList(plainText);
        verify(mMockListener).deviceConnected("serial1", "device");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testProcessDeviceList_plainText_stateChanged() {
        mTracker.setUseProtoText(false);
        // First connect
        String plainText1 = "serial1\tdevice\n";
        mTracker.processDeviceList(plainText1);
        verify(mMockListener).deviceConnected("serial1", "device");

        // Then change state
        String plainText2 = "serial1\toffline\n";
        mTracker.processDeviceList(plainText2);
        verify(mMockListener).deviceChanged("serial1", "offline");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testProcessDeviceList_plainText_disconnected() {
        mTracker.setUseProtoText(false);
        // First connect
        String plainText1 = "serial1\tdevice\n";
        mTracker.processDeviceList(plainText1);
        verify(mMockListener).deviceConnected("serial1", "device");

        // Then disconnect (empty update)
        mTracker.processDeviceList("");
        verify(mMockListener).deviceDisconnected("serial1");
        verifyNoMoreInteractions(mMockListener);
    }

    @Test
    public void testAddRemoveListener() {
        IAdbDeviceChangeListener listener1 = mock(IAdbDeviceChangeListener.class);
        IAdbDeviceChangeListener listener2 = mock(IAdbDeviceChangeListener.class);
        mTracker.addListener(listener1);
        mTracker.addListener(listener2);

        // Remove listener 1
        mTracker.removeListener(listener1);

        // Process device list
        mTracker.setUseProtoText(true);
        String protoText = "device {\n  serial: \"serial1\"\n  state: \"DEVICE\"\n}\n";
        mTracker.processDeviceList(protoText);

        // Verify listener 2 received the event, but listener 1 did not
        verify(listener2).deviceConnected("serial1", "DEVICE");
        verifyNoMoreInteractions(listener1);
    }

    @Test
    public void testRun_streamParsing() throws Exception {
        IRunUtil mockRunUtil = mock(IRunUtil.class);
        Process mockProcess = mock(Process.class);
        AdbDeviceTracker tracker = new AdbDeviceTracker("adb", mockRunUtil);

        CountDownLatch latch = new CountDownLatch(1);
        IAdbDeviceChangeListener listener =
                new IAdbDeviceChangeListener() {
                    @Override
                    public void deviceConnected(String serial, String state) {
                        if ("serial_async".equals(serial) && "DEVICE".equals(state)) {
                            latch.countDown();
                        }
                    }

                    @Override
                    public void deviceChanged(String serial, String newState) {}

                    @Override
                    public void deviceDisconnected(String serial) {}
                };
        tracker.addListener(listener);

        PipedOutputStream pos = new PipedOutputStream();
        PipedInputStream pis = new PipedInputStream(pos);

        when(mockRunUtil.runCmdInBackground(eq("adb"), eq("track-devices"), eq("--proto-text")))
                .thenReturn(mockProcess);
        when(mockProcess.getInputStream()).thenReturn(pis);
        when(mockProcess.isAlive()).thenReturn(true);

        Thread thread = new Thread(tracker);
        thread.start();

        try {
            String message = "device {\n  serial: \"serial_async\"\n  state: \"DEVICE\"\n}\n";
            byte[] payload = message.getBytes(StandardCharsets.UTF_8);
            String prefix = String.format("%04X", payload.length);

            pos.write(prefix.getBytes(StandardCharsets.US_ASCII));
            pos.write(payload);
            pos.flush();

            // Wait for latch to countdown
            assertTrue("Listener was not called in time", latch.await(5, TimeUnit.SECONDS));
        } finally {
            tracker.stop();
            pos.close();
            thread.join(2000);
        }
    }
}
