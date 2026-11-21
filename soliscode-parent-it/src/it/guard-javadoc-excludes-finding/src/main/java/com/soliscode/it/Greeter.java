/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Builds greetings.
public class Greeter {

    /// Creates a greeter.
    public Greeter() {
        // nothing to set up
    }

    protected String greet(final String name) {
        return "Hello, " + name;
    }
}
