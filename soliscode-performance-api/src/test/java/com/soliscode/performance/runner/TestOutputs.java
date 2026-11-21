/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.performance.runner;

import java.net.URISyntaxException;
import java.nio.file.Path;

/// The tests' own output directory, which stands for a module's in the runner's request.
final class TestOutputs {

    private TestOutputs() {
    }

    static Path directory() {
        try {
            return Path.of(TestOutputs.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
