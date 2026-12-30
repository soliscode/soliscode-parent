/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it.release;

/** Greetings. */
public final class Greetings {
    private Greetings() { }

    /**
     * Says hello.
     *
     * @return the word
     */
    public static String hello() {
        return "hello";
    }

    /**
     * Says goodbye.
     *
     * @return the word
     */
    public static String goodbye() {
        return "goodbye";
    }

    /**
     * Says welcome.
     *
     * @return the word
     */
    public static String welcome() {
        return "welcome";
    }
}
