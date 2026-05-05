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
package com.android.tradefed.testtype.suite.params;

import com.android.tradefed.config.IConfiguration;
import com.android.tradefed.config.IDeviceConfiguration;
import com.android.tradefed.targetprep.ITargetPreparer;
import com.android.tradefed.targetprep.RunOnPccSandboxTargetPreparer;
import com.android.tradefed.targetprep.TestAppInstallSetup;

import java.util.List;

/** Handler for {@link ModuleParameters#RUN_ON_PCC_SANDBOX}. */
public class RunOnPccSandboxHandler implements IModuleParameterHandler {

    /** {@inheritDoc} */
    @Override
    public String getParameterIdentifier() {
        return "run-on-pcc-sandbox";
    }

    /** {@inheritDoc} */
    @Override
    public void addParameterSpecificConfig(IConfiguration moduleConfiguration) {
        for (IDeviceConfiguration deviceConfig : moduleConfiguration.getDeviceConfig()) {
            List<ITargetPreparer> preparers = deviceConfig.getTargetPreparers();
            preparers.add(new RunOnPccSandboxTargetPreparer());

            for (ITargetPreparer preparer : preparers) {
                if (preparer instanceof TestAppInstallSetup) {
                    ((TestAppInstallSetup) preparer)
                            .transformTestFileNames(
                                    name -> {
                                        if (name.endsWith(".apk") && !name.endsWith("-pcc.apk")) {
                                            return name.replace(".apk", "-pcc.apk");
                                        }
                                        return name;
                                    });
                }
            }
        }
    }

    /** {@inheritDoc} */
    @Override
    public void applySetup(IConfiguration moduleConfiguration) {
        // nothing to do here, move along.
    }
}
