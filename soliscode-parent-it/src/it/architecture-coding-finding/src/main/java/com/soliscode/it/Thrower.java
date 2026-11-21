/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/** Throws a generic exception. */
public class Thrower {

    /**
     * Refuses an empty name.
     *
     * @param name a name
     */
    public void check(final String name) {
        if (name.isEmpty()) {
            throw new RuntimeException("empty");
        }
    }
}
