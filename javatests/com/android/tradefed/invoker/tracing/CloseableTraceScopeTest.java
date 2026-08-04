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
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;

import perfetto.protos.PerfettoTrace.TrackEvent;

import java.util.Map;

/** Unit tests for {@link CloseableTraceScope}. */
@RunWith(JUnit4.class)
public class CloseableTraceScopeTest {

    @Test
    public void testCloseableTraceScope_withArgs() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);

        try (CloseableTraceScope scope = new CloseableTraceScope(mockTrace, "testScope")) {
            scope.addArg("file_size_bytes", "1024");
            scope.addArg("pull_duration_ms", "50");
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> argsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(mockTrace)
                .reportTraceEvent(
                        eq("invocation"),
                        eq("testScope"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_SLICE_END),
                        argsCaptor.capture());

        Map<String, String> args = argsCaptor.getValue();
        assertNotNull(args);
        assertEquals("1024", args.get("file_size_bytes"));
        assertEquals("50", args.get("pull_duration_ms"));
    }

    @Test
    public void testCloseableTraceScope_noDebugAnnotation() {
        ActiveTrace mockTrace = mock(ActiveTrace.class);

        try (CloseableTraceScope scope = new CloseableTraceScope(mockTrace, "testScope")) {
            // No annotations added
        }

        verify(mockTrace)
                .reportTraceEvent(
                        eq("invocation"),
                        eq("testScope"),
                        anyInt(),
                        anyString(),
                        eq(TrackEvent.Type.TYPE_SLICE_END),
                        isNull());
    }
}
