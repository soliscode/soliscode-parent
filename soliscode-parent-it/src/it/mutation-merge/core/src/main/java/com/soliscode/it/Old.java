/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/// Code on the base branch, whose test asserts nothing.
public final class Old {

    /// Creates one.
    public Old() {
        // nothing to set up
    }

    /// Returns the next number.
    ///
    /// @param value the number
    /// @return the result
    public int next(final int value) {
        return value + 1;
    }
}
