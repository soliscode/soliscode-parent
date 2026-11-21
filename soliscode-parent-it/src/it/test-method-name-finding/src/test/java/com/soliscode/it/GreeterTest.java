/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterTest {

    @Test
    void greet_name_returnsGreeting() {
        assertEquals("Hello, Ada", greet_helper("Ada"));
    }

    @org.junit.jupiter.api.Test
    void greet_otherName_returnsGreeting() {
        assertEquals("Hello, Alan", greet_helper("Alan"));
    }

    // A helper, not a test: held to MethodName like any method in test code, so its underscore is a finding too
    private static String greet_helper(final String name) {
        return new Greeter().greet(name);
    }
}
