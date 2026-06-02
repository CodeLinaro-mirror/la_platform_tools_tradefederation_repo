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
import static org.junit.Assert.assertNull;

import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Unit tests for {@link ConverterV3V4}. */
@RunWith(JUnit4.class)
public final class ConverterV3V4Test {

    @Test
    public void testToV4_null() {
        assertNull(ConverterV3V4.toBuildArtifactMetadataV4(null));
    }

    @Test
    public void testToV3_null() {
        assertNull(ConverterV3V4.toBuildArtifactMetadataV3(null));
    }

    @Test
    public void testConversionBidirectional() {
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();
        // 1. name
        v3.setName("artifact-name");
        // 2. size
        v3.setSize(1024L);
        // 3. last_modified_time
        v3.setLastModifiedTime(1600000005000L);
        // 4. md5
        v3.setMd5("d41d8cd98f00b204e9800998ecf8427e");
        // 5. content_type
        v3.setContentType("text/plain");
        // 6. revision
        v3.setRevision("rev-12345");
        // 7. creation_time
        v3.setCreationTime(1600000000000L);
        // 8. crc32
        v3.setCrc32(4294967295L);
        // 9. artifact_type
        v3.setArtifactType("LOG");
        // 10. invocation_id
        v3.setInvocationId("i12345");
        // 11. work_unit_id
        v3.setWorkUnitId("w67890");
        // 12. test_result_id
        v3.setTestResultId("r112233");
        // 13. storage_path
        v3.setStoragePath("/some/storage/path");
        // 14. google_file_pointer
        v3.setGoogleFilePointer("googlefile:/some/path");

        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata v4 =
                ConverterV3V4.toBuildArtifactMetadataV4(v3);

        // Verify in proto field order
        assertEquals("artifact-name", v4.getName());
        assertEquals(1024L, v4.getSize());
        assertEquals(1600000005000L, v4.getLastModifiedTime());
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", v4.getMd5());
        assertEquals("text/plain", v4.getContentType());
        assertEquals("rev-12345", v4.getRevision());
        assertEquals(1600000000000L, v4.getCreationTime());
        assertEquals(-1, v4.getCrc32()); // 4294967295 as signed int is -1
        assertEquals("LOG", v4.getArtifactType());
        assertEquals("i12345", v4.getInvocationId());
        assertEquals("w67890", v4.getWorkUnitId());
        assertEquals("r112233", v4.getTestResultId());
        assertEquals("/some/storage/path", v4.getStoragePath());
        assertEquals("googlefile:/some/path", v4.getGoogleFilePointer());

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(v4);

        // Verify bidirection in proto field order
        assertEquals(v3.getName(), convertedV3.getName());
        assertEquals(v3.getSize(), convertedV3.getSize());
        assertEquals(v3.getLastModifiedTime(), convertedV3.getLastModifiedTime());
        assertEquals(v3.getMd5(), convertedV3.getMd5());
        assertEquals(v3.getContentType(), convertedV3.getContentType());
        assertEquals(v3.getRevision(), convertedV3.getRevision());
        assertEquals(v3.getCreationTime(), convertedV3.getCreationTime());
        assertEquals(v3.getCrc32(), convertedV3.getCrc32());
        assertEquals(v3.getArtifactType(), convertedV3.getArtifactType());
        assertEquals(v3.getInvocationId(), convertedV3.getInvocationId());
        assertEquals(v3.getWorkUnitId(), convertedV3.getWorkUnitId());
        assertEquals(v3.getTestResultId(), convertedV3.getTestResultId());
        assertEquals(v3.getStoragePath(), convertedV3.getStoragePath());
        assertEquals(v3.getGoogleFilePointer(), convertedV3.getGoogleFilePointer());
    }

    @Test
    public void testConversionEmptyStrings() {
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();
        v3.setName("");
        v3.setSize(0L);
        v3.setLastModifiedTime(0L);
        v3.setMd5("");
        v3.setContentType("");
        v3.setRevision("");
        v3.setCreationTime(0L);
        v3.setCrc32(0L);
        v3.setArtifactType("");
        v3.setInvocationId("");
        v3.setWorkUnitId("");
        v3.setTestResultId("");
        v3.setStoragePath("");
        v3.setGoogleFilePointer("");

        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata v4 =
                ConverterV3V4.toBuildArtifactMetadataV4(v3);

        // Verify in proto field order
        assertEquals("", v4.getName());
        assertEquals(0L, v4.getSize());
        assertEquals(0L, v4.getLastModifiedTime());
        assertEquals("", v4.getMd5());
        assertEquals("", v4.getContentType());
        assertEquals("", v4.getRevision());
        assertEquals(0L, v4.getCreationTime());
        assertEquals(0, v4.getCrc32());
        assertEquals("", v4.getArtifactType());
        assertEquals("", v4.getInvocationId());
        assertEquals("", v4.getWorkUnitId());
        assertEquals("", v4.getTestResultId());
        assertEquals("", v4.getStoragePath());
        assertEquals("", v4.getGoogleFilePointer());

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(v4);

        // Verify bidirection in proto field order
        assertEquals("", convertedV3.getName());
        assertEquals(Long.valueOf(0L), convertedV3.getSize());
        assertEquals(Long.valueOf(0L), convertedV3.getLastModifiedTime());
        assertEquals("", convertedV3.getMd5());
        assertEquals("", convertedV3.getContentType());
        assertEquals("", convertedV3.getRevision());
        assertEquals(Long.valueOf(0L), convertedV3.getCreationTime());
        assertEquals(Long.valueOf(0L), convertedV3.getCrc32());
        assertEquals("", convertedV3.getArtifactType());
        assertEquals("", convertedV3.getInvocationId());
        assertEquals("", convertedV3.getWorkUnitId());
        assertEquals("", convertedV3.getTestResultId());
        assertEquals("", convertedV3.getStoragePath());
        assertEquals("", convertedV3.getGoogleFilePointer());
    }

    @Test
    public void testConversionUnsetFields() {
        // Create empty V3 metadata with all fields explicitly set to null
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();
        v3.setName(null);
        v3.setSize(null);
        v3.setLastModifiedTime(null);
        v3.setMd5(null);
        v3.setContentType(null);
        v3.setRevision(null);
        v3.setCreationTime(null);
        v3.setCrc32(null);
        v3.setArtifactType(null);
        v3.setInvocationId(null);
        v3.setWorkUnitId(null);
        v3.setTestResultId(null);
        v3.setStoragePath(null);
        v3.setGoogleFilePointer(null);

        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata v4 =
                ConverterV3V4.toBuildArtifactMetadataV4(v3);

        // Verify that all fields are unset (hasField() returns false) in V4
        org.junit.Assert.assertFalse(v4.hasName());
        org.junit.Assert.assertFalse(v4.hasSize());
        org.junit.Assert.assertFalse(v4.hasLastModifiedTime());
        org.junit.Assert.assertFalse(v4.hasMd5());
        org.junit.Assert.assertFalse(v4.hasContentType());
        org.junit.Assert.assertFalse(v4.hasRevision());
        org.junit.Assert.assertFalse(v4.hasCreationTime());
        org.junit.Assert.assertFalse(v4.hasCrc32());
        org.junit.Assert.assertFalse(v4.hasArtifactType());
        org.junit.Assert.assertFalse(v4.hasInvocationId());
        org.junit.Assert.assertFalse(v4.hasWorkUnitId());
        org.junit.Assert.assertFalse(v4.hasTestResultId());
        org.junit.Assert.assertFalse(v4.hasStoragePath());
        org.junit.Assert.assertFalse(v4.hasGoogleFilePointer());

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(v4);

        // Verify that all fields are preserved as null in V3
        assertNull(convertedV3.getName());
        assertNull(convertedV3.getSize());
        assertNull(convertedV3.getLastModifiedTime());
        assertNull(convertedV3.getMd5());
        assertNull(convertedV3.getContentType());
        assertNull(convertedV3.getRevision());
        assertNull(convertedV3.getCreationTime());
        assertNull(convertedV3.getCrc32());
        assertNull(convertedV3.getArtifactType());
        assertNull(convertedV3.getInvocationId());
        assertNull(convertedV3.getWorkUnitId());
        assertNull(convertedV3.getTestResultId());
        assertNull(convertedV3.getStoragePath());
        assertNull(convertedV3.getGoogleFilePointer());
    }
}
