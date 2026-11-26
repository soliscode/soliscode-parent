/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

/** Fails the architecture gate (a generic exception), the Javadoc gate (an undocumented method) and, untested, the
 * coverage gate. */
public class Thrower {

    public void check(final String name) {
        if (name.isEmpty()) {
            throw new RuntimeException("empty");
        }
    }
}
