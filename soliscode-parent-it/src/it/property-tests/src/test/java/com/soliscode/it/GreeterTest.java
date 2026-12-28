/*
 * Copyright 2025 Evan Bergstrom
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soliscode.it;

import org.junit.jupiter.api.Test;

import static io.proptastic.Proptastic.forAll;
import static io.proptastic.Proptastic.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GreeterTest {

    @Test
    void greetKeepsTheName() {
        Tries tries = new Tries("unit-default");
        forAll(strings()).check(name -> {
            tries.add(name);
            assertEquals("Hello, " + name, new Greeter().greet(name));
        });
        tries.write();
    }

    @Test
    void greetKeepsTheNameInMoreTries() {
        Tries tries = new Tries("unit-own");
        forAll(strings()).tries(250).check(name -> {
            tries.add(name);
            assertEquals("Hello, " + name, new Greeter().greet(name));
        });
        tries.write();
    }
}
