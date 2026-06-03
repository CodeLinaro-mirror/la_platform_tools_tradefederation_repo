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

import com.google.internal.android.testresults.ants.v4.ArchiveEntry;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.Property;
import com.google.internal.android.testresults.ants.v4.Timing;
public final class ConverterV3V4 {

    private ConverterV3V4() {}

    // ==========================================================
    // BuildArtifactMetadata Converters
    // All fields have presence information.
    // ==========================================================

    public static BuildArtifactMetadata toBuildArtifactMetadataV4(
            com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata v3Artifact) {
        if (v3Artifact == null) {
            return null;
        }

        // The underlying BuildArtifactMetadata proto is defined in proto2 and the proto
        // explicitly specifies field presence for primitive fields.
        //
        // It is therefore important to distinguish between the null value and the empty value
        // for primitive types, as they have different meanings.

        BuildArtifactMetadata.Builder builder = BuildArtifactMetadata.newBuilder();

        // Convert all fields in order of proto definition.
        // 1. optional string name
        if (v3Artifact.getName() != null) {
            builder.setName(v3Artifact.getName());
        }
        // 2. optional int64 size
        if (v3Artifact.getSize() != null) {
            builder.setSize(v3Artifact.getSize());
        }
        // 3. optional int64 last_modified_time
        if (v3Artifact.getLastModifiedTime() != null) {
            builder.setLastModifiedTime(v3Artifact.getLastModifiedTime());
        }
        // 4. optional string md5
        if (v3Artifact.getMd5() != null) {
            builder.setMd5(v3Artifact.getMd5());
        }
        // 5. optional string content_type
        if (v3Artifact.getContentType() != null) {
            builder.setContentType(v3Artifact.getContentType());
        }
        // 6. optional string revision
        if (v3Artifact.getRevision() != null) {
            builder.setRevision(v3Artifact.getRevision());
        }
        // 7. optional int64 creation_time
        if (v3Artifact.getCreationTime() != null) {
            builder.setCreationTime(v3Artifact.getCreationTime());
        }
        // 8. optional fixed32 crc32
        if (v3Artifact.getCrc32() != null) {
            builder.setCrc32(v3Artifact.getCrc32().intValue());
        }
        // 9. optional string artifact_type
        if (v3Artifact.getArtifactType() != null) {
            builder.setArtifactType(v3Artifact.getArtifactType());
        }
        // 10. optional string invocation_id
        if (v3Artifact.getInvocationId() != null) {
            builder.setInvocationId(v3Artifact.getInvocationId());
        }
        // 11. optional string work_unit_id
        if (v3Artifact.getWorkUnitId() != null) {
            builder.setWorkUnitId(v3Artifact.getWorkUnitId());
        }
        // 12. optional string test_result_id
        if (v3Artifact.getTestResultId() != null) {
            builder.setTestResultId(v3Artifact.getTestResultId());
        }
        // 13. optional string storage_path
        if (v3Artifact.getStoragePath() != null) {
            builder.setStoragePath(v3Artifact.getStoragePath());
        }
        // 14. optional string google_file_pointer
        if (v3Artifact.getGoogleFilePointer() != null) {
            builder.setGoogleFilePointer(v3Artifact.getGoogleFilePointer());
        }
        // 15. repeated ArchiveEntry archive_entries
        if (v3Artifact.getArchiveEntries() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry entry : v3Artifact.getArchiveEntries()) {
                ArchiveEntry converted = toArchiveEntryV4(entry);
                if (converted != null) {
                    builder.addArchiveEntries(converted);
                }
            }
        }
        // 101. optional gdata.Media data
        // TODO: data is not converted.

        return builder.build();
    }

    public static com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata toBuildArtifactMetadataV3(
            BuildArtifactMetadata v4Artifact) {
        if (v4Artifact == null) {
            return null;
        }
        com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata v3Artifact = new com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata();

        // Convert all fields checking proto field presence (hasField):
        // 1. optional string name
        if (v4Artifact.hasName()) {
            v3Artifact.setName(v4Artifact.getName());
        }
        // 2. optional int64 size
        if (v4Artifact.hasSize()) {
            v3Artifact.setSize(v4Artifact.getSize());
        }
        // 3. optional int64 last_modified_time
        if (v4Artifact.hasLastModifiedTime()) {
            v3Artifact.setLastModifiedTime(v4Artifact.getLastModifiedTime());
        }
        // 4. optional string md5
        if (v4Artifact.hasMd5()) {
            v3Artifact.setMd5(v4Artifact.getMd5());
        }
        // 5. optional string content_type
        if (v4Artifact.hasContentType()) {
            v3Artifact.setContentType(v4Artifact.getContentType());
        }
        // 6. optional string revision
        if (v4Artifact.hasRevision()) {
            v3Artifact.setRevision(v4Artifact.getRevision());
        }
        // 7. optional int64 creation_time
        if (v4Artifact.hasCreationTime()) {
            v3Artifact.setCreationTime(v4Artifact.getCreationTime());
        }
        // 8. optional fixed32 crc32
        if (v4Artifact.hasCrc32()) {
            v3Artifact.setCrc32(Integer.toUnsignedLong(v4Artifact.getCrc32()));
        }
        // 9. optional string artifact_type
        if (v4Artifact.hasArtifactType()) {
            v3Artifact.setArtifactType(v4Artifact.getArtifactType());
        }
        // 10. optional string invocation_id
        if (v4Artifact.hasInvocationId()) {
            v3Artifact.setInvocationId(v4Artifact.getInvocationId());
        }
        // 11. optional string work_unit_id
        if (v4Artifact.hasWorkUnitId()) {
            v3Artifact.setWorkUnitId(v4Artifact.getWorkUnitId());
        }
        // 12. optional string test_result_id
        if (v4Artifact.hasTestResultId()) {
            v3Artifact.setTestResultId(v4Artifact.getTestResultId());
        }
        // 13. optional string storage_path
        if (v4Artifact.hasStoragePath()) {
            v3Artifact.setStoragePath(v4Artifact.getStoragePath());
        }
        // 14. optional string google_file_pointer
        if (v4Artifact.hasGoogleFilePointer()) {
            v3Artifact.setGoogleFilePointer(v4Artifact.getGoogleFilePointer());
        }
        // 15. repeated ArchiveEntry archive_entries
        if (v4Artifact.getArchiveEntriesCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry> list = new java.util.ArrayList<>();
            for (ArchiveEntry entry : v4Artifact.getArchiveEntriesList()) {
                com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry converted = toArchiveEntryV3(entry);
                if (converted != null) {
                    list.add(converted);
                }
            }
            v3Artifact.setArchiveEntries(list);
        }
        // 101. optional gdata.Media data
        // TODO: data is not converted.

        return v3Artifact;
    }

    static Property toPropertyV4(
            com.google.api.services.androidbuildinternal.v3.model.Property v3Prop) {
        if (v3Prop == null) {
            return null;
        }

        // The underlying Property proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        Property.Builder builder =
                Property.newBuilder();
        // 1. string name
        if (v3Prop.getName() != null) {
            builder.setName(v3Prop.getName());
        }
        // 2. string value
        if (v3Prop.getValue() != null) {
            builder.setValue(v3Prop.getValue());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.Property toPropertyV3(
            Property v4Prop) {
        if (v4Prop == null) {
            return null;
        }

        // The underlying Property proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.Property v3Prop =
                new com.google.api.services.androidbuildinternal.v3.model.Property();
        // 1. string name
        v3Prop.setName(v4Prop.getName());
        // 2. string value
        v3Prop.setValue(v4Prop.getValue());
        return v3Prop;
    }

    static Timing toTimingV4(
            com.google.api.services.androidbuildinternal.v3.model.Timing v3Timing) {
        if (v3Timing == null) {
            return null;
        }

        // The underlying Timing proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        Timing.Builder builder =
                Timing.newBuilder();
        // 1. int64 creation_timestamp
        if (v3Timing.getCreationTimestamp() != null) {
            builder.setCreationTimestamp(v3Timing.getCreationTimestamp());
        }
        // 2. int64 complete_timestamp
        if (v3Timing.getCompleteTimestamp() != null) {
            builder.setCompleteTimestamp(v3Timing.getCompleteTimestamp());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.Timing toTimingV3(
            Timing v4Timing) {
        if (v4Timing == null) {
            return null;
        }

        // The underlying Timing proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.Timing v3Timing =
                new com.google.api.services.androidbuildinternal.v3.model.Timing();
        // 1. int64 creation_timestamp
        v3Timing.setCreationTimestamp(v4Timing.getCreationTimestamp());
        // 2. int64 complete_timestamp
        v3Timing.setCompleteTimestamp(v4Timing.getCompleteTimestamp());
        return v3Timing;
    }

    static ArchiveEntry toArchiveEntryV4(
            com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry v3Entry) {
        if (v3Entry == null) {
            return null;
        }

        // The underlying ArchiveEntry proto is defined in proto2 and the proto
        // explicitly specifies field presence for primitive fields.
        //
        // It is therefore important to distinguish between the null value and the empty value
        // for primitive types, as they have different meanings.

        ArchiveEntry.Builder builder = ArchiveEntry.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. optional string path
        if (v3Entry.getPath() != null) {
            builder.setPath(v3Entry.getPath());
        }
        // 2. optional int64 size
        if (v3Entry.getSize() != null) {
            builder.setSize(v3Entry.getSize());
        }
        // 3. optional string content_type
        if (v3Entry.getContentType() != null) {
            builder.setContentType(v3Entry.getContentType());
        }
        // 4. optional string artifact_type
        if (v3Entry.getArtifactType() != null) {
            builder.setArtifactType(v3Entry.getArtifactType());
        }
        return builder.build();
    }

    /**
     * Converts V4 ArchiveEntry to V3 ArchiveEntry.
     */
    static com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry toArchiveEntryV3(
            ArchiveEntry v4Entry) {
        if (v4Entry == null) {
            return null;
        }

        // The underlying ArchiveEntry proto is defined in proto2 and the proto
        // explicitly specifies field presence for primitive fields.
        //
        // When translating back to v3, we must check the presence of the field using hasField
        // before retrieving and setting the value to ensure we do not populate default values
        // in the v3 representation unless they were explicitly set.

        com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry v3Entry =
                new com.google.api.services.androidbuildinternal.v3.model.ArchiveEntry();
        // Convert all fields checking proto field presence (hasField):
        // 1. optional string path
        if (v4Entry.hasPath()) {
            v3Entry.setPath(v4Entry.getPath());
        }
        // 2. optional int64 size
        if (v4Entry.hasSize()) {
            v3Entry.setSize(v4Entry.getSize());
        }
        // 3. optional string content_type
        if (v4Entry.hasContentType()) {
            v3Entry.setContentType(v4Entry.getContentType());
        }
        // 4. optional string artifact_type
        if (v4Entry.hasArtifactType()) {
            v3Entry.setArtifactType(v4Entry.getArtifactType());
        }
        return v3Entry;
    }
}
