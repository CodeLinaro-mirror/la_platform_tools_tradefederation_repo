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

import com.android.tradefed.log.LogUtil.CLog;
import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.collect.ImmutableList;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.v4.WorkUnitInsertRequest;
import com.google.internal.android.testresults.ants.v4.WorkUnitServiceClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;

/**
 * Helper to create multiple work units concurrently using the AnTS V4 client.
 */
public final class WorkUnitsCreator {

    /* Max number of concurrent outbound requests to AnTS. */
    private static final int MAX_CONCURRENT_REQUESTS = 50;

    private final WorkUnitServiceClient mWorkUnitServiceClient;
    private final Semaphore mConcurrentRequestsSemaphore;

    public WorkUnitsCreator(WorkUnitServiceClient workUnitServiceClient) {
        mWorkUnitServiceClient = workUnitServiceClient;
        mConcurrentRequestsSemaphore = new Semaphore(MAX_CONCURRENT_REQUESTS);
    }

    /**
     * Creates the provided list of work units concurrently.
     *
     * <p>
     * The concurrency is controlled by a Semaphore to ensure we do not overwhelm
     * the server. If insertions fail, a StorageException is thrown.
     *
     * @param workUnits the list of V3 work units to create.
     * @return an ImmutableList of successfully created V3 work units.
     * @throws IOException if one or more insertions fail.
     */
    public ImmutableList<WorkUnit> createWorkUnits(List<WorkUnit> workUnits) throws IOException {
        if (workUnits == null || workUnits.isEmpty()) {
            return ImmutableList.of();
        }

        List<ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit>> futures = new ArrayList<>(
                workUnits.size());

        try {
            for (WorkUnit workUnit : workUnits) {
                var v4WorkUnit = ConverterV3V4.toWorkUnitV4(workUnit);
                var request = WorkUnitInsertRequest.newBuilder().setBody(v4WorkUnit).build();

                mConcurrentRequestsSemaphore.acquire();
                ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit> future;
                try {
                    future = mWorkUnitServiceClient.insertCallable().futureCall(request);
                    // Using the client's thread pool/executor is fine for this, as the
                    // callback method is non-blocking and only releases the semaphore permit.
                    future.addListener(mConcurrentRequestsSemaphore::release, Runnable::run);
                } catch (Throwable t) {
                    mConcurrentRequestsSemaphore.release();
                    throw t;
                }
                futures.add(future);
            }
        } catch (InterruptedException e) {
            throw new IOException("Interrupted while submitting work units for creation", e);
        }

        ImmutableList.Builder<WorkUnit> results = ImmutableList.builder();
        List<IOException> exceptions = new ArrayList<>();

        for (int i = 0; i < futures.size(); i++) {
            ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit> future = futures.get(i);
            try {
                com.google.internal.android.testresults.ants.v4.WorkUnit createdV4 = future.get();
                results.add(ConverterV3V4.toWorkUnitV3(createdV4));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for work units creation", e);
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                IOException ex = new IOException(
                        String.format("Failed to create work unit named '%s'", workUnits.get(i).getName()),
                                cause != null ? cause : e);
                exceptions.add(ex);
                CLog.e(
                        "Failed to create work unit named '%s': %s",
                        workUnits.get(i).getName(),
                                ex.getCause().getMessage());
            }
        }

        ImmutableList<WorkUnit> createdList = results.build();
        if (!exceptions.isEmpty()) {
            throw new IOException("At least some work units failed to be created", exceptions.get(0));
        }

        return createdList;
    }
}
