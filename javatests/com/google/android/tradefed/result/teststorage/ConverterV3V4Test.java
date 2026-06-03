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

import com.google.api.services.androidbuildinternal.v3.model.*;
import com.google.common.collect.ImmutableList;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Unit tests for {@link ConverterV3V4}. */
@RunWith(JUnit4.class)
public final class ConverterV3V4Test {
    // ==========================================================
    // BuildArtifactMetadata Tests (Proto2)
    // ==========================================================

    @Test
    public void testBuildArtifactMetadata_roundTrip() {
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();
        // 1. optional string name
        v3.setName("artifact.txt");
        // 2. optional int64 size
        v3.setSize(1024L);
        // 3. optional int64 last_modified_time
        v3.setLastModifiedTime(1600000000000L);
        // 4. optional string md5
        v3.setMd5("abcdef0123456789");
        // 5. optional string content_type
        v3.setContentType("text/plain");
        // 6. optional string revision
        v3.setRevision("rev123");
        // 7. optional int64 creation_time
        v3.setCreationTime(1500000000000L);
        // 8. optional fixed32 crc32
        v3.setCrc32(4294967295L);
        // 9. optional string artifact_type
        v3.setArtifactType("LOGCAT");
        // 10. optional string invocation_id
        v3.setInvocationId("I12345");
        // 11. optional string work_unit_id
        v3.setWorkUnitId("WU67890");
        // 12. optional string test_result_id
        v3.setTestResultId("TR111222");
        // 13. optional string storage_path
        v3.setStoragePath("/path/to/storage");
        // 14. optional string google_file_pointer
        v3.setGoogleFilePointer("googlefile:/cns/path");
        // 15. repeated ArchiveEntry archive_entries
        ArchiveEntry entry = new ArchiveEntry();
        // Set only one nested field
        entry.setPath("nested/path.txt");
        v3.setArchiveEntries(ImmutableList.of(entry));
        // TODO: 101. optional gdata.Media data is not converted.

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(
                ConverterV3V4.toBuildArtifactMetadataV4(v3));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    @Test
    public void testBuildArtifactMetadata_emptyRoundTrip() {
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();
        // 1. optional string name
        v3.setName("");
        // 2. optional int64 size
        v3.setSize(0L);
        // 3. optional int64 last_modified_time
        v3.setLastModifiedTime(0L);
        // 4. optional string md5
        v3.setMd5("");
        // 5. optional string content_type
        v3.setContentType("");
        // 6. optional string revision
        v3.setRevision("");
        // 7. optional int64 creation_time
        v3.setCreationTime(0L);
        // 8. optional fixed32 crc32
        v3.setCrc32(0L);
        // 9. optional string artifact_type
        v3.setArtifactType("");
        // 10. optional string invocation_id
        v3.setInvocationId("");
        // 11. optional string work_unit_id
        v3.setWorkUnitId("");
        // 12. optional string test_result_id
        v3.setTestResultId("");
        // 13. optional string storage_path
        v3.setStoragePath("");
        // 14. optional string google_file_pointer
        v3.setGoogleFilePointer("");
        // 15. repeated ArchiveEntry archive_entries
        ArchiveEntry entry = new ArchiveEntry();
        // Set only one nested field
        entry.setPath("");
        v3.setArchiveEntries(ImmutableList.of(entry));
        // TODO: 101. optional gdata.Media data is not converted.

        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata v4 =
                ConverterV3V4.toBuildArtifactMetadataV4(v3);

        // Expect equivalent to empty v4 proto with empty values explicitly set on fields with presence:
        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata expectedV4 =
                com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata.newBuilder()
                        .setName("")
                        .setSize(0L)
                        .setLastModifiedTime(0L)
                        .setMd5("")
                        .setContentType("")
                        .setRevision("")
                        .setCreationTime(0L)
                        .setCrc32(0)
                        .setArtifactType("")
                        .setInvocationId("")
                        .setWorkUnitId("")
                        .setTestResultId("")
                        .setStoragePath("")
                        .setGoogleFilePointer("")
                        .addArchiveEntries(
                                com.google.internal.android.testresults.ants.v4.ArchiveEntry.newBuilder()
                                        .setPath(""))
                        .build();

        assertEquals(expectedV4, v4);

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(v4);

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    @Test
    public void testBuildArtifactMetadata_nullRoundTrip() {
        BuildArtifactMetadata v3 = new BuildArtifactMetadata();

        BuildArtifactMetadata convertedV3 = ConverterV3V4.toBuildArtifactMetadataV3(
                ConverterV3V4.toBuildArtifactMetadataV4(v3));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    // ==========================================================
    // ArchiveEntry Tests (Proto2)
    // ==========================================================

    @Test
    public void testArchiveEntry_roundTrip() {
        ArchiveEntry entry = new ArchiveEntry();
        // 1. optional string path
        entry.setPath("a/b/c.txt");
        // 2. optional int64 size
        entry.setSize(512L);
        // 3. optional string content_type
        entry.setContentType("text/plain");
        // 4. optional string artifact_type
        entry.setArtifactType("HOST_LOG");

        ArchiveEntry convertedV3 = ConverterV3V4.toArchiveEntryV3(
                ConverterV3V4.toArchiveEntryV4(entry));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(entry, convertedV3);
    }

    @Test
    public void testArchiveEntry_emptyRoundTrip() {
        ArchiveEntry entry = new ArchiveEntry();
        // 1. optional string path
        entry.setPath("");
        // 2. optional int64 size
        entry.setSize(0L);
        // 3. optional string content_type
        entry.setContentType("");
        // 4. optional string artifact_type
        entry.setArtifactType("");

        com.google.internal.android.testresults.ants.v4.ArchiveEntry v4 =
                ConverterV3V4.toArchiveEntryV4(entry);

        // Expect equivalent to empty v4 proto with empty values explicitly set on fields with presence:
        com.google.internal.android.testresults.ants.v4.ArchiveEntry expectedV4 =
                com.google.internal.android.testresults.ants.v4.ArchiveEntry.newBuilder()
                        .setPath("")
                        .setSize(0L)
                        .setContentType("")
                        .setArtifactType("")
                        .build();

        assertEquals(expectedV4, v4);

        ArchiveEntry convertedV3 = ConverterV3V4.toArchiveEntryV3(v4);

        // Verify V4 to V3 round-trips correctly.
        assertEquals(entry, convertedV3);
    }

    @Test
    public void testArchiveEntry_nullRoundTrip() {
        ArchiveEntry entry = new ArchiveEntry();

        ArchiveEntry convertedV3 = ConverterV3V4.toArchiveEntryV3(
                ConverterV3V4.toArchiveEntryV4(entry));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(entry, convertedV3);
    }

    // ==========================================================
    // Property Tests (Proto3)
    // ==========================================================

    @Test
    public void testProperty_roundTrip() {
        Property prop = new Property();
        // 1. string name
        prop.setName("prop-name");
        // 2. string value
        prop.setValue("prop-value");

        Property convertedV3 = ConverterV3V4.toPropertyV3(
                ConverterV3V4.toPropertyV4(prop));

        assertEquals(prop, convertedV3);
    }

    @Test
    public void testProperty_emptyRoundTrip() {
        Property prop = createEmptyProperty();

        com.google.internal.android.testresults.ants.v4.Property v4 =
                ConverterV3V4.toPropertyV4(prop);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance(),
                v4);

        Property convertedV3 = ConverterV3V4.toPropertyV3(v4);

        assertEquals(prop, convertedV3);
    }

    // ==========================================================
    // Timing Tests (Proto3)
    // ==========================================================

    @Test
    public void testTiming_roundTrip() {
        Timing timing = new Timing();
        // 1. int64 creation_timestamp
        timing.setCreationTimestamp(1000000L);
        // 2. int64 complete_timestamp
        timing.setCompleteTimestamp(2000000L);

        Timing convertedV3 = ConverterV3V4.toTimingV3(
                ConverterV3V4.toTimingV4(timing));

        assertEquals(timing, convertedV3);
    }

    @Test
    public void testTiming_emptyRoundTrip() {
        Timing timing = createEmptyTiming();

        com.google.internal.android.testresults.ants.v4.Timing v4 =
                ConverterV3V4.toTimingV4(timing);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.Timing.getDefaultInstance(),
                v4);

        Timing convertedV3 = ConverterV3V4.toTimingV3(v4);

        assertEquals(timing, convertedV3);
    }


    private static Property createEmptyProperty() {
        Property prop = new Property();
        prop.setName("");
        prop.setValue("");
        return prop;
    }

    private static Timing createEmptyTiming() {
        Timing timing = new Timing();
        timing.setCreationTimestamp(0L);
        timing.setCompleteTimestamp(0L);
        return timing;
    }

}
