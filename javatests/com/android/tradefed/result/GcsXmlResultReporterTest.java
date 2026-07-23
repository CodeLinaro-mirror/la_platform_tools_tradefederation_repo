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
package com.android.tradefed.result;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.android.tradefed.build.BuildInfo;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.OptionSetter;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.invoker.InvocationContext;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.GCSFileUploader;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;
import org.mockito.ArgumentCaptor;

/** Unit tests for {@link GcsXmlResultReporter}. */
@RunWith(JUnit4.class)
public class GcsXmlResultReporterTest {

  private GcsXmlResultReporter mReporter;
  private ILogSaver mMockLogSaver;
  private GCSFileUploader mMockUploader;
  private GcsXmlResultReporter.Sleeper mMockSleeper;
  private IInvocationContext mContext;
  private IBuildInfo mBuildInfo;


  @Before
  public void setUp() throws Exception {
    mMockLogSaver = mock(ILogSaver.class);
    mMockUploader = mock(GCSFileUploader.class);
    mMockSleeper = mock(GcsXmlResultReporter.Sleeper.class);

    // Stub uploadFile
    doAnswer(invocation -> null)
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    // Mock simple delegate log saver behavior
    when(mMockLogSaver.saveLogData(anyString(), any(LogDataType.class), any(InputStream.class)))
        .thenAnswer(
            invocation -> {
              String name = invocation.getArgument(0);
              LogDataType type = invocation.getArgument(1);
              return new LogFile("/local/path/" + name, "http://local/" + name, type);
            });

    mReporter =
        new GcsXmlResultReporter() {
          @Override
          GCSFileUploader createGcsUploader() {
            return mMockUploader;
          }
        };
    mReporter.setSleeper(mMockSleeper);

    mBuildInfo = new BuildInfo("88888", "cf_x86_phone-userdebug");
    mBuildInfo.setBuildFlavor("test-flavor");
    mBuildInfo.addBuildAttribute("build_target", "cf_x86_phone-userdebug");

    mContext = new InvocationContext();
    mContext.addDeviceBuildInfo("fakeDevice", mBuildInfo);
    mContext.addInvocationAttribute("invocation-id", "I9999");
    mContext.setTestTag("sometest");
  }

  @Test
  public void testUpload_disabledByDefault() throws Exception {
    assertThat(mReporter.isDisabled()).isTrue();
    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify uploader is untouched
    verifyNoInteractions(mMockUploader);
  }

  @Test
  public void testUpload_enabledGooglePartner() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    assertThat(mReporter.isDisabled()).isFalse();
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("partner-name", "google");

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify GCS uploader triggered with correct sanitized directory prefix
    String expectedPath =
        "aaos_project/google/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));

    // Verify GCS Path Exposition as attribute
    assertThat(mContext.getAttribute("gcs_junit_result_path"))
        .isEqualTo("gs://my-bucket/aaos_project/google/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz");
  }

  @Test
  public void testUpload_enabledExternalPartner() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("partner-name", "oem_x");
    setter.setOptionValue("partner-account-id", "12345");

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify correct path resolving external oem partner tag
    String expectedPath =
        "aaos_project/PARTNER_12345_oem_x/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }

  @Test
  public void testUpload_gracefulGcsFailure() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // GCS Upload throws IOException (e.g. network timeout or invalid token)
    doThrow(new IOException("GCS connection timeout"))
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    // Ensure this does NOT throw or crash the main invocation
    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify it retried exactly 5 times (1 initial + 4 retries)
    verify(mMockUploader, times(5))
        .uploadFile(
            eq("my-bucket"), anyString(), any(InputStream.class), eq("application/gzip"), eq(true));
  }

  @Test
  public void testUpload_failurePropagationThrowOption() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("fail-on-upload-failure", "true");

    doThrow(new IOException("GCS connection failure"))
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    // Verify exception is propagated up
    assertThrows(
        RuntimeException.class,
        () -> mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource));
  }

  @Test
  public void testCreateGcsUploader_concrete() throws Exception {
    GcsXmlResultReporter concreteReporter = new GcsXmlResultReporter();
    GCSFileUploader uploader = concreteReporter.createGcsUploader();
    assertThat(uploader).isNotNull();

    File tempKeyFile = null;
    try {
      tempKeyFile = File.createTempFile("fake_gcs_key", ".json");
      GcsXmlResultReporter concreteReporterWithKey = new GcsXmlResultReporter();
      OptionSetter setter = new OptionSetter(concreteReporterWithKey);
      setter.setOptionValue("gcs-key-file", tempKeyFile.getAbsolutePath());

      GCSFileUploader uploader2 = concreteReporterWithKey.createGcsUploader();
      assertThat(uploader2).isNotNull();
    } finally {
      if (tempKeyFile != null) {
        FileUtil.deleteFile(tempKeyFile);
      }
    }
  }



  @Test
  public void testInvocationStarted_missingBucket_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    // missing gcs-bucket option
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS bucket is not specified or empty.");
  }

  @Test
  public void testInvocationStarted_invalidPrefix_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project/../evil");

    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS path prefix cannot contain directory traversal '..'");
  }

  @Test
  public void testInvocationStarted_invalidKeyFile_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("gcs-key-file", "/non-existent-path/key.json");

    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS key file does not exist or is not readable");
  }

  @Test
  public void testUpload_retryOnTransientFailure() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Mock Uploader to throw IOException on first 4 calls, succeed on 5th call
    doThrow(new IOException("Transient error"))
        .doThrow(new IOException("Transient error"))
        .doThrow(new IOException("Transient error"))
        .doThrow(new IOException("Transient error"))
        .doNothing()
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify uploadFile was called exactly 5 times and each time with a fresh/distinct InputStream instance
    ArgumentCaptor<InputStream> streamCaptor = ArgumentCaptor.forClass(InputStream.class);
    verify(mMockUploader, times(5))
        .uploadFile(
            eq("my-bucket"), anyString(), streamCaptor.capture(), eq("application/gzip"), eq(true));

    List<InputStream> streams = streamCaptor.getAllValues();
    assertThat(new HashSet<>(streams).size()).isEqualTo(5);

    // Verify backoff sleep durations was captured and increased exponentially
    ArgumentCaptor<Long> delayCaptor = ArgumentCaptor.forClass(Long.class);
    verify(mMockSleeper, times(4)).sleep(delayCaptor.capture());
    List<Long> values = delayCaptor.getAllValues();
    assertThat(values.get(0)).isEqualTo(1000L);
    assertThat(values.get(1)).isAtLeast(2000L);
    assertThat(values.get(2)).isAtLeast(4000L);
    assertThat(values.get(3)).isAtLeast(8000L);
  }

  @Test
  public void testUpload_fatalPermissionFailure_abortsImmediately() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Throw unauthorized HTTP Exception (403 Forbidden)
    com.google.api.client.http.HttpResponseException.Builder builder =
        new com.google.api.client.http.HttpResponseException.Builder(403, "Forbidden", new com.google.api.client.http.HttpHeaders());
    com.google.api.client.googleapis.json.GoogleJsonError error = new com.google.api.client.googleapis.json.GoogleJsonError();
    error.setCode(403);
    GoogleJsonResponseException exception = new GoogleJsonResponseException(builder, error);

    doThrow(exception)
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    verify(mMockUploader, times(1))
        .uploadFile(
            eq("my-bucket"), anyString(), any(InputStream.class), eq("application/gzip"), eq(true));
  }

  @Test
  public void testUpload_fatalHttpResponseException_abortsImmediately() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Throw 401 Unauthorized raw HttpResponseException
    com.google.api.client.http.HttpResponseException exception =
        new com.google.api.client.http.HttpResponseException.Builder(401, "Unauthorized", new com.google.api.client.http.HttpHeaders())
            .build();

    doThrow(exception)
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    verify(mMockUploader, times(1))
        .uploadFile(
            eq("my-bucket"), anyString(), any(InputStream.class), eq("application/gzip"), eq(true));
  }

  @Test
  public void testUpload_allowOverwriteConfigurable() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("allow-overwrite", "false");

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify correct path resolving with allow-overwrite: false
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            anyString(),
            any(InputStream.class),
            eq("application/gzip"),
            eq(false));
  }

  @Test
  public void testUpload_omitPartnerAccountIdConfigurable() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("partner-name", "oem_x");
    setter.setOptionValue("partner-account-id", "12345");
    setter.setOptionValue("omit-partner-account-id", "true");

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify partner account ID is omitted: "oem_x" segment instead of "PARTNER_12345_oem_x"
    String expectedPath =
        "aaos_project/oem_x/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }

  @Test
  public void testUpload_gcsRuntimeException_gracefulFailure() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // GCS Upload throws RuntimeException (e.g. NullPointerException or Bug)
    doThrow(new NullPointerException("Simulated Bug"))
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    // Should swallow RuntimeException and not crash
    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);
  }

  @Test
  public void testPathSanitization_edgeCases() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    // Prefix with trailing slash and invalid chars
    setter.setOptionValue("gcs-path-prefix", "/aaos_project$/sub#dir/");
    setter.setOptionValue("partner-name", "oem..partner"); // double dot in partner name
    setter.setOptionValue("partner-account-id", "99");

    mReporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Expected prefix: "aaos_project_/sub_dir" (slashes preserved, invalid chars replaced with _)
    // Expected partner info: "PARTNER_99_oem_partner"
    String expectedPath =
        "aaos_project_/sub_dir/PARTNER_99_oem_partner/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }

  @Test
  public void testInvocationStarted_invalidBucketName_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Bucket name has uppercase characters
    setter.setOptionValue("gcs-bucket", "My-Bucket");
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS bucket name format is invalid");
  }

  @Test
  public void testInvocationStarted_invalidBucketNameLength_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Bucket name is too short (2 chars)
    setter.setOptionValue("gcs-bucket", "my");
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS bucket name must be between 3 and 63 characters.");
  }

  @Test
  public void testInvocationStarted_googleBucketName_throwsException() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Bucket name has google substring- reserved keyword
    setter.setOptionValue("gcs-bucket", "my-google-bucket");
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> mReporter.invocationStarted(mContext));
    assertThat(e.getMessage()).contains("GCS bucket names cannot contain 'google' or start with 'goog'.");
  }

  @Test
  public void testInvocationStarted_validationErrors() throws Exception {
    GcsXmlResultReporter reporter = new GcsXmlResultReporter() {
      @Override
      GCSFileUploader createGcsUploader() {
        return mMockUploader;
      }
    };
    OptionSetter setter = new OptionSetter(reporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "my-prefix");
    reporter.setLogSaver(mMockLogSaver);

    // Partner name is empty
    setter.setOptionValue("partner-name", "");
    IllegalArgumentException ex1 =
        assertThrows(IllegalArgumentException.class, () -> reporter.invocationStarted(mContext));
    assertThat(ex1.getMessage()).contains("Partner name is not specified or empty.");

    // Partner name is non-Google, but partner-account-id is empty
    setter.setOptionValue("partner-name", "oem_custom");
    setter.setOptionValue("partner-account-id", "");
    IllegalArgumentException ex2 =
        assertThrows(IllegalArgumentException.class, () -> reporter.invocationStarted(mContext));
    assertThat(ex2.getMessage())
        .contains("Partner account ID must be specified for non-Google partners.");

    // Partner name is non-Google, partner-account-id is invalid format (contains symbols)
    setter.setOptionValue("partner-name", "oem_custom");
    setter.setOptionValue("partner-account-id", "123$");
    IllegalArgumentException ex3 =
        assertThrows(IllegalArgumentException.class, () -> reporter.invocationStarted(mContext));
    assertThat(ex3.getMessage())
        .contains("Partner account ID must be alphanumeric");

    // Partner name is google (case-insensitive), partner-account-id is empty - should succeed
    setter.setOptionValue("partner-name", "Google");
    setter.setOptionValue("partner-account-id", "");
    reporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    reporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);
  }

  @Test
  public void testConstructGcsPath_emptyBuildInfos_throwsException() throws Exception {
    IInvocationContext mockContext = mock(IInvocationContext.class);
    List<IBuildInfo> buildInfos = new ArrayList<>();
    buildInfos.add(mock(IBuildInfo.class));
    when(mockContext.getBuildInfos()).thenAnswer(inv -> buildInfos);
    when(mockContext.getDeviceConfigNames()).thenReturn(new ArrayList<>());
    when(mockContext.getTestTag()).thenReturn("sometest");

    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "my-prefix");

    mReporter.invocationStarted(mockContext);
    buildInfos.clear(); // Empty the list after invocationStarted succeeds

    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify upload was aborted due to empty build info error
    verifyNoInteractions(mMockUploader);
  }

  @Test
  public void testUpload_trimOptionsOptionSetter() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "  my-bucket  ");
    setter.setOptionValue("gcs-path-prefix", "  aaos_project  ");
    setter.setOptionValue("partner-name", "  google  ");

    mReporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    String expectedPath =
        "aaos_project/google/88888/cf_x86_phone-userdebug/I9999/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }

  @Test
  public void testUpload_overwriteFailureAbortsImmediately() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("allow-overwrite", "false");

    doThrow(new IOException("Can't write file. Already exists and allowOverwrite is false."))
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    verify(mMockUploader, times(1))
        .uploadFile(
            eq("my-bucket"), anyString(), any(InputStream.class), eq("application/gzip"), eq(false));
  }

  @Test
  public void testUpload_fatalPermissionFailure_propagatesWhenEnabled() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");
    setter.setOptionValue("fail-on-upload-failure", "true");

    com.google.api.client.googleapis.json.GoogleJsonError error = new com.google.api.client.googleapis.json.GoogleJsonError();
    error.setCode(403);
    com.google.api.client.http.HttpResponseException.Builder builder =
        new com.google.api.client.http.HttpResponseException.Builder(403, "Forbidden", new com.google.api.client.http.HttpHeaders());
    GoogleJsonResponseException exception = new GoogleJsonResponseException(builder, error);

    doThrow(exception)
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    assertThrows(
        RuntimeException.class,
        () -> mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource));
  }

  @Test
  public void testUpload_retryDelayCapped() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Fail 5 times continuously to assert delay boundaries
    doThrow(new IOException("Transient error"))
        .when(mMockUploader)
        .uploadFile(anyString(), anyString(), any(InputStream.class), anyString(), anyBoolean());

    mReporter.invocationStarted(mContext);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    ArgumentCaptor<Long> delayCaptor = ArgumentCaptor.forClass(Long.class);
    verify(mMockSleeper, times(4)).sleep(delayCaptor.capture());
    List<Long> values = delayCaptor.getAllValues();
    for (Long delay : values) {
      assertThat(delay).isAtMost(60000L); // Cap delay limit
    }
  }

  @Test
  public void testConstructGcsPath_fallbackMetadata() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-bucket", "my-bucket");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    IBuildInfo emptyBuildInfo = new BuildInfo("", ""); // Empty ID and flavor target
    IInvocationContext context = new InvocationContext();
    context.addDeviceBuildInfo("fakeDevice", emptyBuildInfo);
    context.setTestTag("sometest");

    mReporter.invocationStarted(context);
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    // Verify paths safely fallback to UNKNOWN constants rather than crashing
    String expectedPath =
        "aaos_project/google/unknown_build_id/unknown_target/unknown_invocation/test_result.xml.gz";
    verify(mMockUploader)
        .uploadFile(
            eq("my-bucket"),
            eq(expectedPath),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }

  @Test
  public void testInvocationStarted_domainScopedBucket_succeeds() throws Exception {
    OptionSetter setter = new OptionSetter(mReporter);
    setter.setOptionValue("disable", "false");
    setter.setOptionValue("gcs-path-prefix", "aaos_project");

    // Dotted bucket name matching domain scoped (length > 63, up to 222)
    String domainScopedBucket = "my-subdomain.my-large-domain.com";
    setter.setOptionValue("gcs-bucket", domainScopedBucket);
    mReporter.invocationStarted(mContext); // Should NOT throw exception!
    InputStreamSource mockStreamSource = mock(InputStreamSource.class);
    when(mockStreamSource.createInputStream())
        .thenAnswer(inv -> new ByteArrayInputStream("<fake>xml</fake>".getBytes(StandardCharsets.UTF_8)));


    mReporter.testLog("subprocess-test_result", LogDataType.XML, mockStreamSource);

    verify(mMockUploader)
        .uploadFile(
            eq(domainScopedBucket),
            anyString(),
            any(InputStream.class),
            eq("application/gzip"),
            eq(true));
  }
}
