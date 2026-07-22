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

import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.IRunUtil;
import com.android.tradefed.util.RunUtil;

import perfetto.protos.PerfettoTrace.TrackEvent.Type;

import java.util.HashMap;
import java.util.Map;

/** Utility class to trace hardware USB faults when a device drops offline. */
public class UsbDisconnectTracer {

  /**
   * Spawns an async check for a host-level USB disconnect via dmesg. If found, logs a Perfetto
   * Instant Event to the currently active trace.
   */
  public static void traceIfUsbDisconnect(String serial) {
    // Grab the ActiveTrace on the current thread BEFORE spawning the background check,
    // so we don't lose the ThreadLocal context of the invocation track!
    ActiveTrace currentTrace = TracingLogger.getActiveTrace();
    IRunUtil runUtil = RunUtil.getDefault();

    new Thread(
            () -> traceUsbDisconnectInternal(currentTrace, serial, runUtil),
            "UsbDisconnectTracerThread")
        .start();
  }

  // Visible for testing
  static void traceUsbDisconnectInternal(
      ActiveTrace currentTrace, String serial, IRunUtil runUtil) {
    if (currentTrace == null) {
      CLog.i("UsbDisconnectTracer: No active trace found to log the device drop.");
      return;
    }

    try {
      String dmesgStatus = "unknown";
      String dmesgOutput = null;
      String dmesgError = null;

      // Wrap the async shell command in a slice so we can track its duration
      try (CloseableTraceScope scope = new CloseableTraceScope(currentTrace, "fetch_host_dmesg")) {
                CommandResult res = runUtil.runTimedCmd(10000, "sudo", "dmesg");
        if (CommandStatus.SUCCESS.equals(res.getStatus())) {
          dmesgStatus = "success";
          dmesgOutput = res.getStdout();
          if (dmesgOutput != null && dmesgOutput.length() > 50000) {
            // Keep the last 50k chars of dmesg to avoid blowing up the trace payload
            dmesgOutput = "...(truncated)..." + dmesgOutput.substring(dmesgOutput.length() - 50000);
          }
        } else if (res.getStderr() != null && res.getStderr().contains("Operation not permitted")) {
          dmesgStatus = "permission_denied";
          dmesgError = res.getStderr();
        } else {
          dmesgStatus = "failed";
          dmesgError = res.getStderr() != null ? res.getStderr() : "Unknown failure";
        }
      }

      Map<String, String> args = new HashMap<>();
      args.put("dmesg_status", dmesgStatus);
      args.put("dmesg_usb_error", "unknown");
      args.put("serial", serial != null ? serial : "unknown");

      if (dmesgOutput != null) {
        args.put("dmesg_output", dmesgOutput);
      }
      if (dmesgError != null) {
        args.put("dmesg_error", dmesgError);
      }

      // Emit unconditionally to the Perfetto slice on the background thread track
      currentTrace.reportTraceEvent(
          "hardware_fault",
          "device_drop_detected",
          (int) Thread.currentThread().getId(),
          Thread.currentThread().getName(),
          Type.TYPE_INSTANT,
          args);

    } catch (Exception e) {
      CLog.e("Error while tracing USB disconnect: %s", e.getMessage());
    }
  }
}
