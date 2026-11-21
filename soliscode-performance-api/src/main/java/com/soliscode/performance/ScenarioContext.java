/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.nio.file.Path;
import java.util.List;

/// What the runner gives a scenario's run of a point.
///
/// @param jvmOptions the module's declared JVM options, for a scenario that starts processes of its own
/// @param scratchDirectory a directory the run may write in, emptied before it
public record ScenarioContext(List<String> jvmOptions, Path scratchDirectory) {

    /// Copies the options.
    ///
    /// @param jvmOptions the module's declared JVM options
    /// @param scratchDirectory a directory the run may write in
    public ScenarioContext {
        jvmOptions = List.copyOf(jvmOptions);
    }
}
