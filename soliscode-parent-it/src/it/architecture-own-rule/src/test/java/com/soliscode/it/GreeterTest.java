/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import com.soliscode.it.api.Greeting;
import com.soliscode.it.impl.Greeter;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterTest {

    @Test
    void greetReturnsGreeting() {
        assertEquals("Hello, Ada", new Greeter().greet("Ada"));
        assertEquals("Hello", Greeting.WORD);
    }
}
