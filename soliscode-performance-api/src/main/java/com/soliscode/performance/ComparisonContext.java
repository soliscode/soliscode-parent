/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance;

import java.nio.file.Path;

/// What the runner gives a configuration of an A/B comparison when it starts it.
///
/// @param configurationId the configuration's id in the module's plugin configuration
/// @param scratchDirectory a directory the configuration may write in, its own, kept across its runs of one
///                         comparison
public record ComparisonContext(String configurationId, Path scratchDirectory) {

    /// Checks the id.
    ///
    /// @param configurationId the configuration's id
    /// @param scratchDirectory a directory the configuration may write in
    public ComparisonContext {
        Names.requireName(configurationId, "a comparison configuration's id");
    }
}
