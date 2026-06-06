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

import com.android.tradefed.metrics.proto.MetricMeasurement.DataType;
import com.android.tradefed.metrics.proto.MetricMeasurement.DoubleValues;
import com.android.tradefed.metrics.proto.MetricMeasurement.Measurements;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric.Builder;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.util.HashMap;

/** Unit tests for {@link MetricUtils}. */
@RunWith(JUnit4.class)
public class MetricUtilsTest {

    @Test
    public void testConvertToDouble_emptyMap() {
        HashMap<String, Metric> tfMetrics = new HashMap<>();
        HashMap<String, Double> result = MetricUtils.convertValueToDouble(tfMetrics);
        assertTrue(result.isEmpty());
    }

    @Test
    public void testConvertToDouble_converted() {
        HashMap<String, Metric> tfMetrics = new HashMap<>();

        Measurements measure_int = Measurements.newBuilder().setSingleInt(5).build();
        Builder metricBuilder =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_int);
        tfMetrics.put("integer", metricBuilder.build());

        Measurements measure_double = Measurements.newBuilder().setSingleDouble(5.5d).build();
        Builder metricBuilder_double =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_double);
        tfMetrics.put("double", metricBuilder_double.build());

        HashMap<String, Double> result = MetricUtils.convertValueToDouble(tfMetrics);
        assertEquals(2, result.size());
        assertEquals(Double.valueOf(5), result.get("integer"));
        assertEquals(Double.valueOf(5.5d), result.get("double"));
    }

    @Test
    public void testConvertToDouble_not_converted() {
        HashMap<String, Metric> tfMetrics = new HashMap<>();

        Builder metricBuilder = Metric.newBuilder().setType(DataType.RAW);
        tfMetrics.put("no_measurement", metricBuilder.build());

        DoubleValues doubleValues =
                DoubleValues.newBuilder().addDoubleValue(5.5d).addDoubleValue(6.5d).build();
        Measurements measure_double =
                Measurements.newBuilder().setDoubleValues(doubleValues).build();
        Builder metricBuilder_double =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_double);
        tfMetrics.put("double", metricBuilder_double.build());

        HashMap<String, Double> result = MetricUtils.convertValueToDouble(tfMetrics);
        assertEquals(0, result.size());
    }

    @Test
    public void testConvertToDouble_string_value() {
        HashMap<String, Metric> tfMetrics = new HashMap<>();

        Measurements measure_int = Measurements.newBuilder().setSingleString("5").build();
        Builder metricBuilder =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_int);
        tfMetrics.put("integer_string", metricBuilder.build());

        Measurements measure_string = Measurements.newBuilder().setSingleString("string").build();
        Builder metricBuilder_string =
                Metric.newBuilder().setType(DataType.RAW).setMeasurements(measure_string);
        tfMetrics.put("string_string", metricBuilder_string.build());

        HashMap<String, Double> result = MetricUtils.convertValueToDouble(tfMetrics);
        assertEquals(1, result.size());
        assertEquals(Double.valueOf(5), result.get("integer_string"));
    }
}
