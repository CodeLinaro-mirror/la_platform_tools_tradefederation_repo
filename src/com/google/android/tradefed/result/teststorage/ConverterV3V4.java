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
import com.google.internal.android.testresults.ants.v4.AggregationDetail;
import com.google.internal.android.testresults.ants.v4.AggregationLevel;
import com.google.internal.android.testresults.ants.v4.AggregationStatus;
import com.google.internal.android.testresults.ants.v4.ArchiveEntry;
import com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata;
import com.google.internal.android.testresults.ants.v4.BuildDescriptor;
import com.google.internal.android.testresults.ants.v4.DebugInfo;
import com.google.internal.android.testresults.ants.v4.ErrorType;
import com.google.internal.android.testresults.ants.v4.FlagPermission;
import com.google.internal.android.testresults.ants.v4.FlagState;
import com.google.internal.android.testresults.ants.v4.Invocation;
import com.google.internal.android.testresults.ants.v4.Metric;
import com.google.internal.android.testresults.ants.v4.MetricGroup;
import com.google.internal.android.testresults.ants.v4.Metrics;
import com.google.internal.android.testresults.ants.v4.ModuleInfo;
import com.google.internal.android.testresults.ants.v4.Property;
import com.google.internal.android.testresults.ants.v4.SchedulerState;
import com.google.internal.android.testresults.ants.v4.SkippedReason;
import com.google.internal.android.testresults.ants.v4.SkippedReasonType;
import com.google.internal.android.testresults.ants.v4.Statistics;
import com.google.internal.android.testresults.ants.v4.StatusAggregation;
import com.google.internal.android.testresults.ants.v4.TestDefinition;
import com.google.internal.android.testresults.ants.v4.TestIdentifier;
import com.google.internal.android.testresults.ants.v4.TestResult;
import com.google.internal.android.testresults.ants.v4.TestStatus;
import com.google.internal.android.testresults.ants.v4.Timing;
import com.google.internal.android.testresults.ants.v4.WorkUnit;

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

    // ==========================================================
    // Invocation Converters
    // ==========================================================

    public static Invocation toInvocationV4(
            com.google.api.services.androidbuildinternal.v3.model.Invocation v3Invocation) {
        if (v3Invocation == null) {
            return null;
        }

        // The underlying Invocation proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        Invocation.Builder builder = Invocation.newBuilder();

        // Proto fields in order:
        // 1. string invocation_id
        if (v3Invocation.getInvocationId() != null) {
            builder.setInvocationId(v3Invocation.getInvocationId());
        }
        // 2. SchedulerState scheduler_state
        if (v3Invocation.getSchedulerState() != null) {
            builder.setSchedulerState(toSchedulerStateV4(v3Invocation.getSchedulerState()));
        }
        // 3. TestDefinition test
        if (v3Invocation.getTest() != null) {
            builder.setTest(toTestDefinitionV4(v3Invocation.getTest()));
        }
        // 4. repeated Property properties
        if (v3Invocation.getProperties() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3Invocation.getProperties()) {
                builder.addProperties(toPropertyV4(prop));
            }
        }
        // 5. repeated string test_labels
        if (v3Invocation.getTestLabels() != null) {
            builder.addAllTestLabels(v3Invocation.getTestLabels());
        }
        // 6. BuildDescriptor primary_build
        if (v3Invocation.getPrimaryBuild() != null) {
            builder.setPrimaryBuild(toBuildDescriptorV4(v3Invocation.getPrimaryBuild()));
        }
        // 7. repeated BuildDescriptor extra_builds
        if (v3Invocation.getExtraBuilds() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor bd :
                    v3Invocation.getExtraBuilds()) {
                builder.addExtraBuilds(toBuildDescriptorV4(bd));
            }
        }
        // 8. Timing timing
        if (v3Invocation.getTiming() != null) {
            builder.setTiming(toTimingV4(v3Invocation.getTiming()));
        }
        // 9. string runner
        if (v3Invocation.getRunner() != null) {
            builder.setRunner(v3Invocation.getRunner());
        }
        // 10. string scheduler
        if (v3Invocation.getScheduler() != null) {
            builder.setScheduler(v3Invocation.getScheduler());
        }
        // 11. string summary
        if (v3Invocation.getSummary() != null) {
            builder.setSummary(v3Invocation.getSummary());
        }
        // 12. string trigger
        if (v3Invocation.getTrigger() != null) {
            builder.setTrigger(v3Invocation.getTrigger());
        }
        // 13. repeated string users
        if (v3Invocation.getUsers() != null) {
            builder.addAllUsers(v3Invocation.getUsers());
        }
        // 14. string revision
        if (v3Invocation.getRevision() != null) {
            builder.setRevision(v3Invocation.getRevision());
        }
        // 15. repeated string tags
        if (v3Invocation.getTags() != null) {
            builder.addAllTags(v3Invocation.getTags());
        }
        // 16. string test_definition_id
        if (v3Invocation.getTestDefinitionId() != null) {
            builder.setTestDefinitionId(v3Invocation.getTestDefinitionId());
        }
        // 17. AggregationStatus aggregation_status
        if (v3Invocation.getAggregationStatus() != null) {
            builder.setAggregationStatus(toAggregationStatusV4(v3Invocation.getAggregationStatus()));
        }
        // 18. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v3Invocation.getAconfigFlagOverrides() != null) {
            builder.setAconfigFlagOverrides(toAconfigFlagsV4(v3Invocation.getAconfigFlagOverrides()));
        }

        return builder.build();
    }

    public static com.google.api.services.androidbuildinternal.v3.model.Invocation toInvocationV3(
            Invocation v4Invocation) {
        if (v4Invocation == null) {
            return null;
        }

        // The underlying Invocation proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.Invocation v3Invocation = new com.google.api.services.androidbuildinternal.v3.model.Invocation();

        // Proto fields in order:
        // 1. string invocation_id
        v3Invocation.setInvocationId(v4Invocation.getInvocationId());

        // 2. SchedulerState scheduler_state
        if (v4Invocation.getSchedulerState() != null) {
            v3Invocation.setSchedulerState(SCHEDULER_STATE_MAP.get(v4Invocation.getSchedulerState()));
        }

        // 3. TestDefinition test
        if (v4Invocation.hasTest()) {
            v3Invocation.setTest(toTestDefinitionV3(v4Invocation.getTest()));
        }
        // 4. repeated Property properties
        if (v4Invocation.getPropertiesCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4Invocation.getPropertiesList()) {
                props.add(toPropertyV3(prop));
            }
            v3Invocation.setProperties(props);
        }
        // 5. repeated string test_labels
        if (v4Invocation.getTestLabelsCount() > 0) {
            v3Invocation.setTestLabels(v4Invocation.getTestLabelsList());
        }
        // 6. BuildDescriptor primary_build
        if (v4Invocation.hasPrimaryBuild()) {
            v3Invocation.setPrimaryBuild(toBuildDescriptorV3(v4Invocation.getPrimaryBuild()));
        }
        // 7. repeated BuildDescriptor extra_builds
        if (v4Invocation.getExtraBuildsCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor>
                    extra = new java.util.ArrayList<>();
            for (BuildDescriptor bd :
                    v4Invocation.getExtraBuildsList()) {
                extra.add(toBuildDescriptorV3(bd));
            }
            v3Invocation.setExtraBuilds(extra);
        }
        // 8. Timing timing
        if (v4Invocation.hasTiming()) {
            v3Invocation.setTiming(toTimingV3(v4Invocation.getTiming()));
        }
        // 9. string runner
        v3Invocation.setRunner(v4Invocation.getRunner());
        // 10. string scheduler
        v3Invocation.setScheduler(v4Invocation.getScheduler());
        // 11. string summary
        v3Invocation.setSummary(v4Invocation.getSummary());
        // 12. string trigger
        v3Invocation.setTrigger(v4Invocation.getTrigger());
        // 13. repeated string users
        if (v4Invocation.getUsersCount() > 0) {
            v3Invocation.setUsers(v4Invocation.getUsersList());
        }
        // 14. string revision
        v3Invocation.setRevision(v4Invocation.getRevision());
        // 15. repeated string tags
        if (v4Invocation.getTagsCount() > 0) {
            v3Invocation.setTags(v4Invocation.getTagsList());
        }
        // 16. string test_definition_id
        v3Invocation.setTestDefinitionId(v4Invocation.getTestDefinitionId());
        // 17. AggregationStatus aggregation_status
        if (v4Invocation.getAggregationStatus() != null) {
            v3Invocation.setAggregationStatus(AGGREGATION_STATUS_MAP.get(v4Invocation.getAggregationStatus()));
        }
        // 18. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v4Invocation.hasAconfigFlagOverrides()) {
            v3Invocation.setAconfigFlagOverrides(toAconfigFlagsV3(v4Invocation.getAconfigFlagOverrides()));
        }

        return v3Invocation;
    }

    // ==========================================================
    // WorkUnit Converters
    // WorkUnit is specified in proto3, where fields are not optional by default.
    // ==========================================================

    public static WorkUnit toWorkUnitV4(
            com.google.api.services.androidbuildinternal.v3.model.WorkUnit v3WorkUnit) {
        if (v3WorkUnit == null) {
            return null;
        }

        // The underlying WorkUnit proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        WorkUnit.Builder builder = WorkUnit.newBuilder();

        // Proto fields in order:
        // 1. string name
        if (v3WorkUnit.getName() != null) {
            builder.setName(v3WorkUnit.getName());
        }
        // 2. string id
        if (v3WorkUnit.getId() != null) {
            builder.setId(v3WorkUnit.getId());
        }
        // 3. string parent_id
        if (v3WorkUnit.getParentId() != null) {
            builder.setParentId(v3WorkUnit.getParentId());
        }
        // 4. string invocation_id
        if (v3WorkUnit.getInvocationId() != null) {
            builder.setInvocationId(v3WorkUnit.getInvocationId());
        }
        // 5. Timing timing
        if (v3WorkUnit.getTiming() != null) {
            builder.setTiming(toTimingV4(v3WorkUnit.getTiming()));
        }
        // 6. repeated Property properties
        if (v3WorkUnit.getProperties() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3WorkUnit.getProperties()) {
                builder.addProperties(toPropertyV4(prop));
            }
        }
        // 7. repeated string labels
        if (v3WorkUnit.getLabels() != null) {
            builder.addAllLabels(v3WorkUnit.getLabels());
        }
        // 8. SchedulerState state
        if (v3WorkUnit.getState() != null) {
            builder.setState(toSchedulerStateV4(v3WorkUnit.getState()));
        }
        // 9. DebugInfo debug_info
        if (v3WorkUnit.getDebugInfo() != null) {
            builder.setDebugInfo(toDebugInfoV4(v3WorkUnit.getDebugInfo()));
        }
        // 10. string revision
        if (v3WorkUnit.getRevision() != null) {
            builder.setRevision(v3WorkUnit.getRevision());
        }
        // 11. Metrics metrics
        if (v3WorkUnit.getMetrics() != null) {
            builder.setMetrics(toMetricsV4(v3WorkUnit.getMetrics()));
        }
        // 12. string type
        if (v3WorkUnit.getType() != null) {
            builder.setType(v3WorkUnit.getType());
        }
        // 13. int32 shard_count
        if (v3WorkUnit.getShardCount() != null) {
            builder.setShardCount(v3WorkUnit.getShardCount());
        }
        // 14. int32 run_count
        if (v3WorkUnit.getRunCount() != null) {
            builder.setRunCount(v3WorkUnit.getRunCount());
        }
        // 15. int32 child_shard_number
        if (v3WorkUnit.getChildShardNumber() != null) {
            builder.setChildShardNumber(v3WorkUnit.getChildShardNumber());
        }
        // 16. int32 child_run_number
        if (v3WorkUnit.getChildRunNumber() != null) {
            builder.setChildRunNumber(v3WorkUnit.getChildRunNumber());
        }
        // 17. int32 child_attempt_number
        if (v3WorkUnit.getChildAttemptNumber() != null) {
            builder.setChildAttemptNumber(v3WorkUnit.getChildAttemptNumber());
        }
        // 18. ModuleInfo module_info
        if (v3WorkUnit.getModuleInfo() != null) {
            builder.setModuleInfo(toModuleInfoV4(v3WorkUnit.getModuleInfo()));
        }
        // 19. SkippedReason skipped_reason
        if (v3WorkUnit.getSkippedReason() != null) {
            builder.setSkippedReason(toSkippedReasonV4(v3WorkUnit.getSkippedReason()));
        }
        // 20. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v3WorkUnit.getAconfigFlagOverrides() != null) {
            builder.setAconfigFlagOverrides(toAconfigFlagsV4(v3WorkUnit.getAconfigFlagOverrides()));
        }

        return builder.build();
    }

    public static com.google.api.services.androidbuildinternal.v3.model.WorkUnit toWorkUnitV3(
            WorkUnit v4WorkUnit) {
        if (v4WorkUnit == null) {
            return null;
        }

        // The underlying WorkUnit proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.WorkUnit v3WorkUnit = new com.google.api.services.androidbuildinternal.v3.model.WorkUnit();

        // Proto fields in order:
        // 1. string name
        v3WorkUnit.setName(v4WorkUnit.getName());
        // 2. string id
        v3WorkUnit.setId(v4WorkUnit.getId());
        // 3. string parent_id
        v3WorkUnit.setParentId(v4WorkUnit.getParentId());
        // 4. string invocation_id
        v3WorkUnit.setInvocationId(v4WorkUnit.getInvocationId());
        // 5. Timing timing
        if (v4WorkUnit.hasTiming()) {
            v3WorkUnit.setTiming(toTimingV3(v4WorkUnit.getTiming()));
        }
        // 6. repeated Property properties
        if (v4WorkUnit.getPropertiesCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4WorkUnit.getPropertiesList()) {
                props.add(toPropertyV3(prop));
            }
            v3WorkUnit.setProperties(props);
        }
        // 7. repeated string labels
        if (v4WorkUnit.getLabelsCount() > 0) {
            v3WorkUnit.setLabels(v4WorkUnit.getLabelsList());
        }
        // 8. SchedulerState state
        if (v4WorkUnit.getState() != null) {
            v3WorkUnit.setState(SCHEDULER_STATE_MAP.get(v4WorkUnit.getState()));
        }
        // 9. DebugInfo debug_info
        if (v4WorkUnit.hasDebugInfo()) {
            v3WorkUnit.setDebugInfo(toDebugInfoV3(v4WorkUnit.getDebugInfo()));
        }
        // 10. string revision
        v3WorkUnit.setRevision(v4WorkUnit.getRevision());
        // 11. Metrics metrics
        if (v4WorkUnit.hasMetrics()) {
            v3WorkUnit.setMetrics(toMetricsV3(v4WorkUnit.getMetrics()));
        }
        // 12. string type
        v3WorkUnit.setType(v4WorkUnit.getType());
        // 13. int32 shard_count
        v3WorkUnit.setShardCount(v4WorkUnit.getShardCount());
        // 14. int32 run_count
        v3WorkUnit.setRunCount(v4WorkUnit.getRunCount());
        // 15. int32 child_shard_number
        v3WorkUnit.setChildShardNumber(v4WorkUnit.getChildShardNumber());
        // 16. int32 child_run_number
        v3WorkUnit.setChildRunNumber(v4WorkUnit.getChildRunNumber());
        // 17. int32 child_attempt_number
        v3WorkUnit.setChildAttemptNumber(v4WorkUnit.getChildAttemptNumber());
        // 18. ModuleInfo module_info
        if (v4WorkUnit.hasModuleInfo()) {
            v3WorkUnit.setModuleInfo(toModuleInfoV3(v4WorkUnit.getModuleInfo()));
        }
        // 19. SkippedReason skipped_reason
        if (v4WorkUnit.hasSkippedReason()) {
            v3WorkUnit.setSkippedReason(toSkippedReasonV3(v4WorkUnit.getSkippedReason()));
        }
        // 20. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v4WorkUnit.hasAconfigFlagOverrides()) {
            v3WorkUnit.setAconfigFlagOverrides(toAconfigFlagsV3(v4WorkUnit.getAconfigFlagOverrides()));
        }

        return v3WorkUnit;
    }

    // ==========================================================
    // TestResult Converters
    // ==========================================================

    public static TestResult toTestResultV4(
            com.google.api.services.androidbuildinternal.v3.model.TestResult v3TestResult) {
        if (v3TestResult == null) {
            return null;
        }

        // The underlying TestResult proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        TestResult.Builder builder =
                TestResult.newBuilder();

        // Proto fields in order:
        // 1. string test_result_id
        if (v3TestResult.getTestResultId() != null) {
            builder.setTestResultId(v3TestResult.getTestResultId());
        }
        // 2. string work_unit_id
        if (v3TestResult.getWorkUnitId() != null) {
            builder.setWorkUnitId(v3TestResult.getWorkUnitId());
        }
        // 3. string invocation_id
        if (v3TestResult.getInvocationId() != null) {
            builder.setInvocationId(v3TestResult.getInvocationId());
        }
        // 4. TestIdentifier test_identifier
        if (v3TestResult.getTestIdentifier() != null) {
            builder.setTestIdentifier(toTestIdentifierV4(v3TestResult.getTestIdentifier()));
        }
        // 5. TestStatus test_status
        if (v3TestResult.getTestStatus() != null) {
            builder.setTestStatus(toTestStatusV4(v3TestResult.getTestStatus()));
        }
        // 6. DebugInfo debug_info
        if (v3TestResult.getDebugInfo() != null) {
            builder.setDebugInfo(toDebugInfoV4(v3TestResult.getDebugInfo()));
        }
        // 7. Timing timing
        if (v3TestResult.getTiming() != null) {
            builder.setTiming(toTimingV4(v3TestResult.getTiming()));
        }
        // 8. repeated Property properties
        if (v3TestResult.getProperties() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3TestResult.getProperties()) {
                builder.addProperties(toPropertyV4(prop));
            }
        }
        // 9. string url
        if (v3TestResult.getUrl() != null) {
            builder.setUrl(v3TestResult.getUrl());
        }
        // 10. string revision
        if (v3TestResult.getRevision() != null) {
            builder.setRevision(v3TestResult.getRevision());
        }
        // 11. Metrics metrics
        if (v3TestResult.getMetrics() != null) {
            builder.setMetrics(toMetricsV4(v3TestResult.getMetrics()));
        }
        // 12. int32 attempt_number
        if (v3TestResult.getAttemptNumber() != null) {
            builder.setAttemptNumber(v3TestResult.getAttemptNumber());
        }
        // 13. int32 run_number
        if (v3TestResult.getRunNumber() != null) {
            builder.setRunNumber(v3TestResult.getRunNumber());
        }
        // 14. AggregationDetail aggregation_detail
        if (v3TestResult.getAggregationDetail() != null) {
            builder.setAggregationDetail(toAggregationDetailV4(v3TestResult.getAggregationDetail()));
        }
        // 15. string test_identifier_id
        if (v3TestResult.getTestIdentifierId() != null) {
            builder.setTestIdentifierId(v3TestResult.getTestIdentifierId());
        }
        // 16. string test_definition_id
        if (v3TestResult.getTestDefinitionId() != null) {
            builder.setTestDefinitionId(v3TestResult.getTestDefinitionId());
        }
        // 17. int64 flaky_test_cases
        if (v3TestResult.getFlakyTestCases() != null) {
            builder.setFlakyTestCases(v3TestResult.getFlakyTestCases());
        }
        // 18. string parent_test_identifier_id
        if (v3TestResult.getParentTestIdentifierId() != null) {
            builder.setParentTestIdentifierId(v3TestResult.getParentTestIdentifierId());
        }
        // 19. int32 flaky_modules
        if (v3TestResult.getFlakyModules() != null) {
            builder.setFlakyModules(v3TestResult.getFlakyModules());
        }
        // 20. SkippedReason skipped_reason
        if (v3TestResult.getSkippedReason() != null) {
            builder.setSkippedReason(toSkippedReasonV4(v3TestResult.getSkippedReason()));
        }
        // 21. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v3TestResult.getAconfigFlagOverrides() != null) {
            builder.setAconfigFlagOverrides(toAconfigFlagsV4(v3TestResult.getAconfigFlagOverrides()));
        }

        return builder.build();
    }

    public static com.google.api.services.androidbuildinternal.v3.model.TestResult toTestResultV3(
            TestResult v4TestResult) {
        if (v4TestResult == null) {
            return null;
        }

        // The underlying TestResult proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.TestResult v3TestResult = new com.google.api.services.androidbuildinternal.v3.model.TestResult();

        // Proto fields in order:
        // 1. string test_result_id
        if (v4TestResult.hasTestResultId()) {
            v3TestResult.setTestResultId(v4TestResult.getTestResultId());
        }
        // 2. string work_unit_id
        if (v4TestResult.hasWorkUnitId()) {
            v3TestResult.setWorkUnitId(v4TestResult.getWorkUnitId());
        }
        // 3. string invocation_id
        if (v4TestResult.hasInvocationId()) {
            v3TestResult.setInvocationId(v4TestResult.getInvocationId());
        }
        // 4. TestIdentifier test_identifier
        if (v4TestResult.hasTestIdentifier()) {
            v3TestResult.setTestIdentifier(toTestIdentifierV3(v4TestResult.getTestIdentifier()));
        }
        // 5. TestStatus test_status
        if (v4TestResult.hasTestStatus()) {
            v3TestResult.setTestStatus(TEST_STATUS_MAP.get(v4TestResult.getTestStatus()));
        }
        // 6. DebugInfo debug_info
        if (v4TestResult.hasDebugInfo()) {
            v3TestResult.setDebugInfo(toDebugInfoV3(v4TestResult.getDebugInfo()));
        }
        // 7. Timing timing
        if (v4TestResult.hasTiming()) {
            v3TestResult.setTiming(toTimingV3(v4TestResult.getTiming()));
        }
        // 8. repeated Property properties
        if (v4TestResult.getPropertiesCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4TestResult.getPropertiesList()) {
                props.add(toPropertyV3(prop));
            }
            v3TestResult.setProperties(props);
        }
        // 9. string url
        v3TestResult.setUrl(v4TestResult.getUrl());
        // 10. string revision
        if (v4TestResult.hasRevision()) {
            v3TestResult.setRevision(v4TestResult.getRevision());
        }
        // 11. Metrics metrics
        if (v4TestResult.hasMetrics()) {
            v3TestResult.setMetrics(toMetricsV3(v4TestResult.getMetrics()));
        }
        // 12. int32 attempt_number
        if (v4TestResult.hasAttemptNumber()) {
            v3TestResult.setAttemptNumber(v4TestResult.getAttemptNumber());
        }
        // 13. int32 run_number
        if (v4TestResult.hasRunNumber()) {
            v3TestResult.setRunNumber(v4TestResult.getRunNumber());
        }
        // 14. AggregationDetail aggregation_detail
        if (v4TestResult.hasAggregationDetail()) {
            v3TestResult.setAggregationDetail(toAggregationDetailV3(v4TestResult.getAggregationDetail()));
        }
        // 15. string test_identifier_id
        if (v4TestResult.hasTestIdentifierId()) {
            v3TestResult.setTestIdentifierId(v4TestResult.getTestIdentifierId());
        }
        // 16. string test_definition_id
        if (v4TestResult.hasTestDefinitionId()) {
            v3TestResult.setTestDefinitionId(v4TestResult.getTestDefinitionId());
        }
        // 17. int64 flaky_test_cases
        if (v4TestResult.hasFlakyTestCases()) {
            v3TestResult.setFlakyTestCases(v4TestResult.getFlakyTestCases());
        }
        // 18. string parent_test_identifier_id
        if (v4TestResult.hasParentTestIdentifierId()) {
            v3TestResult.setParentTestIdentifierId(v4TestResult.getParentTestIdentifierId());
        }
        // 19. int32 flaky_modules
        if (v4TestResult.hasFlakyModules()) {
            v3TestResult.setFlakyModules(v4TestResult.getFlakyModules());
        }
        // 20. SkippedReason skipped_reason
        if (v4TestResult.hasSkippedReason()) {
            v3TestResult.setSkippedReason(toSkippedReasonV3(v4TestResult.getSkippedReason()));
        }
        // 21. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        if (v4TestResult.hasAconfigFlagOverrides()) {
            v3TestResult.setAconfigFlagOverrides(toAconfigFlagsV3(v4TestResult.getAconfigFlagOverrides()));
        }

        return v3TestResult;
    }

    // Helper nested sub-object converters mapping in order:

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

    static TestDefinition toTestDefinitionV4(
            com.google.api.services.androidbuildinternal.v3.model.TestDefinition v3TestDef) {
        if (v3TestDef == null) {
            return null;
        }

        // The underlying TestDefinition proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        TestDefinition.Builder builder =
                TestDefinition.newBuilder();
        // 1. string name
        if (v3TestDef.getName() != null) {
            builder.setName(v3TestDef.getName());
        }
        // 2. repeated Property properties
        if (v3TestDef.getProperties() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3TestDef.getProperties()) {
                builder.addProperties(toPropertyV4(prop));
            }
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.TestDefinition toTestDefinitionV3(
            TestDefinition v4TestDef) {
        if (v4TestDef == null) {
            return null;
        }

        // The underlying TestDefinition proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.TestDefinition v3TestDef =
                new com.google.api.services.androidbuildinternal.v3.model.TestDefinition();
        // 1. string name
        v3TestDef.setName(v4TestDef.getName());
        // 2. repeated Property properties
        if (v4TestDef.getPropertiesCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4TestDef.getPropertiesList()) {
                props.add(toPropertyV3(prop));
            }
            v3TestDef.setProperties(props);
        }
        return v3TestDef;
    }

    static BuildDescriptor toBuildDescriptorV4(
            com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor v3BD) {
        if (v3BD == null) {
            return null;
        }

        // The underlying BuildDescriptor proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        BuildDescriptor.Builder builder =
                BuildDescriptor.newBuilder();
        // 1. string build_provider
        if (v3BD.getBuildProvider() != null) {
            builder.setBuildProvider(v3BD.getBuildProvider());
        }
        // 2. string branch
        if (v3BD.getBranch() != null) {
            builder.setBranch(v3BD.getBranch());
        }
        // 3. string build_target
        if (v3BD.getBuildTarget() != null) {
            builder.setBuildTarget(v3BD.getBuildTarget());
        }
        // 4. string build_id
        if (v3BD.getBuildId() != null) {
            builder.setBuildId(v3BD.getBuildId());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor toBuildDescriptorV3(
            BuildDescriptor v4BD) {
        if (v4BD == null) {
            return null;
        }

        // The underlying BuildDescriptor proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor v3BD =
                new com.google.api.services.androidbuildinternal.v3.model.BuildDescriptor();
        // 1. string build_provider
        v3BD.setBuildProvider(v4BD.getBuildProvider());
        // 2. string branch
        v3BD.setBranch(v4BD.getBranch());
        // 3. string build_target
        v3BD.setBuildTarget(v4BD.getBuildTarget());
        // 4. string build_id
        v3BD.setBuildId(v4BD.getBuildId());
        return v3BD;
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

    static ModuleInfo toModuleInfoV4(
            com.google.api.services.androidbuildinternal.v3.model.ModuleInfo v3Mod) {
        if (v3Mod == null) {
            return null;
        }

        // The underlying ModuleInfo proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        ModuleInfo.Builder builder =
                ModuleInfo.newBuilder();
        // 1. optional string name
        if (v3Mod.getName() != null) {
            builder.setName(v3Mod.getName());
        }
        // 2. repeated Property module_parameters
        if (v3Mod.getModuleParameters() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3Mod.getModuleParameters()) {
                builder.addModuleParameters(toPropertyV4(prop));
            }
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.ModuleInfo toModuleInfoV3(
            ModuleInfo v4Mod) {
        if (v4Mod == null) {
            return null;
        }

        // The underlying ModuleInfo proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.ModuleInfo v3Mod =
                new com.google.api.services.androidbuildinternal.v3.model.ModuleInfo();
        // 1. optional string name
        if (v4Mod.hasName()) {
            v3Mod.setName(v4Mod.getName());
        }
        // 2. repeated Property module_parameters
        if (v4Mod.getModuleParametersList() != null) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> params =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4Mod.getModuleParametersList()) {
                params.add(toPropertyV3(prop));
            }
            v3Mod.setModuleParameters(params);
        }
        return v3Mod;
    }

    static SkippedReason toSkippedReasonV4(
            com.google.api.services.androidbuildinternal.v3.model.SkippedReason v3Skip) {
        if (v3Skip == null) {
            return null;
        }

        // The underlying SkippedReason proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        SkippedReason.Builder builder =
                SkippedReason.newBuilder();
        // 1. SkippedReasonType reason_type
        if (v3Skip.getReasonType() != null) {
            builder.setReasonType(toSkippedReasonTypeV4(v3Skip.getReasonType()));
        }
        // 2. string trigger
        if (v3Skip.getTrigger() != null) {
            builder.setTrigger(v3Skip.getTrigger());
        }
        // 3. string reason_message
        if (v3Skip.getReasonMessage() != null) {
            builder.setReasonMessage(v3Skip.getReasonMessage());
        }
        // 4. string bug_id
        if (v3Skip.getBugId() != null) {
            builder.setBugId(v3Skip.getBugId());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.SkippedReason toSkippedReasonV3(
            SkippedReason v4Skip) {
        if (v4Skip == null) {
            return null;
        }

        // The underlying SkippedReason proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.SkippedReason v3Skip =
                new com.google.api.services.androidbuildinternal.v3.model.SkippedReason();
        // 1. SkippedReasonType reason_type
        if (v4Skip.getReasonType() != null) {
            v3Skip.setReasonType(SKIPPED_REASON_TYPE_MAP.get(v4Skip.getReasonType()));
        }
        // 2. string trigger
        v3Skip.setTrigger(v4Skip.getTrigger());
        // 3. string reason_message
        v3Skip.setReasonMessage(v4Skip.getReasonMessage());
        // 4. string bug_id
        v3Skip.setBugId(v4Skip.getBugId());
        return v3Skip;
    }

    static TestIdentifier toTestIdentifierV4(
            com.google.api.services.androidbuildinternal.v3.model.TestIdentifier v3TI) {
        if (v3TI == null) {
            return null;
        }

        // The underlying TestIdentifier proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        TestIdentifier.Builder builder =
                TestIdentifier.newBuilder();
        // 1. string module
        if (v3TI.getModule() != null) {
            builder.setModule(v3TI.getModule());
        }
        // 2. repeated Property module_parameters
        if (v3TI.getModuleParameters() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3TI.getModuleParameters()) {
                builder.addModuleParameters(toPropertyV4(prop));
            }
        }
        // 3. string test_class
        if (v3TI.getTestClass() != null) {
            builder.setTestClass(v3TI.getTestClass());
        }
        // 4. string method
        if (v3TI.getMethod() != null) {
            builder.setMethod(v3TI.getMethod());
        }
        // 5. repeated Property method_parameters
        if (v3TI.getMethodParameters() != null) {
            for (com.google.api.services.androidbuildinternal.v3.model.Property prop :
                    v3TI.getMethodParameters()) {
                builder.addMethodParameters(toPropertyV4(prop));
            }
        }

        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.TestIdentifier toTestIdentifierV3(
            TestIdentifier v4TI) {
        if (v4TI == null) {
            return null;
        }

        // The underlying TestIdentifier proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.TestIdentifier v3TI =
                new com.google.api.services.androidbuildinternal.v3.model.TestIdentifier();
        // 1. string module
        v3TI.setModule(v4TI.getModule());
        // 2. repeated Property module_parameters
        if (v4TI.getModuleParametersCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4TI.getModuleParametersList()) {
                props.add(toPropertyV3(prop));
            }
            v3TI.setModuleParameters(props);
        }
        // 3. string test_class
        v3TI.setTestClass(v4TI.getTestClass());
        // 4. string method
        v3TI.setMethod(v4TI.getMethod());
        // 5. repeated Property method_parameters
        if (v4TI.getMethodParametersCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.Property> props =
                    new java.util.ArrayList<>();
            for (Property prop :
                    v4TI.getMethodParametersList()) {
                props.add(toPropertyV3(prop));
            }
            v3TI.setMethodParameters(props);
        }

        return v3TI;
    }

    static AggregationDetail toAggregationDetailV4(
            com.google.api.services.androidbuildinternal.v3.model.AggregationDetail v3AD) {
        if (v3AD == null) {
            return null;
        }

        // The underlying AggregationDetail proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        AggregationDetail.Builder builder =
                AggregationDetail.newBuilder();
        // 1. AggregationLevel aggregation_level
        if (v3AD.getAggregationLevel() != null) {
            builder.setAggregationLevel(toAggregationLevelV4(v3AD.getAggregationLevel()));
        }
        // 2. repeated StatusAggregation status_aggregation
        if (v3AD.get("statusAggregation") != null) {
            @SuppressWarnings("unchecked")
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.StatusAggregation> list =
                    (java.util.List<com.google.api.services.androidbuildinternal.v3.model.StatusAggregation>) v3AD.get("statusAggregation");
            for (com.google.api.services.androidbuildinternal.v3.model.StatusAggregation sa : list) {
                builder.addStatusAggregation(toStatusAggregationV4(sa));
            }
        }
        // 3. int64 module_errors
        if (v3AD.getModuleErrors() != null) {
            builder.setModuleErrors(v3AD.getModuleErrors());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.AggregationDetail toAggregationDetailV3(
            AggregationDetail v4AD) {
        if (v4AD == null) {
            return null;
        }

        // The underlying AggregationDetail proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.AggregationDetail v3AD =
                new com.google.api.services.androidbuildinternal.v3.model.AggregationDetail();
        // 1. AggregationLevel aggregation_level
        if (v4AD.getAggregationLevel() != null) {
            v3AD.setAggregationLevel(AGGREGATION_LEVEL_MAP.get(v4AD.getAggregationLevel()));
        }
        // 2. repeated StatusAggregation status_aggregation
        if (v4AD.getStatusAggregationCount() > 0) {
            java.util.List<com.google.api.services.androidbuildinternal.v3.model.StatusAggregation>
                    list = new java.util.ArrayList<>();
            for (StatusAggregation sa :
                    v4AD.getStatusAggregationList()) {
                list.add(toStatusAggregationV3(sa));
            }
            v3AD.set("statusAggregation", list);
        }
        // 3. int64 module_errors
        v3AD.setModuleErrors(v4AD.getModuleErrors());
        return v3AD;
    }

    static StatusAggregation toStatusAggregationV4(
            com.google.api.services.androidbuildinternal.v3.model.StatusAggregation v3SA) {
        if (v3SA == null) {
            return null;
        }

        // The underlying StatusAggregation proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // The GenericJson type does however allow fields to be null. We translate both
        // null and the empty value ("" for string, 0 for int, etc) to the empty value
        // in the v4 proto.

        StatusAggregation.Builder builder =
                StatusAggregation.newBuilder();
        // 1. TestStatus status
        if (v3SA.getStatus() != null) {
            builder.setStatus(toTestStatusV4(v3SA.getStatus()));
        }
        // 2. int64 num
        if (v3SA.getNum() != null) {
            builder.setNum(v3SA.getNum());
        }
        return builder.build();
    }

    static com.google.api.services.androidbuildinternal.v3.model.StatusAggregation toStatusAggregationV3(
            StatusAggregation v4SA) {
        if (v4SA == null) {
            return null;
        }

        // The underlying StatusAggregation proto is defined in proto3 where field presence
        // for primitive fields is not standard and it was not added using the "optional"
        // keyword.
        //
        // When translating an empty value from v4 to the v3 GenericJson representation,
        // we prefer to set the empty value instead of null.

        com.google.api.services.androidbuildinternal.v3.model.StatusAggregation v3SA =
                new com.google.api.services.androidbuildinternal.v3.model.StatusAggregation();
        // 1. TestStatus status
        if (v4SA.getStatus() != null) {
            v3SA.setStatus(TEST_STATUS_MAP.get(v4SA.getStatus()));
        }
        // 2. int64 num
        v3SA.setNum(v4SA.getNum());
        return v3SA;
    }

    /**
     * Converts V3 ArchiveEntry to V4 ArchiveEntry.
     */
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

    private static final SchedulerState toSchedulerStateV4(String value) {
        SchedulerState result = SCHEDULER_STATE_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown scheduler state: '" + value + "'");
        }
        return result;
    }

    private static final AggregationStatus toAggregationStatusV4(String value) {
        AggregationStatus result = AGGREGATION_STATUS_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown aggregation status: '" + value + "'");
        }
        return result;
    }

    private static final TestStatus toTestStatusV4(String value) {
        TestStatus result = TEST_STATUS_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown test status: '" + value + "'");
        }
        return result;
    }

    private static final ErrorType toErrorTypeV4(String value) {
        ErrorType result = ERROR_TYPE_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown error type: '" + value + "'");
        }
        return result;
    }

    private static final AggregationLevel toAggregationLevelV4(String value) {
        AggregationLevel result = AGGREGATION_LEVEL_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown aggregation level: '" + value + "'");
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

    private static final SkippedReasonType toSkippedReasonTypeV4(String value) {
        SkippedReasonType result = SKIPPED_REASON_TYPE_MAP.inverse().get(value);
        if (result == null) {
            throw new IllegalArgumentException("Unknown skipped reason type: '" + value + "'");
        }
        return result;
    }

    private static final ImmutableBiMap<SchedulerState, String> SCHEDULER_STATE_MAP =
            new ImmutableBiMap.Builder<SchedulerState, String>()
                    .put(SchedulerState.SCHEDULER_STATE_UNSPECIFIED, "unspecified")
                    .put(SchedulerState.QUEUED, "queued")
                    .put(SchedulerState.PENDING, "pending")
                    .put(SchedulerState.RUNNING, "running")
                    .put(SchedulerState.COMPLETED, "completed")
                    .put(SchedulerState.ERROR, "error")
                    .put(SchedulerState.CANCELLED, "cancelled")
                    .put(SchedulerState.SKIPPED, "skipped")
                    .build();

    private static final ImmutableBiMap<AggregationStatus, String> AGGREGATION_STATUS_MAP =
            new ImmutableBiMap.Builder<AggregationStatus, String>()
                    .put(AggregationStatus.AGGREGATION_STATUS_UNSPECIFIED, "unspecified")
                    .put(AggregationStatus.AGGREGATION_NEW, "aggregationNew")
                    .put(AggregationStatus.AGGREGATION_IN_PROGRESS, "aggregationInProgress")
                    .put(AggregationStatus.AGGREGATION_COMPLETED, "aggregationCompleted")
                    .build();

    private static final ImmutableBiMap<TestStatus, String> TEST_STATUS_MAP =
            new ImmutableBiMap.Builder<TestStatus, String>()
                    .put(TestStatus.TEST_STATUS_UNSPECIFIED, "unspecified")
                    .put(TestStatus.PASS, "pass")
                    .put(TestStatus.FAIL, "fail")
                    .put(TestStatus.IGNORED, "ignored")
                    .put(TestStatus.ASSUMPTION_FAILURE, "assumptionFailure")
                    .put(TestStatus.TEST_ERROR, "testError")
                    .put(TestStatus.TEST_SKIPPED, "testSkipped")
                    .build();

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

    private static final ImmutableBiMap<AggregationLevel, String> AGGREGATION_LEVEL_MAP =
            new ImmutableBiMap.Builder<AggregationLevel, String>()
                    .put(AggregationLevel.AGGREGATION_LEVEL_UNSPECIFIED, "unspecified")
                    .put(AggregationLevel.INVOCATION, "invocation")
                    .put(AggregationLevel.MODULE, "module")
                    .put(AggregationLevel.PACKAGE, "package")
                    .put(AggregationLevel.CLASS, "class")
                    .put(AggregationLevel.METHOD, "method")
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

    private static final ImmutableBiMap<SkippedReasonType, String> SKIPPED_REASON_TYPE_MAP =
            new ImmutableBiMap.Builder<SkippedReasonType, String>()
                    .put(SkippedReasonType.REASON_UNSPECIFIED, "reasonUnspecified")
                    .put(SkippedReasonType.REASON_DEMOTION, "reasonDemotion")
                    .build();

}
