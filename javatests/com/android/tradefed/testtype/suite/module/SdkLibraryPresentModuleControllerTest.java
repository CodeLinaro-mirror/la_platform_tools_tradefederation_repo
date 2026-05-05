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
package com.android.tradefed.testtype.suite.module;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.when;

import com.android.ddmlib.IDevice;
import com.android.tradefed.config.ConfigurationDef;
import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.testtype.suite.ModuleDefinition;
import com.android.tradefed.testtype.suite.module.IModuleController.RunStrategy;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Set;

/** Unit tests for {@link SdkLibraryPresentModuleController}. */
@RunWith(JUnit4.class)
public class SdkLibraryPresentModuleControllerTest {
    private static final String LIBRARY_A = "library.a";
    private static final String LIBRARY_B = "library.b";

    private SdkLibraryPresentModuleController mController;
    private IInvocationContext mContext;
    @Mock ITestDevice mMockDevice;
    @Mock IDevice mMockIDevice;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mController = new SdkLibraryPresentModuleController();
        mContext = new InvocationContext();
        mContext.addAllocatedDevice(ConfigurationDef.DEFAULT_DEVICE_NAME, mMockDevice);
        mContext.addInvocationAttribute(ModuleDefinition.MODULE_NAME, "module1");
    }

    @Test
    public void testDeviceHasRequiredLibrary()
            throws DeviceNotAvailableException, ConfigurationException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getSystemSdkLibraries()).thenReturn(Set.of(LIBRARY_A, LIBRARY_B));

        OptionSetter setter = new OptionSetter(mController);
        setter.setOptionValue("required-sdk-library", LIBRARY_A);
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.RUN);
    }

    @Test
    public void testDeviceDoesNotHaveRequiredLibrary()
            throws DeviceNotAvailableException, ConfigurationException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getSystemSdkLibraries()).thenReturn(Set.of(LIBRARY_B));

        OptionSetter setter = new OptionSetter(mController);
        setter.setOptionValue("required-sdk-library", LIBRARY_A);
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.FULL_MODULE_BYPASS);
    }
}
