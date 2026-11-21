/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.impl;

import com.soliscode.it.api.Greeting;

/** The implementation, which uses the api. */
public class Greeter {

    /** Creates a greeter. */
    public Greeter() {
        // no state
    }

    /**
     * Greets.
     *
     * @param name a name
     * @return the greeting
     */
    public String greet(final String name) {
        return Greeting.WORD + ", " + name;
    }
}
