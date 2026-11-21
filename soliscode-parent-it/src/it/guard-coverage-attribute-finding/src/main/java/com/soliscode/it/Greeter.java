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
        return "Hello, " + name;
    }

    /// Returns the farewell for a name.
    ///
    /// @param name the name to bid farewell
    /// @return the farewell
    public String farewell(final String name) {
        final String farewell = "Goodbye, " + name;
        return farewell;
    }
}
