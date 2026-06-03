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

}
