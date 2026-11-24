/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.support;

/// Stands in for a library's test support, which the published Javadoc leaves out.
public final class Fixtures {

    private Fixtures() {
    }

    /// Returns a word for a test.
    ///
    /// @return the word
    public static String word() {
        return "fixture";
    }
}
