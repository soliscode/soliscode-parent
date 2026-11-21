/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Builds greetings.
public final class Greeter {

    /// Creates a greeter.
    public Greeter() {
        // nothing to set up
    }

    /// Returns the greeting for a name.
    ///
    /// @param name the name to greet
    /// @return the greeting
    public String greet(final String name) {
        if (name.isEmpty()) {
            return null;
        }
        return "Hello, " + name;
    }
}
