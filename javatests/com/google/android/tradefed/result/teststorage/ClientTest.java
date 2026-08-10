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

package com.google.android.tradefed.result.teststorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.androidbuildinternal.v3.Androidbuildinternal;
import com.google.api.services.androidbuildinternal.v3.model.TestResult;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.IOException;
import java.util.Collections;

/** Unit tests for {@link Client}. */
@RunWith(JUnit4.class)
public final class ClientTest {

    private Androidbuildinternal createAndroidbuildClient(HttpTransport transport) {
        return new Androidbuildinternal.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test")
                .setRootUrl("http://localhost/")
                .setServicePath("androidbuildinternal/v3/")
                .build();
    }

    private Client createClient(Androidbuildinternal client, boolean withUploadThread) {
        return new Client(client, null, false, withUploadThread, false, 200, 0);
    }

    @Test
    public void testForceUpload_rpcIOException_bubblesExceptionInFinalizeUploads()
            throws Exception {
        HttpTransport transport =
                new HttpTransport() {
                    @Override
                    protected LowLevelHttpRequest buildRequest(String method, String url)
                            throws IOException {
                        return new LowLevelHttpRequest() {
                            @Override
                            public void addHeader(String name, String value) {}

                            @Override
                            public LowLevelHttpResponse execute() throws IOException {
                                throw new IOException("fake failure");
                            }
                        };
                    }
                };

        Client client = createClient(createAndroidbuildClient(transport), true);
        TestResult r0 = new TestResult().setInvocationId("inv-123");

        client.uploadResult(new TestResultUploadRequest(r0, Collections.emptyList()));
        client.uploadAssociations(Collections.emptyList(), 0);

        try {
            client.finalizeUploads();
            fail("Expected IOException from forceUpload");
        } catch (IOException e) {
            assertEquals(
                    "dropped 1 test results: Http batch upload error fake failure", e.getMessage());
        }
    }
}
