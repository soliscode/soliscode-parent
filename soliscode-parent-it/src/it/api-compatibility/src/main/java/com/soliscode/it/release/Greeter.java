/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.release;

/** Something that greets. */
public interface Greeter {
    /**
     * Greets.
     *
     * @param name who to greet
     * @return the greeting
     */
    String greet(String name);

    /**
     * Greets everyone.
     *
     * @return the greeting
     */
    default String greetAll() {
        return greet("all");
    }
}
