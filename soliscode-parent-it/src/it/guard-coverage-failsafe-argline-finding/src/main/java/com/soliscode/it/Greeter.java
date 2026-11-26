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

    /// Returns the farewell for a name, which only the integration test calls.
    ///
    /// @param name the name to take leave of
    /// @return the farewell
    public String farewell(final String name) {
        final StringBuilder farewell = new StringBuilder("Goodbye");
        farewell.append(", ");
        farewell.append(name);
        farewell.append('.');
        farewell.append(" See you soon.");
        return farewell.toString();
    }
}
