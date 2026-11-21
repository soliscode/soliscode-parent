/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.impl;

/** The implementation. */
public class Greeter {

    /** Creates a greeter. */
    public Greeter() {
        // no state
    }

    /**
     * The word.
     *
     * @return Hello
     */
    public String word() {
        return "Hello";
    }

    /**
     * Greets.
     *
     * @param name a name
     * @return the greeting
     */
    public String greet(final String name) {
        return word() + ", " + name;
    }
}
