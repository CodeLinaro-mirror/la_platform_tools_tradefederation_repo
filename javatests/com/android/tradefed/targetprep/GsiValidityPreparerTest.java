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

import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static com.android.tradefed.targetprep.GsiValidityPreparer.GSI_INIT_RC_PATH;

import com.android.ddmlib.IDevice;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.command.remote.DeviceDescriptor;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.device.StubDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.invoker.TestInformation;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/** Unit Tests for {@link GsiValidityPreparer}. */
@RunWith(JUnit4.class)
public class GsiValidityPreparerTest {

  private GsiValidityPreparer mPreparer;
  @Mock ITestDevice mMockDevice;
  @Mock IDevice mMockIDevice;
  @Mock IBuildInfo mMockBuildInfo;
  private TestInformation mTestInfo;

  @Before
  public void setUp() {
    MockitoAnnotations.openMocks(this);

    mPreparer = new GsiValidityPreparer();

    when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);

    IInvocationContext context = new InvocationContext();
    context.addAllocatedDevice("device", mMockDevice);
    context.addDeviceBuildInfo("device", mMockBuildInfo);
    mTestInfo = TestInformation.newBuilder().setInvocationContext(context).build();
  }

  @Test
  public void testSetUp_gsiDevice() throws Exception {
    when(mMockDevice.doesFileExist(GSI_INIT_RC_PATH)).thenReturn(true);

    mPreparer.setUp(mTestInfo);

    verify(mMockDevice, times(1)).doesFileExist(GSI_INIT_RC_PATH);
  }

  @Test(expected = TargetSetupError.class)
  public void testSetUp_nonGsiDevice() throws Exception {
    when(mMockDevice.doesFileExist(GSI_INIT_RC_PATH)).thenReturn(false);
    DeviceDescriptor descriptor =
        new DeviceDescriptor("serial", false, null, null, null, null, null, null);
    when(mMockDevice.getDeviceDescriptor()).thenReturn(descriptor);

    mPreparer.setUp(mTestInfo);
  }

  @Test
  public void testSetUp_nonGsiDevice_skipGsiValidation() throws Exception {
    when(mMockDevice.doesFileExist(GSI_INIT_RC_PATH)).thenReturn(false);
    OptionSetter setter = new OptionSetter(mPreparer);
    setter.setOptionValue("skip-gsi-validation", "true");

    mPreparer.setUp(mTestInfo);

    verify(mMockDevice, never()).doesFileExist(anyString());
  }

  @Test
  public void testSetUp_stubDevice() throws Exception {
    StubDevice stubDevice = new StubDevice("stub");
    when(mMockDevice.getIDevice()).thenReturn(stubDevice);

    mPreparer.setUp(mTestInfo);

    verify(mMockDevice, never()).doesFileExist(anyString());
  }
}