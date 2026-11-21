/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin;

import com.soliscode.performance.MetricKind;

/// One metric of a case as the runner measured it, converted to its kind's canonical unit (design.md, section 5.2).
///
/// @param name the metric's name: `score` for a JMH benchmark's primary metric, `p50` to `p99.9` for a SampleTime
///             case's percentiles, JMH's name for a secondary one (`gc.alloc.rate.norm`), the scenario's name for a
///             scenario's
/// @param kind what it measures, which decides how it is compared
/// @param unit its kind's canonical unit (a count's own)
/// @param value its value: JMH's score, or a mean over iterations or repeats
/// @param error JMH's error, or the same over the iterations or repeats: the half-width of the 99.9% Student-t
///              interval
/// @param samples the samples it was measured from
/// @param sourceUnit the unit it was reported in
record MeasuredMetric(String name, MetricKind kind, String unit, double value, double error, int samples,
                      String sourceUnit) {
}
