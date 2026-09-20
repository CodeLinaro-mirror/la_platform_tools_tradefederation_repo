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
package com.android.tradefed.invoker.tracing;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.IRunUtil;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;

import perfetto.protos.PerfettoTrace.TrackEvent;

import java.util.Map;

/** Unit tests for {@link UsbDisconnectTracer}. */
@RunWith(JUnit4.class)
public class UsbDisconnectTracerTest {

    @Before
    public void setUp() {
        UsbDisconnectTracer.setDisableSudo(false);
        UsbDisconnectTracer.setDisable(false);
    }

    @After
    public void tearDown() {
        UsbDisconnectTracer.setDisableSudo(false);
        UsbDisconnectTracer.setDisable(false);
    }

    @Test
    public void testTraceUsbDisconnectInternal_success() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        CommandResult fakeRes = new CommandResult();
        fakeRes.setStatus(CommandStatus.SUCCESS);
        fakeRes.setStdout("fake dmesg output");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("sudo"), eq("-n"), eq("dmesg")))
                .thenReturn(fakeRes);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial1", mockRunUtil);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("hardware_fault"),
                        eq("device_drop_detected"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_INSTANT),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertEquals("success", args.get("dmesg_status"));
        assertEquals("unknown", args.get("dmesg_usb_error"));
        assertEquals("serial1", args.get("serial"));
        assertEquals("fake dmesg output", args.get("dmesg_output"));
    }

    @Test
    public void testTraceUsbDisconnectInternal_sudoFailed_fallbackSuccess() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        CommandResult sudoFailedRes = new CommandResult();
        sudoFailedRes.setStatus(CommandStatus.FAILED);
        sudoFailedRes.setStderr("sudo: a password is required");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("sudo"), eq("-n"), eq("dmesg")))
                .thenReturn(sudoFailedRes);

        CommandResult fallbackRes = new CommandResult();
        fallbackRes.setStatus(CommandStatus.SUCCESS);
        fallbackRes.setStdout("fallback dmesg output");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("dmesg"))).thenReturn(fallbackRes);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial1", mockRunUtil);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("hardware_fault"),
                        eq("device_drop_detected"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_INSTANT),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertEquals("success", args.get("dmesg_status"));
        assertEquals("fallback dmesg output", args.get("dmesg_output"));
    }

    @Test
    public void testTraceUsbDisconnectInternal_disableSudo_success() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        UsbDisconnectTracer.setDisableSudo(true);

        CommandResult fakeRes = new CommandResult();
        fakeRes.setStatus(CommandStatus.SUCCESS);
        fakeRes.setStdout("direct dmesg output");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("dmesg"))).thenReturn(fakeRes);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial1", mockRunUtil);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("hardware_fault"),
                        eq("device_drop_detected"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_INSTANT),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertEquals("success", args.get("dmesg_status"));
        assertEquals("direct dmesg output", args.get("dmesg_output"));
        verify(mockRunUtil, never()).runTimedCmd(anyLong(), eq("sudo"), eq("-n"), eq("dmesg"));
    }

    @Test
    public void testTraceUsbDisconnectInternal_disabled() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        UsbDisconnectTracer.setDisable(true);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial1", mockRunUtil);

        verifyNoInteractions(mockTrace);
        verifyNoInteractions(mockRunUtil);
    }

    @Test
    public void testTraceUsbDisconnectInternal_permissionDenied() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        CommandResult fakeRes = new CommandResult();
        fakeRes.setStatus(CommandStatus.FAILED);
        fakeRes.setStderr("dmesg: read kernel buffer failed: Operation not permitted");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("sudo"), eq("-n"), eq("dmesg")))
                .thenReturn(fakeRes);
        when(mockRunUtil.runTimedCmd(anyLong(), eq("dmesg"))).thenReturn(fakeRes);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial2", mockRunUtil);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("hardware_fault"),
                        eq("device_drop_detected"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_INSTANT),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertEquals("permission_denied", args.get("dmesg_status"));
        assertEquals(
                "dmesg: read kernel buffer failed: Operation not permitted",
                args.get("dmesg_error"));
    }

    @Test
    public void testTraceUsbDisconnectInternal_otherFailure() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);
        IRunUtil mockRunUtil = mock(IRunUtil.class);

        CommandResult fakeRes = new CommandResult();
        fakeRes.setStatus(CommandStatus.FAILED);
        fakeRes.setStderr("command not found");
        when(mockRunUtil.runTimedCmd(anyLong(), eq("sudo"), eq("-n"), eq("dmesg")))
                .thenReturn(fakeRes);
        when(mockRunUtil.runTimedCmd(anyLong(), eq("dmesg"))).thenReturn(fakeRes);

        UsbDisconnectTracer.traceUsbDisconnectInternal(mockTrace, "serial3", mockRunUtil);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("hardware_fault"),
                        eq("device_drop_detected"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_INSTANT),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertEquals("failed", args.get("dmesg_status"));
        assertEquals("command not found", args.get("dmesg_error"));
    }

    @Test
    public void testTraceIfUsbDisconnect_noCrash() {
        UsbDisconnectTracer.traceIfUsbDisconnect("12345");
        // Ensure no exception is thrown
    }
}
