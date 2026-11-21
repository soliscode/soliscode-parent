/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.plugin.fixture;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/// Reads the fixtures a run's `soliscode.performance.fixture.` properties name, found by the plugin with
/// `ServiceLoader` on its own class loader.
public interface FixtureSource {

    /// Reads the fixtures the properties name.
    ///
    /// @param basedir the module's directory, which each fixture's path is relative to
    /// @param properties each fixture property, by its name after `soliscode.performance.fixture.`: `host`,
    ///                   `machine`, `raw` or `clock`
    /// @return the fixtures read, each empty where its property is not given
    /// @throws IOException if a fixture cannot be read
    Fixtures read(Path basedir, Map<String, String> properties) throws IOException;
}
