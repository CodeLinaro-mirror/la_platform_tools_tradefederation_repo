/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.tradefed.util;

import com.android.tradefed.cache.ICacheClient;
import com.android.tradefed.cache.remote.ByteStreamDownloader;
import com.android.tradefed.cache.remote.ByteStreamUploader;
import com.android.tradefed.cache.remote.RemoteCacheClient;
import com.android.tradefed.log.LogUtil.CLog;

import io.grpc.CallCredentials;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.auth.MoreCallCredentials;

import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A factory that creates and manages {@link ICacheClient} instances per invocation. */
public final class CacheClientFactory {
    private static final Map<ThreadGroup, ICacheClient> sClients = new ConcurrentHashMap<>();

    /** A list of default Google Cloud authentication scopes. */
    private static final Collection<String> GOOGLE_AUTH_SCOPES =
            Collections.singleton("https://www.googleapis.com/auth/cloud-platform");

    /**
     * The key of the json key file for {@link HostOptions}'s service-account-json-key-file option.
     */
    private static final String REMOTE_CACHE_JSON_KEY = "gcs-json-key";

    /** The URI of remote API used to setup channel. */
    private static final String REMOTE_API_URI = "remotebuildexecution.googleapis.com";

    /**
     * Creates or retrieves an {@link ICacheClient} for the current invocation.
     *
     * @param workFolder The work folder where the client creates temporary files.
     * @param instanceName The instance name of the remote execution API.
     * @return An instance of {@link ICacheClient}.
     */
    public static ICacheClient createCacheClient(File workFolder, String instanceName) {
        ThreadGroup group = Thread.currentThread().getThreadGroup();
        ThreadGroup invocationGroup = findInvocationThreadGroup(group);
        if (invocationGroup == null) {
            CLog.w("Could not find invocation ThreadGroup, using current group: %s",
                    group != null ? group.getName() : "null");
            invocationGroup = group;
        }
        if (invocationGroup == null) {
            CLog.w("ThreadGroup is null, returning unmanaged client. This client will leak!");
            return createNewClient(workFolder, instanceName);
        }
        return sClients.computeIfAbsent(
                invocationGroup, g -> createNewClient(workFolder, instanceName));
    }

    private static ThreadGroup findInvocationThreadGroup(ThreadGroup group) {
        while (group != null) {
            if (group.getName().startsWith("Invocation-")) {
                return group;
            }
            group = group.getParent();
        }
        return null;
    }

    private static ICacheClient createNewClient(File workFolder, String instanceName) {
        CallCredentials callCredentials;
        try {
            callCredentials =
                    MoreCallCredentials.from(
                            GoogleApiClientUtil.createCredential(
                                    GOOGLE_AUTH_SCOPES,
                                    true,
                                    null,
                                    REMOTE_CACHE_JSON_KEY));
        } catch (IOException | GeneralSecurityException e) {
            CLog.e("Exception occurred when creating call credentials!");
            CLog.e(e);
            return null;
        }
        ManagedChannel channel =
                ManagedChannelBuilder.forTarget(REMOTE_API_URI).build();
        return new RemoteCacheClient(
                workFolder,
                instanceName,
                channel,
                callCredentials,
                new ByteStreamDownloader(
                        instanceName,
                        channel,
                        callCredentials,
                        RemoteCacheClient.REMOTE_TIMEOUT),
                new ByteStreamUploader(
                        instanceName,
                        channel,
                        callCredentials,
                        RemoteCacheClient.REMOTE_TIMEOUT));
    }

    /** Shutdown the cache client for the given thread group if it exists. */
    public static void shutdown(ThreadGroup group) {
        ThreadGroup invocationGroup = findInvocationThreadGroup(group);
        if (invocationGroup == null) {
            invocationGroup = group;
        }
        if (invocationGroup != null) {
            ICacheClient client = sClients.remove(invocationGroup);
            if (client != null) {
                client.close();
            }
        }
    }
}
