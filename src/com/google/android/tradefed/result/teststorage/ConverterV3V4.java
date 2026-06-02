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

import com.google.api.services.androidbuildinternal.v3.model.BuildArtifactMetadata;

/** Utility to convert between V3 and V4 API test storage protos. */
public final class ConverterV3V4 {

    private ConverterV3V4() {}

    public static com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata toBuildArtifactMetadataV4(
            BuildArtifactMetadata v3Artifact) {
        if (v3Artifact == null) {
            return null;
        }
        com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata.Builder builder =
                com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata.newBuilder();

        // Convert all fields in order of proto definition.
        // 1. name
        if (v3Artifact.getName() != null) {
            builder.setName(v3Artifact.getName());
        }
        // 2. size
        if (v3Artifact.getSize() != null) {
            builder.setSize(v3Artifact.getSize());
        }
        // 3. last_modified_time
        if (v3Artifact.getLastModifiedTime() != null) {
            builder.setLastModifiedTime(v3Artifact.getLastModifiedTime());
        }
        // 4. md5
        if (v3Artifact.getMd5() != null) {
            builder.setMd5(v3Artifact.getMd5());
        }
        // 5. content_type
        if (v3Artifact.getContentType() != null) {
            builder.setContentType(v3Artifact.getContentType());
        }
        // 6. revision
        if (v3Artifact.getRevision() != null) {
            builder.setRevision(v3Artifact.getRevision());
        }
        // 7. creation_time
        if (v3Artifact.getCreationTime() != null) {
            builder.setCreationTime(v3Artifact.getCreationTime());
        }
        // 8. crc32
        if (v3Artifact.getCrc32() != null) {
            builder.setCrc32(v3Artifact.getCrc32().intValue());
        }
        // 9. artifact_type
        if (v3Artifact.getArtifactType() != null) {
            builder.setArtifactType(v3Artifact.getArtifactType());
        }
        // 10. invocation_id
        if (v3Artifact.getInvocationId() != null) {
            builder.setInvocationId(v3Artifact.getInvocationId());
        }
        // 11. work_unit_id
        if (v3Artifact.getWorkUnitId() != null) {
            builder.setWorkUnitId(v3Artifact.getWorkUnitId());
        }
        // 12. test_result_id
        if (v3Artifact.getTestResultId() != null) {
            builder.setTestResultId(v3Artifact.getTestResultId());
        }
        // 13. storage_path
        if (v3Artifact.getStoragePath() != null) {
            builder.setStoragePath(v3Artifact.getStoragePath());
        }
        // 14. google_file_pointer
        if (v3Artifact.getGoogleFilePointer() != null) {
            builder.setGoogleFilePointer(v3Artifact.getGoogleFilePointer());
        }

        return builder.build();
    }

    public static BuildArtifactMetadata toBuildArtifactMetadataV3(
            com.google.internal.android.testresults.ants.v4.BuildArtifactMetadata v4Artifact) {
        if (v4Artifact == null) {
            return null;
        }
        BuildArtifactMetadata v3Artifact = new BuildArtifactMetadata();

        // Convert all fields in order of proto definition.
        // 1. name
        if (v4Artifact.hasName()) {
            v3Artifact.setName(v4Artifact.getName());
        }
        // 2. size
        if (v4Artifact.hasSize()) {
            v3Artifact.setSize(v4Artifact.getSize());
        }
        // 3. last_modified_time
        if (v4Artifact.hasLastModifiedTime()) {
            v3Artifact.setLastModifiedTime(v4Artifact.getLastModifiedTime());
        }
        // 4. md5
        if (v4Artifact.hasMd5()) {
            v3Artifact.setMd5(v4Artifact.getMd5());
        }
        // 5. content_type
        if (v4Artifact.hasContentType()) {
            v3Artifact.setContentType(v4Artifact.getContentType());
        }
        // 6. revision
        if (v4Artifact.hasRevision()) {
            v3Artifact.setRevision(v4Artifact.getRevision());
        }
        // 7. creation_time
        if (v4Artifact.hasCreationTime()) {
            v3Artifact.setCreationTime(v4Artifact.getCreationTime());
        }
        // 8. crc32
        if (v4Artifact.hasCrc32()) {
            v3Artifact.setCrc32(Integer.toUnsignedLong(v4Artifact.getCrc32()));
        }
        // 9. artifact_type
        if (v4Artifact.hasArtifactType()) {
            v3Artifact.setArtifactType(v4Artifact.getArtifactType());
        }
        // 10. invocation_id
        if (v4Artifact.hasInvocationId()) {
            v3Artifact.setInvocationId(v4Artifact.getInvocationId());
        }
        // 11. work_unit_id
        if (v4Artifact.hasWorkUnitId()) {
            v3Artifact.setWorkUnitId(v4Artifact.getWorkUnitId());
        }
        // 12. test_result_id
        if (v4Artifact.hasTestResultId()) {
            v3Artifact.setTestResultId(v4Artifact.getTestResultId());
        }
        // 13. storage_path
        if (v4Artifact.hasStoragePath()) {
            v3Artifact.setStoragePath(v4Artifact.getStoragePath());
        }
        // 14. google_file_pointer
        if (v4Artifact.hasGoogleFilePointer()) {
            v3Artifact.setGoogleFilePointer(v4Artifact.getGoogleFilePointer());
        }

        return v3Artifact;
    }
}
