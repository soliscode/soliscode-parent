/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/// A measured case that is not a JMH benchmark: a paced load, a latency test, a multi-process topology. A module
/// lists its scenarios in `META-INF/services/com.soliscode.performance.PerformanceScenario` in its test resources;
/// the runner runs each point [#repeats()] times, each in a fresh JVM, and takes each metric's mean and error over
/// the repeats.
public interface PerformanceScenario {

    /// The fewest repeats a point may have: fewer give an error that means nothing.
    int MINIMUM_REPEATS = 5;

    /// Returns the scenario's name, unique in the module.
    ///
    /// @return the name
    String name();

    /// Returns the scenario's parameter points, one case each; a scenario without parameters has one empty point.
    ///
    /// @return the points
    List<Map<String, String>> points();

    /// Runs one point once, in the JVM the runner started for it.
    ///
    /// @param context the module's JVM options and a scratch directory
    /// @param point the point's parameters
    /// @return what the run measured
    /// @throws Exception if the run fails, which fails the gate's run
    ScenarioResult run(ScenarioContext context, Map<String, String> point) throws Exception;

    /// Returns how long one run of the point takes, for the gate's time estimate.
    ///
    /// @param point the point's parameters
    /// @return the estimate
    Duration estimate(Map<String, String> point);

    /// Returns how many times each point is run; at least [#MINIMUM_REPEATS].
    ///
    /// @return the repeats, 10 by default
    default int repeats() {
        return 10;
    }
}
