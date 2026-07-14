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

package com.android.tradefed.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.api.client.http.AbstractInputStreamContent;
import com.google.api.client.http.ByteArrayContent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Unit tests for {@link GCSFileUploader}. */
@RunWith(JUnit4.class)
public class GCSFileUploaderTest {

    private HttpURLConnection mMockConnection;
    private ByteArrayOutputStream mOutputStream;

    @Before
    public void setUp() throws Exception {
        mMockConnection = mock(HttpURLConnection.class);
        mOutputStream = new ByteArrayOutputStream();
        when(mMockConnection.getOutputStream()).thenReturn(mOutputStream);
    }

    @Test
    public void resumableUploadWithSessionUrl_simple() throws Exception {
        String sessionUrl = "https://storage.googleapis.com/upload/session/12345";
        byte[] contentBytes = "Hello, GCS Resumable Upload!".getBytes();
        AbstractInputStreamContent content = new ByteArrayContent("text/plain", contentBytes);

        when(mMockConnection.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        GCSFileUploader uploader =
                new GCSFileUploader() {
                    @Override
                    protected HttpURLConnection createConnection(String urlStr) throws IOException {
                        assertEquals(sessionUrl, urlStr);
                        return mMockConnection;
                    }
                };

        uploader.resumableUploadWithSessionUrl(sessionUrl, content);

        // Verify HTTP request method and headers
        verify(mMockConnection)
                .setRequestProperty(
                        "Content-Range",
                        String.format(
                                "bytes 0-%d/%d", contentBytes.length - 1, contentBytes.length));

        // Verify uploaded body content
        assertEquals("Hello, GCS Resumable Upload!", mOutputStream.toString());
    }

    @Test
    public void resumableUploadWithSessionUrl_retryAndResume() throws Exception {
        String sessionUrl = "https://storage.googleapis.com/upload/session/12345";
        byte[] contentBytes = "0123456789".getBytes(); // 10 bytes
        AbstractInputStreamContent content = new ByteArrayContent("text/plain", contentBytes);

        HttpURLConnection mockConnUpload1 = mock(HttpURLConnection.class);
        ByteArrayOutputStream stream1 = new ByteArrayOutputStream();
        when(mockConnUpload1.getOutputStream()).thenReturn(stream1);
        when(mockConnUpload1.getResponseCode())
                .thenReturn(HttpURLConnection.HTTP_UNAVAILABLE); // 503

        HttpURLConnection mockConnStatus = mock(HttpURLConnection.class);
        when(mockConnStatus.getResponseCode()).thenReturn(308); // Resume Incomplete
        when(mockConnStatus.getHeaderField("Range"))
                .thenReturn("bytes=0-4"); // 5 bytes received (0..4)

        HttpURLConnection mockConnUpload2 = mock(HttpURLConnection.class);
        ByteArrayOutputStream stream2 = new ByteArrayOutputStream();
        when(mockConnUpload2.getOutputStream()).thenReturn(stream2);
        when(mockConnUpload2.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        List<Long> sleepTimes = new ArrayList<>();
        GCSFileUploader uploader =
                new GCSFileUploader() {
                    private int mCallCount = 0;

                    @Override
                    protected HttpURLConnection createConnection(String urlStr) throws IOException {
                        mCallCount++;
                        if (mCallCount == 1) {
                            return mockConnUpload1;
                        } else if (mCallCount == 2) {
                            return mockConnStatus;
                        } else if (mCallCount == 3) {
                            return mockConnUpload2;
                        }
                        throw new IllegalStateException(
                                "Unexpected connection call: " + mCallCount);
                    }

                    @Override
                    protected void sleep(long timeMs) {
                        sleepTimes.add(timeMs);
                    }
                };

        uploader.resumableUploadWithSessionUrl(sessionUrl, content);

        // Verify stream1 received first 5 bytes ("01234")
        verify(mockConnUpload1).setRequestProperty("Content-Range", "bytes 0-9/10");
        assertEquals("0123456789", stream1.toString());

        // Verify status check request headers
        verify(mockConnStatus).setRequestProperty("Content-Range", "bytes */10");

        // Verify second upload segment request headers
        verify(mockConnUpload2).setRequestProperty("Content-Range", "bytes 5-9/10");

        // Verify stream2 received remaining 5 bytes ("56789")
        assertEquals("56789", stream2.toString());
        assertEquals(Collections.singletonList(1000L), sleepTimes);
    }

    @Test
    public void resumableUploadWithSessionUrl_nonRetriableError() throws Exception {
        String sessionUrl = "https://storage.googleapis.com/upload/session/12345";
        byte[] contentBytes = "test data".getBytes();
        AbstractInputStreamContent content = new ByteArrayContent("text/plain", contentBytes);

        when(mMockConnection.getResponseCode())
                .thenReturn(HttpURLConnection.HTTP_BAD_REQUEST); // 400

        GCSFileUploader uploader =
                new GCSFileUploader() {
                    @Override
                    protected HttpURLConnection createConnection(String urlStr) throws IOException {
                        return mMockConnection;
                    }
                };

        try {
            uploader.resumableUploadWithSessionUrl(sessionUrl, content);
            fail("Expected IOException on 400 Bad Request");
        } catch (IOException e) {
            // Expected exception
        }
    }
}
