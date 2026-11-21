/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin.fixture;

import java.io.IOException;
import java.nio.file.Path;

/// Writes a launch's raw output in place of the runner, which is then not started.
@FunctionalInterface
public interface RawFixture {

    /// Writes the raw output of a launch into the raw directory.
    ///
    /// @param remeasure whether the launch is a re-measure of a regressed case, not the run's first
    /// @param raw the launch's raw directory
    /// @throws IOException if it cannot be written
    void write(boolean remeasure, Path raw) throws IOException;
}
