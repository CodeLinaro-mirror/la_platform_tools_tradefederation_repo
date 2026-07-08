/*
 * Copyright (C) 2011 The Android Open Source Project
 *
 * Licensed under the Apache
 * License, Version 2.0 (the "License");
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
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

/** Unit tests for {@link SizeLimitedOutputStreamTest} */
@RunWith(JUnit4.class)
public class SizeLimitedOutputStreamTest {

    /** Test the file size limiting. */
    @Test
    public void testMaxFileSizeHelper() throws IOException {
        final byte[] data = new byte[29];

        // fill data with values
        for (byte i = 0; i < data.length; i++) {
            data[i] = i;
        }

        // use a max size of 20 - expect first 10 bytes to get dropped
        SizeLimitedOutputStream outStream = new SizeLimitedOutputStream(20, 4, "foo", "bar");
        try {
            outStream.write(data);
            outStream.close();
            InputStream readStream = outStream.getData();
            byte[] readData = new byte[64];
            int readDataPos = 0;
            int read;
            while ((read = readStream.read()) != -1) {
                readData[readDataPos] = (byte) read;
                readDataPos++;
            }
            int bytesRead = readDataPos;
            assertEquals(19, bytesRead);
            assertEquals(10, readData[0]);
            assertEquals(28, readData[18]);
        } finally {
            outStream.delete();
        }
    }

    @Test
    public void testGetData_currentFileMtimeStale() throws Exception {
        // Create with large limit so no auto-rollover
        SizeLimitedOutputStream outStream = new SizeLimitedOutputStream(1000, 2, "foo", "bar");
        try {
            // 1. Write initial data before startTime
            outStream.write("data_before".getBytes(StandardCharsets.UTF_8));
            outStream.flush();

            // Use reflection to get internal state
            Field filesField = SizeLimitedOutputStream.class.getDeclaredField("mFiles");
            filesField.setAccessible(true);
            File[] files = (File[]) filesField.get(outStream);

            Field posField = SizeLimitedOutputStream.class.getDeclaredField("mCurrentFilePos");
            posField.setAccessible(true);
            int currentPos = (int) posField.get(outStream);

            File currentFile = files[currentPos];

            // 2. Set mtime to past
            long pastTime = System.currentTimeMillis() - 10000; // 10s ago
            currentFile.setLastModified(pastTime);

            // 3. Set startTime to 5s ago (after pastTime)
            long startTime = System.currentTimeMillis() - 5000; // 5s ago

            // 4. Write new data after startTime
            outStream.write("data_after".getBytes(StandardCharsets.UTF_8));
            outStream.flush();

            // Simulate mtime not updating by forcing it back to pastTime
            currentFile.setLastModified(pastTime);

            // 5. Query data since startTime
            InputStream readStream = outStream.getData(startTime);
            byte[] readData = new byte[64];
            int readBytes = readStream.read(readData);

            // If the current file was skipped, we would get -1 (empty stream)
            // If it was not skipped, we should get the data (both data_before and data_after)
            assertTrue("Should not skip current file even if mtime is stale", readBytes > 0);
            String result = new String(readData, 0, readBytes, StandardCharsets.UTF_8);
            assertTrue(
                    "The returned data should contain the data written after the start time.",
                    result.contains("data_after"));
        } finally {
            outStream.delete();
        }
    }
}
