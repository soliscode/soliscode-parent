/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes a marker for each integration test that ran, in the directory the marker property names. */
final class Markers {

    private Markers() {
    }

    static void write(final String test) throws IOException {
        Path directory = Path.of(System.getProperty("basedir"), "target", "markers", System.getProperty("marker"));
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(test), "ran");
    }
}
