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
import com.google.internal.android.testresults.ants.v4.FlagPermission;
import com.google.internal.android.testresults.ants.v4.FlagState;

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
    // Invocation Tests (Proto3)
    // ==========================================================

    @Test
    public void testInvocation_roundTrip() {
        Invocation v3 = createEmptyInvocation();
        // 1. string invocation_id
        v3.setInvocationId("inv-123");
        // 2. SchedulerState scheduler_state
        v3.setSchedulerState(SchedulerState.QUEUED.toString());
        // 3. TestDefinition test
        TestDefinition testDef = createEmptyTestDefinition();
        testDef.setName("test-name");
        v3.setTest(testDef);
        // 4. repeated Property properties
        Property prop = createEmptyProperty();
        prop.setName("prop-key");
        v3.setProperties(ImmutableList.of(prop));
        // 5. repeated string test_labels
        v3.setTestLabels(ImmutableList.of("label1"));
        // 6. BuildDescriptor primary_build
        BuildDescriptor primary = createEmptyBuildDescriptor();
        primary.setBuildProvider("provider1");
        v3.setPrimaryBuild(primary);
        // 7. repeated BuildDescriptor extra_builds
        BuildDescriptor extra = createEmptyBuildDescriptor();
        extra.setBuildProvider("provider2");
        v3.setExtraBuilds(ImmutableList.of(extra));
        // 8. Timing timing
        Timing timing = createEmptyTiming();
        timing.setCreationTimestamp(1000L);
        v3.setTiming(timing);
        // 9. string runner
        v3.setRunner("runner1");
        // 10. string scheduler
        v3.setScheduler("scheduler1");
        // 11. string summary
        v3.setSummary("summary1");
        // 12. string trigger
        v3.setTrigger("trigger1");
        // 13. repeated string users
        v3.setUsers(ImmutableList.of("user1"));
        // 14. string revision
        v3.setRevision("rev1");
        // 15. repeated string tags
        v3.setTags(ImmutableList.of("tag1"));
        // 16. string test_definition_id
        v3.setTestDefinitionId("td-id");
        // 17. AggregationStatus aggregation_status
        v3.setAggregationStatus("aggregationNew");
        // 18. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("pkg1");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        Invocation convertedV3 = ConverterV3V4.toInvocationV3(
                ConverterV3V4.toInvocationV4(v3));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    @Test
    public void testInvocation_emptyRoundTrip() {
        Invocation v3 = createEmptyInvocation();
        // 1. string invocation_id
        v3.setInvocationId("");
        // 2. SchedulerState scheduler_state
        v3.setSchedulerState("unspecified");
        // 3. TestDefinition test
        v3.setTest(createEmptyTestDefinition());
        // 4. repeated Property properties
        v3.setProperties(ImmutableList.of(createEmptyProperty()));
        // 5. repeated string test_labels
        v3.setTestLabels(ImmutableList.of(""));
        // 6. BuildDescriptor primary_build
        v3.setPrimaryBuild(createEmptyBuildDescriptor());
        // 7. repeated BuildDescriptor extra_builds
        v3.setExtraBuilds(ImmutableList.of(createEmptyBuildDescriptor()));
        // 8. Timing timing
        v3.setTiming(createEmptyTiming());
        // 9. string runner
        v3.setRunner("");
        // 10. string scheduler
        v3.setScheduler("");
        // 11. string summary
        v3.setSummary("");
        // 12. string trigger
        v3.setTrigger("");
        // 13. repeated string users
        v3.setUsers(ImmutableList.of(""));
        // 14. string revision
        v3.setRevision("");
        // 15. repeated string tags
        v3.setTags(ImmutableList.of(""));
        // 16. string test_definition_id
        v3.setTestDefinitionId("");
        // 17. AggregationStatus aggregation_status
        v3.setAggregationStatus("unspecified");
        // 18. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        com.google.internal.android.testresults.ants.v4.Invocation v4 =
                ConverterV3V4.toInvocationV4(v3);

        // Invocation is proto3, so standard fields without optional should map to default values.
        // However, fields with presence (like nested AconfigFlag fields and nested AconfigFlags, which use editions 2023)
        // will explicitly set their presence fields to empty.
        com.google.internal.android.testresults.ants.v4.Invocation expectedV4 =
                com.google.internal.android.testresults.ants.v4.Invocation.newBuilder()
                        .setTest(com.google.internal.android.testresults.ants.v4.TestDefinition.getDefaultInstance())
                        .addProperties(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .addTestLabels("")
                        .setPrimaryBuild(com.google.internal.android.testresults.ants.v4.BuildDescriptor.getDefaultInstance())
                        .addExtraBuilds(com.google.internal.android.testresults.ants.v4.BuildDescriptor.getDefaultInstance())
                        .setTiming(com.google.internal.android.testresults.ants.v4.Timing.getDefaultInstance())
                        .addUsers("")
                        .addTags("")
                        .setAconfigFlagOverrides(
                                com.google.internal.android.testresults.ants.v4.AconfigFlags.newBuilder()
                                        .addAconfigFlags(
                                                com.google.internal.android.testresults.ants.v4.AconfigFlag.newBuilder()
                                                        .setFlagPackage("")))
                        .build();

        assertEquals(expectedV4, v4);

        Invocation convertedV3 = ConverterV3V4.toInvocationV3(v4);

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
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
    // TestDefinition Tests (Proto3)
    // ==========================================================

    @Test
    public void testTestDefinition_roundTrip() {
        TestDefinition testDef = createEmptyTestDefinition();
        // 1. string name
        testDef.setName("my-test");
        // 2. repeated Property properties
        Property prop = createEmptyProperty();
        prop.setName("prop-name");
        testDef.setProperties(ImmutableList.of(prop));

        TestDefinition convertedV3 = ConverterV3V4.toTestDefinitionV3(
                ConverterV3V4.toTestDefinitionV4(testDef));

        assertEquals(testDef, convertedV3);
    }

    @Test
    public void testTestDefinition_emptyRoundTrip() {
        TestDefinition testDef = createEmptyTestDefinition();
        // 1. string name
        testDef.setName("");
        // 2. repeated Property properties
        Property prop = createEmptyProperty();
        testDef.setProperties(ImmutableList.of(prop));

        com.google.internal.android.testresults.ants.v4.TestDefinition v4 =
                ConverterV3V4.toTestDefinitionV4(testDef);

        com.google.internal.android.testresults.ants.v4.TestDefinition expectedV4 =
                com.google.internal.android.testresults.ants.v4.TestDefinition.newBuilder()
                        .addProperties(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        TestDefinition convertedV3 = ConverterV3V4.toTestDefinitionV3(v4);

        assertEquals(testDef, convertedV3);
    }

    // ==========================================================
    // BuildDescriptor Tests (Proto3)
    // ==========================================================

    @Test
    public void testBuildDescriptor_roundTrip() {
        BuildDescriptor primary = new BuildDescriptor();
        // 1. string build_provider
        primary.setBuildProvider("provider");
        // 2. string branch
        primary.setBranch("git_master");
        // 3. string build_target
        primary.setBuildTarget("cf_x86_phone-userdebug");
        // 4. string build_id
        primary.setBuildId("123456");

        BuildDescriptor convertedV3 = ConverterV3V4.toBuildDescriptorV3(
                ConverterV3V4.toBuildDescriptorV4(primary));

        assertEquals(primary, convertedV3);
    }

    @Test
    public void testBuildDescriptor_emptyRoundTrip() {
        BuildDescriptor primary = createEmptyBuildDescriptor();

        com.google.internal.android.testresults.ants.v4.BuildDescriptor v4 =
                ConverterV3V4.toBuildDescriptorV4(primary);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.BuildDescriptor.getDefaultInstance(),
                v4);

        BuildDescriptor convertedV3 = ConverterV3V4.toBuildDescriptorV3(v4);

        assertEquals(primary, convertedV3);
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

    // ==========================================================
    // AconfigFlags Tests (Proto Editions 2023)
    // ==========================================================

    @Test
    public void testAconfigFlags_roundTrip() {
        AconfigFlags flags = new AconfigFlags();
        // 1. repeated AconfigFlag aconfig_flags
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("pkg1");
        flags.setAconfigFlags(ImmutableList.of(flag));

        AconfigFlags convertedV3 = ConverterV3V4.toAconfigFlagsV3(
                ConverterV3V4.toAconfigFlagsV4(flags));

        assertEquals(flags, convertedV3);
    }

    @Test
    public void testAconfigFlags_emptyRoundTrip() {
        AconfigFlags flags = new AconfigFlags();
        // 1. repeated AconfigFlag aconfig_flags
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("");
        flags.setAconfigFlags(ImmutableList.of(flag));

        com.google.internal.android.testresults.ants.v4.AconfigFlags v4 =
                ConverterV3V4.toAconfigFlagsV4(flags);

        com.google.internal.android.testresults.ants.v4.AconfigFlags expectedV4 =
                com.google.internal.android.testresults.ants.v4.AconfigFlags.newBuilder()
                        .addAconfigFlags(
                                com.google.internal.android.testresults.ants.v4.AconfigFlag.newBuilder()
                                        .setFlagPackage(""))
                        .build();

        assertEquals(expectedV4, v4);

        AconfigFlags convertedV3 = ConverterV3V4.toAconfigFlagsV3(v4);

        assertEquals(flags, convertedV3);
    }

    @Test
    public void testAconfigFlags_nullRoundTrip() {
        AconfigFlags flags = new AconfigFlags();

        AconfigFlags convertedV3 = ConverterV3V4.toAconfigFlagsV3(
                ConverterV3V4.toAconfigFlagsV4(flags));

        assertEquals(flags, convertedV3);
    }

    // ==========================================================
    // AconfigFlag Tests (Proto Editions 2023)
    // ==========================================================

    @Test
    public void testAconfigFlag_roundTrip() {
        AconfigFlag flag = new AconfigFlag();
        // 1. string flag_package
        flag.setFlagPackage("com.android.core");
        // 2. string flag_name
        flag.setFlagName("my_cool_flag");
        // 3. string flag_namespace
        flag.setFlagNamespace("core_team");
        // 4. FlagState state
        flag.setState("enabled"); // camelCase as expected by apiary.
        // 5. FlagPermission permission
        flag.setPermission("readWrite"); // camelCase as expected by apiary.
        // 6. string description
        flag.setDescription("A very important feature flag");
        // 7. string bug
        flag.setBug("123456789");

        AconfigFlag convertedV3 = ConverterV3V4.toAconfigFlagV3(
                ConverterV3V4.toAconfigFlagV4(flag));

        assertEquals(flag, convertedV3);
    }

    @Test
    public void testAconfigFlag_emptyRoundTrip() {
        AconfigFlag flag = new AconfigFlag();
        // 1. string flag_package
        flag.setFlagPackage("");
        // 2. string flag_name
        flag.setFlagName("");
        // 3. string flag_namespace
        flag.setFlagNamespace("");
        // 4. FlagState state
        flag.setState("unspecified");
        // 5. FlagPermission permission
        flag.setPermission("unspecified");
        // 6. string description
        flag.setDescription("");
        // 7. string bug
        flag.setBug("");

        com.google.internal.android.testresults.ants.v4.AconfigFlag v4 =
                ConverterV3V4.toAconfigFlagV4(flag);

        com.google.internal.android.testresults.ants.v4.AconfigFlag expectedFlagsV4 =
                com.google.internal.android.testresults.ants.v4.AconfigFlag.newBuilder()
                        .setFlagPackage("")
                        .setFlagName("")
                        .setFlagNamespace("")
                        .setState(FlagState.FLAG_STATE_UNSPECIFIED)
                        .setPermission(FlagPermission.FLAG_PERMISSION_UNSPECIFIED)
                        .setDescription("")
                        .setBug("")
                        .build();

        assertEquals(expectedFlagsV4, v4);

        AconfigFlag convertedV3 = ConverterV3V4.toAconfigFlagV3(v4);

        assertEquals(flag, convertedV3);
    }

    @Test
    public void testAconfigFlag_nullRoundTrip() {
        AconfigFlag flag = new AconfigFlag();

        AconfigFlag convertedV3 = ConverterV3V4.toAconfigFlagV3(
                ConverterV3V4.toAconfigFlagV4(flag));

        assertEquals(flag, convertedV3);
    }

    // ==========================================================
    // WorkUnit Tests (Proto3)
    // ==========================================================

    @Test
    public void testWorkUnit_roundTrip() {
        WorkUnit v3 = createEmptyWorkUnit();
        // 1. string name
        v3.setName("wu-name");
        // 2. string id
        v3.setId("wu-id");
        // 3. string parent_id
        v3.setParentId("parent-id");
        // 4. string invocation_id
        v3.setInvocationId("inv-id");
        // 5. Timing timing
        Timing timing = createEmptyTiming();
        timing.setCreationTimestamp(1000L);
        v3.setTiming(timing);
        // 6. repeated Property properties
        Property prop = createEmptyProperty();
        prop.setName("prop1");
        v3.setProperties(ImmutableList.of(prop));
        // 7. repeated string labels
        v3.setLabels(ImmutableList.of("label1"));
        // 8. SchedulerState state
        v3.setState(SchedulerState.RUNNING.toString());
        // 9. DebugInfo debug_info
        DebugInfo debug = createEmptyDebugInfo();
        debug.setErrorMessage("err-msg");
        v3.setDebugInfo(debug);
        // 10. string revision
        v3.setRevision("rev1");
        // 11. Metrics metrics
        Metrics metrics = new Metrics();
        MetricGroup group = createEmptyMetricGroup();
        metrics.setMetricGroups(ImmutableList.of(group));
        v3.setMetrics(metrics);
        // 12. string type
        v3.setType("wu-type");
        // 13. int32 shard_count
        v3.setShardCount(5);
        // 14. int32 run_count
        v3.setRunCount(2);
        // 15. int32 child_shard_number
        v3.setChildShardNumber(1);
        // 16. int32 child_run_number
        v3.setChildRunNumber(0);
        // 17. int32 child_attempt_number
        v3.setChildAttemptNumber(1);
        // 18. ModuleInfo module_info
        ModuleInfo modInfo = createEmptyModuleInfo();
        modInfo.setName("mod-name");
        v3.setModuleInfo(modInfo);
        // 19. SkippedReason skipped_reason
        SkippedReason skip = createEmptySkippedReason();
        skip.setTrigger("trigger1");
        v3.setSkippedReason(skip);
        // 20. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("pkg1");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        WorkUnit convertedV3 = ConverterV3V4.toWorkUnitV3(
                ConverterV3V4.toWorkUnitV4(v3));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    @Test
    public void testWorkUnit_emptyRoundTrip() {
        WorkUnit v3 = createEmptyWorkUnit();
        // 1. string name
        v3.setName("");
        // 2. string id
        v3.setId("");
        // 3. string parent_id
        v3.setParentId("");
        // 4. string invocation_id
        v3.setInvocationId("");
        // 5. Timing timing
        v3.setTiming(createEmptyTiming());
        // 6. repeated Property properties
        v3.setProperties(ImmutableList.of(createEmptyProperty()));
        // 7. repeated string labels
        v3.setLabels(ImmutableList.of(""));
        // 8. SchedulerState state
        v3.setState("unspecified");
        // 9. DebugInfo debug_info
        v3.setDebugInfo(createEmptyDebugInfo());
        // 10. string revision
        v3.setRevision("");
        // 11. Metrics metrics
        Metrics metrics = new Metrics();
        metrics.setMetricGroups(ImmutableList.of(createEmptyMetricGroup()));
        v3.setMetrics(metrics);
        // 12. string type
        v3.setType("");
        // 13. int32 shard_count
        v3.setShardCount(0);
        // 14. int32 run_count
        v3.setRunCount(0);
        // 15. int32 child_shard_number
        v3.setChildShardNumber(0);
        // 16. int32 child_run_number
        v3.setChildRunNumber(0);
        // 17. int32 child_attempt_number
        v3.setChildAttemptNumber(0);
        // 18. ModuleInfo module_info
        v3.setModuleInfo(createEmptyModuleInfo());
        // 19. SkippedReason skipped_reason
        v3.setSkippedReason(createEmptySkippedReason());
        // 20. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        com.google.internal.android.testresults.ants.v4.WorkUnit v4 =
                ConverterV3V4.toWorkUnitV4(v3);

        com.google.internal.android.testresults.ants.v4.WorkUnit expectedV4 =
                com.google.internal.android.testresults.ants.v4.WorkUnit.newBuilder()
                        .setId("")
                        .setName("")
                        .setParentId("")
                        .setInvocationId("")
                        .setTiming(com.google.internal.android.testresults.ants.v4.Timing.getDefaultInstance())
                        .addProperties(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .addLabels("")
                        .setDebugInfo(com.google.internal.android.testresults.ants.v4.DebugInfo.getDefaultInstance())
                        .setRevision("")
                        .setMetrics(
                                com.google.internal.android.testresults.ants.v4.Metrics.newBuilder()
                                        .addMetricGroups(
                                                com.google.internal.android.testresults.ants.v4.MetricGroup.getDefaultInstance()))
                        .setType("")
                        .setShardCount(0)
                        .setRunCount(0)
                        .setChildShardNumber(0)
                        .setChildRunNumber(0)
                        .setChildAttemptNumber(0)
                        .setModuleInfo(
                                com.google.internal.android.testresults.ants.v4.ModuleInfo.newBuilder()
                                        .setName("")) // optional field has presence
                        .setSkippedReason(com.google.internal.android.testresults.ants.v4.SkippedReason.getDefaultInstance())
                        .setAconfigFlagOverrides(
                                com.google.internal.android.testresults.ants.v4.AconfigFlags.newBuilder()
                                        .addAconfigFlags(
                                                com.google.internal.android.testresults.ants.v4.AconfigFlag.newBuilder()
                                                        .setFlagPackage("")))
                        .build();

        assertEquals(expectedV4, v4);

        WorkUnit convertedV3 = ConverterV3V4.toWorkUnitV3(v4);

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    // ==========================================================
    // DebugInfo Tests (Proto3)
    // ==========================================================

    @Test
    public void testDebugInfo_roundTrip() {
        DebugInfo debug = new DebugInfo();
        // 1. string error_message
        debug.setErrorMessage("Something failed");
        // 2. string trace
        debug.setTrace("java.lang.NullPointerException at ...");
        // 3. ErrorType error_type
        debug.setErrorType(ErrorType.LOST_SYSTEM_UNDER_TEST.toString());
        // 4. string phase_in_progress
        debug.setPhaseInProgress("setup");
        // 5. string error_name
        debug.setErrorName("NPE");
        // 6. int64 error_code
        debug.setErrorCode(500L);
        // 7. string error_origin
        debug.setErrorOrigin("DeviceRunner");

        DebugInfo convertedV3 = ConverterV3V4.toDebugInfoV3(
                ConverterV3V4.toDebugInfoV4(debug));

        assertEquals(debug, convertedV3);
    }

    @Test
    public void testDebugInfo_emptyRoundTrip() {
        DebugInfo debug = createEmptyDebugInfo();

        com.google.internal.android.testresults.ants.v4.DebugInfo v4 =
                ConverterV3V4.toDebugInfoV4(debug);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.DebugInfo.getDefaultInstance(),
                v4);

        DebugInfo convertedV3 = ConverterV3V4.toDebugInfoV3(v4);

        assertEquals(debug, convertedV3);
    }

    // ==========================================================
    // Metrics Tests (Proto3)
    // ==========================================================

    @Test
    public void testMetrics_roundTrip() {
        Metrics metrics = new Metrics();
        // 1. repeated MetricGroup metric_groups
        MetricGroup group = createEmptyMetricGroup();
        group.setName("group1");
        metrics.setMetricGroups(ImmutableList.of(group));

        Metrics convertedV3 = ConverterV3V4.toMetricsV3(
                ConverterV3V4.toMetricsV4(metrics));

        assertEquals(metrics, convertedV3);
    }

    @Test
    public void testMetrics_emptyRoundTrip() {
        Metrics metrics = new Metrics();
        // 1. repeated MetricGroup metric_groups
        MetricGroup group = createEmptyMetricGroup();
        metrics.setMetricGroups(ImmutableList.of(group));

        com.google.internal.android.testresults.ants.v4.Metrics v4 =
                ConverterV3V4.toMetricsV4(metrics);

        com.google.internal.android.testresults.ants.v4.Metrics expectedV4 =
                com.google.internal.android.testresults.ants.v4.Metrics.newBuilder()
                        .addMetricGroups(com.google.internal.android.testresults.ants.v4.MetricGroup.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        Metrics convertedV3 = ConverterV3V4.toMetricsV3(v4);

        assertEquals(metrics, convertedV3);
    }

    // ==========================================================
    // MetricGroup Tests (Proto3)
    // ==========================================================

    @Test
    public void testMetricGroup_roundTrip() {
        MetricGroup group = new MetricGroup();
        // 1. string name
        group.setName("latency");
        // 2. repeated Metric metrics
        Metric metric = createEmptyMetric();
        metric.setMetadataId(42L);
        group.setMetrics(ImmutableList.of(metric));

        MetricGroup convertedV3 = ConverterV3V4.toMetricGroupV3(
                ConverterV3V4.toMetricGroupV4(group));

        assertEquals(group, convertedV3);
    }

    @Test
    public void testMetricGroup_emptyRoundTrip() {
        MetricGroup group = createEmptyMetricGroup();
        // 1. string name
        group.setName("");
        // 2. repeated Metric metrics
        Metric metric = createEmptyMetric();
        group.setMetrics(ImmutableList.of(metric));

        com.google.internal.android.testresults.ants.v4.MetricGroup v4 =
                ConverterV3V4.toMetricGroupV4(group);

        com.google.internal.android.testresults.ants.v4.MetricGroup expectedV4 =
                com.google.internal.android.testresults.ants.v4.MetricGroup.newBuilder()
                        .addMetrics(com.google.internal.android.testresults.ants.v4.Metric.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        MetricGroup convertedV3 = ConverterV3V4.toMetricGroupV3(v4);

        assertEquals(group, convertedV3);
    }

    // ==========================================================
    // Metric Tests (Proto3)
    // ==========================================================

    @Test
    public void testMetric_roundTrip() {
        Metric metric = new Metric();
        // 1. int64 metadata_id
        metric.setMetadataId(100L);
        // 2. Statistics statistics
        Statistics stats = createEmptyStatistics();
        stats.setMean(12.34);
        metric.setStatistics(stats);

        Metric convertedV3 = ConverterV3V4.toMetricV3(
                ConverterV3V4.toMetricV4(metric));

        assertEquals(metric, convertedV3);
    }

    @Test
    public void testMetric_emptyRoundTrip() {
        Metric metric = createEmptyMetric();
        // 2. Statistics statistics
        metric.setStatistics(createEmptyStatistics());

        com.google.internal.android.testresults.ants.v4.Metric v4 =
                ConverterV3V4.toMetricV4(metric);

        com.google.internal.android.testresults.ants.v4.Metric expectedV4 =
                com.google.internal.android.testresults.ants.v4.Metric.newBuilder()
                        .setStatistics(com.google.internal.android.testresults.ants.v4.Statistics.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        Metric convertedV3 = ConverterV3V4.toMetricV3(v4);

        assertEquals(metric, convertedV3);
    }

    // ==========================================================
    // Statistics Tests (Proto3)
    // ==========================================================

    @Test
    public void testStatistics_roundTrip() {
        Statistics stats = new Statistics();
        // 1. double mean
        stats.setMean(1.5);
        // 2. double standard_deviation
        stats.setStandardDeviation(0.5);
        // 3. double minimum
        stats.setMinimum(0.2);
        // 4. double median
        stats.setMedian(1.4);
        // 5. double maximum
        stats.setMaximum(2.8);
        // 6. uint32 count
        stats.setCount(100L);

        Statistics convertedV3 = ConverterV3V4.toStatisticsV3(
                ConverterV3V4.toStatisticsV4(stats));

        assertEquals(stats, convertedV3);
    }

    @Test
    public void testStatistics_emptyRoundTrip() {
        Statistics stats = createEmptyStatistics();

        com.google.internal.android.testresults.ants.v4.Statistics v4 =
                ConverterV3V4.toStatisticsV4(stats);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.Statistics.getDefaultInstance(),
                v4);

        Statistics convertedV3 = ConverterV3V4.toStatisticsV3(v4);

        assertEquals(stats, convertedV3);
    }

    // ==========================================================
    // ModuleInfo Tests (Proto3, optional field presence)
    // ==========================================================

    @Test
    public void testModuleInfo_roundTrip() {
        ModuleInfo mod = new ModuleInfo();
        // 1. optional string name
        mod.setName("my-module");
        // 2. repeated Property module_parameters
        Property prop = createEmptyProperty();
        prop.setName("param1");
        mod.setModuleParameters(ImmutableList.of(prop));

        ModuleInfo convertedV3 = ConverterV3V4.toModuleInfoV3(
                ConverterV3V4.toModuleInfoV4(mod));

        assertEquals(mod, convertedV3);
    }

    @Test
    public void testModuleInfo_emptyRoundTrip() {
        ModuleInfo mod = createEmptyModuleInfo();

        com.google.internal.android.testresults.ants.v4.ModuleInfo v4 =
                ConverterV3V4.toModuleInfoV4(mod);

        com.google.internal.android.testresults.ants.v4.ModuleInfo expectedV4 =
                com.google.internal.android.testresults.ants.v4.ModuleInfo.newBuilder()
                        .setName("") // optional string has field presence
                        .build();

        assertEquals(expectedV4, v4);

        ModuleInfo convertedV3 = ConverterV3V4.toModuleInfoV3(v4);

        assertEquals(mod, convertedV3);
    }

    // ==========================================================
    // SkippedReason Tests (Proto3)
    // ==========================================================

    @Test
    public void testSkippedReason_roundTrip() {
        SkippedReason skip = new SkippedReason();
        // 1. SkippedReasonType reason_type
        skip.setReasonType("reasonDemotion");
        // 2. string trigger
        skip.setTrigger("LCProxy");
        // 3. string reason_message
        skip.setReasonMessage("Demoted due to failure");
        // 4. string bug_id
        skip.setBugId("12345");

        SkippedReason convertedV3 = ConverterV3V4.toSkippedReasonV3(
                ConverterV3V4.toSkippedReasonV4(skip));

        assertEquals(skip, convertedV3);
    }

    @Test
    public void testSkippedReason_emptyRoundTrip() {
        SkippedReason skip = createEmptySkippedReason();

        com.google.internal.android.testresults.ants.v4.SkippedReason v4 =
                ConverterV3V4.toSkippedReasonV4(skip);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.SkippedReason.getDefaultInstance(),
                v4);

        SkippedReason convertedV3 = ConverterV3V4.toSkippedReasonV3(v4);

        assertEquals(skip, convertedV3);
    }

    // ==========================================================
    // TestResult Tests (Proto3)
    // ==========================================================

    @Test
    public void testTestResult_roundTrip() {
        TestResult v3 = createEmptyTestResult();
        // 1. string test_result_id
        v3.setTestResultId("tr-123");
        // 2. string work_unit_id
        v3.setWorkUnitId("wu-123");
        // 3. string invocation_id
        v3.setInvocationId("inv-123");
        // 4. TestIdentifier test_identifier
        TestIdentifier ti = createEmptyTestIdentifier();
        ti.setModule("mod-1");
        v3.setTestIdentifier(ti);
        // 5. TestStatus test_status
        v3.setTestStatus(TestStatus.ASSUMPTION_FAILURE.toString());
        // 6. DebugInfo debug_info
        DebugInfo debug = createEmptyDebugInfo();
        debug.setErrorMessage("err-msg");
        v3.setDebugInfo(debug);
        // 7. Timing timing
        Timing timing = createEmptyTiming();
        timing.setCreationTimestamp(1000L);
        v3.setTiming(timing);
        // 8. repeated Property properties
        Property prop = createEmptyProperty();
        prop.setName("prop-1");
        v3.setProperties(ImmutableList.of(prop));
        // 9. string url
        v3.setUrl("http://google.com");
        // 10. string revision
        v3.setRevision("rev-1");
        // 11. Metrics metrics
        Metrics metrics = new Metrics();
        MetricGroup group = createEmptyMetricGroup();
        group.setName("group-1");
        metrics.setMetricGroups(ImmutableList.of(group));
        v3.setMetrics(metrics);
        // 12. int32 attempt_number
        v3.setAttemptNumber(1);
        // 13. int32 run_number
        v3.setRunNumber(0);
        // 14. AggregationDetail aggregation_detail
        AggregationDetail detail = createEmptyAggregationDetail();
        detail.setAggregationLevel("module");
        v3.setAggregationDetail(detail);
        // 15. string test_identifier_id
        v3.setTestIdentifierId("ti-id");
        // 16. string test_definition_id
        v3.setTestDefinitionId("td-id");
        // 17. int64 flaky_test_cases
        v3.setFlakyTestCases(5L);
        // 18. string parent_test_identifier_id
        v3.setParentTestIdentifierId("p-ti-id");
        // 19. int32 flaky_modules
        v3.setFlakyModules(2);
        // 20. SkippedReason skipped_reason
        SkippedReason skip = createEmptySkippedReason();
        skip.setTrigger("skip-1");
        v3.setSkippedReason(skip);
        // 21. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("pkg1");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        TestResult convertedV3 = ConverterV3V4.toTestResultV3(
                ConverterV3V4.toTestResultV4(v3));

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    @Test
    public void testTestResult_emptyRoundTrip() {
        TestResult v3 = createEmptyTestResult();
        // 1. string test_result_id
        v3.setTestResultId("");
        // 2. string work_unit_id
        v3.setWorkUnitId("");
        // 3. string invocation_id
        v3.setInvocationId("");
        // 4. TestIdentifier test_identifier
        v3.setTestIdentifier(createEmptyTestIdentifier());
        // 5. TestStatus test_status
        v3.setTestStatus("unspecified");
        // 6. DebugInfo debug_info
        v3.setDebugInfo(createEmptyDebugInfo());
        // 7. Timing timing
        v3.setTiming(createEmptyTiming());
        // 8. repeated Property properties
        v3.setProperties(ImmutableList.of(createEmptyProperty()));
        // 9. string url
        v3.setUrl("");
        // 10. string revision
        v3.setRevision("");
        // 11. Metrics metrics
        Metrics metrics = new Metrics();
        metrics.setMetricGroups(ImmutableList.of(createEmptyMetricGroup()));
        v3.setMetrics(metrics);
        // 12. int32 attempt_number
        v3.setAttemptNumber(0);
        // 13. int32 run_number
        v3.setRunNumber(0);
        // 14. AggregationDetail aggregation_detail
        v3.setAggregationDetail(createEmptyAggregationDetail());
        // 15. string test_identifier_id
        v3.setTestIdentifierId("");
        // 16. string test_definition_id
        v3.setTestDefinitionId("");
        // 17. int64 flaky_test_cases
        v3.setFlakyTestCases(0L);
        // 18. string parent_test_identifier_id
        v3.setParentTestIdentifierId("");
        // 19. int32 flaky_modules
        v3.setFlakyModules(0);
        // 20. SkippedReason skipped_reason
        v3.setSkippedReason(createEmptySkippedReason());
        // 21. wireless.android.launchcontrol.AconfigFlags aconfig_flag_overrides
        AconfigFlags flags = new AconfigFlags();
        AconfigFlag flag = new AconfigFlag();
        flag.setFlagPackage("");
        flags.setAconfigFlags(ImmutableList.of(flag));
        v3.setAconfigFlagOverrides(flags);

        com.google.internal.android.testresults.ants.v4.TestResult v4 =
                ConverterV3V4.toTestResultV4(v3);

        com.google.internal.android.testresults.ants.v4.TestResult expectedV4 =
                com.google.internal.android.testresults.ants.v4.TestResult.newBuilder()
                        .setTestResultId("")
                        .setWorkUnitId("")
                        .setInvocationId("")
                        .setTestIdentifier(com.google.internal.android.testresults.ants.v4.TestIdentifier.getDefaultInstance())
                        .setTestStatus(com.google.internal.android.testresults.ants.v4.TestStatus.TEST_STATUS_UNSPECIFIED)
                        .setDebugInfo(com.google.internal.android.testresults.ants.v4.DebugInfo.getDefaultInstance())
                        .setTiming(com.google.internal.android.testresults.ants.v4.Timing.getDefaultInstance())
                        .addProperties(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .setUrl("")
                        .setRevision("")
                        .setMetrics(
                                com.google.internal.android.testresults.ants.v4.Metrics.newBuilder()
                                        .addMetricGroups(com.google.internal.android.testresults.ants.v4.MetricGroup.getDefaultInstance()))
                        .setAttemptNumber(0)
                        .setRunNumber(0)
                        .setAggregationDetail(com.google.internal.android.testresults.ants.v4.AggregationDetail.getDefaultInstance())
                        .setTestIdentifierId("")
                        .setTestDefinitionId("")
                        .setFlakyTestCases(0L)
                        .setParentTestIdentifierId("")
                        .setFlakyModules(0)
                        .setSkippedReason(com.google.internal.android.testresults.ants.v4.SkippedReason.getDefaultInstance())
                        .setAconfigFlagOverrides(
                                com.google.internal.android.testresults.ants.v4.AconfigFlags.newBuilder()
                                        .addAconfigFlags(
                                                com.google.internal.android.testresults.ants.v4.AconfigFlag.newBuilder()
                                                        .setFlagPackage("")))
                        .build();

        assertEquals(expectedV4, v4);

        TestResult convertedV3 = ConverterV3V4.toTestResultV3(v4);

        // Verify V4 to V3 round-trips correctly.
        assertEquals(v3, convertedV3);
    }

    // ==========================================================
    // TestIdentifier Tests (Proto3)
    // ==========================================================

    @Test
    public void testTestIdentifier_roundTrip() {
        TestIdentifier ti = new TestIdentifier();
        // 1. string module
        ti.setModule("my-module");
        // 2. repeated Property module_parameters
        Property param1 = createEmptyProperty();
        param1.setName("param1");
        ti.setModuleParameters(ImmutableList.of(param1));
        // 3. string test_class
        ti.setTestClass("com.android.MyTest");
        // 4. string method
        ti.setMethod("testMethod");
        // 5. repeated Property method_parameters
        Property param2 = createEmptyProperty();
        param2.setName("param2");
        ti.setMethodParameters(ImmutableList.of(param2));

        TestIdentifier convertedV3 = ConverterV3V4.toTestIdentifierV3(
                ConverterV3V4.toTestIdentifierV4(ti));

        assertEquals(ti, convertedV3);
    }

    @Test
    public void testTestIdentifier_emptyRoundTrip() {
        TestIdentifier ti = createEmptyTestIdentifier();
        // 2. repeated Property module_parameters
        ti.setModuleParameters(ImmutableList.of(createEmptyProperty()));
        // 5. repeated Property method_parameters
        ti.setMethodParameters(ImmutableList.of(createEmptyProperty()));

        com.google.internal.android.testresults.ants.v4.TestIdentifier v4 =
                ConverterV3V4.toTestIdentifierV4(ti);

        com.google.internal.android.testresults.ants.v4.TestIdentifier expectedV4 =
                com.google.internal.android.testresults.ants.v4.TestIdentifier.newBuilder()
                        .addModuleParameters(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .addMethodParameters(com.google.internal.android.testresults.ants.v4.Property.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        TestIdentifier convertedV3 = ConverterV3V4.toTestIdentifierV3(v4);

        assertEquals(ti, convertedV3);
    }

    // ==========================================================
    // AggregationDetail Tests (Proto3)
    // ==========================================================

    @Test
    public void testAggregationDetail_roundTrip() {
        AggregationDetail detail = new AggregationDetail();
        // 1. AggregationLevel aggregation_level
        detail.setAggregationLevel("invocation");
        // 2. repeated StatusAggregation status_aggregation
        StatusAggregation sa = createEmptyStatusAggregation();
        sa.setStatus(TestStatus.TEST_ERROR.toString());
        sa.setNum(3L);
        detail.set("statusAggregation", ImmutableList.of(sa));
        // 3. int64 module_errors
        detail.setModuleErrors(4L);

        AggregationDetail convertedV3 = ConverterV3V4.toAggregationDetailV3(
                ConverterV3V4.toAggregationDetailV4(detail));

        assertEquals(detail, convertedV3);
    }

    @Test
    public void testAggregationDetail_emptyRoundTrip() {
        AggregationDetail detail = createEmptyAggregationDetail();
        // 2. repeated StatusAggregation status_aggregation
        StatusAggregation sa = createEmptyStatusAggregation();
        detail.set("statusAggregation", ImmutableList.of(sa));

        com.google.internal.android.testresults.ants.v4.AggregationDetail v4 =
                ConverterV3V4.toAggregationDetailV4(detail);

        com.google.internal.android.testresults.ants.v4.AggregationDetail expectedV4 =
                com.google.internal.android.testresults.ants.v4.AggregationDetail.newBuilder()
                        .addStatusAggregation(com.google.internal.android.testresults.ants.v4.StatusAggregation.getDefaultInstance())
                        .build();

        assertEquals(expectedV4, v4);

        AggregationDetail convertedV3 = ConverterV3V4.toAggregationDetailV3(v4);

        assertEquals(detail, convertedV3);
    }

    // ==========================================================
    // StatusAggregation Tests (Proto3)
    // ==========================================================

    @Test
    public void testStatusAggregation_roundTrip() {
        StatusAggregation sa = new StatusAggregation();
        // 1. TestStatus status
        sa.setStatus("ignored");
        // 2. int64 num
        sa.setNum(10L);

        StatusAggregation convertedV3 = ConverterV3V4.toStatusAggregationV3(
                ConverterV3V4.toStatusAggregationV4(sa));

        assertEquals(sa, convertedV3);
    }

    @Test
    public void testStatusAggregation_emptyRoundTrip() {
        StatusAggregation sa = createEmptyStatusAggregation();

        com.google.internal.android.testresults.ants.v4.StatusAggregation v4 =
                ConverterV3V4.toStatusAggregationV4(sa);

        assertEquals(
                com.google.internal.android.testresults.ants.v4.StatusAggregation.getDefaultInstance(),
                v4);

        StatusAggregation convertedV3 = ConverterV3V4.toStatusAggregationV3(v4);

        assertEquals(sa, convertedV3);
    }

    // ==========================================================
    // Helper Creators for Proto3 Empty Objects
    // These helpers initialize standard primitive fields of proto3 objects
    // to their default empty values (strings to "", numbers to 0) so they
    // match the V4-to-V3 roundtrip conversion behavior exactly.
    // ==========================================================

    private static Invocation createEmptyInvocation() {
        Invocation inv = new Invocation();
        inv.setInvocationId("");
        inv.setSchedulerState("unspecified");
        inv.setRevision("");
        inv.setRunner("");
        inv.setScheduler("");
        inv.setSummary("");
        inv.setTrigger("");
        inv.setTestDefinitionId("");
        inv.setAggregationStatus("unspecified");
        return inv;
    }

    private static WorkUnit createEmptyWorkUnit() {
        WorkUnit wu = new WorkUnit();
        wu.setId("");
        wu.setName("");
        wu.setParentId("");
        wu.setInvocationId("");
        wu.setRevision("");
        wu.setState("unspecified");
        wu.setType("");
        wu.setShardCount(0);
        wu.setRunCount(0);
        wu.setChildShardNumber(0);
        wu.setChildRunNumber(0);
        wu.setChildAttemptNumber(0);
        return wu;
    }

    private static TestResult createEmptyTestResult() {
        TestResult tr = new TestResult();
        tr.setTestResultId("");
        tr.setWorkUnitId("");
        tr.setInvocationId("");
        tr.setTestStatus("unspecified");
        tr.setUrl("");
        tr.setRevision("");
        tr.setAttemptNumber(0);
        tr.setRunNumber(0);
        tr.setTestIdentifierId("");
        tr.setTestDefinitionId("");
        tr.setFlakyTestCases(0L);
        tr.setParentTestIdentifierId("");
        tr.setFlakyModules(0);
        return tr;
    }

    private static Property createEmptyProperty() {
        Property prop = new Property();
        prop.setName("");
        prop.setValue("");
        return prop;
    }

    private static TestDefinition createEmptyTestDefinition() {
        TestDefinition td = new TestDefinition();
        td.setName("");
        return td;
    }

    private static BuildDescriptor createEmptyBuildDescriptor() {
        BuildDescriptor bd = new BuildDescriptor();
        bd.setBuildProvider("");
        bd.setBranch("");
        bd.setBuildId("");
        bd.setBuildTarget("");
        return bd;
    }

    private static Timing createEmptyTiming() {
        Timing timing = new Timing();
        timing.setCreationTimestamp(0L);
        timing.setCompleteTimestamp(0L);
        return timing;
    }

    private static DebugInfo createEmptyDebugInfo() {
        DebugInfo debug = new DebugInfo();
        debug.setErrorMessage("");
        debug.setTrace("");
        debug.setErrorType("unspecified");
        debug.setPhaseInProgress("");
        debug.setErrorName("");
        debug.setErrorCode(0L);
        debug.setErrorOrigin("");
        return debug;
    }

    private static MetricGroup createEmptyMetricGroup() {
        MetricGroup group = new MetricGroup();
        group.setName("");
        return group;
    }

    private static Metric createEmptyMetric() {
        Metric metric = new Metric();
        metric.setMetadataId(0L);
        return metric;
    }

    private static Statistics createEmptyStatistics() {
        Statistics stats = new Statistics();
        stats.setMean(0.0);
        stats.setStandardDeviation(0.0);
        stats.setMinimum(0.0);
        stats.setMedian(0.0);
        stats.setMaximum(0.0);
        stats.setCount(0L);
        return stats;
    }

    private static ModuleInfo createEmptyModuleInfo() {
        ModuleInfo mod = new ModuleInfo();
        mod.setName("");
        mod.setModuleParameters(ImmutableList.of());
        return mod;
    }

    private static SkippedReason createEmptySkippedReason() {
        SkippedReason skip = new SkippedReason();
        skip.setReasonType("reasonUnspecified");
        skip.setTrigger("");
        skip.setReasonMessage("");
        skip.setBugId("");
        return skip;
    }

    private static TestIdentifier createEmptyTestIdentifier() {
        TestIdentifier ti = new TestIdentifier();
        ti.setModule("");
        ti.setTestClass("");
        ti.setMethod("");
        return ti;
    }

    private static AggregationDetail createEmptyAggregationDetail() {
        AggregationDetail detail = new AggregationDetail();
        detail.setAggregationLevel("unspecified");
        detail.setModuleErrors(0L);
        return detail;
    }

    private static StatusAggregation createEmptyStatusAggregation() {
        StatusAggregation sa = new StatusAggregation();
        sa.setStatus("unspecified");
        sa.setNum(0L);
        return sa;
    }
}
