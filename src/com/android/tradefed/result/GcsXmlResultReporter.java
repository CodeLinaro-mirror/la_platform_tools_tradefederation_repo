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

import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.invoker.IInvocationContext;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.GCSFileUploader;
import com.android.tradefed.util.IDisableable;
import com.google.api.client.http.HttpResponseException;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Strings;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

/** Intercepts and uploads subprocess test results to Google Cloud Storage. */
@OptionClass(alias = "gcs-xml")
public class GcsXmlResultReporter implements ILogSaverListener, IDisableable {

  private static final Pattern SANITIZE_PATH_PATTERN = Pattern.compile("[^a-zA-Z0-9_.-]");
  private static final Pattern SANITIZE_PREFIX_PATTERN = Pattern.compile("[^a-zA-Z0-9_./-]");
  private static final Pattern DOUBLE_SLASH_PATTERN = Pattern.compile("//+");
  private static final Pattern BUCKET_NAME_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9._-]*[a-z0-9]$");
  private static final Pattern PARTNER_ACCOUNT_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9]+$");

  private static final String GCS_BUCKET_OPTION = "gcs-bucket";
  private static final String GCS_PATH_PREFIX_OPTION = "gcs-path-prefix";
  private static final String PARTNER_NAME_OPTION = "partner-name";
  private static final String PARTNER_ACCOUNT_ID_OPTION = "partner-account-id";
  private static final String GCS_KEY_FILE_OPTION = "gcs-key-file";
  private static final String ALLOW_OVERWRITE_OPTION = "allow-overwrite";
  private static final String OMIT_PARTNER_ACCOUNT_ID_OPTION = "omit-partner-account-id";
  private static final String FAIL_ON_UPLOAD_FAILURE_OPTION = "fail-on-upload-failure";

  private static final String GOOGLE_PARTNER = "google";
  private static final String DEFAULT_PARTNER_NAME = "google";
  private static final String DEFAULT_PARTNER_ACCOUNT_ID = "1";
  private static final String UNKNOWN_BUILD_ID = "unknown_build_id";
  private static final String UNKNOWN_TARGET = "unknown_target";
  private static final String UNKNOWN_INVOCATION = "unknown_invocation";

  private static final int UPLOAD_MAX_RETRIES = 5;
  private static final int UPLOAD_INITIAL_RETRY_DELAY_MS = 1000;
  private static final int UPLOAD_MAX_RETRY_DELAY_MS = 60000; // 60 seconds cap
  private static final String GCS_CONTENT_TYPE_GZIP = "application/gzip";

  // Functional interface supporting native exception propagation in stream suppliers
  @FunctionalInterface
  private interface ThrowingSupplier<T, E extends Exception> {
    T get() throws E;
  }

  @Option(
      name = GCS_BUCKET_OPTION,
      description = "The GCS bucket name to upload the test results to.")
  private String mGcsBucket = null;

  @Option(
      name = GCS_PATH_PREFIX_OPTION,
      description = "The prefix within the GCS bucket for the upload path.")
  private String mGcsPathPrefix = null;

  @Option(
      name = PARTNER_NAME_OPTION,
      description = "The partner name for constructing the upload path.")
  private String mPartnerName = DEFAULT_PARTNER_NAME;

  @Option(
      name = PARTNER_ACCOUNT_ID_OPTION,
      description = "The partner account ID for constructing the upload path.")
  private String mPartnerAccountId = DEFAULT_PARTNER_ACCOUNT_ID;

  @Option(name = GCS_KEY_FILE_OPTION, description = "Path to GCS service account key file.")
  private File mGcsKeyFile = null;

  @Option(
      name = ALLOW_OVERWRITE_OPTION,
      description = "Whether to allow overwriting existing files on GCS.")
  private boolean mAllowOverwrite = true;

  @Option(
      name = OMIT_PARTNER_ACCOUNT_ID_OPTION,
      description = "Whether to omit the partner account ID in the GCS path.")
  private boolean mOmitPartnerAccountId = false;

  @Option(
      name = FAIL_ON_UPLOAD_FAILURE_OPTION,
      description = "Whether to fail the invocation/run if the GCS result upload task fails.")
  private boolean mFailOnUploadFailure = false;

  @Option(name = "disable", description = "Whether or not to disable this reporter.")
  private boolean mDisable = true;

  private static final String TEST_RESULT = "test_result";

  public GcsXmlResultReporter() {
    // Disabled by default to prevent accidental execution unless explicitly enabled.
  }

  public interface Sleeper {
    void sleep(long ms) throws InterruptedException;
  }

  private Sleeper mSleeper = Thread::sleep;
  private volatile GCSFileUploader mUploader = null;
  private volatile IInvocationContext mContext;

  private final Object mLock = new Object();

  private volatile String mFinalGcsBucket = null;
  private volatile String mFinalGcsPathPrefix = null;
  private volatile String mFinalPartnerName = null;
  private volatile String mFinalPartnerAccountId = null;

  @VisibleForTesting
  void setSleeper(Sleeper sleeper) {
    mSleeper = sleeper;
  }

  @Override
  public boolean isDisabled() {
    return mDisable;
  }

  @Override
  public void setDisable(boolean isDisabled) {
    mDisable = isDisabled;
  }

  @Override
  public void invocationStarted(IInvocationContext context) {
    mContext = context;

    // Fail-fast validation of GCS options to catch configuration errors at startup
    if (!isDisabled()) {
      synchronized (mLock) {
        // Trim option values and store them in helper fields to avoid mutating configuration options
        mFinalGcsBucket = mGcsBucket != null ? mGcsBucket.trim() : null;
        mFinalGcsPathPrefix = mGcsPathPrefix != null ? mGcsPathPrefix.trim() : null;
        mFinalPartnerName = mPartnerName != null ? mPartnerName.trim() : null;
        mFinalPartnerAccountId = mPartnerAccountId != null ? mPartnerAccountId.trim() : null;

        validateBucket(mFinalGcsBucket);
        validatePathPrefix(mFinalGcsPathPrefix);
        validatePartner(mFinalPartnerName, mFinalPartnerAccountId, mOmitPartnerAccountId);
        validateKeyFile(mGcsKeyFile);

        if (mUploader == null) {
          mUploader = createGcsUploader();
        }
      }
    }
  }

  @Override
  public void testLog(String dataName, LogDataType dataType, InputStreamSource dataStream) {
    if (isDisabled()) {
      return;
    }

    boolean isCompressed = dataType == LogDataType.GZIP || dataName.endsWith(".gz");
    handleInterceptedFile(dataName, dataStream::createInputStream, isCompressed, "testLog");
  }

  private void handleInterceptedFile(
      String dataName,
      ThrowingSupplier<InputStream, IOException> streamSupplier,
      boolean isCompressed,
      String logSource) {
    if (!dataName.contains("test_result")) {
      return;
    }

    CLog.i("Intercepted subprocess test result via %s: %s", logSource, dataName);
    GCSFileUploader uploader;
    synchronized (mLock) {
      if (mUploader == null) {
        mUploader = createGcsUploader();
      }
      uploader = mUploader;
    }

    try {
      String resolvedGcsPath = constructGcsPath(TEST_RESULT + ".xml.gz");

      if (isCompressed) {
        uploadStreamToGcs(streamSupplier, resolvedGcsPath, uploader);
      } else {
        CLog.d("Intercepted file via %s is not compressed, compressing now: %s", logSource, dataName);
        File localGzipFile = null;
        try {
          localGzipFile = FileUtil.createTempFile("gcs-xml-intercept-" + logSource, ".xml.gz");
          try (OutputStream fos =
                  new BufferedOutputStream(new FileOutputStream(localGzipFile));
              GZIPOutputStream gzipOut = new GZIPOutputStream(fos, 16384);
              InputStream is = streamSupplier.get()) {
            if (is == null) {
              throw new IOException("Input stream obtained from supplier is null");
            }
            com.android.tradefed.util.StreamUtil.copyStreams(is, gzipOut);
          }
          uploadFileToGcs(localGzipFile, resolvedGcsPath, uploader);
        } finally {
          if (localGzipFile != null) {
            FileUtil.deleteFile(localGzipFile);
          }
        }
      }

      CLog.i(
          "Successfully uploaded intercepted subprocess results via %s to GCS: gs://%s/%s",
          logSource, mFinalGcsBucket, resolvedGcsPath);
      exposeGcsPathAttribute(resolvedGcsPath);
    } catch (Exception e) {
      CLog.e("Failed to upload intercepted subprocess results via %s to GCS: %s", logSource, e.getMessage());
      if (mFailOnUploadFailure) {
        if (e instanceof RuntimeException) {
          throw (RuntimeException) e;
        }
        throw new RuntimeException("GCS upload task failed", e);
      }
    }
  }

  @VisibleForTesting
  GCSFileUploader createGcsUploader() {
    if (mGcsKeyFile != null) {
      return new GCSFileUploader(mGcsKeyFile);
    }
    return new GCSFileUploader();
  }

  private void exposeGcsPathAttribute(String gcsPath) {
    IInvocationContext context = mContext;
    if (context != null) {
      context.addInvocationAttribute("gcs_junit_result_path", String.format("gs://%s/%s", mFinalGcsBucket, gcsPath));
    }
  }

  private void uploadStreamToGcs(ThrowingSupplier<InputStream, IOException> streamSupplier, String gcsPath, GCSFileUploader mainUploader) throws IOException {
    GCSFileUploader uploader = mainUploader != null ? mainUploader : createGcsUploader();
    int retryDelayMs = UPLOAD_INITIAL_RETRY_DELAY_MS;
    IOException lastException = null;

    boolean allowOverwrite = mAllowOverwrite;
    for (int attempt = 1; attempt <= UPLOAD_MAX_RETRIES; attempt++) {
      long startTime = System.currentTimeMillis();
      try (InputStream uploadStream = streamSupplier.get()) {
        uploader.uploadFile(
            mFinalGcsBucket, gcsPath, uploadStream, GCS_CONTENT_TYPE_GZIP, allowOverwrite);
        long durationMs = System.currentTimeMillis() - startTime;
        CLog.i(
            "Successfully uploaded Divo results to GCS on attempt %d (took %d ms).",
            attempt, durationMs);
        return;
      } catch (IOException e) {
        lastException = e;

        // Check complete exception cause chain to abort early on fatal 401/403/Forbidden failures
        boolean isFatal = false;
        Throwable t = e;
        while (t != null) {
          if (t instanceof HttpResponseException) {
            int statusCode = ((HttpResponseException) t).getStatusCode();
            if (statusCode == 401 || statusCode == 403 || statusCode == 409 || statusCode == 412) {
              isFatal = true;
              break;
            }
          }
          String tMsg = t.getMessage() != null ? t.getMessage().toLowerCase(Locale.ROOT) : "";
          if (tMsg.contains("already exists") && !allowOverwrite) {
            isFatal = true;
            break;
          }
          t = t.getCause();
        }

        if (isFatal) {
          CLog.e("Fatal authentication/permission failure to GCS: %s. Aborting.", e.getMessage());
          throw e; // Bypasses loop retries!
        }

        if (attempt < UPLOAD_MAX_RETRIES) {
          CLog.w(
              "Failed to upload test results to GCS on attempt %d: %s. Retrying...",
              attempt, e.getMessage());
          try {
            mSleeper.sleep(retryDelayMs);
          } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Upload interrupted", ie);
          }
          // Stable exponential backoff with additive jitter variance capped correctly to max delay
          int backoff = retryDelayMs * 2;
          int jitter = (int) (ThreadLocalRandom.current().nextDouble() * (backoff / 2));
          retryDelayMs = Math.min(backoff + jitter, UPLOAD_MAX_RETRY_DELAY_MS);
        } else {
          CLog.w(
              "Failed to upload test results to GCS on final attempt %d: %s.",
              attempt, e.getMessage());
        }
      }
    }

    throw new IOException(
        String.format(
            "Failed to upload test results to GCS after %d attempts. Last error: %s",
            UPLOAD_MAX_RETRIES,
            lastException != null ? lastException.getMessage() : "Unknown error"),
        lastException);
  }

  private void uploadFileToGcs(File file, String gcsPath, GCSFileUploader mainUploader) throws IOException {
    CLog.i("Uploading gzipped XML results file to gs://%s/%s", mFinalGcsBucket, gcsPath);
    uploadStreamToGcs(() -> new BufferedInputStream(new FileInputStream(file)), gcsPath, mainUploader);
  }

  private String constructGcsPath(String dataName) throws IOException {
    IInvocationContext context = mContext;
    if (context == null) {
      throw new IOException("Invocation context is null, cannot resolve GCS path.");
    }

    IBuildInfo buildInfo = null;
    List<String> deviceConfigNames = context.getDeviceConfigNames();
    if (deviceConfigNames != null && !deviceConfigNames.isEmpty()) {
      buildInfo = context.getBuildInfo(deviceConfigNames.get(0));
    }
    if (buildInfo == null) {
      List<IBuildInfo> buildInfos = context.getBuildInfos();
      if (buildInfos == null || buildInfos.isEmpty()) {
        throw new IOException("No build info in context, cannot resolve GCS path.");
      }
      buildInfo = buildInfos.get(0);
    }

    String partnerName = mFinalPartnerName != null ? mFinalPartnerName.toLowerCase(Locale.ROOT) : DEFAULT_PARTNER_NAME;
    String partnerAccountId =
        mFinalPartnerAccountId != null ? mFinalPartnerAccountId.toLowerCase(Locale.ROOT) : DEFAULT_PARTNER_ACCOUNT_ID;

    String partnerInfo;
    // For the 'google' partner (or if configured), the account ID is intentionally omitted per Divo requirements.
    if (GOOGLE_PARTNER.equalsIgnoreCase(partnerName) || mOmitPartnerAccountId) {
      partnerInfo = partnerName;
    } else {
      partnerInfo = String.format("PARTNER_%s_%s", partnerAccountId, partnerName);
    }

    String buildId = UNKNOWN_BUILD_ID;
    String target = UNKNOWN_TARGET;
    if (buildInfo != null) {
      buildId = buildInfo.getBuildId();
      if (Strings.isNullOrEmpty(buildId)) {
        buildId = UNKNOWN_BUILD_ID;
      }

      target = buildInfo.getBuildTargetName();
      if (Strings.isNullOrEmpty(target)) {
        target = buildInfo.getBuildFlavor();
      }
      if (Strings.isNullOrEmpty(target)) {
        target = UNKNOWN_TARGET;
      }
    }

    String invocationId = context.getAttribute("invocation_id");
    if (Strings.isNullOrEmpty(invocationId)) {
      invocationId = context.getInvocationId();
    }
    if (Strings.isNullOrEmpty(invocationId)) {
      invocationId = UNKNOWN_INVOCATION;
    }

    partnerInfo = sanitizePathSegment(partnerInfo, /* allowSlash= */ false);
    buildId = sanitizePathSegment(buildId, /* allowSlash= */ false);
    target = sanitizePathSegment(target, /* allowSlash= */ false);
    invocationId = sanitizePathSegment(invocationId, /* allowSlash= */ false);

    String filename = dataName;

    filename = sanitizePathSegment(filename, /* allowSlash= */ false);

    String formatPrefix = sanitizePathSegment(mFinalGcsPathPrefix, /* allowSlash= */ true);
    formatPrefix = DOUBLE_SLASH_PATTERN.matcher(formatPrefix).replaceAll("/");
    formatPrefix = formatPrefix.replaceAll("^/+|/+$", "");

    String gcsPath =
        String.format(
            "%s/%s/%s/%s/%s/%s",
            formatPrefix, partnerInfo, buildId, target, invocationId, filename);

    gcsPath = DOUBLE_SLASH_PATTERN.matcher(gcsPath).replaceAll("/");
    if (gcsPath.startsWith("/")) {
      gcsPath = gcsPath.substring(1);
    }
    return gcsPath;
  }

  private String sanitizePathSegment(String segment, boolean allowSlash) {
    if (segment == null) {
      return "";
    }
    String safeSegment = segment.replace("..", "_");
    Pattern pattern = allowSlash ? SANITIZE_PREFIX_PATTERN : SANITIZE_PATH_PATTERN;
    return pattern.matcher(safeSegment).replaceAll("_");
  }

  private void validateBucket(String bucket) {
    if (Strings.isNullOrEmpty(bucket)) {
      throw new IllegalArgumentException("GCS bucket is not specified or empty.");
    }
    int maxLen = bucket.contains(".") ? 222 : 63;
    if (bucket.length() < 3 || bucket.length() > maxLen) {
      throw new IllegalArgumentException(
          String.format("GCS bucket name format is invalid: '%s'. GCS bucket name must be between 3 and %d characters.", bucket, maxLen));
    }
    if (bucket.contains(".")) {
      String[] parts = bucket.split("\\.", -1);
      for (String part : parts) {
        if (part.length() == 0 || part.length() > 63) {
          throw new IllegalArgumentException(
              String.format("GCS bucket name format is invalid: '%s'. Each dot-separated component must be between 1 and 63 characters.", bucket));
        }
        if (!part.matches("^[a-z0-9]([a-z0-9_-]*[a-z0-9])?$")) {
          throw new IllegalArgumentException(
              String.format("GCS bucket name format is invalid: '%s'. Each dot-separated component must start and end with an alphanumeric character and contain only lowercase, numbers, dashes, underscores.", bucket));
        }
      }
    } else {
      if (!BUCKET_NAME_PATTERN.matcher(bucket).matches()) {
        throw new IllegalArgumentException(
            String.format("GCS bucket name format is invalid: '%s'. GCS bucket name must be between 3 and 63 characters.", bucket));
      }
    }
    if (bucket.startsWith("goog") || bucket.contains("google")) {
      throw new IllegalArgumentException("GCS bucket names cannot contain 'google' or start with 'goog'.");
    }
  }

  private void validatePathPrefix(String prefix) {
    if (Strings.isNullOrEmpty(prefix)) {
      throw new IllegalArgumentException("GCS path prefix is not specified or empty.");
    }
    // Check for path traversal in prefix
    if (prefix.contains("..")) {
      throw new IllegalArgumentException(
          "GCS path prefix cannot contain directory traversal '..'");
    }
  }

  private void validatePartner(String partnerName, String partnerAccountId, boolean omitPartnerAccountId) {
    if (Strings.isNullOrEmpty(partnerName)) {
      throw new IllegalArgumentException("Partner name is not specified or empty.");
    }
    if (!GOOGLE_PARTNER.equalsIgnoreCase(partnerName)) {
      if (!omitPartnerAccountId) {
        if (Strings.isNullOrEmpty(partnerAccountId)) {
          throw new IllegalArgumentException(
              "Partner account ID must be specified for non-Google partners.");
        }
        if (!PARTNER_ACCOUNT_ID_PATTERN.matcher(partnerAccountId).matches()) {
          throw new IllegalArgumentException(
              String.format("Partner account ID must be alphanumeric: '%s'", partnerAccountId));
        }
      }
    }
  }

  private void validateKeyFile(File keyFile) {
    if (keyFile != null) {
      if (!keyFile.exists() || !keyFile.isFile() || !keyFile.canRead()) {
        throw new IllegalArgumentException(
            String.format(
                "GCS key file does not exist or is not readable: %s",
                keyFile.getAbsolutePath()));
      }
    }
  }
}
