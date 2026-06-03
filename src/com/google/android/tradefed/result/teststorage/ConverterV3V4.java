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

import com.google.common.collect.ImmutableBiMap;
import com.google.internal.android.testresults.ants.v4.AconfigFlag;
import com.google.internal.android.testresults.ants.v4.AconfigFlags;
import com.google.internal.android.testresults.ants.v4.ArchiveEntry;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.DebugInfo;
import com.google.internal.android.testresults.ants.v4.ErrorType;
import com.google.internal.android.testresults.ants.v4.FlagPermission;
import com.google.internal.android.testresults.ants.v4.FlagState;
import com.google.internal.android.testresults.ants.v4.Metric;
import com.google.internal.android.testresults.ants.v4.MetricGroup;
import com.google.internal.android.testresults.ants.v4.Metrics;
import com.google.internal.android.testresults.ants.v4.Property;
import com.google.internal.android.testresults.ants.v4.Statistics;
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

    static DebugInfo toDebugInfoV4(
            com.google.api.services.androidbuildinternal.v3.model.DebugInfo v3Debug) {
        if (v3Debug == null) {
            return null;
        }

        // The underlying DebugInfo proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        DebugInfo.Builder builder =
                DebugInfo.newBuilder();
        // 1. string error_message
        if (v3Debug.getErrorMessage() != null) {
            builder.setErrorMessage(v3Debug.getErrorMessage());
        }
        // 2. string trace
        if (v3Debug.getTrace() != null) {
            builder.setTrace(v3Debug.getTrace());
        }
        // 3. ErrorType error_type
        if (v3Debug.getErrorType() != null) {
            builder.setErrorType(toErrorTypeV4(v3Debug.getErrorType()));
        }
        // 4. string phase_in_progress
        if (v3Debug.getPhaseInProgress() != null) {
            builder.setPhaseInProgress(v3Debug.getPhaseInProgress());
        }
        // 5. string error_name
        if (v3Debug.getErrorName() != null) {
            builder.setErrorName(v3Debug.getErrorName());
        }
        // 6. int64 error_code
        if (v3Debug.getErrorCode() != null) {
            builder.setErrorCode(v3Debug.getErrorCode());
        }
        // 7. string error_origin
        if (v3Debug.getErrorOrigin() != null) {
            builder.setErrorOrigin(v3Debug.getErrorOrigin());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.DebugInfo toDebugInfoV3(
            DebugInfo v4Debug) {
        if (v4Debug == null) {
            return null;
        }

        // The underlying DebugInfo proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.DebugInfo v3Debug =
                new com.google.api.services.androidbuildinternal.v3.model.DebugInfo();
        // 1. string error_message
        v3Debug.setErrorMessage(v4Debug.getErrorMessage());
        // 2. string trace
        v3Debug.setTrace(v4Debug.getTrace());
        // 3. ErrorType error_type
        if (v4Debug.getErrorType() != null) {
            v3Debug.setErrorType(ERROR_TYPE_MAP.get(v4Debug.getErrorType()));
        }
        // 4. string phase_in_progress
        v3Debug.setPhaseInProgress(v4Debug.getPhaseInProgress());
        // 5. string error_name
        v3Debug.setErrorName(v4Debug.getErrorName());
        // 6. int64 error_code
        v3Debug.setErrorCode(v4Debug.getErrorCode());
        // 7. string error_origin
        v3Debug.setErrorOrigin(v4Debug.getErrorOrigin());
        return v3Debug;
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

    /**
     * Converts V3 AconfigFlags to V4 AconfigFlags.
     */
    static AconfigFlags toAconfigFlagsV4(
            com.google.api.services.androidbuildinternal.v3.model.AconfigFlags v3Flags) {
        if (v3Flags == null) {
            return null;
        }

        // The underlying AconfigFlags proto is defined in Proto Editions ("2023")
        // where field presence is automatically enabled for all fields.

        AconfigFlags.Builder builder = AconfigFlags.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. repeated AconfigFlag aconfig_flags
        if (v3Flags.getAconfigFlags() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.AconfigFlag flag :
                    v3Flags.getAconfigFlags()) {
                AconfigFlag converted = toAconfigFlagV4(flag);
                if (converted != null) {
                    builder.addAconfigFlags(converted);
                }
            }
        }
        return builder.build();
    }

    /**
     * Converts V3 AconfigFlag to V4 AconfigFlag.
     */
    static AconfigFlag toAconfigFlagV4(
            com.google.api.services.androidbuildinternal.v3.model.AconfigFlag flag) {
        if (flag == null) {
            return null;
        }

        // The underlying AconfigFlag proto is defined in Proto Editions ("2023")
        // where field presence is automatically enabled for all fields even without the
        // "optional" keyword.
        //
        // When converting from V3 to V4, we only map non-null fields to preserve presence.

        AconfigFlag.Builder flagBuilder = AconfigFlag.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. string flag_package
        if (flag.getFlagPackage() != null) {
            flagBuilder.setFlagPackage(flag.getFlagPackage());
        }
        // 2. string flag_name
        if (flag.getFlagName() != null) {
            flagBuilder.setFlagName(flag.getFlagName());
        }
        // 3. string flag_namespace
        if (flag.getFlagNamespace() != null) {
            flagBuilder.setFlagNamespace(flag.getFlagNamespace());
        }
        // 4. FlagState state
        if (flag.getState() != null) {
            flagBuilder.setState(toFlagStateV4(flag.getState()));
        }
        // 5. FlagPermission permission
        if (flag.getPermission() != null) {
            flagBuilder.setPermission(toFlagPermissionV4(flag.getPermission()));
        }
        // 6. string description
        if (flag.getDescription() != null) {
            flagBuilder.setDescription(flag.getDescription());
        }
        // 7. string bug
        if (flag.getBug() != null) {
            flagBuilder.setBug(flag.getBug());
        }
        return flagBuilder.build();
    }

    /**
     * Converts V4 AconfigFlags to V3 AconfigFlags.
     */
    static com.google.api.services.androidbuildinternal.v3.model.AconfigFlags toAconfigFlagsV3(
            AconfigFlags v4Flags) {
        if (v4Flags == null) {
            return null;
        }

        // The underlying AconfigFlags proto is defined in Proto Editions ("2023")
        // where field presence is automatically enabled for all fields.

        com.google.api.services.androidbuildinternal.v3.model.AconfigFlags v3Flags =
                new com.google.api.services.androidbuildinternal.v3.model.AconfigFlags();
        // Convert all fields in order of proto definition:
        // 1. repeated AconfigFlag aconfig_flags
        if (v4Flags.getAconfigFlagsCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.AconfigFlag> list =
                    new java.util.ArrayList<>();
            for (AconfigFlag flag : v4Flags.getAconfigFlagsList()) {
                com.google.api.services.androidbuildinternal.v3.model.AconfigFlag converted = toAconfigFlagV3(flag);
                if (converted != null) {
                    list.add(converted);
                }
            }
            v3Flags.setAconfigFlags(list);
        }
        return v3Flags;
    }

    /**
     * Converts V4 AconfigFlag to V3 AconfigFlag.
     */
    static com.google.api.services.androidbuildinternal.v3.model.AconfigFlag toAconfigFlagV3(
            AconfigFlag flag) {
        if (flag == null) {
            return null;
        }

        // The underlying AconfigFlag proto is defined in Proto Editions ("2023")
        // where field presence is automatically enabled for all fields.
        //
        // When translating back to V3, we verify presence using hasField to avoid populating
        // default values in the V3 representation.

        com.google.api.services.androidbuildinternal.v3.model.AconfigFlag v3Flag =
                new com.google.api.services.androidbuildinternal.v3.model.AconfigFlag();
        // Convert all fields checking proto field presence (hasField):
        // 1. string flag_package
        if (flag.hasFlagPackage()) {
            v3Flag.setFlagPackage(flag.getFlagPackage());
        }
        // 2. string flag_name
        if (flag.hasFlagName()) {
            v3Flag.setFlagName(flag.getFlagName());
        }
        // 3. string flag_namespace
        if (flag.hasFlagNamespace()) {
            v3Flag.setFlagNamespace(flag.getFlagNamespace());
        }
        // 4. FlagState state
        if (flag.hasState()) {
            v3Flag.setState(FLAG_STATE_MAP.get(flag.getState()));
        }
        // 5. FlagPermission permission
        if (flag.hasPermission()) {
            v3Flag.setPermission(FLAG_PERMISSION_MAP.get(flag.getPermission()));
        }
        // 6. string description
        if (flag.hasDescription()) {
            v3Flag.setDescription(flag.getDescription());
        }
        // 7. string bug
        if (flag.hasBug()) {
            v3Flag.setBug(flag.getBug());
        }
        return v3Flag;
    }

    /**
     * Converts V3 Metrics to V4 Metrics.
     */
    static Metrics toMetricsV4(
            com.google.api.services.androidbuildinternal.v3.model.Metrics v3Metrics) {
        if (v3Metrics == null) {
            return null;
        }

        // The underlying Metrics proto is defined in proto3.

        Metrics.Builder builder = Metrics.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. repeated MetricGroup metric_groups
        if (v3Metrics.getMetricGroups() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.MetricGroup mg :
                    v3Metrics.getMetricGroups()) {
                MetricGroup converted = toMetricGroupV4(mg);
                if (converted != null) {
                    builder.addMetricGroups(converted);
                }
            }
        }
        return builder.build();
    }

    /**
     * Converts V3 MetricGroup to V4 MetricGroup.
     */
    static MetricGroup toMetricGroupV4(
            com.google.api.services.androidbuildinternal.v3.model.MetricGroup v3MetricGroup) {
        if (v3MetricGroup == null) {
            return null;
        }

        // The underlying MetricGroup proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        MetricGroup.Builder builder = MetricGroup.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. string name
        if (v3MetricGroup.getName() != null) {
            builder.setName(v3MetricGroup.getName());
        }
        // 2. repeated Metric metrics
        if (v3MetricGroup.getMetrics() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Metric m :
                    v3MetricGroup.getMetrics()) {
                Metric converted = toMetricV4(m);
                if (converted != null) {
                    builder.addMetrics(converted);
                }
            }
        }
        return builder.build();
    }

    /**
     * Converts V3 Metric to V4 Metric.
     */
    static Metric toMetricV4(
            com.google.api.services.androidbuildinternal.v3.model.Metric v3Metric) {
        if (v3Metric == null) {
            return null;
        }

        // The underlying Metric proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        Metric.Builder builder = Metric.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. int64 metadata_id
        if (v3Metric.getMetadataId() != null) {
            builder.setMetadataId(v3Metric.getMetadataId());
        }
        // 2. Statistics statistics
        if (v3Metric.getStatistics() != null) {
            Statistics converted = toStatisticsV4(v3Metric.getStatistics());
            if (converted != null) {
                builder.setStatistics(converted);
            }
        }
        return builder.build();
    }

    /**
     * Converts V3 Statistics to V4 Statistics.
     */
    static Statistics toStatisticsV4(
            com.google.api.services.androidbuildinternal.v3.model.Statistics v3Stats) {
        if (v3Stats == null) {
            return null;
        }

        // The underlying Statistics proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        Statistics.Builder builder = Statistics.newBuilder();
        // Convert all fields in order of proto definition.
        // 1. double mean
        if (v3Stats.getMean() != null) {
            builder.setMean(v3Stats.getMean());
        }
        // 2. double standard_deviation
        if (v3Stats.getStandardDeviation() != null) {
            builder.setStandardDeviation(v3Stats.getStandardDeviation());
        }
        // 3. double minimum
        if (v3Stats.getMinimum() != null) {
            builder.setMinimum(v3Stats.getMinimum());
        }
        // 4. double median
        if (v3Stats.getMedian() != null) {
            builder.setMedian(v3Stats.getMedian());
        }
        // 5. double maximum
        if (v3Stats.getMaximum() != null) {
            builder.setMaximum(v3Stats.getMaximum());
        }
        // 6. uint32 count
        if (v3Stats.getCount() != null) {
            builder.setCount(v3Stats.getCount().intValue());
        }
        return builder.build();
    }

    /**
     * Converts V4 Metrics to V3 Metrics.
     */
    static com.google.api.services.androidbuildinternal.v3.model.Metrics toMetricsV3(
            Metrics v4Metrics) {
        if (v4Metrics == null) {
            return null;
        }

        // The underlying Metrics proto is defined in proto3.

        com.google.api.services.androidbuildinternal.v3.model.Metrics v3Metrics =
                new com.google.api.services.androidbuildinternal.v3.model.Metrics();
        // Convert all fields in order of proto definition.
        // 1. repeated MetricGroup metric_groups
        if (v4Metrics.getMetricGroupsCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.MetricGroup> list =
                    new java.util.ArrayList<>();
            for (MetricGroup mg :
                    v4Metrics.getMetricGroupsList()) {
                com.google.api.services.androidbuildinternal.v3.model.MetricGroup converted = toMetricGroupV3(mg);
                if (converted != null) {
                    list.add(converted);
                }
            }
            v3Metrics.setMetricGroups(list);
        }
        return v3Metrics;
    }

    /**
     * Converts V4 MetricGroup to V3 MetricGroup.
     */
    static com.google.api.services.androidbuildinternal.v3.model.MetricGroup toMetricGroupV3(
            MetricGroup v4MetricGroup) {
        if (v4MetricGroup == null) {
            return null;
        }

        // The underlying MetricGroup proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.MetricGroup v3mg =
                new com.google.api.services.androidbuildinternal.v3.model.MetricGroup();
        // Convert all fields in order of proto definition.
        // 1. string name
        v3mg.setName(v4MetricGroup.getName());
        // 2. repeated Metric metrics
        if (v4MetricGroup.getMetricsCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Metric> mList =
                    new java.util.ArrayList<>();
            for (Metric m :
                    v4MetricGroup.getMetricsList()) {
                com.google.api.services.androidbuildinternal.v3.model.Metric converted = toMetricV3(m);
                if (converted != null) {
                    mList.add(converted);
                }
            }
            v3mg.setMetrics(mList);
        }
        return v3mg;
    }

    /**
     * Converts V4 Metric to V3 Metric.
     */
    static com.google.api.services.androidbuildinternal.v3.model.Metric toMetricV3(
            Metric v4Metric) {
        if (v4Metric == null) {
            return null;
        }

        // The underlying Metric proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.Metric v3m =
                new com.google.api.services.androidbuildinternal.v3.model.Metric();
        // Convert all fields checking proto field presence.
        // 1. int64 metadata_id
        v3m.setMetadataId(v4Metric.getMetadataId());
        // 2. Statistics statistics
        if (v4Metric.hasStatistics()) {
            com.google.api.services.androidbuildinternal.v3.model.Statistics converted = toStatisticsV3(v4Metric.getStatistics());
            if (converted != null) {
                v3m.setStatistics(converted);
            }
        }
        return v3m;
    }

    /**
     * Converts V4 Statistics to V3 Statistics.
     */
    static com.google.api.services.androidbuildinternal.v3.model.Statistics toStatisticsV3(
            Statistics v4Stats) {
        if (v4Stats == null) {
            return null;
        }

        // The underlying Statistics proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.Statistics v3Stats =
                new com.google.api.services.androidbuildinternal.v3.model.Statistics();
        // Convert all fields in order of proto definition.
        // 1. double mean
        v3Stats.setMean(v4Stats.getMean());
        // 2. double standard_deviation
        v3Stats.setStandardDeviation(v4Stats.getStandardDeviation());
        // 3. double minimum
        v3Stats.setMinimum(v4Stats.getMinimum());
        // 4. double median
        v3Stats.setMedian(v4Stats.getMedian());
        // 5. double maximum
        v3Stats.setMaximum(v4Stats.getMaximum());
        // 6. uint32 count
        v3Stats.setCount((long) v4Stats.getCount());
        return v3Stats;
    }

    private static final ErrorType toErrorTypeV4(String value) {
        ErrorType result = ERROR_TYPE_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown error type: '" + value + "'");
        }
        return result;
    }

    private static final FlagState toFlagStateV4(String value) {
        FlagState result = FLAG_STATE_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown flag state: '" + value + "'");
        }
        return result;
    }

    private static final FlagPermission toFlagPermissionV4(String value) {
        FlagPermission result = FLAG_PERMISSION_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown flag permission: '" + value + "'");
        }
        return result;
    }

    private static final ImmutableBiMap<ErrorType, String> ERROR_TYPE_MAP =
            new ImmutableBiMap.Builder<ErrorType, String>()
                    .put(ErrorType.ERROR_TYPE_UNSPECIFIED, "unspecified")
                    .put(ErrorType.TEST_FAILURE, "testFailure")
                    .put(ErrorType.TIMEOUT, "timeout")
                    .put(ErrorType.TEST_CANCELLED, "testCancelled")
                    .put(ErrorType.INFRA_ERROR, "infraError")
                    .put(ErrorType.SYSTEM_UNDER_TEST_CRASHED, "systemUnderTestCrashed")
                    .put(ErrorType.NOT_EXECUTED, "notExecuted")
                    .put(ErrorType.LOST_SYSTEM_UNDER_TEST, "lostSystemUnderTest")
                    .put(ErrorType.DEPENDENCY_ISSUE, "dependencyIssue")
                    .put(ErrorType.CUSTOMER_ISSUE, "customerIssue")
                    .build();

    private static final ImmutableBiMap<FlagState, String> FLAG_STATE_MAP =
            new ImmutableBiMap.Builder<FlagState, String>()
                    .put(FlagState.FLAG_STATE_UNSPECIFIED, "unspecified")
                    .put(FlagState.FLAG_STATE_ENABLED, "enabled")
                    .put(FlagState.FLAG_STATE_DISABLED, "disabled")
                    .build();

    private static final ImmutableBiMap<FlagPermission, String> FLAG_PERMISSION_MAP =
            new ImmutableBiMap.Builder<FlagPermission, String>()
                    .put(FlagPermission.FLAG_PERMISSION_UNSPECIFIED, "unspecified")
                    .put(FlagPermission.FLAG_PERMISSION_READ_ONLY, "readOnly")
                    .put(FlagPermission.FLAG_PERMISSION_READ_WRITE, "readWrite")
                    .build();
}
