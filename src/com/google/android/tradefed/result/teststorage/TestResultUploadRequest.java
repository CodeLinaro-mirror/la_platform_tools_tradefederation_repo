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

import com.google.api.services.androidbuildinternal.v3.model.TestResult;
import java.util.List;

/**
 * Represents a request to upload test results to the AnTS Test Result service.
 *
 * <p>
 * This class encapsulates the test results and the set of associated log
 * associations.
 */
public class TestResultUploadRequest {
  /* The test result to upload. */
  private final TestResult mTestResult;

  /*
   * The log associations, if any, for the test result. These can only be uploaded
   * after the test result has been uploaded, as they depend on the test result's
   * assigned test result ID.
   */
  private final List<LogAssociation> mLogAssociations;

  /**
   * Creates a new {@code TestResultUploadRequest}.
   *
   * @param testResult      The test result to upload.
   * @param logAssociations The list of log associations to upload.
   */
  public TestResultUploadRequest(TestResult testResult, List<LogAssociation> logAssociations) {
    if (testResult == null) {
      throw new NullPointerException("testResult cannot be null");
    }
    if (logAssociations == null) {
      throw new NullPointerException("logAssociations cannot be null");
    }
    mTestResult = testResult;
    mLogAssociations = logAssociations;
  }

  /**
   * Returns the test result.
   *
   * @return The test result.
   */
  public TestResult getTestResult() {
    return mTestResult;
  }

  /**
   * Returns the log associations.
   *
   * @return The list of log associations.
   */
  public List<LogAssociation> getLogAssociations() {
    return mLogAssociations;
  }
}
