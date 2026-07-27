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

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.android.resultdb.proto.WorkUnit;
import com.android.tradefed.command.ICommandOptions;
import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.result.resultdb.IRecorderClient;
import com.android.tradefed.util.UniqueMultiMap;
import com.google.protobuf.FieldMask;
import com.google.protobuf.Struct;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;

/** Unit tests for {@link CrosRichMetadataPreparer}. */
@RunWith(JUnit4.class)
public class CrosRichMetadataPreparerTest {

  @Rule public final MockitoRule mockito = MockitoJUnit.rule();

  private CrosRichMetadataPreparer mPreparer;
  @Mock private ITestDevice mMockDevice;
  @Mock private IRecorderClient mMockRecorder;
  @Mock private IConfiguration mMockConfiguration;
  @Mock private ICommandOptions mMockCommandOptions;
  private UniqueMultiMap<String, String> mInvocationData;
  private TestInformation mTestInfo;
  private IInvocationContext mContext;

  @Before
  public void setUp() throws Exception {
    mPreparer = spy(new CrosRichMetadataPreparer());
    mPreparer.setConfiguration(mMockConfiguration);

    when(mMockConfiguration.getCommandOptions()).thenReturn(mMockCommandOptions);
    mInvocationData = new UniqueMultiMap<>();
    when(mMockCommandOptions.getInvocationData()).thenReturn(mInvocationData);

    doReturn(mMockRecorder)
        .when(mPreparer)
        .createRecorderClient(anyString(), anyString(), anyBoolean());

    when(mMockDevice.executeShellCommand("crossystem ro_fwid")).thenReturn("Google_Brya.14505.0.0");
    when(mMockDevice.executeShellCommand("crossystem fwid")).thenReturn("Google_Brya.14505.0.0");
    when(mMockDevice.executeShellCommand("ectool version"))
        .thenReturn(
            "RO version:    brya_v2.0.1234\n"
                + "RW version:    brya_v2.0.1234\n"
                + "Firmware copy: RO\n"
                + "RO cros fwid:  brya_v2.0.1234-ro\n"
                + "RW cros fwid:  brya_v2.0.1234-rw\n");
    when(mMockDevice.executeShellCommand("gsctool -a -f"))
        .thenReturn(
            "start\n"
                + "target running protocol version 6\n"
                + "keyids: RO 0x4321, RW 0x1234\n"
                + "offsets: backup RO at 0, backup RW at 0x4000\n"
                + "Current versions:\n"
                + "RO 0.0.11\n"
                + "RW 0.3.26\n");

    mContext = new InvocationContext();
    mContext.addAllocatedDevice("device", mMockDevice);
    mTestInfo = TestInformation.newBuilder().setInvocationContext(mContext).build();
  }

  @Test
  public void setUp_skipsUploadIfTokensMissing() throws Exception {
    mPreparer.setUp(mTestInfo);

    // Verify NO upload
    verify(mPreparer, never()).createRecorderClient(anyString(), anyString(), anyBoolean());
  }

  @Test
  public void setUp_uploadsMetadataWhenTokensPresent() throws Exception {
    mContext.addInvocationAttribute("resultdb_root_invocation_id", "root_inv");
    mContext.addInvocationAttribute("resultdb_work_unit_id", "wu_id");
    mContext.addInvocationAttribute("resultdb_work_unit_update_token", "token");
    mContext.addInvocationAttribute("android-build-environment", "prod");

    mPreparer.setUp(mTestInfo);

    // Verify upload
    verify(mPreparer).createRecorderClient("root_inv", "token", false);

    ArgumentCaptor<WorkUnit> workUnitCaptor = ArgumentCaptor.forClass(WorkUnit.class);
    ArgumentCaptor<FieldMask> maskCaptor = ArgumentCaptor.forClass(FieldMask.class);
    verify(mMockRecorder).updateWorkUnit(workUnitCaptor.capture(), maskCaptor.capture());

    WorkUnit wu = workUnitCaptor.getValue();
    assertThat(wu.getName()).isEqualTo("rootInvocations/root_inv/workUnits/wu_id");
    Struct props = wu.getInheritedProperties();
    assertThat(props.getFieldsOrThrow("test_harness").getStringValue()).isEqualTo("Tradefed");
    assertThat(props.getFieldsOrThrow("ap_ro_fwid").getStringValue())
        .isEqualTo("Google_Brya.14505.0.0");
    assertThat(props.getFieldsOrThrow("ap_rw_fwid").getStringValue())
        .isEqualTo("Google_Brya.14505.0.0");
    assertThat(props.getFieldsOrThrow("ec_ro_fwid").getStringValue())
        .isEqualTo("brya_v2.0.1234-ro");
    assertThat(props.getFieldsOrThrow("ec_rw_fwid").getStringValue())
        .isEqualTo("brya_v2.0.1234-rw");
    assertThat(props.getFieldsOrThrow("gsc_ro_version").getStringValue()).isEqualTo("0.0.11");
    assertThat(props.getFieldsOrThrow("gsc_rw_version").getStringValue()).isEqualTo("0.3.26");

    assertThat(maskCaptor.getValue().getPathsList()).containsExactly("inherited_properties");
  }

  @Test
  public void setUp_extractsUfsZone() throws Exception {
    mContext.addInvocationAttribute("resultdb_root_invocation_id", "root_inv");
    mContext.addInvocationAttribute("resultdb_work_unit_id", "wu_id");
    mContext.addInvocationAttribute("resultdb_work_unit_update_token", "token");
    mInvocationData.put("ufs_zone", "ZONE_SATLAB");

    mPreparer.setUp(mTestInfo);

    ArgumentCaptor<WorkUnit> workUnitCaptor = ArgumentCaptor.forClass(WorkUnit.class);
    verify(mMockRecorder).updateWorkUnit(workUnitCaptor.capture(), any());

    Struct props = workUnitCaptor.getValue().getInheritedProperties();
    assertThat(props.getFieldsOrThrow("test_harness").getStringValue()).isEqualTo("Tradefed");
    assertThat(props.getFieldsOrThrow("ufs_zone").getStringValue()).isEqualTo("ZONE_SATLAB");
  }

  @Test
  public void setUp_gscCommandFailsOrEmpty_setsEmptyVersions() throws Exception {
    mContext.addInvocationAttribute("resultdb_root_invocation_id", "root_inv");
    mContext.addInvocationAttribute("resultdb_work_unit_id", "wu_id");
    mContext.addInvocationAttribute("resultdb_work_unit_update_token", "token");
    when(mMockDevice.executeShellCommand("gsctool -a -f")).thenReturn("");

    mPreparer.setUp(mTestInfo);

    ArgumentCaptor<WorkUnit> workUnitCaptor = ArgumentCaptor.forClass(WorkUnit.class);
    verify(mMockRecorder).updateWorkUnit(workUnitCaptor.capture(), any());

    Struct props = workUnitCaptor.getValue().getInheritedProperties();
    assertThat(props.getFieldsOrThrow("gsc_ro_version").getStringValue()).isEmpty();
    assertThat(props.getFieldsOrThrow("gsc_rw_version").getStringValue()).isEmpty();
  }
}
