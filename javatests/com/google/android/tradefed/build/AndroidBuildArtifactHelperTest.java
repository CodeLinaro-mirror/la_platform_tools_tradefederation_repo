/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.google.android.tradefed.build;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.android.tradefed.result.error.InfraErrorIdentifier;

import com.google.android.ci.build.shadow.api.gax.rpc.ApiException;
import com.google.android.ci.build.shadow.api.gax.rpc.StatusCode;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.IOException;

/** Unit tests for {@link AndroidBuildArtifactHelper} */
@RunWith(JUnit4.class)
public class AndroidBuildArtifactHelperTest {

  @Test
  public void testGetBuildFlavor() {
    assertEquals("flavor", AndroidBuildArtifactHelper.getBuildFlavor("flavor", "linux"));
        assertEquals("flavor", AndroidBuildArtifactHelper.getBuildFlavor("flavor", "linux_arm64"));
    assertEquals("flavor", AndroidBuildArtifactHelper.getBuildFlavor("flavor", "mac"));
    assertEquals("flavor", AndroidBuildArtifactHelper.getBuildFlavor("flavor", "mac_arm64"));
    assertEquals(
        "flavor_something", AndroidBuildArtifactHelper.getBuildFlavor("flavor", "something"));
    assertEquals("flavor", AndroidBuildArtifactHelper.getBuildFlavor("flavor", null));
  }

    @Test
    public void testMapApiException_resourceExhausted() {
        StatusCode mockStatusCode = mock(StatusCode.class);
        when(mockStatusCode.getCode()).thenReturn(StatusCode.Code.RESOURCE_EXHAUSTED);
        ApiException apiException = new ApiException("quota exceeded", null, mockStatusCode, false);

        assertEquals(
                InfraErrorIdentifier.BUILD_API_RESOURCE_EXHAUSTED,
                AndroidBuildArtifactHelper.mapApiException(apiException));
    }

    @Test
    public void testMapApiException_otherError() {
        StatusCode mockStatusCode = mock(StatusCode.class);
        when(mockStatusCode.getCode()).thenReturn(StatusCode.Code.INTERNAL);
        ApiException apiException = new ApiException("internal error", null, mockStatusCode, false);

        assertEquals(
                InfraErrorIdentifier.ARTIFACT_DOWNLOAD_ERROR,
                AndroidBuildArtifactHelper.mapApiException(apiException));
    }

    @Test
    public void testMapException_wrappedResourceExhausted() {
        StatusCode mockStatusCode = mock(StatusCode.class);
        when(mockStatusCode.getCode()).thenReturn(StatusCode.Code.RESOURCE_EXHAUSTED);
        ApiException apiException = new ApiException("quota exceeded", null, mockStatusCode, false);
        IOException wrapped = new IOException("wrapped", apiException);

        assertEquals(
                InfraErrorIdentifier.BUILD_API_RESOURCE_EXHAUSTED,
                AndroidBuildArtifactHelper.mapException(wrapped));
    }
}
