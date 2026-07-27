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

import com.android.resultdb.proto.WorkUnit;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IConfigurationReceiver;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.resultdb.IRecorderClient;
import com.android.tradefed.result.resultdb.RecorderClient;
import com.android.tradefed.result.resultdb.ResultDBUtil;
import com.android.tradefed.util.UniqueMultiMap;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import com.google.protobuf.FieldMask;
import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A target preparer that extracts rich metadata from a ChromeOS device (DUT) and uploads it as
 * inherited properties to the ResultDB work unit.
 */
@OptionClass(alias = "cros-rich-metadata-preparer")
public class CrosRichMetadataPreparer extends BaseTargetPreparer
    implements IConfigurationReceiver {

  private static final Pattern GSC_RO_PATTERN =
      Pattern.compile("^\\s*RO\\s+(\\S+)", Pattern.MULTILINE);
  private static final Pattern GSC_RW_PATTERN =
      Pattern.compile("^\\s*RW\\s+(\\S+)", Pattern.MULTILINE);

  private IConfiguration mConfiguration;

  @Override
  public void setConfiguration(IConfiguration configuration) {
    mConfiguration = configuration;
  }

  @Override
  public void setUp(TestInformation testInfo) throws DeviceNotAvailableException {
    if (isDisabled()) {
      return;
    }
    ITestDevice device = testInfo.getDevice();
    Struct.Builder metadataBuilder = Struct.newBuilder();

    metadataBuilder.putFields(
        "test_harness", Value.newBuilder().setStringValue("Tradefed").build());

    if (mConfiguration != null) {
      UniqueMultiMap<String, String> invocationData =
          mConfiguration.getCommandOptions().getInvocationData();
      if (invocationData.containsKey("ufs_zone")) {
        List<String> values = invocationData.get("ufs_zone");
        if (values != null && !values.isEmpty()) {
          metadataBuilder.putFields(
              "ufs_zone", Value.newBuilder().setStringValue(values.get(0)).build());
        }
      }
    }
    metadataBuilder.putFields(
        "ap_ro_fwid",
        Value.newBuilder().setStringValue(getCrossystemKey(device, "ro_fwid")).build());
    metadataBuilder.putFields(
        "ap_rw_fwid", Value.newBuilder().setStringValue(getCrossystemKey(device, "fwid")).build());

    String ecVersionOutput = executeCommand(device, "ectool version");
    metadataBuilder.putFields(
        "ec_ro_fwid",
        Value.newBuilder().setStringValue(getEcResult(ecVersionOutput, "RO cros fwid")).build());
    metadataBuilder.putFields(
        "ec_rw_fwid",
        Value.newBuilder().setStringValue(getEcResult(ecVersionOutput, "RW cros fwid")).build());

    String gscVersionOutput = executeCommand(device, "gsctool -a -f");
    metadataBuilder.putFields(
        "gsc_ro_version",
        Value.newBuilder().setStringValue(getGscResult(gscVersionOutput, GSC_RO_PATTERN)).build());
    metadataBuilder.putFields(
        "gsc_rw_version",
        Value.newBuilder().setStringValue(getGscResult(gscVersionOutput, GSC_RW_PATTERN)).build());

    Struct metadata = metadataBuilder.build();
    uploadMetadataToResultDb(testInfo.getContext(), metadata);
  }

  private void uploadMetadataToResultDb(IInvocationContext context, Struct metadata) {
    String rootInvocationId = context.getAttribute("resultdb_root_invocation_id");
    String workUnitId = context.getAttribute("resultdb_work_unit_id");
    String workUnitUpdateToken = context.getAttribute("resultdb_work_unit_update_token");

    if (Strings.isNullOrEmpty(rootInvocationId)
        || Strings.isNullOrEmpty(workUnitId)
        || Strings.isNullOrEmpty(workUnitUpdateToken)) {
      CLog.w(
          "ResultDB tokens are missing in context. Skipping metadata upload. "
              + "rootInvocationId: %s, workUnitId: %s, workUnitUpdateToken: %s",
          rootInvocationId, workUnitId, workUnitUpdateToken);
      return;
    }

    String workUnitName = ResultDBUtil.makeWorkUnitName(rootInvocationId, workUnitId);
    WorkUnit workUnitUpdate =
        WorkUnit.newBuilder().setName(workUnitName).setInheritedProperties(metadata).build();

    String buildEnvironment = context.getAttribute("android-build-environment");
    boolean isStaging = !Objects.equals(buildEnvironment, "prod");

    try (IRecorderClient recorder =
        createRecorderClient(rootInvocationId, workUnitUpdateToken, isStaging)) {
      recorder.updateWorkUnit(
          workUnitUpdate, FieldMask.newBuilder().addPaths("inherited_properties").build());
      CLog.i("Uploaded rich metadata to ResultDB work unit: %s", workUnitName);
    } catch (Exception e) {
      CLog.e("Failed to upload metadata to ResultDB", e);
    }
  }

  @VisibleForTesting
  IRecorderClient createRecorderClient(
      String rootInvocationId, String updateToken, boolean isStaging) {
    return RecorderClient.create(rootInvocationId, updateToken, isStaging);
  }

  @Override
  public void tearDown(TestInformation testInfo, Throwable e) {
    // no-op
  }

  private String getCrossystemKey(ITestDevice device, String key)
      throws DeviceNotAvailableException {
    return executeCommand(device, "crossystem " + key);
  }

  private static String getEcResult(String versionOutput, String prefix) {
    if (versionOutput == null) {
      return "";
    }
    for (String line : versionOutput.split("\n")) {
      if (line.contains(prefix)) {
        String[] parts = line.split(":", 2);
        if (parts.length == 2) {
          return parts[1].trim();
        }
      }
    }
    return "";
  }

  private static String getGscResult(String gscOutput, Pattern pattern) {
    if (gscOutput == null) {
      return "";
    }
    Matcher matcher = pattern.matcher(gscOutput);
    if (matcher.find()) {
      return matcher.group(1).trim();
    }
    return "";
  }

  private String executeCommand(ITestDevice device, String cmd) throws DeviceNotAvailableException {
    String output = device.executeShellCommand(cmd);
    return output == null ? "" : output.trim();
  }
}
