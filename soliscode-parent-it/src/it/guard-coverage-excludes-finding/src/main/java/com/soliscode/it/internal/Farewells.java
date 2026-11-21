/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.internal;

/// Builds farewells. No test calls it, so the module is below its 0.90 minimum unless it is left out.
public final class Farewells {

    /// Not instantiated.
    private Farewells() {
    }

    /// Returns the farewell for a name.
    ///
    /// @param name the name to bid farewell
    /// @return the farewell
    public static String farewell(final String name) {
        final String start = "Goodbye, ";
        final String farewell = start + name;
        return farewell;
    }
}
