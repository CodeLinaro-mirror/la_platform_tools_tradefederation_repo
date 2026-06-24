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
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;

import com.google.api.services.androidbuildinternal.v3.model.WorkUnit;
import com.google.common.collect.ImmutableList;
import com.google.internal.android.testresults.ants.shadow.api.core.ApiFuture;
import com.google.internal.android.testresults.ants.shadow.api.gax.rpc.UnaryCallable;
import com.google.internal.android.testresults.ants.v4.WorkUnitServiceClient;
import com.google.internal.android.testresults.ants.v4.WorkUnitInsertRequest;
import com.google.internal.android.testresults.ants.v4.stub.WorkUnitServiceStub;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/** Unit tests for {@link WorkUnitsCreator}. */
@RunWith(JUnit4.class)
public final class WorkUnitsCreatorTest {

        private WorkUnitServiceClient mMockClient;
        private FakeWorkUnitServiceStub mFakeStub;
        private WorkUnitsCreator mCreator;

        @Before
        public void setUp() throws Exception {
                mMockClient = mock(WorkUnitServiceClient.class);
                mFakeStub = new FakeWorkUnitServiceStub();

                // Inject the fake stub into the client's internal "stub" field because
                // insertCallable() is final.
                java.lang.reflect.Field stubField = WorkUnitServiceClient.class.getDeclaredField("stub");
                stubField.setAccessible(true);
                stubField.set(mMockClient, mFakeStub);

                mCreator = new WorkUnitsCreator(mMockClient);
        }

        @Test
        public void testCreateWorkUnits_emptyOrNull() throws Exception {
                assertTrue(mCreator.createWorkUnits(null).isEmpty());
                assertTrue(mFakeStub.getInsertCallable().getInsertedWorkUnits().isEmpty());

                assertTrue(mCreator.createWorkUnits(new ArrayList<>()).isEmpty());
                assertTrue(mFakeStub.getInsertCallable().getInsertedWorkUnits().isEmpty());
        }

        @Test
        public void testCreateWorkUnits_allSuccess() throws Exception {
                WorkUnit wu1 = new WorkUnit().setName("wu-1");
                WorkUnit wu2 = new WorkUnit().setName("wu-2");

                ImmutableList<WorkUnit> results = mCreator.createWorkUnits(Arrays.asList(wu1, wu2));

                // Assert return list.
                assertEquals(2, results.size());
                assertEquals("id-wu-1", results.get(0).getId());
                assertEquals("wu-1", results.get(0).getName());
                assertEquals("id-wu-2", results.get(1).getId());
                assertEquals("wu-2", results.get(1).getName());

                // Assert internal fake collection.
                List<com.google.internal.android.testresults.ants.v4.WorkUnit> inserted = mFakeStub.getInsertCallable()
                                .getInsertedWorkUnits();
                assertEquals(2, inserted.size());
                assertEquals("id-wu-1", inserted.get(0).getId());
                assertEquals("wu-1", inserted.get(0).getName());
                assertEquals("id-wu-2", inserted.get(1).getId());
                assertEquals("wu-2", inserted.get(1).getName());
        }

        @Test
        public void testCreateWorkUnits_partialFailure() throws Exception {
                WorkUnit wu1 = new WorkUnit().setName("wu-1");
                WorkUnit wu2 = new WorkUnit().setName("wu-2");

                mFakeStub.getInsertCallable().addFailedName("wu-2");

                try {
                        mCreator.createWorkUnits(Arrays.asList(wu1, wu2));
                        fail("Expected IOException because wu-2 failed insertion");
                } catch (IOException e) {
                        assertTrue(e.getCause().getMessage().contains("Failed to create work unit named 'wu-2'"));
                }

                // Verify that only wu-1 was successfully written to the internal collection.
                List<com.google.internal.android.testresults.ants.v4.WorkUnit> inserted = mFakeStub.getInsertCallable()
                                .getInsertedWorkUnits();
                assertEquals(1, inserted.size());
                assertEquals("id-wu-1", inserted.get(0).getId());
                assertEquals("wu-1", inserted.get(0).getName());
        }

        @Test
        public void testCreateWorkUnits_allFail() throws Exception {
                WorkUnit wu1 = new WorkUnit().setName("wu-1");
                WorkUnit wu2 = new WorkUnit().setName("wu-2");

                mFakeStub.getInsertCallable().setShouldFailAll(true);

                try {
                        mCreator.createWorkUnits(Arrays.asList(wu1, wu2));
                        fail("Expected IOException when all creations fail");
                } catch (IOException e) {
                        assertTrue(e.getCause().getMessage().contains("Failed to create work unit named 'wu-1'"));
                }

                // Verify that nothing was written to the internal collection.
                assertTrue(mFakeStub.getInsertCallable().getInsertedWorkUnits().isEmpty());
        }

        // =========================================================================
        // Fakes and Stubs
        // =========================================================================

        private static class FakeWorkUnitServiceStub extends WorkUnitServiceStub {
                private final FakeInsertCallable mInsertCallable = new FakeInsertCallable();

                public FakeInsertCallable getInsertCallable() {
                        return mInsertCallable;
                }

                @Override
                public UnaryCallable<WorkUnitInsertRequest, com.google.internal.android.testresults.ants.v4.WorkUnit> insertCallable() {
                        return mInsertCallable;
                }

                @Override
                public void close() {
                }

                @Override
                public void shutdown() {
                }

                @Override
                public boolean isShutdown() {
                        return false;
                }

                @Override
                public boolean isTerminated() {
                        return false;
                }

                @Override
                public void shutdownNow() {
                }

                @Override
                public boolean awaitTermination(long duration, TimeUnit unit) {
                        return true;
                }
        }

        private static class FakeInsertCallable
                        extends
                        UnaryCallable<WorkUnitInsertRequest, com.google.internal.android.testresults.ants.v4.WorkUnit> {

                private final List<com.google.internal.android.testresults.ants.v4.WorkUnit> mInsertedWorkUnits = new ArrayList<>();
                private final List<String> mFailedNames = new ArrayList<>();
                private boolean mShouldFailAll = false;

                public void setShouldFailAll(boolean shouldFailAll) {
                        mShouldFailAll = shouldFailAll;
                }

                public void addFailedName(String name) {
                        mFailedNames.add(name);
                }

                public List<com.google.internal.android.testresults.ants.v4.WorkUnit> getInsertedWorkUnits() {
                        return mInsertedWorkUnits;
                }

                @Override
                public ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit> futureCall(
                                WorkUnitInsertRequest request,
                                com.google.internal.android.testresults.ants.shadow.api.gax.rpc.ApiCallContext context) {
                        com.google.internal.android.testresults.ants.v4.WorkUnit wu = request.getBody();
                        if (mShouldFailAll || mFailedNames.contains(wu.getName())) {
                                return new FakeFailureFuture(
                                                new RuntimeException("Injected insert failure for: " + wu.getName()));
                        }
                        com.google.internal.android.testresults.ants.v4.WorkUnit createdWu = wu.toBuilder()
                                        .setId("id-" + wu.getName()).build();
                        mInsertedWorkUnits.add(createdWu);
                        return new FakeSuccessFuture(createdWu);
                }
        }

        private static class FakeSuccessFuture
                        implements ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit> {
                private final com.google.internal.android.testresults.ants.v4.WorkUnit mValue;

                public FakeSuccessFuture(com.google.internal.android.testresults.ants.v4.WorkUnit value) {
                        mValue = value;
                }

                @Override
                public void addListener(Runnable listener, Executor executor) {
                        executor.execute(listener);
                }

                @Override
                public boolean cancel(boolean mayInterruptIfRunning) {
                        return false;
                }

                @Override
                public boolean isCancelled() {
                        return false;
                }

                @Override
                public boolean isDone() {
                        return true;
                }

                @Override
                public com.google.internal.android.testresults.ants.v4.WorkUnit get() {
                        return mValue;
                }

                @Override
                public com.google.internal.android.testresults.ants.v4.WorkUnit get(long timeout, TimeUnit unit) {
                        return mValue;
                }
        }

        private static class FakeFailureFuture
                        implements ApiFuture<com.google.internal.android.testresults.ants.v4.WorkUnit> {
                private final Exception mException;

                public FakeFailureFuture(Exception exception) {
                        mException = exception;
                }

                @Override
                public void addListener(Runnable listener, Executor executor) {
                        executor.execute(listener);
                }

                @Override
                public boolean cancel(boolean mayInterruptIfRunning) {
                        return false;
                }

                @Override
                public boolean isCancelled() {
                        return false;
                }

                @Override
                public boolean isDone() {
                        return true;
                }

                @Override
                public com.google.internal.android.testresults.ants.v4.WorkUnit get() throws ExecutionException {
                        throw new ExecutionException(mException);
                }

                @Override
                public com.google.internal.android.testresults.ants.v4.WorkUnit get(long timeout, TimeUnit unit)
                                throws ExecutionException {
                        throw new ExecutionException(mException);
                }
        }
}