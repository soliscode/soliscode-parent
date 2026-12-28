/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/// Counts one property's tries and writes them, with a hash of its inputs, under the build's name: a property Surefire
/// and Failsafe pass on, or the fuzz search's environment variable. A mutation run has neither, since Mutastic starts
/// its own JVMs, without the build's user properties.
final class Tries {

    private final String property;
    private int count;
    private int inputs;

    Tries(final String name) {
        this.property = name;
    }

    void add(final String input) {
        count++;
        inputs = 31 * inputs + input.hashCode();
    }

    void write() {
        String search = System.getenv().getOrDefault("SOLISCODE_IT_BUILD", "mutation");
        Path file = Path.of("target/tries", System.getProperty("soliscode.it.build", search), property);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, count + " " + inputs + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
