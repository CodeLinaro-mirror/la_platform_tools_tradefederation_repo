/*
 * Copyright (C) 2019 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.tradefed.util;

import com.android.tradefed.log.LogUtil;
import com.android.tradefed.util.gcs.GCSCommon;

import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.client.http.InputStreamContent;
import com.google.api.services.storage.Storage;
import com.google.api.services.storage.model.StorageObject;
import com.google.common.annotations.VisibleForTesting;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** File uploader to upload file data to google cloud storage (GCS). */
public class GCSFileUploader extends GCSCommon {
    private static final Collection<String> WRITE_SCOPE =
            Collections.singleton("https://www.googleapis.com/auth/devstorage.read_write");
    private static final Pattern RANGE_HEADER_PATTERN = Pattern.compile("^bytes=0-(\\d+)$");
    private static final int MAX_RETRIES = 3;
    private static final long INITIAL_RETRY_BACKOFF_MS = 1000L;
    private static final long MAX_RETRY_BACKOFF_MS = 32 * 1000L;

    public GCSFileUploader(File jsonKeyFile) {
        super();
        mJsonKeyFile = jsonKeyFile;
    }

    public GCSFileUploader() {}

    /**
     * Upload data to a GCS bucket file. gs://[bucketName]/[gcsFileName]
     *
     * @param bucketName GCS bucket name
     * @param gcsFilename the filename.
     * @param fileContents InputStream of data to be written to the GCS File.
     * @param contentType is the MIME media type of the object being uploaded.
     * @param allowOverwrite True will allow this method to overwrite a file on GCS.
     */
    public void uploadFile(
            String bucketName,
            String gcsFilename,
            InputStream fileContents,
            String contentType,
            boolean allowOverwrite)
            throws IOException {
        InputStreamContent inputStreamData = new InputStreamContent(contentType, fileContents);

        StorageObject object = new StorageObject().setName(gcsFilename);
        if (!allowOverwrite) {
            if (getWritableStorage()
                            .objects()
                            .list(bucketName)
                            .setPrefix(gcsFilename)
                            .execute()
                            .getItems()
                    != null) {
                throw new IOException(
                        "Can't write file.  Already exists and allowOverwrite is false.");
            }
        }

        getWritableStorage().objects().insert(bucketName, object, inputStreamData).execute();

        LogUtil.CLog.d("Created file at: %s", gcsFilename);
    }

    /**
     * Upload data to a GCS via a GCS signed URL.
     *
     * @param signedUrl The GCS signed URL.
     * @param content The {@link AbstractInputStreamContent} containing the file contents to upload.
     * @throws IOException If the upload fails.
     */
    public void uploadWithSignedUrl(String signedUrl, AbstractInputStreamContent content)
            throws IOException {
        int attempt = 0;
        long backoffMs = INITIAL_RETRY_BACKOFF_MS;
        while (true) {
            try {
                singleUploadWithSignedUrl(signedUrl, content);
                return;
            } catch (IOException e) {
                attempt++;
                if (attempt >= MAX_RETRIES || !isRetriableError(e)) {
                    throw e;
                }
                LogUtil.CLog.w(
                        "Upload with signed URL failed (attempt %d/%d) due to transient error: %s."
                                + " Retrying...",
                        attempt, MAX_RETRIES, e.getMessage());
                sleep(backoffMs);
                backoffMs = Math.min(backoffMs * 2, MAX_RETRY_BACKOFF_MS);
            }
        }
    }

    private void singleUploadWithSignedUrl(String signedUrl, AbstractInputStreamContent content)
            throws IOException {
        HttpURLConnection connection = createConnection(signedUrl);
        connection.setRequestMethod("PUT");
        connection.setDoOutput(true);

        try (OutputStream os = connection.getOutputStream();
                InputStream is = content.getInputStream()) {
            StreamUtil.copyStreams(is, os);
        }

        int responseCode = connection.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK
                && responseCode != HttpURLConnection.HTTP_CREATED) {
            throw new GCSUploadException(
                    "Failed to upload artifact to GCS", responseCode, getErrorBody(connection));
        }
    }

    /**
     * Upload data to a GCS bucket file using a resumable session initiated via a signed URL.
     *
     * @param sessionUrl The signed URL string to initiate the resumable upload.
     * @param content The AbstractInputStreamContent containing the data to upload.
     * @throws IOException If the upload fails.
     */
    public void resumableUploadWithSessionUrl(String sessionUrl, AbstractInputStreamContent content)
            throws IOException {
        long totalLength = content.getLength();
        // The offset to the stream for the next upload attempt.
        long nextOffset = 0;
        int attempt = 0;
        long backoffMs = INITIAL_RETRY_BACKOFF_MS;
        while (true) {
            try {
                singleUploadWithSessionURL(sessionUrl, content, totalLength, nextOffset);
                return; // Success!
            } catch (IOException e) {
                attempt++;
                if (attempt >= MAX_RETRIES || !isRetriableError(e)) {
                    throw e;
                }
                LogUtil.CLog.w(
                        "Upload failed (attempt %d/%d) due to transient error: %s. Checking"
                                + " status...",
                        attempt, MAX_RETRIES, e.getMessage());

                try {
                    nextOffset = checkUploadStatus(sessionUrl, totalLength);
                    if (nextOffset == -1) {
                        return; // Completed!
                    }
                    LogUtil.CLog.d("Resuming upload from byte %d/%d", nextOffset, totalLength);
                } catch (IOException statusEx) {
                    LogUtil.CLog.w(
                            "Status check failed: %s. Try upload from the current nextByte again.",
                            statusEx.getMessage());
                }

                sleep(backoffMs);
                backoffMs = Math.min(backoffMs * 2, MAX_RETRY_BACKOFF_MS);
            }
        }
    }

    /**
     * Make a single HTTP PUT request to send data to the GCS resumable upload session URL.
     *
     * @param sessionUrlStr The resumable upload session URL.
     * @param content The {@link AbstractInputStreamContent} containing data.
     * @param totalLength The total data length in bytes.
     * @param nextByte The starting byte offset for this upload segment.
     * @throws IOException If an error occurs during upload or if the HTTP status is not 200/201.
     */
    private void singleUploadWithSessionURL(
            String sessionUrlStr,
            AbstractInputStreamContent content,
            long totalLength,
            long nextByte)
            throws IOException {
        long uploadSize = totalLength - nextByte;
        if (uploadSize <= 0) {
            return;
        }

        HttpURLConnection connection = createConnection(sessionUrlStr);
        connection.setRequestMethod("PUT");
        connection.setDoOutput(true);

        connection.setRequestProperty("Content-Length", String.valueOf(uploadSize));
        // The Content-Range header is in the format: bytes
        // NEXT_BYTE-LAST_BYTE/TOTAL_OBJECT_SIZE.
        // Both NEXT_BYTE and LAST_BYTE are inclusive.
        connection.setRequestProperty(
                "Content-Range",
                String.format("bytes %d-%d/%d", nextByte, nextByte + uploadSize - 1, totalLength));

        connection.setFixedLengthStreamingMode(uploadSize);

        try (OutputStream os = connection.getOutputStream();
                InputStream input = content.getInputStream()) {
            StreamUtil.copyStreams(input, os, nextByte, uploadSize);
        }
        int responseCode = connection.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK
                && responseCode != HttpURLConnection.HTTP_CREATED) {
            throw new GCSUploadException(
                    "Failed to upload data from byte "
                            + nextByte
                            + " to session URI. Message: "
                            + connection.getResponseMessage(),
                    responseCode,
                    getErrorBody(connection));
        }
    }

    /**
     * Check the status of a resumable upload session.
     *
     * @param sessionUriStr The resumable upload session URI.
     * @param totalLength The total data length in bytes.
     * @return The next byte offset to upload, or -1 if the upload is complete.
     * @throws IOException If an error occurs during status check.
     */
    private long checkUploadStatus(String sessionUriStr, long totalLength) throws IOException {
        // Send a PUT request with the Content-Range header to query GCS for the last
        // byte
        // successfully uploaded to the session URI.
        // See
        // https://docs.cloud.google.com/storage/docs/performing-resumable-uploads#status-check
        HttpURLConnection connection = createConnection(sessionUriStr);
        connection.setRequestMethod("PUT");
        connection.setRequestProperty("Content-Range", "bytes */" + totalLength);
        // This sets the content-length header to 0, which is required for the status
        // check.
        connection.setDoOutput(true);
        connection.setFixedLengthStreamingMode(0);
        int responseCode = connection.getResponseCode();
        if (responseCode == HttpURLConnection.HTTP_OK
                || responseCode == HttpURLConnection.HTTP_CREATED) {
            // Upload complete!
            return -1;
        }
        if (responseCode == 308 /* Resume Incomplete */) {
            String rangeHeader = connection.getHeaderField("Range");
            if (rangeHeader == null) {
                // No bytes have been persisted yet.
                return 0;
            }
            // Parse the Range header to determine how many bytes have been uploaded.
            Matcher matcher = RANGE_HEADER_PATTERN.matcher(rangeHeader);
            if (matcher.matches()) {
                // The Range header is in the format "bytes=0-X", where X is the last byte
                // successfully uploaded.
                return Long.parseLong(matcher.group(1)) + 1;
            }
        }
        throw new GCSUploadException(
                "Failed to check status of resumable upload",
                responseCode,
                getErrorBody(connection));
    }

    /** Custom {@link IOException} that includes the HTTP response code and body. */
    private static class GCSUploadException extends IOException {
        private final int mResponseCode;

        public GCSUploadException(String message, int responseCode, String errorBody) {
            super(
                    message
                            + ". Response Code: "
                            + responseCode
                            + (errorBody == null || errorBody.isEmpty()
                                    ? ""
                                    : ". Details: " + errorBody));
            mResponseCode = responseCode;
        }

        public int getResponseCode() {
            return mResponseCode;
        }
    }

    private boolean isRetriableError(IOException e) {
        if (e instanceof GCSUploadException) {
            int code = ((GCSUploadException) e).getResponseCode();
            // HTTP 5xx (Server Errors) are transient errors that may succeed upon
            // retry/resuming. HTTP 308 (Resume Incomplete) response indicates that you need
            // to continue uploading the data.

            return (code >= 500 && code < 600) || code == 308;
        }
        // Generic IOExceptions (e.g., socket timeout, connection reset) are assumed
        // to be transient network issues and are retriable.
        return true;
    }

    @VisibleForTesting
    protected void sleep(long timeMs) {
        RunUtil.getDefault().sleep(timeMs);
    }

    @VisibleForTesting
    protected HttpURLConnection createConnection(String urlStr) throws IOException {
        URL url = java.net.URI.create(urlStr).toURL();
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(
                60 * 1000); // 60 seconds timeout for establishing the connection.
        connection.setReadTimeout(
                10 * 60 * 1000); // 10 minutes timeout for receiving a read() response.
        return connection;
    }

    private String getErrorBody(HttpURLConnection connection) {
        try (InputStream es = connection.getErrorStream()) {
            if (es != null) {
                return StreamUtil.getStringFromStream(es);
            }
        } catch (IOException e) {
            // ignore
        }
        return "";
    }

    private Storage getWritableStorage() throws IOException {
        return getStorage(WRITE_SCOPE);
    }

    /**
     * Override the implementation in base to support credential based on TF options.
     *
     * @param scopes specific scopes to request credential for.
     * @return {@link Storage} object of the GCS bucket
     * @throws IOException
     */
    @Override
    protected Storage getStorage(Collection<String> scopes) throws IOException {
        return GCSHelper.getStorage(scopes, mJsonKeyFile);
    }
}
