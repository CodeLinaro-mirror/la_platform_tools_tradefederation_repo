/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.tradefed.testtype;

import com.android.tradefed.config.ConfigurationException;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionCopier;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.device.ITestDevice;
import com.android.tradefed.invoker.TestInformation;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.result.FailureDescription;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.util.CommandResult;
import com.android.tradefed.util.CommandStatus;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.SearchArtifactUtil;
import com.android.tradefed.util.ZipUtil;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/* Generic test runner for ART.
 *  - It receives all needed data as one tarball(produced as build step of ART).
 *  - Information/metadata about the individual tests is stored in JSON file(s).
 *  - The tests are exectued as sequence of 'adb push' and 'adb shell' commands.
 *  - In general, we just execute a single BASH file per test using 'adb shell'.
 *  - ART translates any test-specific python steps into a per-test BASH script.
 *
 *  The JSON file might look like the following (subject to change):
 *  [{
 *    "name": "001-HelloWorld#1f5cdb07",
 *    "tags": ["armeabi-v7a"],
 *    "deps": ["setup#compile-boot-image"],
 *    "cmds": [{
 *      "kind": "push",
 *      "args": ["../target/001-HelloWorld", "/data/local/tmp/art/test/1f5cdb07"]
 *    }, {
 *      "kind": "push",
 *      "args": ["001-HelloWorld/1f5cdb07.sh", "/data/local/tmp/art/test/1f5cdb07/run.sh"]
 *    }, {
 *      "kind": "shell",
 *      "args": ["sh", "/data/local/tmp/art/test/1f5cdb07/run.sh"]
 *    }]
 *  }, {
 *    "name": "setup#compile-boot-image",
 *    "cmds": [{
 *      "kind": "push",
 *      "args": ["setup.sh", "/data/local/tmp/art/setup.sh"]
 *    }, {
 *      "kind": "shell",
 *      "args": ["rm", "-rf", "/data/local/tmp/art/test"]
 *    }, {
 *      "kind": "shell",
 *      "args": ["sh", "/data/local/tmp/art/setup.sh"]
 *    }]
 *  }]
 */
public class ArtTest implements IShardableTest, IAbiReceiver, ITestFilterReceiver {
    private static final int ADB_TIMEOUT = 900;
    private static final int ADB_RETRIES = 3;

    protected TestInformation mTestInfo;
    protected ITestDevice mDevice;
    protected File mRunnerDir;
    protected List<Test> mTests = new ArrayList<>();
    protected int mShardIndex = 0;
    protected int mShardCount = 1;

    private IAbi mAbi;
    private boolean mIsRoot = false;
    private Set<String> mIncludeFilters = new TreeSet<>();
    private Set<String> mExcludeFilters = new TreeSet<>();

    @Option(name = "include-tags", description = "Run tests with these JSON test tags only")
    private Set<String> mIncludeTags = new TreeSet<>();

    @Option(name = "testJobs", description = "The number of parallel adb shell commands")
    private int mTestJobs = 0;

    private transient Semaphore mTestSemaphore;

    // Tradefed's push implementation has higher latency than native "adb push" command.
    // Hide the latency by allowing more parallel pushes before each test starts.
    @Option(name = "pushJobs", description = "The number of parallel adb push commands")
    private int mPushJobs = 0;

    private transient Semaphore mPushSemaphore;

    @Option(name = "shuffle", description = "Shuffle test order before running")
    private boolean mShuffle = true;

    @Override
    public void setAbi(IAbi abi) {
        mAbi = abi;
    }

    @Override
    public IAbi getAbi() {
        return mAbi;
    }

    @Override
    public void addIncludeFilter(String filter) {
        mIncludeFilters.add(filter);
    }

    @Override
    public void addAllIncludeFilters(Set<String> filters) {
        mIncludeFilters.addAll(filters);
    }

    @Override
    public void addExcludeFilter(String filter) {
        mExcludeFilters.add(filter);
    }

    @Override
    public void addAllExcludeFilters(Set<String> filters) {
        mExcludeFilters.addAll(filters);
    }

    @Override
    public Set<String> getIncludeFilters() {
        return mIncludeFilters;
    }

    @Override
    public Set<String> getExcludeFilters() {
        return mExcludeFilters;
    }

    @Override
    public void clearIncludeFilters() {
        mIncludeFilters.clear();
    }

    @Override
    public void clearExcludeFilters() {
        mExcludeFilters.clear();
    }

    boolean shouldIncludeTest(String testName) {
        for (String filter : mExcludeFilters) {
            if (testName.matches(filter)) {
                return false;
            }
        }
        for (String filter : mIncludeFilters) {
            if (testName.matches(filter)) {
                return true;
            }
        }
        return mIncludeFilters.isEmpty();
    }

    @Override
    public void run(TestInformation testInfo, ITestInvocationListener listener)
            throws DeviceNotAvailableException {
        mTestInfo = testInfo;
        mDevice = testInfo.getDevice();
        File tmp_dir = null;
        ExecutorService executor = null;
        try {
            init();

            try {
                tmp_dir = FileUtil.createTempDir("art-tf-");
                mRunnerDir = extractZip(tmp_dir);
                mTests = loadTests();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

            long startTime = System.currentTimeMillis();
            List<Future<Boolean>> futures = null;
            try {
                clean();
                int jobs = mTestJobs + mPushJobs;
                CLog.i("Using %s threads (testJobs:%s, pushJobs:%s)", jobs, mTestJobs, mPushJobs);
                executor = Executors.newFixedThreadPool(jobs);
                final ExecutorService executorRef = executor;
                listener.testRunStarted("ArtTest", mTests.size());

                // Schedule all tests to run.
                futures =
                        mTests.stream()
                                .map(test -> executorRef.submit(() -> run(test, listener)))
                                .collect(Collectors.toList());

                // Wait for all tests to complete.
                for (Future<Boolean> future : futures) {
                    try {
                        future.get();
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    } catch (ExecutionException e) {
                        if (e.getCause() instanceof DeviceNotAvailableException) {
                            throw (DeviceNotAvailableException) e.getCause();
                        }
                        throw new RuntimeException(e);
                    }
                }

                clean();
            } catch (RuntimeException e) {
                listener.testRunFailed(e.toString());
                throw e;
            } finally {
                if (futures != null) {
                    for (Future<Boolean> future : futures) {
                        future.cancel(/* mayInterruptIfRunning= */ false);
                    }
                }
                if (executor != null) {
                    executor.shutdown();
                    try {
                        executor.awaitTermination(Long.MAX_VALUE, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        CLog.e(e);
                    }
                }
                listener.testRunEnded(
                        System.currentTimeMillis() - startTime, Collections.emptyMap());
            }
        } finally {
            FileUtil.recursiveDelete(tmp_dir);
        }
    }

    void init() throws DeviceNotAvailableException {
        mIsRoot = mDevice.enableAdbRoot();
        if (mTestJobs == 0) {
            mTestJobs = (int) getDeviceCpuCount();
        }
        if (mPushJobs == 0) {
            mPushJobs = mTestJobs * 8;
        }
        mTestSemaphore = new Semaphore(mTestJobs, true);
        mPushSemaphore = new Semaphore(mPushJobs, true);
    }

    long getDeviceCpuCount() throws DeviceNotAvailableException {
        String stdout = mTestInfo.getDevice().executeShellCommand("cat /proc/cpuinfo");
        if (stdout != null) {
            return Stream.of(stdout.split("\\n")).filter(l -> l.startsWith("processor")).count();
        }
        CLog.e("Failed to get device CPU count");
        return 4;
    }

    File extractZip(File dstDir) throws IOException {
        File archive =
                SearchArtifactUtil.searchFile(
                        "art-test-target.zip", false, mAbi, null, null, mTestInfo);
        if (archive == null) {
            throw new FileNotFoundException("Could not find art-test-target.zip");
        }
        CLog.i(
                "Found test archive %s for ABI %s (bitness %s)",
                archive.getAbsolutePath(),
                mAbi != null ? mAbi.getName() : "unknown",
                mAbi != null ? mAbi.getBitness() : "unknown");
        extractNestedZips(archive, dstDir);
        return new File(dstDir, "runner");
    }

    void extractNestedZips(File outerZip, File dstDir) throws IOException {
        File tempDir = FileUtil.createTempDir("art-outer-zip-");
        try {
            try (ZipFile zip = new ZipFile(outerZip)) {
                ZipUtil.extractZip(zip, tempDir);
            }
            for (File nestedZip : FileUtil.findFilesObject(tempDir, ".*\\.zip", false)) {
                try (ZipFile zip = new ZipFile(nestedZip)) {
                    ZipUtil.extractZip(zip, dstDir);
                }
            }
        } finally {
            FileUtil.recursiveDelete(tempDir);
        }
    }

    List<Test> loadTests() throws IOException {
        // Load and parse JSON files.
        Map<String, Test> allTests = new TreeMap<>();
        for (File jsonFile : mRunnerDir.listFiles((d, n) -> n.endsWith(".json"))) {
            Gson gson = new Gson();
            Test[] tests = gson.fromJson(FileUtil.readStringFromFile(jsonFile), Test[].class);
            for (Test test : tests) {
                allTests.put(test.mName, test);
            }
            CLog.i("Loaded %s tests from %s", tests.length, jsonFile);
        }

        // Finish object initialization.
        for (Test test : allTests.values()) {
            Stream<String> deps = test.mDependencies.stream();
            test.mResolvedDependencies =
                    deps.map(depName -> allTests.get(depName)).toArray(Test[]::new);
            test.mResult = Optional.empty();
        }

        // Filter tests by name and abi.
        CLog.i("Shard %s of %s", mShardIndex + 1, mShardCount);
        CLog.i("Include filter: %s", mIncludeFilters);
        CLog.i("Exclude filter: %s", mExcludeFilters);
        CLog.i("Include tags: %s", mIncludeTags);
        CLog.i("Abi: %s", mAbi);
        CLog.i("Is root: %s", mIsRoot);
        List<Test> tests =
                allTests.values().stream()
                        .filter(test -> shouldIncludeTest(test.mName))
                        .filter(test -> test.mTags.containsAll(mIncludeTags))
                        .filter(test -> mAbi == null || test.mTags.contains(mAbi.getName()))
                        .filter(test -> test.mTags.contains(mIsRoot ? "root" : "no-root"))
                        .sorted(Comparator.comparing(a -> a.mName))
                        .collect(Collectors.toList());
        if (tests.isEmpty()) {
            throw new RuntimeException("No tests found that match filters");
        }

        // Apply sharding after verifying that the filtered test list is not empty.
        // Individual shards may receive 0 tests when filtering to a small subset (e.g. on retry).
        tests =
                tests.stream()
                        .filter(t -> Math.floorMod(t.mName.hashCode(), mShardCount) == mShardIndex)
                        .collect(Collectors.toList());
        CLog.i("Collected %s tests", tests.size());

        // Shuffle tests in a deterministic and well-distributed way.
        // This will uniformly spread expensive tests over time and over shards.
        if (mShuffle) {
            ToIntFunction<Integer> hash = i -> (i * 0x9E3779B1); // Prime near golden ratio.
            Stream<Integer> indices = IntStream.range(0, tests.size()).boxed();
            Stream<Integer> permutation = indices.sorted(Comparator.comparingInt(hash));
            final List<Test> testsCopy = tests; // Effectively final copy for lambda
            tests = permutation.map(i -> testsCopy.get(i)).collect(Collectors.toList());
        }

        // Also include all dependencies recursively.
        Queue<Test> todo = new ArrayDeque<>(tests);
        Set<String> names = tests.stream().map(t -> t.mName).collect(Collectors.toSet());
        while (!todo.isEmpty()) {
            Test test = todo.remove();
            for (Test dep : test.mResolvedDependencies) {
                if (names.add(dep.mName)) {
                    tests.add(dep);
                    todo.add(dep);
                }
            }
        }

        return tests;
    }

    static class Command {
        @SerializedName("kind")
        String mKind;

        @SerializedName("args")
        List<String> mArgs = new ArrayList<>();

        Command() {}

        Command(String kind, String... args) {
            mKind = kind;
            mArgs.addAll(Arrays.asList(args));
        }
    }

    static class Test {
        @SerializedName("name")
        String mName;

        @SerializedName("tags")
        Set<String> mTags = new TreeSet<>();

        @SerializedName("deps")
        List<String> mDependencies = new ArrayList<>();

        @SerializedName("cmds")
        List<Command> mCommands = new ArrayList<>();

        transient Optional<Boolean> mResult = Optional.empty();
        transient Test[] mResolvedDependencies = new Test[0];

        Test() {}

        Test(String name, List<String> tags, List<String> deps, Command... commands) {
            mName = name;
            mTags.addAll(tags);
            mDependencies.addAll(deps);
            mCommands.addAll(Arrays.asList(commands));
        }
    }

    boolean run(Test test, ITestInvocationListener listener) throws DeviceNotAvailableException {
        synchronized (test) {
            // Check if the test has already completed (e.g., as a dependency of another test)
            if (test.mResult.isPresent()) {
                return test.mResult.get();
            }

            TestDescription testId = TestDescription.fromString(test.mName);
            for (Test dep : test.mResolvedDependencies) {
                if (!run(dep, listener)) {
                    synchronized (listener) {
                        listener.testIgnored(testId);
                    }
                    return false;
                }
            }

            String error = null;
            long startTime = System.currentTimeMillis();
            try {
                CLog.i("Running ART test %s", test.mName);
                try {
                    error = executeCommands(test.mCommands);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            } catch (DeviceNotAvailableException e) {
                error = e.toString();
                throw e;
            } finally {
                long endTime = System.currentTimeMillis();
                // Check if it might be an issue with the device.
                if (error != null) {
                    adbHealthCheck();
                }
                synchronized (listener) {
                    listener.testStarted(testId, startTime);
                    if (error != null) {
                        listener.testFailed(testId, FailureDescription.create(error));
                    }
                    listener.testEnded(testId, endTime, Collections.emptyMap());
                }
                test.mResult = Optional.of(error == null);
            }
            return error == null;
        }
    }

    String executeCommands(List<Command> commands)
            throws DeviceNotAvailableException, InterruptedException {
        for (Command cmd : commands) {
            if (cmd.mKind.equals("push")) {
                if (cmd.mArgs.size() != 2) {
                    throw new RuntimeException("Invalid adb push command: " + cmd.mArgs);
                }
                File src = new File(mRunnerDir, cmd.mArgs.get(0));
                String dst = cmd.mArgs.get(1);

                mPushSemaphore.acquire();
                try {
                    if (!adbPush(src, dst)) {
                        return "Failed to push '" + src + "'";
                    }
                } finally {
                    mPushSemaphore.release();
                }
            } else if (cmd.mKind.equals("shell")) {
                mTestSemaphore.acquire();
                try {
                    String shellCmd = String.join(" ", cmd.mArgs);
                    CommandResult res =
                            mDevice.executeShellV2Command(
                                    shellCmd, ADB_TIMEOUT, TimeUnit.SECONDS, ADB_RETRIES);
                    if (res.getStatus() != CommandStatus.SUCCESS) {
                        return String.format(
                                "stdout:\n%s\nstderr:\n%s", res.getStdout(), res.getStderr());
                    }
                } finally {
                    mTestSemaphore.release();
                }
            } else {
                throw new RuntimeException("Unknown command kind: " + cmd.mKind);
            }
        }
        return null;
    }

    void clean() throws DeviceNotAvailableException {
        mDevice.deleteFile("/data/local/tmp/art");
    }

    boolean adbPush(File src, String dst) throws DeviceNotAvailableException {
        for (int i = 1; i <= ADB_RETRIES; i++) {
            if (src.isDirectory() ? mDevice.pushDir(src, dst) : mDevice.pushFile(src, dst)) {
                return true;
            }
            adbHealthCheck();
            CLog.e("Retry %s of push %s -> %s", i, src, dst);
            try {
                TimeUnit.SECONDS.sleep(1 << i); // Explonential increase.
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
        return false;
    }

    // Check device health by executing trivial shell command.
    void adbHealthCheck() throws DeviceNotAvailableException {
        CLog.e("Device health check using 'adb shell echo ping'");
        String cmd = "echo ping";
        CommandResult res = mDevice.executeShellV2Command(cmd);
        String stdout = res.getStdout().strip();
        if (res.getStatus() != CommandStatus.SUCCESS || !stdout.equals("ping")) {
            throw new DeviceNotAvailableException("device unavailable", mDevice.getSerialNumber());
        }
    }

    @Override
    public Collection<IRemoteTest> split(int shardCount) {
        Collection<IRemoteTest> shards = new ArrayList<>(shardCount);
        for (int i = 0; i < shardCount; i++) {
            // Clone this class, even if it is derived class (used for testing).
            ArtTest shard;
            try {
                shard = this.getClass().getDeclaredConstructor().newInstance();
            } catch (InstantiationException
                    | IllegalAccessException
                    | InvocationTargetException
                    | NoSuchMethodException e) {
                throw new RuntimeException(e);
            }
            try {
                OptionCopier.copyOptions(this, shard);
            } catch (ConfigurationException e) {
                CLog.e("failed to copy ART test options: %s", e.getMessage());
                throw new RuntimeException(e);
            }
            shard.mShardIndex = i;
            shard.mShardCount = shardCount;
            shard.mAbi = this.mAbi;
            shard.mIncludeFilters = new TreeSet<>(this.mIncludeFilters);
            shard.mExcludeFilters = new TreeSet<>(this.mExcludeFilters);
            shards.add(shard);
        }
        return shards;
    }
}
