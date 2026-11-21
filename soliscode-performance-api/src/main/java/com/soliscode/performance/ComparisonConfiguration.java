/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/// One configuration of an A/B comparison, the plugin's `compare` goal: what is started before the module's cases
/// run under it and stopped after, and what is frozen and resumed during each measurement, at the times it names.
/// A module names its configurations in its plugin configuration, by id and class; a class has a public
/// no-argument constructor.
public interface ComparisonConfiguration {

    /// Returns the project factors this configuration adds to the module's own host-key factors, its value winning
    /// for a name in both, so that its key says what differs (`feed=on`).
    ///
    /// @return the factors, by name; none by default
    default Map<String, String> hostFactors() {
        return Map.of();
    }

    /// Starts the configuration, before the cases run under it.
    ///
    /// @param context the configuration's id and a scratch directory
    /// @throws Exception if it cannot start, which fails that run of the comparison
    void start(ComparisonContext context) throws Exception;

    /// Stops the configuration, after the cases ran under it.
    ///
    /// @throws Exception if it cannot stop
    void stop() throws Exception;

    /// Returns how far into each measurement [#freeze()] is called, if the configuration freezes anything.
    ///
    /// @return the time, or empty for none
    default Optional<Duration> freezeAt() {
        return Optional.empty();
    }

    /// Returns how far into each measurement [#resume()] is called, after [#freezeAt()].
    ///
    /// @return the time, or empty for none
    default Optional<Duration> resumeAt() {
        return Optional.empty();
    }

    /// Freezes what the configuration started, such as a broker stopped with `kill -STOP`.
    ///
    /// @throws Exception if it cannot freeze
    default void freeze() throws Exception {
        // nothing to freeze unless the configuration says so
    }

    /// Resumes what [#freeze()] froze.
    ///
    /// @throws Exception if it cannot resume
    default void resume() throws Exception {
        // nothing to resume unless the configuration says so
    }
}
