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
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.testtype.suite.module.IModuleController.RunStrategy;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/** Unit tests for {@link SkipSystemDriverANGLEModuleController}. */
@RunWith(JUnit4.class)
public class SkipSystemDriverANGLEModuleControllerTest {
    private SkipSystemDriverANGLEModuleController mController;
    private IInvocationContext mContext;
    @Mock private ITestDevice mMockDevice;
    @Mock private IDevice mMockIDevice;
    private static final String RO_HARDWARE_EGL = "ro.hardware.egl";
    private static final String PERSIST_GRAPHICS_EGL = "persist.graphics.egl";

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mController = new SkipSystemDriverANGLEModuleController();
        mContext = new InvocationContext();
        mContext.addAllocatedDevice(ConfigurationDef.DEFAULT_DEVICE_NAME, mMockDevice);
    }

    @Test
    public void testShouldSkipWhenAngleIsDefaultDriver1() throws DeviceNotAvailableException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getProperty(RO_HARDWARE_EGL)).thenReturn("vendor");
        when(mMockDevice.getProperty(PERSIST_GRAPHICS_EGL)).thenReturn("angle");
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.FULL_MODULE_BYPASS);
    }

    @Test
    public void testShouldSkipWhenAngleIsDefaultDriver2() throws DeviceNotAvailableException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getProperty(RO_HARDWARE_EGL)).thenReturn("angle");
        when(mMockDevice.getProperty(PERSIST_GRAPHICS_EGL)).thenReturn("");
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.FULL_MODULE_BYPASS);
    }

    @Test
    public void testShouldRunWhenAngleIsNotDefaultDriver1() throws DeviceNotAvailableException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getProperty(RO_HARDWARE_EGL)).thenReturn("vendor");
        when(mMockDevice.getProperty(PERSIST_GRAPHICS_EGL)).thenReturn("");
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.RUN);
    }

    @Test
    public void testShouldRunWhenAngleIsNotDefaultDriver2() throws DeviceNotAvailableException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getProperty(RO_HARDWARE_EGL)).thenReturn("vendor");
        when(mMockDevice.getProperty(PERSIST_GRAPHICS_EGL)).thenReturn("notangle");
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.RUN);
    }

    @Test
    public void testShouldRunWhenAngleIsNotDefaultDriver3() throws DeviceNotAvailableException {
        when(mMockDevice.getIDevice()).thenReturn(mMockIDevice);
        when(mMockDevice.getProperty(RO_HARDWARE_EGL)).thenReturn("angle");
        when(mMockDevice.getProperty(PERSIST_GRAPHICS_EGL)).thenReturn("notangle");
        assertThat(mController.shouldRunModule(mContext)).isEqualTo(RunStrategy.RUN);
    }
}
